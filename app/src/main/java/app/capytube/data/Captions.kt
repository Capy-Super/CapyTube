package app.capytube.data

import app.capytube.data.innertube.get
import app.capytube.data.innertube.list
import app.capytube.data.innertube.text
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.Normalizer

/** One spoken line, with its translation if there is one. */
data class Line(val startMs: Long, val endMs: Long, val text: String, val translation: String? = null)

/** Subtitles as data instead of pixels, for showing two languages and for searching what was said. */
class Captions(private val http: OkHttpClient) {

    /** [url] is a caption address of any format. */
    suspend fun load(url: String): List<Line> = parse(
        runInterruptible(Dispatchers.IO) {
            val address = url.toHttpUrl().newBuilder().setQueryParameter("fmt", "json3").build()
            http.newCall(Request.Builder().url(address).build()).execute().use {
                if (!it.isSuccessful) error("HTTP ${it.code}")
                Json.parseToJsonElement(it.body.string())
            }
        },
    )

    /**
     * Translates lines that belong together in one go, which also reads better than one by one.
     * YouTube's own translation is refused without an account, so this asks Google Translate.
     */
    suspend fun translate(lines: List<Line>, language: String): List<Line> {
        val answer = runInterruptible(Dispatchers.IO) {
            val form = FormBody.Builder().add("q", lines.joinToString("\n") { it.text }).build()
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&dt=t&tl=$language"
            http.newCall(Request.Builder().url(url).post(form).build()).execute().use {
                if (!it.isSuccessful) error("HTTP ${it.code}")
                Json.parseToJsonElement(it.body.string())
            }
        }
        val translated = answer[0].list.joinToString("") { it[0].text.orEmpty() }.split('\n').map { it.trim() }
        // If the service merged lines, none of them can be trusted to sit in the right place.
        if (translated.size != lines.size) return lines
        return lines.zip(translated) { line, text -> line.copy(translation = text.takeIf { it.isNotEmpty() && it != line.text }) }
    }

    companion object {
        fun parse(json: JsonElement): List<Line> {
            val lines = json["events"].list.mapNotNull { event ->
                val text = event["segs"].list.joinToString("") { it["utf8"].text.orEmpty() }.replace('\n', ' ').trim()
                val start = event["tStartMs"].text?.toLongOrNull()
                if (text.isEmpty() || start == null) null
                else Line(start, start + (event["dDurationMs"].text?.toLongOrNull() ?: 3000), text)
            }
            // Automatic captions overlap: each line stays until the one after next. Cut them short.
            return lines.mapIndexed { i, line -> lines.getOrNull(i + 1)?.let { line.copy(endMs = minOf(line.endMs, it.startMs)) } ?: line }
        }

        /** Puts subtitles of a second language under those of the first, by their times. */
        fun pair(lines: List<Line>, translated: List<Line>): List<Line> {
            val byStart = translated.associateBy { it.startMs }
            return lines.map { line ->
                val match = byStart[line.startMs] ?: translated.firstOrNull { line.startMs in it.startMs until it.endMs }
                line.copy(translation = match?.text?.takeIf { it != line.text })
            }
        }

        fun at(lines: List<Line>, ms: Long): Line? {
            val i = lines.binarySearchBy(ms) { it.startMs }.let { if (it >= 0) it else -it - 2 }
            return lines.getOrNull(i)?.takeIf { ms < it.endMs }
        }

        /** Finds words whether or not they are typed with their accents. */
        fun search(lines: List<Line>, query: String): List<Line> {
            val wanted = plain(query)
            if (wanted.isBlank()) return lines
            return lines.filter { wanted in plain(it.text) || it.translation?.let { t -> wanted in plain(t) } == true }
        }

        fun plain(text: String): String = Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "").replace('đ', 'd').trim()
    }
}
