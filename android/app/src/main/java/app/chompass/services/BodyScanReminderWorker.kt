package app.chompass.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.chompass.ChompassApp
import app.chompass.R
import app.chompass.ui.navigation.ChompassRoutes
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/**
 * Kacl: daily check whether a body-composition scan is due (last scan + the chosen interval).
 * Posts one notification on each due day until a new scan is imported. Before the first scan
 * it reminds once, so the user knows where to add one.
 */
class BodyScanReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        checkAndNotify(applicationContext)
        return Result.success()
    }

    companion object {
        /** Posts the reminder when a scan is due and none was posted today (worker + app open). */
        suspend fun checkAndNotify(context: Context) {
            val container = (context.applicationContext as? ChompassApp)?.container ?: return
            val store = container.inBodyScans
            val days = store.reminderDays.first()
            if (days <= 0) return
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val last = store.load().maxOfOrNull { it.takenAt }
                ?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
            val due = dueDate(last, days) ?: return
            if (today.isBefore(due)) return
            if (store.lastReminderDay.first() == today.toString()) return
            if (notify(context, last == null)) store.setLastReminderDay(today.toString())
        }

        private const val UNIQUE_NAME = "kacl_body_scan_reminder"
        private const val CHANNEL = "kacl_body_scan"
        private const val NOTIFICATION_ID = 7310

        /** Next due date; null when there's no scan yet and nothing to remind about. */
        fun dueDate(lastScan: LocalDate?, intervalDays: Int): LocalDate? =
            lastScan?.plusDays(intervalDays.toLong())

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<BodyScanReminderWorker>(12, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun notify(context: Context, firstScan: Boolean): Boolean {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) return false
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.body_scan_channel), NotificationManager.IMPORTANCE_DEFAULT),
            )
            val tap = PendingIntent.getActivity(
                context, NOTIFICATION_ID,
                ChompassLaunchIntents.openApp(context, destination = ChompassRoutes.SETTINGS_BODY_SCANS),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val notif = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_monochrome_kacl)
                .setContentTitle(context.getString(R.string.body_scan_due_title))
                .setContentText(context.getString(if (firstScan) R.string.body_scan_first_text else R.string.body_scan_due_text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build()
            return runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notif) }.isSuccess
        }
    }
}
