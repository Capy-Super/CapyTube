package app.capytube.data.innertube

import app.capytube.data.attempt
import app.capytube.data.auth.Account
import app.capytube.data.auth.Auth
import app.capytube.data.local.Followed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/** Who we say we are. Account tokens work with the VR app, website cookies with the website. */
enum class Client(val id: String, val version: String, val userAgent: String, val device: Map<String, String> = emptyMap()) {
    /** Answers with plain JSON both signed out and with a token; the phone app gets a compiled layout instead. */
    VR("ANDROID_VR", "1.64.34", "com.google.android.apps.youtube.vr.pico/1.64.34 (Linux; U; Android 10) gzip"),
    WEB("WEB", "2.20261119.07.00", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36"),

    /** The only one whose files can be read to the end without a proof of origin. It knows no accounts. */
    VISION(
        "VISIONOS", "1.06", "com.google.visionosyoutube/1.06 (RealityDevice17,1; U; CPU visionOS 27_2 like Mac OS X; en_US) gzip",
        mapOf("deviceMake" to "Apple", "deviceModel" to "RealityDevice17,1", "osName" to "visionOS", "osVersion" to "27.2"),
    ),
}

class HttpError(val code: Int) : IOException("YouTube answered $code")

/** YouTube's own API, for what NewPipeExtractor does not cover: personal feeds and account actions. */
class InnerTube(private val http: OkHttpClient, private val account: Account) {

    /** Personal when signed in, general otherwise. */
    suspend fun feed(browseId: String, continuation: String? = null): FeedPage = FeedParser.parse(
        call("browse", signedIn = true, required = browseId in PERSONAL) { if (continuation != null) put("continuation", continuation) else put("browseId", browseId) },
    )

    /** Every channel the account is subscribed to. */
    suspend fun subscriptions(): List<Followed> {
        val found = LinkedHashMap<String, Followed>()
        var next: String? = null
        // ponytail: 40 pages are well over a thousand channels.
        for (page in 0 until 40) {
            val at = next
            val answer = call("browse", signedIn = true, required = true) { if (at != null) put("continuation", at) else put("browseId", CHANNELS) }
            FeedParser.channels(answer).forEach { found.putIfAbsent(it.url, it) }
            next = FeedParser.parse(answer).continuation ?: break
        }
        // Not every client has that page, but all have the list in the side menu.
        if (found.isEmpty()) FeedParser.channels(call("guide", signedIn = true, required = true) {}).forEach { found.putIfAbsent(it.url, it) }
        return found.values.toList()
    }

    suspend fun accountName(): String? = call("account/account_menu", signedIn = true, required = true) {}
        .findAll("activeAccountHeaderRenderer").firstOrNull()["accountName"].label

    suspend fun shorts(continuation: String?): FeedPage = FeedParser.shorts(
        call("reel/reel_watch_sequence", Client.WEB) {
            if (continuation != null) put("continuation", continuation) else put("sequenceParams", "CA8%3D")
        },
    )

    suspend fun rate(videoId: String, like: Boolean?) {
        val action = when (like) { true -> "like"; false -> "dislike"; null -> "removelike" }
        act("like/$action") { putJsonObject("target") { put("videoId", videoId) } }
    }

    suspend fun subscribe(channelId: String, on: Boolean) =
        act(if (on) "subscription/subscribe" else "subscription/unsubscribe") { putJsonArray("channelIds") { add(channelId) } }

    suspend fun comment(videoId: String, text: String) = act("comment/create_comment") {
        put("createCommentParams", commentParams(videoId))
        put("commentText", text)
    }

    /** [playlistId] "WL" is Watch later. */
    suspend fun editPlaylist(playlistId: String, videoId: String, add: Boolean) = act("browse/edit_playlist") {
        put("playlistId", playlistId)
        putJsonArray("actions") {
            addJsonObject {
                put("action", if (add) "ACTION_ADD_VIDEO" else "ACTION_REMOVE_VIDEO_BY_VIDEO_ID")
                put(if (add) "addedVideoId" else "removedVideoId", videoId)
            }
        }
    }

    /** Tells YouTube a video was opened, so it appears in the account's history. */
    suspend fun markWatched(videoId: String) {
        val tracking = call("player", signedIn = true, required = true) { put("videoId", videoId) }["playbackTracking"]
        val url = tracking["videostatsPlaybackUrl"]["baseUrl"].text ?: return
        val auth = account.auth() ?: return
        val cpn = (1..16).map { CPN.random() }.joinToString("")
        val request = Request.Builder().url("$url&ver=2&c=${auth.client.id}&cpn=$cpn").header("User-Agent", auth.client.userAgent)
        auth.headers.forEach(request::header)
        runInterruptible(Dispatchers.IO) { http.newCall(request.build()).execute().close() }
    }

    /**
     * The second way to a video's files. It asks by itself and reads plain JSON, so it goes on
     * working when a change at YouTube breaks NewPipeExtractor.
     */
    suspend fun player(videoId: String): JsonObject {
        // Without a visitor id, the answer is "sign in to confirm you're not a bot".
        if (visitors[Client.VISION] == null) attempt { send("visitor_id", Client.VISION, null) {} }
        return send("player", Client.VISION, null) {
            put("videoId", videoId)
            put("contentCheckOk", true)
            put("racyCheckOk", true)
        }
    }

    /** How often each part of a video is watched again, from 0 to 1. Empty for videos with few views. */
    suspend fun mostReplayed(videoId: String): List<Float> = replayed(call("next", Client.WEB) { put("videoId", videoId) })

    private val visitors = ConcurrentHashMap<Client, String>()

    private suspend fun act(endpoint: String, body: JsonObjectBuilder.() -> Unit) {
        call(endpoint, signedIn = true, required = true, body = body)
    }

    private suspend fun call(
        endpoint: String, client: Client = Client.VR, signedIn: Boolean = false, required: Boolean = false, body: JsonObjectBuilder.() -> Unit,
    ): JsonObject {
        val auth = if (signedIn) account.auth() else null
        if (required && auth == null) throw Account.Unavailable()
        return try {
            send(endpoint, auth?.client ?: client, auth, body)
        } catch (e: HttpError) {
            if (e.code != 401 || auth == null) throw e
            // The token was withdrawn before its time. One new one, then the error is real.
            val renewed = account.auth(renew = true) ?: throw e.also { account.notRecognised() }
            attempt { send(endpoint, renewed.client, renewed, body) }.onFailure { if ((it as? HttpError)?.code == 401) account.notRecognised() }.getOrThrow()
        }
    }

    private suspend fun send(endpoint: String, client: Client, auth: Auth?, body: JsonObjectBuilder.() -> Unit): JsonObject {
        val locale = Locale.getDefault()
        val json = buildJsonObject {
            putJsonObject("context") {
                putJsonObject("client") {
                    put("clientName", client.id)
                    put("clientVersion", client.version)
                    put("hl", locale.language)
                    put("gl", locale.country.ifEmpty { "US" })
                    client.device.forEach { (name, value) -> put(name, value) }
                    visitors[client]?.let { put("visitorData", it) }
                }
                auth?.channel?.let { putJsonObject("user") { put("onBehalfOfUser", it) } }
            }
            body()
        }
        val request = Request.Builder().url("https://www.youtube.com/youtubei/v1/$endpoint?prettyPrint=false")
            .header("User-Agent", client.userAgent).post(json.toString().toRequestBody(JSON))
        visitors[client]?.let { request.header("X-Goog-Visitor-Id", it) }
        auth?.headers?.forEach(request::header)
        val answer = runInterruptible(Dispatchers.IO) {
            http.newCall(request.build()).execute().use { response ->
                if (!response.isSuccessful) throw HttpError(response.code)
                if (client == Client.WEB && auth != null) account.keep(response.headers("Set-Cookie"))
                Json.parseToJsonElement(response.body.string()) as JsonObject
            }
        }
        // To YouTube this is not an error, so it has to be made one here.
        if (auth != null && asStranger(answer)) throw HttpError(401)
        if (client != Client.WEB) answer["responseContext"]["visitorData"].text?.let { visitors.putIfAbsent(client, it) }
        return answer
    }

    companion object {
        const val HOME = "FEwhat_to_watch"
        const val SUBSCRIPTIONS = "FEsubscriptions"
        const val HISTORY = "FEhistory"
        const val PLAYLISTS = "FEplaylist_aggregation"
        const val CHANNELS = "FEchannels"
        const val LATER = "VLWL"
        const val LIKED = "VLLL"

        /** These mean nothing without an account. */
        private val PERSONAL = setOf(SUBSCRIPTIONS, HISTORY, PLAYLISTS, CHANNELS, LATER, LIKED)

        fun asStranger(answer: JsonObject): Boolean {
            val context = answer["responseContext"]
            return context["mainAppWebResponseContext"]["loggedOut"].text == "true" ||
                context.findAll("params").any { list -> list.list.any { it["key"].text == "logged_in" && it["value"].text == "0" } }
        }

        private val JSON = "application/json".toMediaType()
        private val CPN = ('a'..'z') + ('A'..'Z') + ('0'..'9')

        fun replayed(json: JsonObject): List<Float> =
            json.findAll("markersList").firstOrNull { it["markerType"].text == "MARKER_TYPE_HEATMAP" }["markers"].list
                .map { it["intensityScoreNormalized"].text?.toFloatOrNull() ?: 0f }

        /** A tiny protobuf message: field 2 is the video, 5.1 the sort order, 10 a constant the website sends. */
        fun commentParams(videoId: String): String {
            val id = videoId.toByteArray()
            val out = ByteArrayOutputStream()
            out.write(byteArrayOf(0x12, id.size.toByte())); out.write(id)
            out.write(byteArrayOf(0x2A, 0x02, 0x08, 0x00, 0x50, 0x07))
            return URLEncoder.encode(Base64.getEncoder().encodeToString(out.toByteArray()), "UTF-8")
        }
    }
}
