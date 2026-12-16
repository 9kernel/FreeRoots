package org.freeroots.app.field

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import kotlinx.coroutines.flow.first
import org.freeroots.app.R
import org.freeroots.app.data.InventoryDao
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.today
import org.freeroots.app.settings
import org.freeroots.app.ui.MainActivity
import org.freeroots.app.ui.lastBackupPref
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

private const val CHANNEL = "field_care"

class CareNotifications(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        if (notificationPermissionMissing(context)) return Result.success()
        val dao = InventoryDatabase.get(context).inventory()
        val preferences = context.getSharedPreferences("display", Context.MODE_PRIVATE)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.care_reminders),
            NotificationManager.IMPORTANCE_DEFAULT))
        if (preferences.isSilenced()) {
            for (id in 1..4) manager.cancel(id)
            return Result.success()
        }
        if (LocalTime.now() < preferences.preferredTime()) return Result.success()
        if (preferences.getBoolean("reminder_photos", true)) photoStationNotice(context, dao, manager) else manager.cancel(3)
        if (preferences.getBoolean("backup_reminder", false)) backupNotice(context, manager, preferences)
        careNotice(context, dao, manager, preferences)
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(CHANNEL, ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CareNotifications>(1, TimeUnit.HOURS).build())
        }
    }
}

private fun notificationPermissionMissing(context: Context) =
    android.os.Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

private fun SharedPreferences.isSilenced(): Boolean =
    getString("reminder_silence", null)?.let(LocalDate::parse)?.let { LocalDate.now() <= it } ?: false

private fun SharedPreferences.preferredTime(): LocalTime =
    getString("reminder_time", null)?.let(LocalTime::parse) ?: LocalTime.of(8, 0)

private suspend fun careNotice(context: Context, dao: InventoryDao, manager: NotificationManager, preferences: SharedPreferences) {
    val time = LocalTime.now().toString().take(5)
    val waterEnabled = preferences.getBoolean("reminder_water", true)
    val water = if (waterEnabled) dao.dueWaterCount(today(), time) else 0
    val groupWater = waterEnabled && dao.groupWaterDue(today(), time)
    val maintenance = if (preferences.getBoolean("reminder_maintenance", true)) dao.dueMaintenanceCount(today()) else 0
    val pending = if (preferences.getBoolean("reminder_plans", true)) dao.duePlanCount(today()) else 0
    if (water + maintenance + pending == 0 && !groupWater) {
        manager.cancel(1)
        return
    }
    if (preferences.getString("last_care_notice", null) == today()) return
    val intent = Intent(context, MainActivity::class.java).putExtra("agenda", true)
    val open = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val summary = context.getString(R.string.reminder_summary, water, maintenance, pending) +
        if (groupWater) "\n" + context.getString(R.string.group_water_reminder) else ""
    val notice = NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_seed)
        .setContentTitle(context.getString(R.string.care_reminders)).setContentText(summary)
        .setStyle(NotificationCompat.BigTextStyle().bigText(summary)).setContentIntent(open)
        .setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
    manager.notify(1, notice)
    preferences.edit().putString("last_care_notice", today()).apply()
}

private suspend fun backupNotice(context: Context, manager: NotificationManager, preferences: SharedPreferences) {
    val last = context.settings.data.first()[lastBackupPref] ?: 0L
    val now = System.currentTimeMillis()
    val lastReminder = preferences.getLong("backup_notice", 0)
    val fortnight = TimeUnit.DAYS.toMillis(14)
    if (now - last < fortnight || now - lastReminder < fortnight) return
    val open = PendingIntent.getActivity(context, 2, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    manager.notify(2, NotificationCompat.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_seed)
        .setContentTitle(context.getString(R.string.backup)).setContentText(context.getString(R.string.backup_notice))
        .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
    preferences.edit().putLong("backup_notice", now).apply()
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
    manager.notify(3, NotificationCompat.Builder(context, CHANNEL)
        .setSmallIcon(R.drawable.ic_seed)
        .setContentTitle(context.getString(R.string.photo_stations))
        .setContentText(context.getString(R.string.photo_station_notice))
        .setContentIntent(open).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build())
    preferences.edit().putString("last_photo_notice", today()).apply()
}
