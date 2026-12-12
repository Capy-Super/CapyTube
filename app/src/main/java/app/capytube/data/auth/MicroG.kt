package app.capytube.data.auth

import android.accounts.AccountManager
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.IBinder
import androidx.core.content.edit
import app.capytube.data.attempt
import com.google.android.auth.IAuthManagerService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Asks MicroG RE for an account token. It is only ever called while CapyTube is on screen and a
 * new token is needed, about once an hour. Nothing here needs microG to run in the background,
 * so nothing here asks for battery or autostart permission.
 */
class MicroG(private val context: Context) {
    enum class Install { Missing, Unofficial, Ready }

    sealed interface Answer {
        data class Token(val value: String) : Answer
        /** microG wants the user to confirm something on this screen. */
        data class Ask(val screen: Intent) : Answer
        /** The phone does not let us reach microG, even after waking it. */
        data object Blocked : Answer
        data class Refused(val reason: String) : Answer
    }

    /** The user said that the microG on this phone, signed by someone else, is theirs. */
    var trusted: Boolean
        get() = context.getSharedPreferences("microg", Context.MODE_PRIVATE).getBoolean("trusted", false)
        set(value) = context.getSharedPreferences("microg", Context.MODE_PRIVATE).edit { putBoolean("trusted", value) }

    fun install(): Install {
        val packages = context.packageManager
        if (attempt { packages.getPackageInfo(PACKAGE, 0) }.isFailure) return Install.Missing
        // Another app could take this package name and collect the account, so check who signed it.
        val official = packages.hasSigningCertificate(PACKAGE, CERTIFICATE, PackageManager.CERT_INPUT_SHA256)
        return if (official || trusted) Install.Ready else Install.Unofficial
    }

    /** Android's own account list. It may add a new account, which opens microG's sign-in. */
    fun chooseAccount(): Intent = AccountManager.newChooseAccountIntent(null, null, arrayOf(ACCOUNT_TYPE), null, null, null, null)

    suspend fun token(accountName: String): Answer {
        if (install() != Install.Ready) return Answer.Refused("microG is not installed")
        request(accountName)?.let { return it }
        // Some phones refuse to start another app's service. Opening a screen of that app is
        // allowed while we are in front, and this one is invisible and closes by itself.
        wake()
        repeat(3) {
            delay(400)
            request(accountName)?.let { return it }
        }
        return Answer.Blocked
    }

    suspend fun forget(token: String) {
        withService { it.clearToken(token, caller()) }
    }

    private suspend fun request(accountName: String): Answer? = withService { service ->
        val result = service.getTokenWithAccount(android.accounts.Account(accountName, ACCOUNT_TYPE), SCOPE, caller())
            ?: return@withService Answer.Refused("no answer")
        val token = result.getString("authtoken")
        @Suppress("DEPRECATION") val screen = result.getParcelable<Intent>("userRecoveryIntent")
        when {
            token != null -> Answer.Token(token)
            screen != null -> Answer.Ask(screen)
            else -> Answer.Refused(result.getString("Error") ?: "unknown")
        }
    }

    private fun caller() = Bundle().apply {
        putString("androidPackageName", context.packageName)
        putString("clientPackageName", context.packageName)
    }

    @SuppressLint("WrongConstant")
    private fun wake() {
        attempt {
            context.startActivity(
                Intent().setClassName(PACKAGE, "org.microg.gms.ui.UnpackingRedirectActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS),
            )
        }
    }

    /** Null if microG could not be reached. */
    private suspend fun <T : Any> withService(call: (IAuthManagerService) -> T?): T? {
        val connected = CompletableDeferred<IBinder?>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) { connected.complete(service) }
            override fun onServiceDisconnected(name: ComponentName) { connected.complete(null) }
            override fun onNullBinding(name: ComponentName) { connected.complete(null) }
            override fun onBindingDied(name: ComponentName) { connected.complete(null) }
        }
        val intent = Intent().setClassName(PACKAGE, "com.google.android.gms.auth.GetToken")
        val bound = attempt { context.bindService(intent, connection, Context.BIND_AUTO_CREATE) }.getOrDefault(false)
        return try {
            if (!bound) return null
            val binder = withTimeoutOrNull(4_000) { connected.await() } ?: return null
            attempt { runInterruptible(Dispatchers.IO) { call(IAuthManagerService.Stub.asInterface(binder)) } }.getOrNull()
        } finally {
            attempt { context.unbindService(connection) }
        }
    }

    companion object {
        const val PACKAGE = "app.revanced.android.gms"
        const val DOWNLOAD = "https://github.com/MorpheApp/MicroG-RE/releases/latest"
        private const val ACCOUNT_TYPE = "app.revanced"
        private const val SCOPE = "oauth2:https://www.googleapis.com/auth/youtube"
        private val CERTIFICATE = "0b6c9515afb195fac59601696ba0a7907a0b217ccf720b43148427ccf64343e7".chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }
}
