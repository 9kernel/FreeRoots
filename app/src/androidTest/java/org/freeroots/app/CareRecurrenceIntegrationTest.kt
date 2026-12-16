package org.freeroots.app

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.ActivityPlan
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.Tree
import org.freeroots.app.data.newId
import org.freeroots.app.data.recordCare
import org.freeroots.app.storage.ExportFormat
import org.freeroots.app.storage.PortableData
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId
import java.io.File

@RunWith(AndroidJUnit4::class)
class CareRecurrenceIntegrationTest {
    @Test fun completionCreatesOneNextOccurrenceAndCorrectionsReplaceTime() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val database = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        try {
            val dao = database.inventory()
            val tree = Tree(name = "Tree")
            dao.save(tree)
            val plan = ActivityPlan(treeId = tree.id, kind = EventKind.PRUNING, date = "2026-12-01",
                title = "Prune", repeatDays = 7)
            dao.save(plan)
            val timestamp = LocalDate.parse("2026-12-17").atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val event = CareEvent(treeId = tree.id, kind = EventKind.PRUNING, timestamp = timestamp, durationMinutes = 10.0)
            database.recordCare(event, plan = plan)
            assertTrue(requireNotNull(dao.plan(plan.id)).done)
            val next = dao.agenda(false, null, null, 0).single()
            assertEquals("2026-12-22", next.date)
            assertEquals(plan.id, next.seriesId)
            assertEquals(7L, requireNotNull(next.repeatDays))
            assertTrue(runCatching { database.recordCare(event.copy(id = newId()), plan = plan) }.isFailure)
            assertEquals(1, dao.allEvents().size)
            database.recordCare(event.copy(id = newId(), corrects = event.id, durationMinutes = 12.0))
            assertEquals(plan.id, dao.allEvents().single { it.corrects == event.id }.planId)
            assertEquals(12.0, dao.careMinutes(), 0.0)
            val file = File.createTempFile("care-roundtrip", ".json", context.cacheDir)
            val restored = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
            try {
                PortableData(context, database).export(Uri.fromFile(file), ExportFormat.JSON, true, true)
                PortableData(context, restored).import(Uri.fromFile(file), ExportFormat.JSON)
                assertEquals(12.0, restored.inventory().careMinutes(), 0.0)
                assertEquals(next.seriesId, restored.inventory().agenda(false, null, null, 0).single().seriesId)
            } finally {
                restored.close()
                file.delete()
            }
        } finally {
            database.close()
        }
        Unit
    }
}
