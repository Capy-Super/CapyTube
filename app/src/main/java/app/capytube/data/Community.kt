package app.capytube.data

import android.util.LruCache
import app.capytube.data.innertube.get
import app.capytube.data.innertube.list
import app.capytube.data.innertube.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.OkHttpClient
import okhttp3.Request

/** Things other viewers contribute: dislike counts and titles without the shouting. */
class Community(private val http: OkHttpClient) {
    /** "" means looked up and not found, so it is not asked again. */
    private val titles = LruCache<String, String>(500)

    /** Estimated by Return YouTube Dislike. */
    suspend fun dislikes(videoId: String): Long? = attempt {
        json("https://returnyoutubedislikeapi.com/votes?videoId=$videoId")["dislikes"].text?.toLongOrNull()
    }.getOrNull()

    /** A title from DeArrow that viewers voted for, or null. Like SponsorBlock, only a hash prefix is sent. */
    suspend fun title(videoId: String): String? {
        titles[videoId]?.let { return it.ifEmpty { null } }
        val found = attempt { bestTitle(json("https://sponsor.ajay.app/api/branding/${SponsorBlock.hashPrefix(videoId)}")[videoId]) }.getOrElse { return null }
        titles.put(videoId, found.orEmpty())
        return found
    }

    private suspend fun json(url: String): JsonElement = runInterruptible(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).build()).execute().use {
            if (it.code == 404) return@use Json.parseToJsonElement("{}")
            if (!it.isSuccessful) error("HTTP ${it.code}")
            Json.parseToJsonElement(it.body.string())
        }
    }

    companion object {
        /** DeArrow marks words that must keep their case with ">". */
        fun bestTitle(branding: JsonElement?): String? = branding["titles"].list.firstOrNull {
            it["original"].text != "true" && (it["locked"].text == "true" || (it["votes"].text?.toIntOrNull() ?: -1) >= 0)
        }["title"].text?.replace(Regex(">(?=\\S)"), "")?.trim()
    }
}
