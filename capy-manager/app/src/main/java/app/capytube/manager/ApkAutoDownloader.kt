package app.capytube.manager

import android.annotation.SuppressLint
import android.app.Application
import android.os.Build
import android.os.SystemClock
import android.webkit.CookieManager
import android.webkit.WebView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONTokener
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Downloads the original APK the patches ask for, so nobody has to fetch it by hand.
 *
 * The APK comes from APKMirror, which keeps every release of the Google apps as a full APK. Its
 * pages sit behind a bot check that a real browser passes, so they are read in a WebView nobody
 * sees; the file itself is then fetched with that browser's cookies. What arrives is checked by the
 * patch flow like any picked file: package, version and Google's signature.
 */
class ApkAutoDownloader(private val app: Application) {

    /** Where the apps CapyTube patches live on APKMirror: developer/app/release-name. */
    private val pages = mapOf(
        "com.google.android.youtube" to "google-inc/youtube/youtube",
        "com.google.android.apps.youtube.music" to "google-inc/youtube-music/youtube-music",
    )

    fun canDownload(packageName: String) = packageName in pages

    /**
     * Downloads [packageName] at [version] to the cache and returns the file.
     * [status] is told what is happening, in words for the user.
     */
    suspend fun download(packageName: String, version: String, status: (String, Float?) -> Unit): File {
        val page = pages[packageName] ?: throw IOException("No download page for $packageName")
        val slug = version.replace('.', '-').lowercase(Locale.ROOT)
        val release = "https://www.apkmirror.com/apk/${page.substringBeforeLast('/')}/${page.substringAfterLast('/')}-$slug-release/"
        status(text("Đang tìm YouTube $version…", "Finding YouTube $version…"), null)

        val web = withContext(Dispatchers.Main) { newWebView() }
        try {
            val variants = JSONArray(web.read(release, VARIANTS_JS))
            val variant = pickVariant(variants) ?: throw IOException("No full APK of $version for ${Build.SUPPORTED_ABIS.toList()}")
            val downloadPage = web.read(variant, DOWNLOAD_BUTTON_JS)
            val fileUrl = web.read(downloadPage, DOWNLOAD_LINK_JS)
            val userAgent = withContext(Dispatchers.Main) { web.settings.userAgentString }
            return withContext(Dispatchers.IO) {
                fetch(fileUrl, downloadPage, userAgent, File(app.cacheDir, "capytube-original-$packageName-$version.apk")) {
                    status(text("Đang tải YouTube $version… $it%", "Downloading YouTube $version… $it%"), it / 100f)
                }
            }
        } finally {
            withContext(Dispatchers.Main) { web.destroy() }
        }
    }

    /**
     * The full APK for this phone's processor, preferring the one for every screen density.
     * arm64 comes first wherever the phone runs it: Capycro-G is built for arm64 only, and signing
     * in loads its native code into the patched app, which must then be arm64 as well (an x86_64
     * emulator runs arm64 apps by translation, but cannot load arm64 code into an x86_64 one).
     */
    private fun pickVariant(rows: JSONArray): String? {
        val supported = Build.SUPPORTED_ABIS.toList()
        val abis = supported.filter { it == "arm64-v8a" } + supported + listOf("universal", "noarch")
        val candidates = (0 until rows.length()).map { rows.getJSONObject(it) }
            .filter { it.optString("badge").trim().equals("APK", ignoreCase = true) && it.optString("href").isNotEmpty() }
        for (abi in abis) {
            val fits = candidates.filter { row -> row.optString("arch").split(',', ' ').any { it.trim() == abi } }
            (fits.firstOrNull { it.optString("dpi").contains("nodpi") } ?: fits.firstOrNull())?.let { return it.getString("href") }
        }
        return null
    }

    private fun fetch(url: String, referer: String, userAgent: String, out: File, progress: (Int) -> Unit): File {
        var connection = URL(url).openConnection() as HttpURLConnection
        // Follows the redirects itself, so the cookies of the page go along on every hop.
        var hops = 0
        while (true) {
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("User-Agent", userAgent)
            connection.setRequestProperty("Referer", referer)
            CookieManager.getInstance().getCookie(connection.url.toString())?.let { connection.setRequestProperty("Cookie", it) }
            if (connection.responseCode !in 300..399 || hops++ >= 5) break
            val next = URL(connection.url, connection.getHeaderField("Location"))
            connection.disconnect()
            connection = next.openConnection() as HttpURLConnection
        }
        if (connection.responseCode != 200) throw IOException("Download answered ${connection.responseCode}")
        val total = connection.contentLengthLong
        val part = File(out.path + ".part")
        connection.inputStream.use { input ->
            part.outputStream().use { output ->
                val buffer = ByteArray(1 shl 16)
                var done = 0L
                var shown = -1
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    output.write(buffer, 0, n)
                    done += n
                    if (total > 0) (done * 100 / total).toInt().let { if (it != shown) { shown = it; progress(it) } }
                }
            }
        }
        out.delete()
        if (!part.renameTo(out)) throw IOException("Could not keep the download")
        return out
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun newWebView() = WebView(app).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)
    }

    /**
     * Opens [url] and runs [js] until it gives an answer: the bot check first shows a page of its
     * own and moves on to the real one by itself, which can take a few seconds.
     */
    private suspend fun WebView.read(url: String, js: String, timeoutMs: Long = 60_000): String {
        val path = URL(url).path
        withContext(Dispatchers.Main) { loadUrl(url) }
        val end = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < end) {
            delay(1_500)
            val answer = withContext(Dispatchers.Main) { evaluate("(function(){if(location.pathname!=${quote(path)})return '';$js})()") }
            val value = (JSONTokener(answer).nextValue() as? String).orEmpty()
            if (value.isNotBlank()) return value
        }
        throw IOException("$url did not answer in time")
    }

    private suspend fun WebView.evaluate(js: String): String = suspendCancellableCoroutine { done ->
        evaluateJavascript(js) { done.resume(it ?: "null") }
    }

    private fun quote(s: String) = JSONArray(listOf(s)).toString().removeSurrounding("[", "]")

    private fun text(vi: String, en: String) =
        if (app.resources.configuration.locales[0].language == "vi") vi else en

    private companion object {
        /** The variants of a release: link, APK or bundle, processor and screen density. */
        const val VARIANTS_JS = """
            var rows = Array.prototype.slice.call(document.querySelectorAll('.variants-table .table-row')).slice(1);
            if (!rows.length) return '';
            return JSON.stringify(rows.map(function (r) {
                var cells = r.querySelectorAll('.table-cell'), a = r.querySelector('a.accent_color');
                return { href: a ? a.href : '', badge: (r.querySelector('.apkm-badge') || {}).textContent || '',
                         arch: cells[1] ? cells[1].textContent.trim() : '', dpi: cells[3] ? cells[3].textContent.trim() : '' };
            }));"""

        /** The page of a variant leads to its download page. */
        const val DOWNLOAD_BUTTON_JS = """
            var a = document.querySelector('a.downloadButton');
            return a ? a.href : '';"""

        /** The download page holds the link to the file. */
        const val DOWNLOAD_LINK_JS = """
            var a = document.querySelector('a#download-link') || Array.prototype.slice.call(document.querySelectorAll('a'))
                .filter(function (x) { return x.href.indexOf('download.php') >= 0; })[0];
            return a ? a.href : '';"""
    }
}
