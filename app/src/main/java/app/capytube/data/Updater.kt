package app.capytube.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.capytube.BuildConfig
import app.capytube.data.innertube.get
import app.capytube.data.innertube.list
import app.capytube.data.innertube.text
import app.capytube.data.local.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** Looks for a newer release on GitHub, downloads it and hands it to Android to install. */
class Updater(private val context: Context, private val http: OkHttpClient, private val settings: Settings) {
    class Release(val version: String, val notes: String, val url: String, val size: Long, val sha256: String?)

    sealed interface State {
        data object Idle : State
        data object Checking : State
        data object UpToDate : State
        data class Available(val release: Release) : State
        data class Downloading(val release: Release, val progress: Float) : State
        data class Failed(val release: Release?) : State
    }

    var state by mutableStateOf<State>(State.Idle)

    /** [quiet] is the check at start-up: it stays silent unless there is something new. */
    suspend fun check(quiet: Boolean) {
        if (state is State.Downloading) return
        if (!quiet) state = State.Checking
        val found = attempt { latest() }.getOrElse { if (!quiet) state = State.Failed(null); return }
        state = when {
            found == null || !isNewer(found.version, BuildConfig.VERSION_NAME) -> if (quiet) State.Idle else State.UpToDate
            quiet && settings.skippedUpdate() == found.version -> State.Idle
            else -> State.Available(found)
        }
    }

    suspend fun later(release: Release) {
        settings.skipUpdate(release.version)
        state = State.Idle
    }

    suspend fun install(release: Release) {
        state = State.Downloading(release, 0f)
        attempt {
            val file = download(release)
            hand(file)
            file.delete()
        }.onSuccess { state = State.Available(release) }.onFailure { state = State.Failed(release) }
    }

    private suspend fun latest(): Release? = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.github.com/repos/${BuildConfig.REPOSITORY}/releases/latest")
            .header("Accept", "application/vnd.github+json").build()
        http.newCall(request).execute().use { response ->
            if (response.code == 404) return@use null
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val json = Json.parseToJsonElement(response.body.string())
            val apk = json["assets"].list.firstOrNull { it["name"].text?.endsWith(".apk") == true } ?: return@use null
            Release(
                version = json["tag_name"].text?.removePrefix("v") ?: return@use null,
                notes = json["body"].text.orEmpty().trim(),
                url = apk["browser_download_url"].text ?: return@use null,
                size = apk["size"].text?.toLongOrNull() ?: 0,
                sha256 = apk["digest"].text?.removePrefix("sha256:"),
            )
        }
    }

    private suspend fun download(release: Release): File = runInterruptible(Dispatchers.IO) {
        val file = File(context.cacheDir, "update.apk")
        val digest = MessageDigest.getInstance("SHA-256")
        http.newCall(Request.Builder().url(release.url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val total = response.body.contentLength().takeIf { it > 0 } ?: release.size
            response.body.byteStream().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var shown = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        digest.update(buffer, 0, n)
                        done += n
                        if (done - shown > 200_000) {
                            shown = done
                            state = State.Downloading(release, if (total > 0) done / total.toFloat() else 0f)
                        }
                    }
                }
            }
        }
        // Android also refuses an update that is not signed with the same key as this app.
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && release.sha256 != actual) { file.delete(); throw IOException("Damaged download") }
        file
    }

    private suspend fun hand(file: File) = runInterruptible(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // After the first update, Android lets an app update itself without asking each time.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        installer.openSession(installer.createSession(params)).use { session ->
            session.openWrite("app", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val done = PendingIntent.getBroadcast(
                context, 0, Intent(context, InstallReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(done.intentSender)
        }
    }

    companion object {
        /** "0.10.0" is newer than "0.9.3". */
        fun isNewer(candidate: String, current: String): Boolean {
            fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
            val a = parts(candidate)
            val b = parts(current)
            for (i in 0 until maxOf(a.size, b.size)) {
                val difference = (a.getOrNull(i) ?: 0) - (b.getOrNull(i) ?: 0)
                if (difference != 0) return difference > 0
            }
            return false
        }
    }
}

/** Android reports here how the installation goes; the first time it needs the user to agree. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1) != PackageInstaller.STATUS_PENDING_USER_ACTION) return
        val ask = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
        context.startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
