package app.capytube.player

import android.content.ComponentName
import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.capytube.data.VideoItem
import com.google.common.util.concurrent.ListenableFuture
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** One entry of a playback menu. */
data class TrackOption(val label: String, val selected: Boolean, val select: () -> Unit)

/** A video waiting in the queue. [index] is its place in the player's list. */
data class Queued(val index: Int, val id: String, val title: String, val channel: String)

/** The screen's view of the player in [PlaybackService]. */
@OptIn(UnstableApi::class)
class PlayerConnection(private val context: Context) {
    var controller by mutableStateOf<MediaController?>(null); private set
    var currentId by mutableStateOf<String?>(null); private set
    var queue by mutableStateOf<List<Queued>>(emptyList()); private set
    var isPlaying by mutableStateOf(false); private set
    var isBuffering by mutableStateOf(false); private set
    var hasEnded by mutableStateOf(false); private set
    var error by mutableStateOf<PlaybackException?>(null); private set
    var videoSize by mutableStateOf(VideoSize.UNKNOWN); private set
    var speed by mutableFloatStateOf(1f); private set
    var tracks by mutableStateOf(Tracks.EMPTY); private set
    var isLive by mutableStateOf(false); private set

    /** The chosen quality by its short side, or 0 to leave it to the player. */
    var height by mutableIntStateOf(0); private set

    private var onScreen = true
    private var soundOnly = false

    suspend fun connect(): MediaController = controller ?: MediaController
        .Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java)))
        .buildAsync().await().also {
            controller = it
            it.addListener(object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) = read(player)
            })
            read(it)
        }

    private fun read(p: Player) {
        isPlaying = p.isPlaying
        isBuffering = p.playbackState == Player.STATE_BUFFERING && p.playWhenReady
        hasEnded = p.playbackState == Player.STATE_ENDED
        error = p.playerError
        if (p.videoSize.width > 0) videoSize = p.videoSize
        speed = p.playbackParameters.speed
        if (tracks != p.currentTracks) {
            tracks = p.currentTracks
            if (height > 0 && !tracks.isEmpty) applyHeight()
        }
        isLive = p.isCurrentMediaItemLive
        val id = p.currentMediaItem?.mediaId
        if (id != currentId) {
            currentId = id
            videoSize = VideoSize.UNKNOWN
        }
        val waiting = (p.currentMediaItemIndex + 1 until p.mediaItemCount).map {
            val item = p.getMediaItemAt(it)
            Queued(it, item.mediaId, item.mediaMetadata.title?.toString().orEmpty(), item.mediaMetadata.artist?.toString().orEmpty())
        }
        if (waiting != queue) queue = waiting
    }

    /** Replaces what is playing. [next] becomes the queue; null keeps the one there is. */
    suspend fun play(videoId: String, startMs: Long, speed: Float = 1f, height: Int = 0, next: List<VideoItem>? = null) {
        val c = connect()
        val waiting = next?.map(::waiting) ?: (c.currentMediaItemIndex + 1 until c.mediaItemCount).map(c::getMediaItemAt).filter { it.mediaId != videoId }
        // If the new video cannot be loaded, the old one must not go on playing behind the message.
        c.stop()
        c.clearMediaItems()
        videoSize = VideoSize.UNKNOWN
        this.height = height
        c.trackSelectionParameters = c.trackSelectionParameters.buildUpon().clearOverrides().build()
        c.setPlaybackSpeed(speed)
        c.setMediaItem(MediaItem.Builder().setMediaId(videoId).build(), startMs)
        if (waiting.isNotEmpty()) c.addMediaItems(waiting)
        c.prepare()
        c.play()
    }

    suspend fun enqueue(video: VideoItem, next: Boolean) {
        val c = connect()
        if (next) c.addMediaItem(c.currentMediaItemIndex + 1, waiting(video)) else c.addMediaItem(waiting(video))
    }

    private fun waiting(video: VideoItem) = MediaItem.Builder().setMediaId(video.id).setMediaMetadata(
        MediaMetadata.Builder().setTitle(video.title).setArtist(video.channel).setArtworkUri(video.thumbnail.toUri()).build(),
    ).build()

    fun jumpTo(queued: Queued) { controller?.run { seekTo(queued.index, 0); play() } }
    fun dropFromQueue(queued: Queued) { controller?.removeMediaItem(queued.index) }

    fun togglePlay() {
        val c = controller ?: return
        when {
            c.playerError != null -> { c.prepare(); c.play() }
            hasEnded -> { c.seekTo(0); c.play() }
            c.isPlaying -> c.pause()
            else -> c.play()
        }
    }

    fun repeatOne(on: Boolean) { controller?.repeatMode = if (on) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF }

    fun stop() { controller?.run { stop(); clearMediaItems() } }

    /** With no picture on screen there is no reason to download or decode it. */
    fun setOnScreen(on: Boolean) { onScreen = on; applyVideo() }
    fun setSoundOnly(on: Boolean) { soundOnly = on; applyVideo() }

    private fun applyVideo() {
        controller?.run {
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, !onScreen || soundOnly).build()
        }
    }

    fun qualities(autoLabel: String): List<TrackOption> = listOf(TrackOption(autoLabel, height == 0) { chooseHeight(0) }) +
        heights().map { h -> TrackOption(videoEntries().first { it.side == h }.name, height == h) { chooseHeight(h) } }

    /** The qualities this video has, best first. */
    fun heights(): List<Int> = videoEntries().map { it.side }.distinct().sortedDescending()

    fun chooseHeight(h: Int) {
        height = h
        if (h == 0) controller?.run { trackSelectionParameters = trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).build() }
        else applyHeight()
    }

    private fun applyHeight() {
        val all = videoEntries()
        // A remembered quality may not exist here: take the next one below it.
        val side = all.map { it.side }.filter { it <= height }.maxOrNull() ?: return
        val entry = all.filter { it.side == side }.maxBy { (if (it.group.isSelected) 1000 else 0) + it.format.frameRate.toInt() }
        choose(entry)
    }

    /** Only worth showing when a video has dubbed versions. */
    fun audioTracks(): List<TrackOption> = entries(C.TRACK_TYPE_AUDIO)
        .filter { it.format.label != null }
        .sortedByDescending { it.group.isSelected }
        .distinctBy { it.format.label }
        .sortedBy { it.format.label }
        .map { TrackOption(it.format.label!!, it.group.isSelected) { choose(it) } }
        .takeIf { it.size > 1 }.orEmpty()

    private class Entry(val group: Tracks.Group, val index: Int) {
        val format: Format get() = group.getTrackFormat(index)
        val side get() = minOf(format.width, format.height)
        val name get() = "${side}p" + if (format.frameRate > 31) format.frameRate.toInt() else ""
    }

    private fun videoEntries() = entries(C.TRACK_TYPE_VIDEO).filter { it.format.height > 0 }.sortedByDescending { it.format.frameRate }

    private fun entries(type: Int) = tracks.groups.filter { it.type == type }
        .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { Entry(g, it) } }

    private fun choose(entry: Entry) {
        controller?.run {
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setOverrideForType(TrackSelectionOverride(entry.group.mediaTrackGroup, entry.index)).build()
        }
    }
}

private suspend fun <T> ListenableFuture<T>.await(): T = suspendCancellableCoroutine { next ->
    addListener({
        try { next.resume(get()) } catch (e: ExecutionException) { next.resumeWithException(e.cause ?: e) }
    }, Runnable::run)
    next.invokeOnCancellation { cancel(false) }
}
