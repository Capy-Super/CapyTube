package app.capytube.player

import android.app.ActivityManager
import android.app.PendingIntent
import android.content.Intent
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.capytube.App
import app.capytube.BuildConfig
import app.capytube.MainActivity
import app.capytube.Notice
import app.capytube.data.SkipSegment
import app.capytube.data.attempt
import app.capytube.data.extractor.best
import app.capytube.data.local.Saved
import app.capytube.data.local.Switch
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Owns the player, so sound keeps going when the app is not on screen. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val app get() = application as App
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val recovery = Recovery()
    private val evenVolume = EvenVolume()
    private lateinit var player: ExoPlayer
    private var session: MediaSession? = null
    private var ticker: Job? = null
    private var skips: List<SkipSegment> = emptyList()

    override fun onCreate() {
        super.onCreate()
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(app.offline.playing).setLoadErrorHandlingPolicy(FailFastOnExpired))
            .setLoadControl(
                // Start quickly, then keep up to a minute ahead, never more than 64 MB of 4K video.
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(20_000, 60_000, 700, 1_500)
                    .setTargetBufferBytes(64 * 1024 * 1024)
                    .setPrioritizeTimeOverSizeThresholds(false)
                    .setBackBuffer(15_000, true)
                    .build(),
            )
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(10_000)
            .setSeekForwardIncrementMs(10_000)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredVideoMimeTypes(MimeTypes.VIDEO_AV1, MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264)
            .build()
        player.addListener(Events())
        if (BuildConfig.DEBUG) player.addAnalyticsListener(EventLogger("CapyPlayer"))
        scope.launch {
            app.settings.switches.collect {
                player.skipSilenceEnabled = it.getValue(Switch.SkipSilence)
                evenVolume.apply(player.audioSessionId, it.getValue(Switch.EvenVolume))
            }
        }

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setCallback(Callback()).setSessionActivity(open).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        note(playing = false)
        scope.cancel()
        evenVolume.release()
        session?.release()
        player.release()
        session = null
        super.onDestroy()
    }

    private inner class Callback : MediaSession.Callback {
        /** The app only sends video ids; titles and addresses are filled in here. */
        override fun onAddMediaItems(
            mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> {
            val result = SettableFuture.create<List<MediaItem>>()
            scope.launch {
                attempt { mediaItems.map { playableItem(it.mediaId) } }.onSuccess(result::set).onFailure(result::setException)
            }
            return result
        }
    }

    private suspend fun playableItem(id: String): MediaItem {
        val stored = app.offline.item(id)
        val saved = if (stored != null) app.dao.savedOne(Saved.DOWNLOADED, id) else null
        if (stored != null && saved != null) {
            return stored.buildUpon().setMediaId(id).setMediaMetadata(metadata(saved.title, saved.channel, saved.thumbnail)).build()
        }
        val hls = app.resolver.playable(id) is Playable.Hls
        val metadata = attempt { app.resolver.info(id) }.map { metadata(it.name, it.uploaderName, it.thumbnails.best(640)) }
            .getOrElse { app.resolver.backup(id).video.run { metadata(title, channel, thumbnail) } }
        return MediaItem.Builder()
            .setMediaId(id)
            .setUri(Offline.address(id, hls))
            .setMimeType(if (hls) MimeTypes.APPLICATION_M3U8 else MimeTypes.APPLICATION_MPD)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun metadata(title: String, channel: String?, picture: String?) =
        MediaMetadata.Builder().setTitle(title).setArtist(channel).setArtworkUri(picture?.toUri()).build()

    private inner class Events : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            skips = emptyList()
            recovery.onProgress()
            app.tuning.clearLoop()
            val id = mediaItem?.mediaId ?: return
            if (app.settings.isOn(Switch.SponsorBlock)) scope.launch {
                val found = attempt { app.sponsorBlock.segments(id) }.getOrDefault(emptyList())
                if (player.currentMediaItem?.mediaId == id) skips = found
            }
            // Failing to note it in the account must never disturb playback.
            app.background.launch { attempt { app.innerTube.markWatched(id) } }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) = evenVolume.apply(audioSessionId, app.settings.isOn(Switch.EvenVolume))

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            ticker?.cancel()
            note(isPlaying)
            if (isPlaying) ticker = scope.launch { tick() } else savePosition()
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = player.currentMediaItem?.mediaId ?: return
            val action = recovery.onError(error.errorCode, Recovery.httpStatus(error))
            if (action == Recovery.Action.GiveUp) return
            scope.launch {
                delay(recovery.delayMs())
                if (action == Recovery.Action.RefreshAndRetry) app.resolver.invalidate(id)
                if (player.currentMediaItem?.mediaId != id || player.playbackState != Player.STATE_IDLE) return@launch
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) player.seekToDefaultPosition()
                player.prepare()
            }
        }
    }

    /** Left with the system, so after an unexpected end the app can tell whether it was playing. */
    private fun note(playing: Boolean) {
        getSystemService(ActivityManager::class.java).setProcessStateSummary(if (playing) App.PLAYING else ByteArray(0))
    }

    private suspend fun tick() {
        var n = 0
        while (scope.isActive) {
            delay(250)
            n++
            val now = player.currentPosition
            val tuning = app.tuning
            val loopStart = tuning.loopStart
            val loopEnd = tuning.loopEnd
            if (loopStart != null && loopEnd != null && now >= loopEnd) player.seekTo(loopStart)
            skips.firstOrNull { now >= it.startMs && now < it.endMs - 250 }?.let { segment ->
                // Once only: going back into a part on purpose must be possible.
                skips = skips - segment
                player.seekTo(segment.endMs)
                app.notices.tryEmit(Notice.Skipped(segment.category))
            }
            if (player.pauseAtEndOfMediaItems != tuning.stopAfterVideo) player.pauseAtEndOfMediaItems = tuning.stopAfterVideo
            if (tuning.sleepAt in 1..System.currentTimeMillis()) {
                tuning.sleepAt = 0
                player.pause()
            }
            if (n % 20 == 0) savePosition()
            if (n == 40) recovery.onProgress()
            if (n % 120 == 0) countTime(30)
        }
    }

    private suspend fun countTime(seconds: Int) {
        val today = app.settings.addWatched(seconds)
        val limit = app.settings.dailyLimit.first() * 60
        if (limit > 0 && today >= limit && today - seconds < limit) app.notices.tryEmit(Notice.DailyLimit)
    }

    private fun savePosition() {
        val id = player.currentMediaItem?.mediaId ?: return
        val position = player.currentPosition
        if (position < 1000 || player.isCurrentMediaItemLive) return
        app.background.launch { app.saveProgress(id, position) }
    }

    /** An expired address fails for every quality, so go straight to [Recovery] instead of trying them all. */
    private object FailFastOnExpired : DefaultLoadErrorHandlingPolicy() {
        private fun expired(info: LoadErrorHandlingPolicy.LoadErrorInfo) =
            (info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode in setOf(403, 410)

        override fun getFallbackSelectionFor(
            options: LoadErrorHandlingPolicy.FallbackOptions, info: LoadErrorHandlingPolicy.LoadErrorInfo,
        ) = if (expired(info)) null else super.getFallbackSelectionFor(options, info)

        override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo) =
            if (expired(info)) C.TIME_UNSET else super.getRetryDelayMsFor(info)
    }
}
