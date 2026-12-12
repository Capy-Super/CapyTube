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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest

/** What a signed-in request needs to carry. */
class Auth(val client: Client, val headers: Map<String, String>)

/**
 * The YouTube account, if there is one. Everything that can be watched without it keeps working
 * when it is missing, expired or out of reach.
 */
class Account(context: Context, private val settings: Settings) {
    sealed interface State {
        data object SignedOut : State
        data class MicroG(val name: String) : State
        data object Web : State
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

    suspend fun restore() {
        val saved = settings.account()
        state = when {
            saved == null -> State.SignedOut
            saved == WEB -> State.Web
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
        State.Web -> webAuth()
        is State.MicroG -> lock.withLock {
            if (renew) {
                token?.let { if (inFront) microG.forget(it) }
                token = null
            }
            val value = token?.takeIf { System.currentTimeMillis() < expires } ?: if (inFront) fetch(who.name) else null
            value?.let { Auth(Client.VR, mapOf("Authorization" to "Bearer $it")) }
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

    suspend fun signedInOnWeb(): Boolean {
        if (cookie("SAPISID") == null) return false
        CookieManager.getInstance().flush()
        problem = null
        state = State.Web
        settings.setAccount(WEB)
        return true
    }

    suspend fun signOut() {
        token = null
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
        val secret = cookie("SAPISID") ?: return null.also { report(Problem.WebExpired) }
        val now = System.currentTimeMillis() / 1000
        return Auth(
            Client.WEB,
            mapOf(
                "Cookie" to cookies.orEmpty(),
                "Authorization" to "SAPISIDHASH ${now}_${sha1("$now $secret $ORIGIN")}",
                "Origin" to ORIGIN, "X-Origin" to ORIGIN, "X-Goog-AuthUser" to "0",
            ),
        )
    }

    private fun cookies(): String? = attempt { CookieManager.getInstance().getCookie(ORIGIN) }.getOrNull()

    private fun cookie(name: String) = cookies()?.split(';')?.map { it.trim() }
        ?.firstOrNull { it.startsWith("$name=") }?.substringAfter('=')?.ifEmpty { null }

    companion object {
        const val ORIGIN = "https://www.youtube.com"
        private const val WEB = "\u0000web"

        fun sha1(text: String) = MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
