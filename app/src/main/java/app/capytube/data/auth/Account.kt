package app.capytube.data.auth

import android.content.Context
import android.content.Intent
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.capytube.data.attempt
import app.capytube.data.innertube.Client
import app.capytube.data.local.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.MessageDigest

/** What a signed-in request needs to carry. [channel] is set when the user watches as one of several channels. */
class Auth(val client: Client, val headers: Map<String, String>, val channel: String? = null)

/** What YouTube's own page says about the person behind the cookies. */
data class WebSession(val index: String, val channel: String?) {
    companion object {
        /** Null when the page was made for a stranger. */
        fun read(page: String): WebSession? {
            fun value(name: String) = Regex("\"$name\":\"?([^\",}]+)").find(page)?.groupValues?.get(1)
            if (value("LOGGED_IN") != "true") return null
            return WebSession(value("SESSION_INDEX") ?: "0", value("DELEGATED_SESSION_ID")?.takeIf { it != "null" })
        }
    }
}

/**
 * The YouTube account, if there is one. Everything that can be watched without it keeps working
 * when it is missing, expired or out of reach.
 */
class Account(context: Context, private val settings: Settings, private val http: OkHttpClient) {
    sealed interface State {
        data object SignedOut : State
        data class MicroG(val name: String) : State
        data class Web(val name: String) : State
    }

    /** A problem worth one small card that can be dismissed, never a dialog. */
    sealed interface Problem {
        data object Blocked : Problem
        data class Ask(val screen: Intent) : Problem
        data class Refused(val reason: String) : Problem
        data object WebExpired : Problem
    }

    class Unavailable : IOException("No account right now")

    val microG = MicroG(context)
    var state by mutableStateOf<State>(State.SignedOut); private set
    var problem by mutableStateOf<Problem?>(null); private set

    /** Set by the activity. microG may only be reached while we are on screen. */
    @Volatile var inFront = false

    private val vault = Vault()
    private val lock = Mutex()
    private var token: String? = null
    private var expires = 0L
    private var muted = false
    private var session: WebSession? = null

    suspend fun restore() {
        val saved = settings.account()
        state = when {
            saved == null -> State.SignedOut
            saved.startsWith(WEB) -> {
                val (_, index, channel, name) = (saved + "|||").split('|', limit = 4)
                if (index.isNotEmpty()) session = WebSession(index, channel.ifEmpty { null })
                State.Web(name.trimEnd('|'))
            }
            else -> State.MicroG(saved)
        }
        muted = settings.accountMuted()
        settings.token()?.let { (sealed, until) ->
            attempt { vault.open(sealed) }.onSuccess { token = it; expires = until }
        }
    }

    /** Null when signed out or when no valid token can be had at the moment. */
    suspend fun auth(renew: Boolean = false): Auth? = when (val who = state) {
        State.SignedOut -> null
        is State.Web -> if (renew) null else webAuth()
        is State.MicroG -> lock.withLock {
            if (renew) {
                token?.let { if (inFront) microG.forget(it) }
                token = null
            }
            val value = token?.takeIf { System.currentTimeMillis() < expires } ?: if (inFront) fetch(who.name) else null
            value?.let { Auth(Client.PHONE, mapOf("Authorization" to "Bearer $it")) }
        }
    }

    private suspend fun fetch(name: String): String? = when (val answer = microG.token(name)) {
        is MicroG.Answer.Token -> answer.value.also {
            token = it
            // microG hands out tokens that live an hour; stop a little earlier.
            expires = System.currentTimeMillis() + 50 * 60_000
            settings.setToken(vault.seal(it), expires)
            problem = null
            if (muted) { muted = false; settings.setAccountMuted(false) }
        }
        is MicroG.Answer.Ask -> null.also { report(Problem.Ask(answer.screen)) }
        MicroG.Answer.Blocked -> null.also { report(Problem.Blocked) }
        is MicroG.Answer.Refused -> null.also { report(Problem.Refused(answer.reason)) }
    }

    /**
     * YouTube did not know who was asking. It does not say so with an error but answers as if to a
     * stranger, which used to look like an account with nothing in it.
     */
    fun notRecognised() = report(if (state is State.Web) Problem.WebExpired else Problem.Refused("YouTube"))

    private fun report(found: Problem) {
        if (!muted) problem = found
    }

    /** Once dismissed, it stays away until signing in has worked again. */
    suspend fun dismissProblem() {
        problem = null
        muted = true
        settings.setAccountMuted(true)
    }

    /** True if the account works. False leaves the reason in [problem]. */
    suspend fun signInWithMicroG(name: String): Boolean {
        muted = false
        token = null
        state = State.MicroG(name)
        settings.setAccount(name)
        return auth() != null
    }

    /** Called when the sign-in page has reached YouTube. False if YouTube does not see an account yet. */
    suspend fun signedInOnWeb(): Boolean {
        if (secret() == null) return false
        CookieManager.getInstance().flush()
        val found = attempt { askWho() }.getOrNull() ?: return false
        muted = false
        problem = null
        session = found
        state = State.Web("")
        remember("")
        return true
    }

    /** The name to show, known only after asking YouTube. */
    suspend fun named(name: String) {
        if (state !is State.Web) return
        state = State.Web(name)
        remember(name)
    }

    private suspend fun remember(name: String) = settings.setAccount("$WEB|${session?.index ?: ""}|${session?.channel ?: ""}|$name")

    private suspend fun askWho(): WebSession? = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url("$ORIGIN/").header("User-Agent", Client.WEB.userAgent).header("Cookie", cookies().orEmpty())
        http.newCall(request.build()).execute().use { keep(it.headers("Set-Cookie")); WebSession.read(it.body.string()) }
    }

    /** YouTube renews parts of the session all the time. Not keeping them would end it within days. */
    fun keep(renewed: List<String>) {
        if (renewed.isEmpty()) return
        attempt { CookieManager.getInstance().run { renewed.forEach { setCookie(ORIGIN, it) } } }
    }

    suspend fun signOut() {
        token = null
        session = null
        problem = null
        state = State.SignedOut
        settings.setAccount(null)
        withContext(Dispatchers.Main) {
            attempt {
                CookieManager.getInstance().run { removeAllCookies(null); flush() }
                WebStorage.getInstance().deleteAllData()
            }
        }
    }

    private fun webAuth(): Auth? {
        val cookies = cookies()
        val secret = secret() ?: return null.also { report(Problem.WebExpired) }
        val now = System.currentTimeMillis() / 1000
        return Auth(
            Client.WEB,
            mapOf(
                "Cookie" to cookies.orEmpty(),
                "Authorization" to "SAPISIDHASH ${now}_${sha1("$now $secret $ORIGIN")}",
                "Origin" to ORIGIN, "X-Origin" to ORIGIN, "X-Goog-AuthUser" to (session?.index ?: "0"),
            ) + listOfNotNull(session?.channel?.let { "X-Goog-PageId" to it }),
            session?.channel,
        )
    }

    private fun cookies(): String? = attempt { CookieManager.getInstance().getCookie(ORIGIN) }.getOrNull()

    private fun secret() = cookie("SAPISID") ?: cookie("__Secure-3PAPISID")

    private fun cookie(name: String) = cookies()?.split(';')?.map { it.trim() }
        ?.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.ifEmpty { null }

    companion object {
        const val ORIGIN = "https://www.youtube.com"
        private const val WEB = "\u0000web"

        fun sha1(text: String) = MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
