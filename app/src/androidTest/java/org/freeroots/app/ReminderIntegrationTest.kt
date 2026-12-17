package org.freeroots.app

import android.app.Application
import android.app.NotificationManager
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.freeroots.app.data.FieldModel
import org.freeroots.app.data.Tree
import org.freeroots.app.data.today
import org.freeroots.app.field.CareNotifications
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ReminderIntegrationTest {
    @Test fun dueWateringPostsALocalNotification() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val permission = InstrumentationRegistry.getInstrumentation().uiAutomation
        if (Build.VERSION.SDK_INT >= 33) {
            permission.grantRuntimePermission(context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        }
        val notifications = context.getSystemService(NotificationManager::class.java)
        val parameters = context.getSharedPreferences("display", Application.MODE_PRIVATE)
        val previousTime = parameters.getString("reminder_time", null)
        val previousSilence = parameters.getString("reminder_silence", null)
        val previousNotice = parameters.getString("last_care_notice", null)
        val previousWater = if (parameters.contains("reminder_water")) parameters.getBoolean("reminder_water", true) else null
        parameters.edit().putString("reminder_time", "00:00").remove("reminder_silence")
            .putBoolean("reminder_water", true).remove("last_care_notice").commit()
        notifications.cancel(1)
        val model = FieldModel(context)
        val tree = model.saveTree(Tree(name = "Notification test tree", waterDays = 3, nextWater = today()), true)
        val worker = WorkManager.getInstance(context)
        val request = OneTimeWorkRequestBuilder<CareNotifications>().build()
        try {
            withContext(Dispatchers.IO) { worker.enqueue(request).result.get(6, TimeUnit.SECONDS) }
            var status: WorkInfo? = null
            for (attempt in 1..30) {
                status = withContext(Dispatchers.IO) { worker.getWorkInfoById(request.id).get(5, TimeUnit.SECONDS) }
                if (status?.state?.isFinished == true) break
                delay(150)
            }
            assertEquals(WorkInfo.State.SUCCEEDED, status?.state)
            var posted = notifications.activeNotifications.any { it.id == 1 }
            for (attempt in 1..30) {
                if (posted) break
                delay(100)
                posted = notifications.activeNotifications.any { it.id == 1 }
            }
            assertTrue("The due watering notification was not posted", posted)
        } finally {
            model.dao.archive(listOf(tree.id), true)
            notifications.cancel(1)
            parameters.edit().putString("reminder_time", previousTime).putString("reminder_silence", previousSilence)
                .putString("last_care_notice", previousNotice).apply {
                    if (previousWater == null) remove("reminder_water") else putBoolean("reminder_water", previousWater)
                }.commit()
        }
    }
}
