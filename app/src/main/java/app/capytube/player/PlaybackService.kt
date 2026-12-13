package app.capytube.player

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.ConnectivityManager
import android.os.PowerManager
import android.util.Log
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
import androidx.media3.exoplayer.trackselection.AdaptiveTrackSelection
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.util.EventLogger
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.capytube.App
import app.capytube.BuildConfig
import app.capytube.MainActivity
import app.capytube.Notice
import app.capytube.R
import app.capytube.data.SkipSegment
import app.capytube.data.attempt
import app.capytube.data.extractor.best
import app.capytube.data.local.Saved
import app.capytube.data.local.Choice
import app.capytube.data.local.Switch
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException

/** Owns the player, so sound keeps going when the app is not on screen. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private val app get() = application as App
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val recovery = Recovery()
    private val evenVolume = EvenVolume()
    private lateinit var player: ExoPlayer
    private lateinit var speed: DefaultBandwidthMeter

    /** The phone's player, or the TV while the video is shown there. */
    private lateinit var active: Player
    private var session: MediaSession? = null
    private val events = Events()
    private var ticker: Job? = null
    private var skips: List<SkipSegment> = emptyList()

    override fun onCreate() {
        super.onCreate()
        running = true
        // A short read of what is already in memory. The player needs it now.
        val (wifi, mobile) = runBlocking { app.settings.speed(wifi = true) to app.settings.speed(wifi = false) }
        speed = DefaultBandwidthMeter.Builder(this)
            .setInitialBitrateEstimate(C.NETWORK_TYPE_WIFI, startingSpeed(wifi, 12_000_000))
            .setInitialBitrateEstimate(C.NETWORK_TYPE_5G_NSA, startingSpeed(mobile, 12_000_000))
            .setInitialBitrateEstimate(C.NETWORK_TYPE_5G_SA, startingSpeed(mobile, 12_000_000))
            .setInitialBitrateEstimate(C.NETWORK_TYPE_4G, startingSpeed(mobile, 7_000_000))
            .build()
        // The skip length chosen in the settings; it takes effect the next time the player starts.
        val step = app.settings.value(Choice.SeekStep)
        val (back, ahead) = when (step) {
            5 -> CommandButton.ICON_SKIP_BACK_5 to CommandButton.ICON_SKIP_FORWARD_5
            15 -> CommandButton.ICON_SKIP_BACK_15 to CommandButton.ICON_SKIP_FORWARD_15
            30 -> CommandButton.ICON_SKIP_BACK_30 to CommandButton.ICON_SKIP_FORWARD_30
            else -> CommandButton.ICON_SKIP_BACK_10 to CommandButton.ICON_SKIP_FORWARD_10
        }
        player = ExoPlayer.Builder(this)
            .setBandwidthMeter(speed)
            // Left alone, the player would first show everything it had loaded in a low quality, up to a
            // minute of it. This way it changes after a few seconds and throws the blurred rest away.
            .setTrackSelector(DefaultTrackSelector(this, AdaptiveTrackSelection.Factory(3_000, 20_000, 5_000, 1919, 1079, 0.8f)))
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
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(step * 1000L)
            .setSeekForwardIncrementMs(step * 1000L)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredVideoMimeTypes(MimeTypes.VIDEO_AV1, MimeTypes.VIDEO_VP9, MimeTypes.VIDEO_H264)
            .build()
        active = player
        player.addListener(events)
        if (BuildConfig.DEBUG) player.addAnalyticsListener(EventLogger("CapyPlayer"))
        scope.launch {
            app.settings.switches.collect {
                player.skipSilenceEnabled = it.getValue(Switch.SkipSilence)
                evenVolume.apply(player.audioSessionId, it.getValue(Switch.EvenVolume))
            }
        }

        // Made here and not by the library, which would make it one that phones may hide from the lock screen.
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.now_playing), NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val standard = DefaultMediaNotificationProvider.Builder(this).setChannelId(CHANNEL).setChannelName(R.string.now_playing).build()
        standard.setSmallIcon(R.drawable.ic_notification)
        setMediaNotificationProvider(OwnCard(this, standard) { app.settings.isOn(Switch.OwnCard) })
        scope.launch { app.settings.switches.map { it.getValue(Switch.OwnCard) }.distinctUntilChanged().drop(1).collect { triggerNotificationUpdate() } }

        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_PLAYER, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, player).setCallback(Callback()).setSessionActivity(open)
            .setMediaButtonPreferences(
                listOf(
                    button(back, Player.COMMAND_SEEK_BACK, R.string.seek_back, CommandButton.SLOT_BACK_SECONDARY),
                    button(ahead, Player.COMMAND_SEEK_FORWARD, R.string.seek_forward, CommandButton.SLOT_FORWARD_SECONDARY),
                ),
            )
            .build()
        scope.launch { app.tv.target.collectLatest(::moveTo) }
    }

    private fun button(icon: Int, command: Int, name: Int, slot: Int) =
        CommandButton.Builder(icon).setPlayerCommand(command).setDisplayName(getString(name)).setSlots(slot, CommandButton.SLOT_OVERFLOW).build()

    /** Carries the queue and the position over to a TV, or back to the phone, where it waits for play. */
    private suspend fun moveTo(device: TvDevice?) {
        if (device == app.tv.current.value) return
        val next = if (device == null) player else attempt { TvPlayer.open(app, device) { app.tv.target.value = null } }.getOrElse {
            Log.w("CapyTube", "No connection to the TV", it)
            app.notices.tryEmit(Notice.Text(R.string.tv_failed))
            app.tv.target.value = app.tv.current.value
            return
        }
        val before = active
        val items = (0 until before.mediaItemCount).map(before::getMediaItemAt)
        val index = before.currentMediaItemIndex
        val position = before.currentPosition
        savePosition()
        before.stop()
        before.clearMediaItems()
        if (next !== player) next.addListener(events)
        active = next
        session?.player = next
        app.tv.current.value = device
        if (items.isNotEmpty()) {
            next.setMediaItems(items, index, position)
            next.prepare()
            next.playWhenReady = device != null
        }
        if (before !== player) before.release()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        running = false
        note(playing = false)
        scope.cancel()
        evenVolume.release()
        session?.release()
        if (active !== player) active.release()
        player.release()
        app.tv.target.value = null
        app.tv.current.value = null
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
                attempt { mediaItems.map { if (it.mediaMetadata.title == null) playableItem(it.mediaId) else waitingItem(it) } }.onSuccess(result::set).onFailure(result::setException)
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

    /** One for later comes with its title. It is looked up when its turn comes, so long lists start at once. */
    private suspend fun waitingItem(item: MediaItem): MediaItem =
        (app.offline.item(item.mediaId)?.buildUpon() ?: item.buildUpon().setUri(Offline.address(item.mediaId, hls = false)).setMimeType(MimeTypes.APPLICATION_MPD))
            .setMediaId(item.mediaId).setMediaMetadata(item.mediaMetadata).build()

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
                if (active.currentMediaItem?.mediaId == id) skips = found
            }
            // Failing to note it in the account must never disturb playback.
            if (!app.settings.isOn(Switch.Incognito)) app.background.launch { attempt { app.innerTube.markWatched(id) } }
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) = evenVolume.apply(audioSessionId, app.settings.isOn(Switch.EvenVolume))

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            ticker?.cancel()
            note(isPlaying)
            if (isPlaying) ticker = scope.launch { tick() } else savePosition()
        }

        override fun onPlayerError(error: PlaybackException) {
            if (active !== player) return
            val id = player.currentMediaItem?.mediaId ?: return
            // YouTube said no for good, such as for children's videos. Trying again will not help.
            val refused = generateSequence<Throwable>(error) { it.cause }.any { it is ContentNotAvailableException }
            val action = if (refused) Recovery.Action.GiveUp else recovery.onError(error.errorCode, Recovery.httpStatus(error))
            if (action == Recovery.Action.GiveUp) {
                // A queue does not stop at one video that cannot be played.
                if (player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.prepare()
                }
                return
            }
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
            val now = active.currentPosition
            val tuning = app.tuning
            val loopStart = tuning.loopStart
            val loopEnd = tuning.loopEnd
            if (loopStart != null && loopEnd != null && now >= loopEnd) active.seekTo(loopStart)
            skips.firstOrNull { now >= it.startMs && now < it.endMs - 250 }?.let { segment ->
                // Once only: going back into a part on purpose must be possible.
                skips = skips - segment
                active.seekTo(segment.endMs)
                app.notices.tryEmit(Notice.Skipped(segment.category))
            }
            if (player.pauseAtEndOfMediaItems != tuning.stopAfterVideo) player.pauseAtEndOfMediaItems = tuning.stopAfterVideo
            if (tuning.sleepAt in 1..System.currentTimeMillis()) {
                tuning.sleepAt = 0
                active.pause()
            }
            if (n % 20 == 0) savePosition()
            keepControls(n)
            if (n == 40) recovery.onProgress()
            if (n % 120 == 0) countTime(30)
            if (n % 80 == 0 && active === player) app.settings.setSpeed(!getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered, speed.bitrateEstimate)
        }
    }

    private var heard = false

    /** Some phones take the controls away when the app is left, though the sound goes on. Put them back. */
    private fun keepControls(n: Int) {
        val justLeft = app.tuning.listening && !heard
        heard = app.tuning.listening
        val own = app.settings.isOn(Switch.OwnCard) && n % 4 == 0 && getSystemService(PowerManager::class.java).isInteractive
        val gone = n % 12 == 0 && getSystemService(NotificationManager::class.java).activeNotifications.none { it.id == DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID }
        if (justLeft || own || gone) triggerNotificationUpdate()
    }

    private suspend fun countTime(seconds: Int) {
        val today = app.settings.addWatched(seconds)
        val limit = app.settings.dailyLimit.first() * 60
        if (limit > 0 && today >= limit && today - seconds < limit) app.notices.tryEmit(Notice.DailyLimit)
    }

    private fun savePosition() {
        val id = active.currentMediaItem?.mediaId ?: return
        val position = active.currentPosition
        if (position < 1000 || active.isCurrentMediaItemLive) return
        app.background.launch { app.saveProgress(id, position) }
    }

    companion object {
        const val CHANNEL = "playing"

        /** What to expect of the connection: what it gave last time, within reason, or else a decent one. */
        fun startingSpeed(last: Long?, otherwise: Long) = (last ?: otherwise).coerceIn(2_500_000, 40_000_000)

        /** True while there is something to come back to, even if the app's screen was thrown away. */
        @Volatile var running = false; private set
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
