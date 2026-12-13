package app.capytube.manager

import android.app.Application
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/** The apps Capy Manager looks after. CapyTube and Manager share a repository; Manager's tags start with "manager-v". */
enum class Capy(
    val packageName: String, val title: String, val repo: String, val prefix: String, val about: Int, val logo: Int, val back: Int = R.drawable.logo_background,
) {
    Tube("app.capytube", "CapyTube", "CodeForFee/CapyTube", "v", R.string.about_tube, R.drawable.logo_tube),
    Cro("app.capytube.android.gms", "Capycro-G", "CodeForFee/Capycro-G", "v", R.string.about_cro, R.drawable.logo_cro, R.drawable.logo_cro_background),
    Manager(BuildConfig.APPLICATION_ID, "Capy Manager", "CodeForFee/CapyTube", "manager-v", R.string.about_manager, R.drawable.logo_manager);

    val releases get() = "https://github.com/$repo/releases"
}

class Release(val version: String, val notes: String, val url: String, val size: Long, val sha256: String?, val date: String)

/** What is happening to one app right now. */
sealed interface Step {
    data object Idle : Step
    data class Downloading(val progress: Float, val done: Long = 0, val total: Long = 0) : Step
    data object Verifying : Step
    data object Installing : Step
    /** Android shows its own confirmation and we wait for the answer. */
    data object Waiting : Step
    /** Installed just now; shown until the next action. */
    data object Done : Step
    data class Failed(val reason: String) : Step
}

class ManagerApp : Application() {
    val manager by lazy { Manager(this) }

    override fun onCreate() {
        super.onCreate()
        CheckWorker.schedule(this, manager.daily)
    }
}

val Context.manager get() = (applicationContext as ManagerApp).manager

/**
 * Finds the newest release of each app on GitHub, downloads it, checks that it is whole and signed
 * with the same key as this app, and installs it through Android's package installer.
 */
class Manager(private val context: Context) {
    private val http = OkHttpClient()
    private val scope: CoroutineScope = MainScope()
    private val prefs = context.getSharedPreferences("manager", Context.MODE_PRIVATE)

    val latest = mutableStateMapOf<Capy, Release?>()
    val installed = mutableStateMapOf<Capy, String?>()
    val steps = mutableStateMapOf<Capy, Step>()
    var checking by mutableStateOf(false); private set
    var offline by mutableStateOf(false); private set
    /** False until GitHub answered or failed once, so that nothing reads "no release" before it is known. */
    var known by mutableStateOf(false); private set
    private var checked = 0L
    private val jobs = HashMap<Capy, Job>()

    var daily: Boolean
        get() = prefs.getBoolean("daily", true)
        set(value) {
            prefs.edit { putBoolean("daily", value) }
            CheckWorker.schedule(context, value)
        }

    fun step(app: Capy): Step = steps[app] ?: Step.Idle

    fun readInstalled() = Capy.entries.forEach { installed[it] = versionOf(it.packageName) }

    /** [always] false skips GitHub when it was asked less than five minutes ago. */
    fun refresh(always: Boolean = true) {
        readInstalled()
        if (checking || (!always && System.currentTimeMillis() - checked < 300_000)) return
        checking = true
        scope.launch {
            val found = attempt { fetchAll() }
            found.onSuccess { latest.putAll(it); checked = System.currentTimeMillis() }
            offline = found.isFailure
            known = true
            checking = false
        }
    }

    /** Each repository once, though two apps live in one. */
    suspend fun fetchAll(): Map<Capy, Release?> {
        val lists = Capy.entries.map { it.repo }.distinct().map { repo -> scope.async { repo to fetch(repo) } }.awaitAll().toMap()
        return Capy.entries.associateWith { pick(lists.getValue(it.repo), it.prefix) }
    }

    private suspend fun fetch(repo: String): JsonElement = runInterruptible(Dispatchers.IO) {
        val request = Request.Builder().url("https://api.github.com/repos/$repo/releases?per_page=30")
            .header("Accept", "application/vnd.github+json").build()
        http.newCall(request).execute().use { response ->
            // A repository without releases yet answers 404.
            if (response.code == 404) return@use JsonArray(emptyList())
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            Json.parseToJsonElement(response.body.string())
        }
    }

    fun hasUpdate(app: Capy): Boolean {
        val have = installed[app] ?: return false
        val newest = latest[app] ?: return false
        return isNewer(newest.version, have)
    }

    fun install(app: Capy) {
        val release = latest[app] ?: return
        if (jobs[app]?.isActive == true) return
        jobs[app] = scope.launch {
            steps[app] = Step.Downloading(0f, 0, release.size)
            attempt {
                val file = download(app, release)
                steps[app] = Step.Verifying
                verify(app, file)
                steps[app] = Step.Installing
                hand(app, file)
            }.onFailure { steps[app] = Step.Failed(reasonOf(it)) }
        }
    }

    fun uninstall(app: Capy) {
        val done = PendingIntent.getBroadcast(
            context, 100 + app.ordinal, Intent(context, InstallReceiver::class.java).putExtra(InstallReceiver.APP, app.name).putExtra(InstallReceiver.REMOVE, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        context.packageManager.packageInstaller.uninstall(app.packageName, done.intentSender)
    }

    fun open(app: Capy) {
        val intent = context.packageManager.getLaunchIntentForPackage(app.packageName) ?: return
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Called by [InstallReceiver] with Android's answer. */
    internal fun report(app: Capy, status: Int, message: String?, removed: Boolean) {
        steps[app] = when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> Step.Waiting
            PackageInstaller.STATUS_SUCCESS -> if (removed) Step.Idle else Step.Done
            PackageInstaller.STATUS_FAILURE_ABORTED -> Step.Idle
            else -> Step.Failed(message ?: "status $status")
        }
        if (status == PackageInstaller.STATUS_SUCCESS || removed) readInstalled()
    }

    private fun versionOf(packageName: String): String? = attempt { context.packageManager.getPackageInfo(packageName, 0).versionName ?: "?" }.getOrNull()

    private suspend fun download(app: Capy, release: Release): File = runInterruptible(Dispatchers.IO) {
        val file = File(context.cacheDir, "${app.name}.apk")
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
                        if (done - shown > 150_000) {
                            shown = done
                            steps[app] = Step.Downloading(if (total > 0) done / total.toFloat() else 0f, done, total)
                        }
                    }
                }
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && release.sha256 != actual) { file.delete(); throw Problem(R.string.failed_damaged) }
        file
    }

    /** Only an app of the expected name, signed with this app's own key, gets installed. */
    private suspend fun verify(app: Capy, file: File) = runInterruptible(Dispatchers.IO) {
        val packages = context.packageManager
        val archive = packages.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNING_CERTIFICATES) ?: throw Problem(R.string.failed_damaged)
        if (archive.packageName != app.packageName) throw Problem(R.string.failed_package)
        val own = packages.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        if (signers(archive) != signers(own)) { file.delete(); throw Problem(R.string.failed_signer) }
    }

    private fun signers(info: PackageInfo) = info.signingInfo?.apkContentsSigners?.toSet().orEmpty()

    private suspend fun hand(app: Capy, file: File) = runInterruptible(Dispatchers.IO) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            setPackageSource(PackageInstaller.PACKAGE_SOURCE_DOWNLOADED_FILE)
            // Once Android has said yes to an app this installer put there, later updates need no tap.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            if (Build.VERSION.SDK_INT >= 34) setRequestUpdateOwnership(true)
        }
        installer.openSession(installer.createSession(params)).use { session ->
            session.openWrite("app", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val done = PendingIntent.getBroadcast(
                context, app.ordinal, Intent(context, InstallReceiver::class.java).putExtra(InstallReceiver.APP, app.name),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(done.intentSender)
        }
        file.delete()
    }

    private fun reasonOf(error: Throwable) = (error as? Problem)?.let { context.getString(it.text) } ?: error.message ?: error.javaClass.simpleName

    private class Problem(val text: Int) : IOException()

    companion object {
        /** "0.10.0" is newer than "0.9.3"; "7.6.1.2" than "7.6.1.1". */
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

        /** The newest finished release whose tag is [prefix] and a number, with its APK. */
        fun pick(releases: JsonElement, prefix: String): Release? {
            val release = (releases as? JsonArray).orEmpty().firstOrNull { r ->
                val tag = r["tag_name"].text.orEmpty()
                r["draft"].text != "true" && r["prerelease"].text != "true" && tag.startsWith(prefix) && tag.getOrNull(prefix.length)?.isDigit() == true
            } ?: return null
            val apk = (release["assets"] as? JsonArray).orEmpty().firstOrNull { it["name"].text?.endsWith(".apk") == true }
            return Release(
                version = release["tag_name"].text!!.removePrefix(prefix),
                notes = release["body"].text.orEmpty().trim(),
                url = apk?.get("browser_download_url").text.orEmpty(),
                size = apk?.get("size").text?.toLongOrNull() ?: 0,
                sha256 = apk?.get("digest").text?.removePrefix("sha256:"),
                date = release["published_at"].text.orEmpty().take(10),
            )
        }

        private operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
        private val JsonElement?.text: String? get() = (this as? JsonPrimitive)?.contentOrNull
    }
}

/** Android reports here how an installation or removal went. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = attempt { Capy.valueOf(intent.getStringExtra(APP)!!) }.getOrNull() ?: return
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        context.manager.report(app, status, intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), intent.getBooleanExtra(REMOVE, false))
    }

    companion object {
        const val APP = "app"
        const val REMOVE = "remove"
    }
}

inline fun <T> attempt(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
