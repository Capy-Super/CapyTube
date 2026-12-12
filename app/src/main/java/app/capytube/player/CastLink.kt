package app.capytube.player

import android.annotation.SuppressLint
import app.capytube.data.attempt
import app.capytube.data.innertube.get
import app.capytube.data.innertube.list
import app.capytube.data.innertube.text
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager

/** One message between the phone and a TV: who to whom, about what, and the words as JSON. */
data class CastMessage(val from: String, val to: String, val topic: String, val body: String) {

    /** Protocol buffers by hand: five text fields and two numbers do not need a library. */
    fun encode(): ByteArray = ByteArrayOutputStream().apply {
        fun number(field: Int, value: Int) { varint(field shl 3); varint(value) }
        fun text(field: Int, value: String) { val bytes = value.toByteArray(); varint(field shl 3 or 2); varint(bytes.size); write(bytes) }
        number(1, 0)
        text(2, from); text(3, to); text(4, topic)
        number(5, 0)
        text(6, body)
    }.toByteArray()

    companion object {
        private fun ByteArrayOutputStream.varint(value: Int) {
            var left = value
            while (left >= 0x80) { write(left and 0x7F or 0x80); left = left ushr 7 }
            write(left)
        }

        fun decode(bytes: ByteArray): CastMessage {
            var at = 0
            fun varint(): Int {
                var value = 0
                var shift = 0
                while (true) {
                    val b = bytes[at++].toInt()
                    value = value or (b and 0x7F shl shift)
                    if (b and 0x80 == 0) return value
                    shift += 7
                }
            }
            val texts = HashMap<Int, String>()
            while (at < bytes.size) {
                val tag = varint()
                if (tag and 7 == 2) { val size = varint(); texts[tag ushr 3] = String(bytes, at, size); at += size } else varint()
            }
            return CastMessage(texts[2].orEmpty(), texts[3].orEmpty(), texts[4].orEmpty(), texts[6].orEmpty())
        }
    }
}

/**
 * Talks to a Chromecast or a TV with one built in. Google's own library is closed source, which the
 * licence of this app does not allow, and needs Google's services on the phone; this needs neither.
 *
 * [onMedia], [onVolume] and [onLost] are called on the main thread.
 */
class CastLink(
    private val host: String,
    private val port: Int,
    private val scope: CoroutineScope,
    private val onMedia: (JsonElement) -> Unit,
    private val onVolume: (Float) -> Unit,
    private val onLost: () -> Unit,
) {
    private val outbox = Channel<CastMessage>(Channel.UNLIMITED)
    private val ready = CompletableDeferred<Unit>()
    private var socket: Socket? = null
    private var session: String? = null
    private var transport: String? = null
    private var requests = 0
    private var closed = false

    /** The phone's address as the TV sees it. */
    val ownAddress: String get() = socket!!.localAddress.hostAddress!!

    /** Connects and starts the TV's plain media player. */
    suspend fun open() {
        val s = runInterruptible(Dispatchers.IO) {
            val plain = Socket()
            plain.connect(InetSocketAddress(host, port), 6000)
            tls.socketFactory.createSocket(plain, host, port, true).apply { soTimeout = 20_000 }
        }
        socket = s
        scope.launch(Dispatchers.IO) {
            attempt {
                val out = DataOutputStream(s.getOutputStream())
                for (message in outbox) message.encode().let { out.writeInt(it.size); out.write(it); out.flush() }
            }
        }
        scope.launch(Dispatchers.IO) {
            attempt {
                val input = DataInputStream(s.getInputStream())
                while (true) {
                    val size = input.readInt()
                    if (size !in 1..MAX_MESSAGE) throw IOException("Not a message")
                    val message = CastMessage.decode(ByteArray(size).also(input::readFully))
                    withContext(Dispatchers.Main) { read(message) }
                }
            }
            withContext(Dispatchers.Main) { lose() }
        }
        scope.launch {
            // The TV answers each of these, so silence means it is gone.
            while (!closed) { say(RECEIVER, HEARTBEAT) { put("type", "PING") }; delay(5000) }
        }
        say(RECEIVER, CONNECTION) { put("type", "CONNECT") }
        ask(RECEIVER, CONTROL) { put("type", "LAUNCH"); put("appId", PLAYER_APP) }
        withTimeout(20_000) { ready.await() }
    }

    fun media(body: JsonObjectBuilder.() -> Unit) { transport?.let { ask(it, MEDIA, body) } }

    fun load(body: JsonObjectBuilder.() -> Unit) = media { put("type", "LOAD"); put("sessionId", session); body() }

    fun setVolume(level: Float) = ask(RECEIVER, CONTROL) { put("type", "SET_VOLUME"); putJsonObject("volume") { put("level", level) } }

    /** Ends what the TV shows and hangs up. */
    fun close() {
        if (closed) return
        session?.let { ask(RECEIVER, CONTROL) { put("type", "STOP"); put("sessionId", it) } }
        closed = true
        outbox.close()
        scope.launch(Dispatchers.IO) {
            delay(500) // lets the goodbye out
            attempt { socket?.close() }
        }
    }

    private fun lose() {
        ready.completeExceptionally(IOException("The TV hung up"))
        if (closed) return
        closed = true
        outbox.close()
        scope.launch(Dispatchers.IO) { attempt { socket?.close() } }
        onLost()
    }

    private fun read(message: CastMessage) {
        if (closed) return
        val json = attempt { Json.parseToJsonElement(message.body) }.getOrNull() ?: return
        when (message.topic) {
            HEARTBEAT -> if (json["type"].text == "PING") say(message.from, HEARTBEAT) { put("type", "PONG") }
            CONNECTION -> if (json["type"].text == "CLOSE" && message.from == transport) lose()
            MEDIA -> onMedia(json)
            CONTROL -> when (json["type"].text) {
                "LAUNCH_ERROR" -> ready.completeExceptionally(IOException("The TV cannot start its player: ${json["reason"].text}"))
                "RECEIVER_STATUS" -> {
                    json["status"]["volume"]["level"].text?.toFloatOrNull()?.let(onVolume)
                    val app = json["status"]["applications"].list.firstOrNull { it["appId"].text == PLAYER_APP }
                    if (app != null && transport == null) {
                        transport = app["transportId"].text
                        session = app["sessionId"].text
                        say(transport!!, CONNECTION) { put("type", "CONNECT") }
                        ready.complete(Unit)
                    } else if (app == null && transport != null) lose() // someone started something else on the TV
                }
            }
        }
    }

    private fun ask(to: String, topic: String, body: JsonObjectBuilder.() -> Unit) = say(to, topic) { put("requestId", ++requests); body() }

    private fun say(to: String, topic: String, body: JsonObjectBuilder.() -> Unit) {
        outbox.trySend(CastMessage("sender-capytube", to, topic, buildJsonObject(body).toString()))
    }

    private companion object {
        const val RECEIVER = "receiver-0"
        const val CONNECTION = "urn:x-cast:com.google.cast.tp.connection"
        const val HEARTBEAT = "urn:x-cast:com.google.cast.tp.heartbeat"
        const val CONTROL = "urn:x-cast:com.google.cast.receiver"
        const val MEDIA = "urn:x-cast:com.google.cast.media"
        const val MAX_MESSAGE = 1 shl 20

        /** The player every Cast device has. It plays an address and shows nothing else. */
        const val PLAYER_APP = "CC1AD845"

        /**
         * TVs sign their certificates themselves and change them often, so there is nothing to check
         * them against. Only a title and an address on the home network pass through here.
         */
        @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
        val tls: SSLContext = SSLContext.getInstance("TLS").apply {
            val anyone = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<X509Certificate>, type: String) = Unit
                override fun checkServerTrusted(chain: Array<X509Certificate>, type: String) = Unit
                override fun getAcceptedIssuers() = emptyArray<X509Certificate>()
            }
            init(null, arrayOf(anyone), SecureRandom())
        }
    }
}
