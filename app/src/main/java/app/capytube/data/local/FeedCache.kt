package app.capytube.data.local

import app.capytube.data.VideoItem
import app.capytube.data.attempt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/** The last home page, so the app opens with videos instead of an empty screen. */
class FeedCache(private val file: File) {
    /** True if the saved page is recent enough to leave alone. */
    fun isFresh() = System.currentTimeMillis() - file.lastModified() < 20 * 60 * 1000

    suspend fun read(): List<VideoItem> = withContext(Dispatchers.IO) {
        attempt { Json.decodeFromString<List<VideoItem>>(file.readText()) }.getOrDefault(emptyList())
    }

    suspend fun write(videos: List<VideoItem>) = withContext(Dispatchers.IO) {
        // Written beside and renamed, so a kill halfway cannot leave half a file.
        val next = File(file.path + ".new")
        next.writeText(Json.encodeToString(videos.take(60)))
        next.renameTo(file)
        Unit
    }
}
