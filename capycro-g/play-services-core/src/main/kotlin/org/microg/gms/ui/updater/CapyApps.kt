/*
 * SPDX-FileCopyrightText: 2026 Capy team
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui.updater

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.net.toUri
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * The other Capy apps. Capycro-G does not update itself: Capy Manager installs and updates all
 * three apps from the one CapyTube release, so here we only read which version is out and send
 * the user to Manager.
 */
object CapyApps {
    const val TUBE = "app.capytube"
    const val MANAGER = "app.capytube.manager"
    const val REPOSITORY = "https://github.com/CodeForFee/CapyTube"
    const val RELEASES = "$REPOSITORY/releases/latest"
    const val ISSUES = "$REPOSITORY/issues"
    private const val API = "https://api.github.com/repos/CodeForFee/CapyTube/releases/latest"
    private val asset = Regex("""Capycro-G-(\d[0-9.]*)\.apk""")

    fun installed(context: Context, packageName: String): Boolean =
        runCatching { context.packageManager.getPackageInfo(packageName, 0) }.isSuccess

    fun version(context: Context, packageName: String = context.packageName): String? =
        runCatching { context.packageManager.getPackageInfo(packageName, 0).versionName }.getOrNull()

    /** Capycro-G's version in the latest release, or null when GitHub can't be reached. Blocks. */
    fun latest(): String? = runCatching {
        val connection = URL(API).openConnection() as HttpURLConnection
        connection.connectTimeout = 10_000
        connection.readTimeout = 10_000
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            val assets = JSONObject(connection.inputStream.bufferedReader().readText()).getJSONArray("assets")
            (0 until assets.length()).firstNotNullOfOrNull { asset.matchEntire(assets.getJSONObject(it).getString("name"))?.groupValues?.get(1) }
        } finally {
            connection.disconnect()
        }
    }.onFailure { Log.w("CapyApps", "release check failed", it) }.getOrNull()

    fun isNewer(latest: String, current: String?): Boolean {
        val a = latest.split('.').map { it.toIntOrNull() ?: 0 }
        val b = current.orEmpty().substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (d != 0) return d > 0
        }
        return false
    }

    /** Opens an app if it is installed, otherwise the release page where Capy Manager is. */
    fun open(context: Context, packageName: String) {
        val launch = context.packageManager.getLaunchIntentForPackage(packageName)
        openIntent(context, launch ?: Intent(Intent.ACTION_VIEW, RELEASES.toUri()))
    }

    fun openUrl(context: Context, url: String) = openIntent(context, Intent(Intent.ACTION_VIEW, url.toUri()))

    private fun openIntent(context: Context, intent: Intent) {
        try {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Log.w("CapyApps", "can't open $intent", e)
        }
    }
}
