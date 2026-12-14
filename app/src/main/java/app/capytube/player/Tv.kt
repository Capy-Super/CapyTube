package app.capytube.player

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.DeviceInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import app.capytube.App
import app.capytube.data.attempt
import app.capytube.data.innertube.get
import app.capytube.data.innertube.text
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.Inet4Address
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.roundToInt

data class TvDevice(val name: String, val host: String, val port: Int = 8009)

/** The TVs at home. The screen sets [target]; the playback service follows and reports in [current]. */
class Tv(private val context: Context) {
    val found = MutableStateFlow<List<TvDevice>>(emptyList())
    val target = MutableStateFlow<TvDevice?>(null)
    val current = MutableStateFlow<TvDevice?>(null)

    /** Looks for TVs until cancelled. */
    suspend fun search() {
        val nsd = context.getSystemService(NsdManager::class.java)
        val seen = Channel<NsdServiceInfo>(Channel.UNLIMITED)
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(service: NsdServiceInfo) { seen.trySend(service) }
            override fun onServiceLost(service: NsdServiceInfo) = Unit
            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStartDiscoveryFailed(type: String, error: Int) { seen.close() }
            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit
        }
        found.value = emptyList()
        attempt { nsd.discoverServices("_googlecast._tcp", NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { return }
        try {
            // One after the other: older Android answers only one such question at a time.
            for (service in seen) nsd.resolve(service)?.let { tv -> found.value = (found.value.filter { it.host != tv.host } + tv).sortedBy { it.name } }
            awaitCancellation()
        } finally {
            attempt { nsd.stopServiceDiscovery(listener) }
        }
    }

    @Suppress("DEPRECATION") // The replacement is not in Android 13.
    private suspend fun NsdManager.resolve(service: NsdServiceInfo): TvDevice? = suspendCancellableCoroutine { next ->
        val listener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(info: NsdServiceInfo, error: Int) { if (next.isActive) next.resume(null) }
            override fun onServiceResolved(info: NsdServiceInfo) {
                val name = info.attributes["fn"]?.let(::String) ?: info.serviceName
                // Groups of speakers have no picture; addresses of the newer kind often lead nowhere at home.
                val host = (info.host as? Inet4Address)?.hostAddress
                if (next.isActive) next.resume(host?.let { TvDevice(name, it, info.port) })
            }
        }
        // The kind with an executor came in an update to Android 13; Android 11 only has the old one.
        if (android.os.ext.SdkExtensions.getExtensionVersion(android.os.Build.VERSION_CODES.TIRAMISU) >= 3) resolveService(service, Executor(Runnable::run), listener)
        else resolveService(service, listener)
    }
}

/**
 * The TV, dressed as a player. The media session can hold this in place of the phone's own player,
 * so the buttons in the app, in the notification and on headphones all work without knowing.
 */
@OptIn(UnstableApi::class)
class TvPlayer private constructor(private val app: App, device: TvDevice, private val onLost: () -> Unit) : SimpleBasePlayer(Looper.getMainLooper()) {
    private class Entry(val item: MediaItem)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val link = CastLink(device.host, device.port, scope, ::onMedia, { volume = it; invalidateState() }, onLost)
    private val bridge = TvBridge(app.http)
    private val awake = app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CapyTube:tv")
    @Suppress("DEPRECATION") // Its replacement only works while the screen is on.
    private val wifi = app.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "CapyTube:tv")

    private var entries = emptyList<Entry>()
    private var index = 0
    private var state = Player.STATE_IDLE
    private var wanted = false
    private var problem: PlaybackException? = null
    private var speed = 1f
    private var volume = 0.5f

    /** Where the TV was at [at], in milliseconds. */
    private var position = 0L
    private var at = 0L
    private var moving = false
    private var durationMs = C.TIME_UNSET
    private var live = false

    private var loading: Job? = null
    /** What the TV was told to open, and what its last answers are about. */
    private var address: String? = null
    private var reported: String? = null
    private var mediaSession: String? = null
    private var autoplay = false

    private fun now() = if (moving) position + ((SystemClock.elapsedRealtime() - at) * speed).toLong() else position
    private fun place(ms: Long) { position = ms; at = SystemClock.elapsedRealtime() }

    override fun getState(): State = State.Builder()
        .setAvailableCommands(COMMANDS)
        .setPlaylist(
            entries.mapIndexed { i, entry ->
                MediaItemData.Builder(entry).setMediaItem(entry.item).setIsSeekable(i != index || durationMs != C.TIME_UNSET)
                    .setIsDynamic(i == index && live).setLiveConfiguration(if (i == index && live) MediaItem.LiveConfiguration.UNSET else null)
                    .setDurationUs(if (i == index && durationMs != C.TIME_UNSET) durationMs * 1000 else C.TIME_UNSET).build()
            },
        )
        .setCurrentMediaItemIndex(if (entries.isEmpty()) C.INDEX_UNSET else index)
        .setContentPositionMs(if (moving) PositionSupplier.getExtrapolating(now(), speed) else PositionSupplier.getConstant(position))
        .setPlaybackState(if (entries.isEmpty() && state != Player.STATE_ENDED) Player.STATE_IDLE else state)
        .setPlayWhenReady(wanted, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        .setPlayerError(problem)
        .setPlaybackParameters(PlaybackParameters(speed))
        .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
        .setDeviceInfo(DeviceInfo.Builder(DeviceInfo.PLAYBACK_TYPE_REMOTE).setMaxVolume(STEPS).build())
        .setDeviceVolume((volume * STEPS).roundToInt().coerceIn(0, STEPS))
        .build()

    private fun load(from: Long) {
        loading?.cancel()
        val item = entries.getOrNull(index)?.item ?: return
        problem = null
        moving = false
        mediaSession = null
        address = null
        durationMs = C.TIME_UNSET
        live = false
        state = Player.STATE_BUFFERING
        place(from)
        loading = scope.launch {
            attempt { app.resolver.playable(item.mediaId) }.onFailure { return@launch fail(it) }.onSuccess { playable ->
                live = playable is Playable.Hls
                val url = bridge.offer(playable)
                address = url
                autoplay = wanted
                link.load {
                    put("autoplay", autoplay)
                    if (!live) put("currentTime", position / 1000.0) // otherwise the TV starts at what is happening now
                    putJsonObject("media") {
                        put("contentId", url)
                        put("contentType", if (live) "application/x-mpegurl" else "application/dash+xml")
                        put("streamType", if (live) "LIVE" else "BUFFERED")
                        putJsonObject("metadata") {
                            put("metadataType", 0)
                            put("title", item.mediaMetadata.title?.toString().orEmpty())
                            put("subtitle", item.mediaMetadata.artist?.toString().orEmpty())
                            item.mediaMetadata.artworkUri?.let { picture -> putJsonArray("images") { addJsonObject { put("url", picture.toString()) } } }
                        }
                    }
                }
            }
        }
    }

    private fun fail(cause: Throwable?) {
        problem = PlaybackException("The TV cannot play this", cause, PlaybackException.ERROR_CODE_REMOTE_ERROR)
        place(now())
        moving = false
        state = Player.STATE_IDLE
        invalidateState()
    }

    private fun onMedia(json: JsonElement) {
        when (json["type"].text) {
            "LOAD_FAILED" -> if (address != null) fail(null)
            "MEDIA_STATUS" -> {
                val status = json["status"][0] ?: return
                status["media"]["contentId"].text?.let { reported = it }
                // Late news about the video before this one.
                if (reported == null || reported != address) return
                val first = mediaSession == null
                mediaSession = status["mediaSessionId"].text
                // Play or pause was pressed while the TV was still opening the video.
                if (first && wanted != autoplay) return tell(if (wanted) "PLAY" else "PAUSE")
                status["media"]["duration"].text?.toDoubleOrNull()?.takeIf { it > 0 }?.let { durationMs = (it * 1000).toLong() }
                status["currentTime"].text?.toDoubleOrNull()?.let { place((it * 1000).toLong()) }
                when (status["playerState"].text) {
                    "PLAYING" -> { state = Player.STATE_READY; wanted = true; moving = true }
                    "PAUSED" -> { state = Player.STATE_READY; wanted = false; moving = false }
                    "BUFFERING", "LOADING" -> { state = Player.STATE_BUFFERING; moving = false }
                    "IDLE" -> when (status["idleReason"].text) {
                        "FINISHED" -> finish()
                        "ERROR" -> return fail(null)
                    }
                }
                invalidateState()
                if (speed != 1f && state == Player.STATE_READY && status["playbackRate"].text?.toFloatOrNull() != speed) tellSpeed()
            }
        }
    }

    private fun finish() {
        moving = false
        address = null
        when {
            app.tuning.stopAfterVideo -> { app.tuning.stopAfterVideo = false; wanted = false; state = Player.STATE_ENDED }
            index < entries.lastIndex -> { index++; load(0) }
            else -> { if (durationMs != C.TIME_UNSET) place(durationMs); state = Player.STATE_ENDED }
        }
    }

    private fun tell(type: String, more: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) {
        val session = mediaSession?.toIntOrNull() ?: return
        link.media { put("type", type); put("mediaSessionId", session); more() }
    }

    private fun tellSpeed() = tell("SET_PLAYBACK_RATE") { put("playbackRate", speed.coerceIn(0.5f, 2f)) }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean) = done {
        place(now())
        wanted = playWhenReady
        if (!playWhenReady) moving = false
        if (state == Player.STATE_ENDED && playWhenReady) load(0) else tell(if (playWhenReady) "PLAY" else "PAUSE")
    }

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int) = done {
        val to = if (positionMs == C.TIME_UNSET) 0 else positionMs
        if (mediaItemIndex != index || state == Player.STATE_ENDED || mediaSession == null) {
            index = mediaItemIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0))
            if (state == Player.STATE_IDLE) place(to) else load(to)
        } else {
            place(to)
            tell("SEEK") { put("currentTime", to / 1000.0) }
        }
    }

    override fun handleSetMediaItems(mediaItems: List<MediaItem>, startIndex: Int, startPositionMs: Long) = done {
        entries = mediaItems.map(::Entry)
        index = if (startIndex == C.INDEX_UNSET) 0 else startIndex
        val from = if (startPositionMs == C.TIME_UNSET) 0 else startPositionMs
        if (state == Player.STATE_IDLE) place(from) else load(from)
    }

    override fun handleAddMediaItems(index: Int, mediaItems: List<MediaItem>) = done {
        entries = entries.toMutableList().apply { addAll(index.coerceAtMost(size), mediaItems.map(::Entry)) }
        if (index <= this.index && entries.size > mediaItems.size) this.index += mediaItems.size
    }

    override fun handleRemoveMediaItems(fromIndex: Int, toIndex: Int) = done {
        val playing = entries.getOrNull(index)
        entries = entries.filterIndexed { i, _ -> i !in fromIndex until toIndex }
        val still = entries.indexOf(playing)
        if (still >= 0) index = still
        else {
            index = fromIndex.coerceIn(0, entries.lastIndex.coerceAtLeast(0))
            halt()
            if (entries.isNotEmpty() && state != Player.STATE_IDLE) load(0) else state = Player.STATE_IDLE
        }
    }

    override fun handlePrepare() = done { if (state == Player.STATE_IDLE) load(position) }
    override fun handleStop() = done { place(now()); halt(); state = Player.STATE_IDLE }

    private fun halt() {
        loading?.cancel()
        tell("STOP")
        moving = false
        mediaSession = null
        address = null
    }

    override fun handleSetPlaybackParameters(playbackParameters: PlaybackParameters) = done {
        place(now())
        speed = playbackParameters.speed.coerceIn(0.5f, 2f)
        tellSpeed()
    }

    override fun handleSetDeviceVolume(deviceVolume: Int, flags: Int) = done { loud(deviceVolume) }
    override fun handleIncreaseDeviceVolume(flags: Int) = done { loud((volume * STEPS).roundToInt() + 1) }
    override fun handleDecreaseDeviceVolume(flags: Int) = done { loud((volume * STEPS).roundToInt() - 1) }

    private fun loud(step: Int) {
        volume = step.coerceIn(0, STEPS) / STEPS.toFloat()
        link.setVolume(volume)
    }

    override fun handleRelease() = done {
        loading?.cancel()
        link.close()
        bridge.close()
        if (awake.isHeld) awake.release()
        if (wifi.isHeld) wifi.release()
        scope.launch { delay(2000); scope.cancel() }
    }

    private inline fun done(action: () -> Unit): ListenableFuture<*> {
        action()
        return Futures.immediateVoidFuture()
    }

    companion object {
        private const val STEPS = 20
        private val COMMANDS = Player.Commands.Builder().addAll(
            Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP, Player.COMMAND_RELEASE,
            Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_MEDIA_ITEM,
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD, Player.COMMAND_SET_SPEED_AND_PITCH,
            Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA,
            Player.COMMAND_SET_MEDIA_ITEM, Player.COMMAND_CHANGE_MEDIA_ITEMS,
            Player.COMMAND_GET_DEVICE_VOLUME, Player.COMMAND_SET_DEVICE_VOLUME_WITH_FLAGS, Player.COMMAND_ADJUST_DEVICE_VOLUME_WITH_FLAGS,
        ).build()

        /** Connects first, so that the phone goes on playing if the TV does not answer. */
        suspend fun open(app: App, device: TvDevice, onLost: () -> Unit): TvPlayer {
            val player = TvPlayer(app, device, onLost)
            try {
                player.link.open()
            } catch (e: Throwable) {
                player.release()
                throw e
            }
            player.bridge.host = player.link.ownAddress
            player.awake.acquire(12 * 60 * 60 * 1000L)
            player.wifi.acquire()
            return player
        }
    }
}
