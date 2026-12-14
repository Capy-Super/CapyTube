package app.capytube

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.capytube.data.attempt
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Looks for new videos of followed channels now and then. This is our own check, not a push
 * through microG: it may come later, but it needs no permission to run in the background.
 */
class NewVideosWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as App
        if (android.os.Build.VERSION.SDK_INT >= 33 && app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val seen = app.getSharedPreferences("new_videos", Context.MODE_PRIVATE)
        val notifications = app.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, app.getString(R.string.new_videos), NotificationManager.IMPORTANCE_DEFAULT),
        )
        for (channel in app.dao.followed().first().take(60)) {
            val newest = attempt { app.youtube.newest(channel.url) }.getOrNull() ?: continue
            val before = seen.getString(channel.url, null)
            seen.edit { putString(channel.url, newest.id) }
            // The first look at a channel only remembers where it stands.
            if (before == null || before == newest.id) continue
            val open = PendingIntent.getActivity(
                app, newest.id.hashCode(), Intent(Intent.ACTION_VIEW, newest.url.toUri(), app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            notifications.notify(
                newest.id.hashCode(),
                NotificationCompat.Builder(app, CHANNEL).setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(channel.name).setContentText(newest.title).setContentIntent(open).setAutoCancel(true).build(),
            )
        }
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "new_videos"

        fun schedule(context: Context, on: Boolean) {
            val work = WorkManager.getInstance(context)
            if (!on) {
                work.cancelUniqueWork(CHANNEL)
                return
            }
            val request = PeriodicWorkRequestBuilder<NewVideosWorker>(2, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
            work.enqueueUniquePeriodicWork(CHANNEL, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
