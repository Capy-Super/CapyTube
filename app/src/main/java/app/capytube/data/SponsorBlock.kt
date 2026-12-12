package app.capytube.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.security.MessageDigest

/** A part of a video to jump over, in milliseconds. */
data class SkipSegment(val startMs: Long, val endMs: Long, val category: String)

/** Community-marked sponsor segments. Only a 4-character hash prefix of the video id is sent. */
class SponsorBlock(private val http: OkHttpClient) {

    suspend fun segments(videoId: String): List<SkipSegment> = runInterruptible(Dispatchers.IO) {
        val url = "https://sponsor.ajay.app/api/skipSegments/${hashPrefix(videoId)}".toHttpUrl().newBuilder()
            .addQueryParameter("categories", CATEGORIES.joinToString(",", "[", "]") { "\"$it\"" })
            .build()
        http.newCall(Request.Builder().url(url).build()).execute().use {
            if (it.isSuccessful) parse(it.body.string(), videoId) else emptyList()
        }
    }

    @Serializable private class Entry(val videoID: String, val segments: List<Segment>)
    @Serializable private class Segment(val segment: List<Double>, val category: String, val actionType: String = "skip")

    companion object {
        val CATEGORIES = listOf("sponsor", "selfpromo", "interaction")
        private val json = Json { ignoreUnknownKeys = true }

        fun hashPrefix(videoId: String): String =
            MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray())
                .take(2).joinToString("") { "%02x".format(it) }

        /** The prefix matches many videos, so the answer is filtered here. */
        fun parse(body: String, videoId: String): List<SkipSegment> =
            json.decodeFromString<List<Entry>>(body)
                .filter { it.videoID == videoId }
                .flatMap { it.segments }
                .filter { it.actionType == "skip" && it.segment.size == 2 && it.segment[1] > it.segment[0] }
                .map { SkipSegment((it.segment[0] * 1000).toLong(), (it.segment[1] * 1000).toLong(), it.category) }
                .sortedBy { it.startMs }
    }
}
