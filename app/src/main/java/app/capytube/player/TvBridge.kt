package app.capytube.player

import app.capytube.data.attempt
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.Closeable
import java.io.IOException
import java.io.OutputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * The TV's player runs in a web page, which YouTube's servers do not let read their files. The
 * phone therefore passes them on. Only someone who knows the secret word in the address gets
 * anything, and only from YouTube's video servers.
 */
class TvBridge(private val http: OkHttpClient) : Closeable {
    private val server = ServerSocket(0)
    private val secret = UUID.randomUUID().toString()
    private val manifests = ConcurrentHashMap<String, String>()
    private val threads = Executors.newCachedThreadPool()

    /** The phone's address on the home network. */
    @Volatile var host = "127.0.0.1"

    private val base get() = "http://${if (':' in host) "[${host.substringBefore('%')}]" else host}:${server.localPort}/$secret"

    init {
        threads.execute {
            while (!server.isClosed) {
                val caller = try { server.accept() } catch (_: IOException) { break }
                threads.execute { attempt { caller.use(::answer) } }
            }
        }
    }

    /** The address under which the TV finds this video. A new one each time, so answers about the last are told apart. */
    fun offer(playable: Playable): String = when (playable) {
        is Playable.Hls -> "${pass(playable.url)}#${UUID.randomUUID()}"
        is Playable.Dash -> {
            val name = "${UUID.randomUUID()}.mpd"
            manifests.clear()
            manifests[name] = forTv(playable.manifest, ::pass)
            "$base/$name"
        }
    }

    private fun pass(url: String) = "$base/p/${Base64.getUrlEncoder().withoutPadding().encodeToString(url.toByteArray())}"

    private fun answer(caller: Socket) {
        caller.soTimeout = 15_000
        val input = caller.getInputStream().bufferedReader(Charsets.ISO_8859_1)
        val (method, path) = input.readLine()?.split(' ')?.takeIf { it.size == 3 } ?: return
        val headers = generateSequence { input.readLine()?.ifEmpty { null } }.associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
        val out = caller.getOutputStream()
        val name = path.removePrefix("/$secret/")
        when {
            name == path -> out.head(404, "Not Found")
            method == "OPTIONS" -> out.head(204, "No Content")
            name.startsWith("p/") -> forward(name.drop(2), headers["range"], out, method == "HEAD")
            else -> manifests[name]?.let { out.page(it, "application/dash+xml") } ?: out.head(404, "Not Found")
        }
        out.flush()
    }

    private fun forward(code: String, range: String?, out: OutputStream, onlyHead: Boolean) {
        val url = attempt { String(Base64.getUrlDecoder().decode(code)).toHttpUrlOrNull() }.getOrNull()
        if (url == null || !mayPass(url)) return out.head(403, "Forbidden")
        val request = Request.Builder().url(url)
        range?.let { request.header("Range", it) }
        http.newCall(request.build()).execute().use { answer ->
            val type = answer.header("Content-Type").orEmpty()
            if (answer.isSuccessful && "mpegurl" in type) return out.page(playlist(answer.body.string(), url, ::pass), type)
            out.head(answer.code, answer.message.ifEmpty { "OK" }, COPIED.mapNotNull { name -> answer.header(name)?.let { "$name: $it" } })
            if (!onlyHead) answer.body.byteStream().copyTo(out, 64 * 1024)
        }
    }

    private fun OutputStream.page(text: String, type: String) {
        val bytes = text.toByteArray()
        head(200, "OK", listOf("Content-Type: $type", "Content-Length: ${bytes.size}"))
        write(bytes)
    }

    private fun OutputStream.head(code: Int, message: String, more: List<String> = emptyList()) = write(
        (listOf("HTTP/1.1 $code $message") + more + CORS).joinToString("\r\n", postfix = "\r\n\r\n").toByteArray(Charsets.ISO_8859_1),
    )

    override fun close() {
        server.close()
        threads.shutdownNow()
    }

    companion object {
        private val COPIED = listOf("Content-Type", "Content-Length", "Content-Range", "Accept-Ranges")
        private val CORS = listOf(
            "Access-Control-Allow-Origin: *", "Access-Control-Allow-Headers: *, Range, Content-Type", "Access-Control-Allow-Methods: GET, HEAD, OPTIONS",
            "Access-Control-Expose-Headers: Content-Length, Content-Range", "Access-Control-Allow-Private-Network: true", "Connection: close",
        )
        private val SET = Regex("<AdaptationSet.*?</AdaptationSet>", RegexOption.DOT_MATCHES_ALL)
        private val ADDRESS = Regex("<BaseURL>(.*?)</BaseURL>")
        private val QUOTED = Regex("URI=\"([^\"]+)\"")

        fun mayPass(url: HttpUrl) = url.isHttps && url.host.endsWith(".googlevideo.com")

        /** Every Cast device plays H.264 with AAC; the others only some. Keeps those where there is a choice. */
        fun forTv(manifest: String, pass: (String) -> String): String {
            val sets = SET.findAll(manifest).map { it.value }.toList()
            val common = sets.filter { "codecs=\"avc1" in it || "codecs=\"mp4a" in it }
            val enough = common.any { "contentType=\"video\"" in it } && common.any { "contentType=\"audio\"" in it }
            return SET.replace(manifest) { if (!enough || it.value in common) it.value else "" }.replace(ADDRESS) {
                val address = it.groupValues[1].replace("&amp;", "&").replace(Regex("&${Offline.MARK}=[^&#]*"), "")
                "<BaseURL>${pass(address)}</BaseURL>"
            }
        }

        /** Live streams are lists of addresses, some leading to further lists. All must come back through the phone. */
        fun playlist(text: String, at: HttpUrl, pass: (String) -> String): String = text.lineSequence().joinToString("\n") { line ->
            fun through(address: String) = pass((at.resolve(address) ?: address.toHttpUrl()).toString())
            when {
                line.isBlank() -> line
                line.startsWith("#") -> line.replace(QUOTED) { "URI=\"${through(it.groupValues[1])}\"" }
                else -> through(line.trim())
            }
        }
    }
}
