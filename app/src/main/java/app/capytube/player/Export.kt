package app.capytube.player

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaMuxer.OutputFormat
import android.provider.MediaStore
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheSpan
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.math.min

/**
 * Puts a finished download into the phone's own gallery as one normal file. Picture and sound are
 * stored apart, so they are packed together here, without encoding anything again. Blocks.
 */
@OptIn(UnstableApi::class)
fun exportDownload(context: Context, cache: Cache, id: String, title: String) {
    fun largest(kind: String) = cache.keys.filter { it.substringAfter("${Offline.MARK}=").startsWith("$id/$kind") }.maxByOrNull { key -> cache.getCachedSpans(key).sumOf { it.length } }
    val stored = listOfNotNull(largest("v"), largest("a")).map { Stored(cache, it) }
    val extractors = stored.map { source -> MediaExtractor().apply { setDataSource(source); if (trackCount > 0) selectTrack(0) } }
    try {
        if (extractors.none { it.trackCount > 0 }) throw IOException("Nothing is stored for $id")
        val formats = extractors.map { it.getTrackFormat(0) }
        val types = formats.map { it.getString(MediaFormat.KEY_MIME).orEmpty() }
        val picture = types.any { it.startsWith("video") }
        val opus = MediaFormat.MIMETYPE_AUDIO_OPUS in types
        val (container, extension, mime) = when {
            !picture && opus -> Triple(OutputFormat.MUXER_OUTPUT_OGG, "ogg", "audio/ogg")
            !picture -> Triple(OutputFormat.MUXER_OUTPUT_MPEG_4, "m4a", "audio/mp4")
            opus && MediaFormat.MIMETYPE_VIDEO_AVC !in types -> Triple(OutputFormat.MUXER_OUTPUT_WEBM, "webm", "video/webm")
            else -> Triple(OutputFormat.MUXER_OUTPUT_MPEG_4, "mp4", "video/mp4")
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, title.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(120).ifEmpty { id } + ".$extension")
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, if (picture) "Movies/CapyTube" else "Music/CapyTube")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val place = if (picture) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val file = context.contentResolver.insert(place, values) ?: throw IOException("The gallery refused the file")
        try {
            context.contentResolver.openFileDescriptor(file, "rw")!!.use { out ->
                val muxer = MediaMuxer(out.fileDescriptor, container)
                try {
                    copy(extractors, formats, muxer)
                } finally {
                    muxer.release()
                }
            }
            context.contentResolver.update(file, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            // Half a file must not stay behind.
            context.contentResolver.delete(file, null, null)
            throw e
        }
    } finally {
        extractors.forEach { it.release() }
        stored.forEach { it.close() }
    }
}

private fun copy(extractors: List<MediaExtractor>, formats: List<MediaFormat>, muxer: MediaMuxer) {
    val tracks = extractors.zip(formats.map(muxer::addTrack))
    val buffer = ByteBuffer.allocateDirect(8 * 1024 * 1024)
    val info = MediaCodec.BufferInfo()
    muxer.start()
    while (true) {
        // Whichever is behind goes next, so picture and sound lie side by side in the file.
        val (from, to) = tracks.filter { it.first.sampleTime >= 0 }.minByOrNull { it.first.sampleTime } ?: break
        val key = if (from.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
        info.set(0, from.readSampleData(buffer, 0), from.sampleTime, key)
        muxer.writeSampleData(to, buffer, info)
        from.advance()
    }
    muxer.stop()
}

/** A stored track, which lies in many small files, read as if it were one. */
@OptIn(UnstableApi::class)
private class Stored(cache: Cache, key: String) : MediaDataSource() {
    private val parts = cache.getCachedSpans(key).toList()
    private var part: CacheSpan? = null
    private var file: RandomAccessFile? = null

    override fun getSize() = parts.lastOrNull()?.let { it.position + it.length } ?: 0

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (size == 0) return 0
        fun CacheSpan.holds() = position >= this.position && position < this.position + length
        val here = part?.takeIf { it.holds() } ?: parts.firstOrNull { it.holds() }?.also {
            file?.close()
            file = RandomAccessFile(it.file!!, "r")
            part = it
        } ?: return -1
        return file!!.run {
            seek(position - here.position)
            read(buffer, offset, min(size.toLong(), here.position + here.length - position).toInt())
        }
    }

    override fun close() { file?.close() }
}
