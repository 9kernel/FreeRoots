package org.freeroots.app.field

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import org.freeroots.app.R
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.InventoryDao
import org.freeroots.app.data.today
import org.freeroots.app.ui.MainActivity
import org.freeroots.app.ui.lastBackupPref
import org.freeroots.app.settings
import kotlinx.coroutines.flow.first
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class CareNotifications(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return Result.success()
        val dao = InventoryDatabase.get(context).inventory()
        val totals = dao.totals(today())
        val pending = dao.agenda(false, null, today(), 0).size
        val water = dao.wateringReminder(today(), LocalTime.now().toString().take(5)) != null
        val preferences = context.getSharedPreferences("display", Context.MODE_PRIVATE)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.care_reminders), NotificationManager.IMPORTANCE_DEFAULT))
        photoStationNotice(context, dao, manager)
        if (preferences.getBoolean("backup_reminder", false)) {
            val last = context.settings.data.first()[lastBackupPref] ?: 0L
            val now = System.currentTimeMillis()
            val lastReminder = preferences.getLong("backup_notice", 0)
            val fortnight = TimeUnit.DAYS.toMillis(14)
            if (now - last >= fortnight && now - lastReminder >= fortnight) {
                val openApp = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                manager.notify(2, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_seed)
                    .setContentTitle(context.getString(R.string.backup)).setContentText(context.getString(R.string.backup_notice))
                    .setContentIntent(openApp).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
                preferences.edit().putLong("backup_notice", now).apply()
            }
        }
        if (!water && totals.maintenanceDue + pending == 0) {
            manager.cancel(1)
            return Result.success()
        }
        if (preferences.getString("last_care_notice", null) == today()) return Result.success()
        val intent = Intent(context, MainActivity::class.java).putExtra("agenda", true)
        val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notice = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_seed)
            .setContentTitle(context.getString(R.string.care_reminders))
            .setContentText(context.getString(R.string.reminder_summary, totals.waterDue, totals.maintenanceDue, pending))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        manager.notify(1, notice)
        preferences.edit().putString("last_care_notice", today()).apply()
        return Result.success()
    }

    companion object {
        private const val CHANNEL = "field_care"
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(CHANNEL, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CareNotifications>(1, TimeUnit.HOURS).build())
        }
    }
}

private suspend fun photoStationNotice(context: Context, dao: InventoryDao, manager: NotificationManager) {
    val preferences = context.getSharedPreferences("display", Context.MODE_PRIVATE)
    if (!dao.photoStationsDue(today())) {
        manager.cancel(3)
        return
    }
    if (preferences.getString("last_photo_notice", null) == today()) return
    val intent = Intent(context, MainActivity::class.java).putExtra("photo_stations", true)
    val open = PendingIntent.getActivity(context, 3, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    manager.notify(3, NotificationCompat.Builder(context, "field_care")
        .setSmallIcon(R.drawable.ic_seed)
        .setContentTitle(context.getString(R.string.photo_stations))
        .setContentText(context.getString(R.string.photo_station_notice))
        .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
    preferences.edit().putString("last_photo_notice", today()).apply()
}
