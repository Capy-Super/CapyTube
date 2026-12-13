package app.capytube.manager

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.app.Notification
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Once a day: one notification naming the apps that have a newer version, each version told once. */
class CheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val manager = applicationContext.manager
        manager.readInstalled()
        val latest = attempt { manager.fetchAll() }.getOrElse { return Result.retry() }
        val prefs = applicationContext.getSharedPreferences("manager", Context.MODE_PRIVATE)
        val news = Capy.entries.mapNotNull { app ->
            val have = manager.installed[app] ?: return@mapNotNull null
            val release = latest[app] ?: return@mapNotNull null
            val told = prefs.getString("told_${app.name}", null)
            if (!Manager.isNewer(release.version, have) || told == release.version) null else app to release.version
        }
        if (news.isEmpty()) return Result.success()
        notify(news.joinToString(", ") { (app, version) -> "${app.title} $version" })
        prefs.edit { news.forEach { (app, version) -> putString("told_${app.name}", version) } }
        return Result.success()
    }

    private fun notify(text: String) {
        val context = applicationContext
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.channel_updates), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, ManagerActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.notify_title)).setContentText(context.getString(R.string.notify_text, text))
            .setContentIntent(open).setAutoCancel(true).build()
        attempt { notifications.notify(1, notification) }
    }

    companion object {
        private const val NAME = "daily-check"
        private const val CHANNEL = "updates"

        fun schedule(context: Context, on: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!on) return work.cancelUniqueWork(NAME).let { }
            val request = PeriodicWorkRequestBuilder<CheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            work.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
