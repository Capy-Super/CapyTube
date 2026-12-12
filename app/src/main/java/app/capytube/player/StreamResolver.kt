package app.capytube.player

import app.capytube.data.attempt
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamType
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** What the player should open for a video. */
sealed interface Playable {
    /** A manifest we wrote ourselves; the player changes quality on its own. */
    data class Dash(val manifest: String) : Playable
    /** Live streams, and the rare video without seekable files. */
    data class Hls(val url: String) : Playable
}

/**
 * Turns a video id into something playable and remembers it, so the watch page and the player share
 * one request. There are two independent sources: if the first fails, or its addresses keep being
 * refused, the second takes over without anyone noticing.
 *
 * Addresses stop working after about six hours or when the phone changes network; [invalidate]
 * then makes the next call fetch new ones.
 */
class StreamResolver(
    private val fetch: suspend (String) -> StreamInfo,
    private val fetchBackup: suspend (String) -> Backup,
    private val hasHardwareDecoder: (mime: String) -> Boolean,
    private val clock: () -> Long = { System.nanoTime() / 1_000_000 },
) {
    private class Entry<T>(val value: T, val at: Long)

    private inner class Store<T>(private val load: suspend (String) -> T) {
        private val lock = Mutex()
        private val entries = object : LinkedHashMap<String, Entry<T>>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, Entry<T>>) = size > 12
        }
        private val inFlight = HashMap<String, Mutex>()

        suspend fun get(id: String): T = lock.withLock { inFlight.getOrPut(id) { Mutex() } }.withLock {
            lock.withLock { entries[id] }?.takeIf { clock() - it.at < MAX_AGE_MS }?.value
                ?: load(id).also { lock.withLock { entries[id] = Entry(it, clock()) } }
        }

        suspend fun remove(id: String) { lock.withLock { entries.remove(id) } }
    }

    private val infos = Store(fetch)
    private val backups = Store(fetchBackup)
    private val refusals = ConcurrentHashMap<String, Int>()

    suspend fun info(id: String): StreamInfo = infos.get(id)
    suspend fun backup(id: String): Backup = backups.get(id)

    /** The addresses of this video were refused. */
    suspend fun invalidate(id: String) {
        refusals.merge(id, 1, Int::plus)
        infos.remove(id)
        backups.remove(id)
    }

    suspend fun playable(id: String): Playable {
        val first = suspend { playableOf(info(id), hasHardwareDecoder) }
        val second = suspend { backup(id).playable }
        // New addresses from the same place were refused as well: start with the other one.
        val order = if ((refusals[id] ?: 0) >= 2) listOf(second, first) else listOf(first, second)
        return attempt { order[0]() }.getOrElse { problem -> attempt { order[1]() }.getOrElse { throw problem } }
    }

    companion object {
        private const val MAX_AGE_MS = 5 * 60 * 60 * 1000L

        fun isLive(info: StreamInfo) =
            info.streamType == StreamType.LIVE_STREAM || info.streamType == StreamType.AUDIO_LIVE_STREAM

        fun playableOf(info: StreamInfo, hasHardwareDecoder: (String) -> Boolean): Playable {
            val video = videoTracks(info)
            val audio = audioTracks(info)
            val hls = info.hlsUrl?.ifEmpty { null }
            return when {
                !isLive(info) && audio.isNotEmpty() && (video.isNotEmpty() || hls == null) ->
                    Playable.Dash(dashManifest(info.duration * 1000, decodable(video, hasHardwareDecoder), audio))
                hls != null -> Playable.Hls(hls)
                else -> throw IOException("No playable stream for ${info.id}")
            }
        }

        /** Software decoding of large video drains the battery and heats the phone, so avoid it. */
        fun decodable(tracks: List<Track>, hasHardwareDecoder: (String) -> Boolean): List<Track> =
            tracks.filter { hasHardwareDecoder(codecMime(it.codecFamily)) }.ifEmpty { tracks }

        private fun codecMime(family: String) = when (family) {
            "av01" -> "video/av01"
            "vp9", "vp09" -> "video/x-vnd.on2.vp9"
            else -> "video/avc"
        }

        private fun videoTracks(info: StreamInfo) = info.videoOnlyStreams.mapNotNull { s ->
            val itag = s.itagItem ?: return@mapNotNull null
            if (s.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP || !s.isUrl || itag.indexEnd <= 0) return@mapNotNull null
            Track(
                id = "v${itag.id}", url = "${s.content}&${Offline.MARK}=${info.id}/v${itag.id}",
                mime = if (s.format == MediaFormat.WEBM) "video/webm" else "video/mp4",
                codecs = itag.codec ?: return@mapNotNull null, bitrate = itag.bitrate,
                init = itag.initStart..itag.initEnd, index = itag.indexStart..itag.indexEnd,
                width = itag.width, height = itag.height, fps = itag.getFps(),
            )
        }

        private fun audioTracks(info: StreamInfo) = info.audioStreams.mapNotNull { s ->
            val itag = s.itagItem ?: return@mapNotNull null
            if (s.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP || !s.isUrl || itag.indexEnd <= 0) return@mapNotNull null
            if (itag.isDrc == true) return@mapNotNull null
            Track(
                id = "a${itag.id}-${s.audioTrackId.orEmpty()}",
                url = "${s.content}&${Offline.MARK}=${info.id}/a${itag.id}-${s.audioTrackId.orEmpty()}",
                mime = if (s.format == MediaFormat.WEBMA || s.format == MediaFormat.WEBMA_OPUS) "audio/webm" else "audio/mp4",
                codecs = itag.codec ?: return@mapNotNull null, bitrate = itag.bitrate,
                init = itag.initStart..itag.initEnd, index = itag.indexStart..itag.indexEnd,
                sampleRate = itag.sampleRate, language = s.audioLocale?.toLanguageTag(), label = s.audioTrackName,
                isOriginal = s.audioTrackType == null || s.audioTrackType == AudioTrackType.ORIGINAL,
            )
        }
    }
}
