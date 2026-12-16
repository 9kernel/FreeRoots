package org.freeroots.app

import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.PlantingArea
import org.freeroots.app.data.Project
import org.freeroots.app.data.Tree
import org.freeroots.app.data.newId
import org.freeroots.app.storage.FieldReports
import org.freeroots.app.storage.ReportKind
import org.freeroots.app.storage.ReportSelection
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FieldReportsTest {
    @Test fun pagedReportsKeepEventsWithEqualTimestamps() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val database = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        val file = File.createTempFile("report-pages", ".json", context.cacheDir)
        try {
            val dao = database.inventory()
            val tree = Tree(name = "Tree")
            dao.save(tree)
            val events = List(260) { CareEvent(treeId = tree.id, kind = EventKind.MEASUREMENT, timestamp = 1000L, heightCm = it.toDouble()) }
            dao.addEvents(events)
            FieldReports(context, database).export(Uri.fromFile(file), ReportSelection(ReportKind.MEASUREMENTS, tree = tree.id),
                false, false, false)
            val array = JSONObject(file.readText()).getJSONArray("events")
            val ids = (0 until array.length()).map { array.getJSONObject(it).getString("id") }.toSet()
            assertEquals(events.map(CareEvent::id).toSet(), ids)
        } finally {
            database.close()
            file.delete()
        }
        Unit
    }

    @Test fun scopedReportsPreserveCorrectionsAndRedactPrivateFields() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val database = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        val file = File.createTempFile("report-test", ".json", context.cacheDir)
        try {
            val dao = database.inventory()
            val project = Project(name = "Project", description = "Private")
            val other = Project(name = "Other", description = "")
            dao.save(project)
            dao.save(other)
            val root = PlantingArea(name = "Root", projectId = project.id, geometry = "1,2")
            val child = PlantingArea(name = "Child", projectId = null, parentId = root.id)
            dao.save(root)
            dao.save(child)
            val tree = Tree(name = "Tree", areaId = child.id, latitude = -23.0, longitude = -46.0, notes = "Private")
            val unrelated = Tree(name = "Other", projectId = other.id)
            dao.saveTrees(listOf(tree, unrelated))
            val original = CareEvent(treeId = tree.id, kind = EventKind.MEASUREMENT, heightCm = 10.0, notes = "=SUM(1,2)",
                title = "Private title", durationMinutes = 10.0)
            val correction = original.copy(id = newId(), corrects = original.id, heightCm = 20.0, durationMinutes = 12.0)
            dao.addEvents(listOf(original, correction, CareEvent(treeId = unrelated.id, kind = EventKind.WATERING, amount = 9.0)))
            val reports = FieldReports(context, database)
            reports.export(Uri.fromFile(file), ReportSelection(ReportKind.PROJECT, project = project.id), false, false, false)
            val document = JSONObject(file.readText())
            assertEquals(project.id, document.getJSONObject("scope").getString("project"))
            assertFalse(document.getBoolean("includesLocation"))
            assertEquals(2, document.getJSONArray("areas").length())
            assertEquals(1, document.getJSONArray("trees").length())
            assertEquals(2, document.getJSONArray("events").length())
            assertFalse(file.readText().contains("-23.0"))
            assertFalse(file.readText().contains("Private"))
            reports.export(Uri.fromFile(file), ReportSelection(ReportKind.STATISTICS, area = root.id), false, false, false)
            val stats = JSONObject(file.readText()).getJSONObject("statistics")
            assertEquals(1, stats.getLong("trees"))
            assertEquals(1, stats.getLong("measurements"))
            assertEquals(0.0, stats.getDouble("waterLitres"), 0.0)
            assertEquals(12.0, stats.getDouble("careMinutes"), 0.0)
            reports.export(Uri.fromFile(file), ReportSelection(ReportKind.MEASUREMENTS, tree = tree.id), true, true, true)
            assertTrue(file.readText().contains("'=SUM"))
            assertTrue(file.readText().contains(original.id))
        } finally {
            database.close()
            file.delete()
        }
        Unit
    }
}
