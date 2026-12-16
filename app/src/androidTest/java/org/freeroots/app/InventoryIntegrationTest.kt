package org.freeroots.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.*
import org.freeroots.app.storage.ExportFormat
import org.freeroots.app.storage.PhotoFiles
import org.freeroots.app.storage.PortableData
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(AndroidJUnit4::class)
class InventoryIntegrationTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun database() = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()

    @Test fun growthSeriesUsesCurrentMeasurementsAndSeparatesSpecies() = runBlocking {
        database().inTest { database ->
            val dao = database.inventory()
            val oak = Tree(name = "Oak", scientific = "Quercus alba")
            val secondOak = Tree(name = "Oak 2", scientific = "Quercus alba")
            val pine = Tree(name = "Pine", common = "Pine")
            dao.saveTrees(listOf(oak, secondOak, pine))
            val time = LocalDate.parse("2026-06-10").atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val original = CareEvent(treeId = oak.id, kind = EventKind.MEASUREMENT, timestamp = time, heightCm = 10.0)
            dao.addEvents(listOf(original, original.copy(id = newId(), corrects = original.id, heightCm = 20.0),
                CareEvent(treeId = secondOak.id, kind = EventKind.MEASUREMENT, timestamp = time, heightCm = 40.0, diameterCm = 4.0),
                CareEvent(treeId = pine.id, kind = EventKind.MEASUREMENT, timestamp = time, heightCm = 100.0)))
            assertEquals(setOf("Quercus alba", "Pine"), dao.growthSpecies(0).toSet())
            val month = dao.growthMonths("Quercus alba", 0).single()
            assertEquals("2026-06", month.month)
            assertEquals(30.0, requireNotNull(month.meanHeight), 0.0)
            assertEquals(2, month.heightCount)
            assertEquals(4.0, requireNotNull(month.meanDiameter), 0.0)
            assertEquals(1, month.diameterCount)
            val treeMonth = dao.treeGrowthMonths(oak.id, 0).single()
            assertEquals(20.0, requireNotNull(treeMonth.meanHeight), 0.0)
            assertEquals(1, treeMonth.heightCount)
            assertEquals(original.id, dao.treeMeasurements(oak.id, 0).single().corrects)
            assertTrue(dao.treeMeasurements(oak.id, 50).isEmpty())
        }
        Unit
    }

    @Test fun groupWateringPreservesHistoryAndRejectsInvalidSelections() = runBlocking {
        database().inTest { database ->
            val dao = database.inventory()
            val first = Tree(name = "First")
            val second = Tree(name = "Second")
            val archived = Tree(name = "Archived", archived = true)
            dao.saveTrees(listOf(first, second, archived))
            val note = CareEvent(treeId = first.id, kind = EventKind.NOTE, notes = "Original")
            dao.add(note)
            val schedule = GroupWateringSchedule(LocalDate.parse("2026-12-16"), 3, 5.0,
                LocalDate.parse("2027-01-01"), LocalTime.of(8, 0), 1)
            assertTrue(runCatching { database.scheduleGroupWatering(setOf(first.id, archived.id), schedule) }.isFailure)
            assertNull(dao.tree(first.id)?.nextWater)
            database.scheduleGroupWatering(setOf(first.id, second.id), schedule)
            assertEquals("2026-12-16", dao.tree(first.id)?.nextWater)
            assertEquals(5.0, requireNotNull(dao.tree(second.id)?.litres), 0.0)
            val timestamp = LocalDate.parse("2026-12-17").atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            assertTrue(runCatching { database.recordGroupWatering(setOf(first.id, "missing"), timestamp, 2.0, "") }.isFailure)
            assertEquals(0, dao.waterTotals().count)
            database.recordGroupWatering(setOf(first.id, second.id), timestamp, 2.0, "Field visit")
            assertEquals(2, dao.waterTotals().count)
            assertEquals(4.0, dao.waterTotals().litres, 0.0)
            assertEquals("2026-12-20", dao.tree(first.id)?.nextWater)
            assertEquals("2026-12-20", dao.tree(second.id)?.nextWater)
            assertTrue(dao.events(first.id, null, null, 0).any { it.id == note.id })
        }
        Unit
    }

    @Test fun relationalInventorySearchAndJournal() = runBlocking {
        database().inTest { database ->
            val dao = database.inventory()
            val project = Project(name = "Canopy", description = "")
            val area = PlantingArea(name = "Hill", projectId = project.id)
            val tree = Tree(name = "Oak 100%", projectId = project.id, areaId = area.id, latitude = 0.0,
                longitude = -179.999, health = Health.ALIVE, nextWater = "2026-01-01")
            dao.save(project)
            dao.save(area)
            dao.save(tree)
            val event = CareEvent(treeId = tree.id, kind = EventKind.WATERING, amount = 7.0)
            dao.add(event)
            dao.add(event.copy(id = newId(), amount = 8.0, corrects = event.id))
            assertEquals(2, dao.events(tree.id, null, null, 0).size)
            assertEquals(8.0, dao.waterTotals().litres, 0.01)
            assertEquals(1, dao.totals("2026-12-16").waterDue)
            assertEquals(tree, dao.spatial(-1.0, 1.0, 179.9, -179.9, 10, 0).single())
            assertEquals(tree, dao.search("%100\\%%", false, null, null, null, false, 10, 0).single())
            dao.archive(listOf(tree.id), true)
            assertEquals(0, dao.totals("2026-12-16").total)
            assertEquals(1, dao.search("%", true, null, null, null, false, 10, 0).size)
        }
    }

    @Test fun backupRoundTripWithEncryptedMediaAndIdempotentMerge() = runBlocking {
        val root = kotlin.io.path.createTempDirectory(context.cacheDir.toPath(), "roundtrip").toFile()
        val tree = Tree(name = "Cedar", sequence = 1, latitude = -23.0, longitude = -46.0)
        val photo = Photo(treeId = tree.id)
        val station = PhotoStation(name = "North view", latitude = -23.0, longitude = -46.0,
            bearing = 90.0, intervalDays = 7, nextDue = today())
        val backup = File(root, "backup.fre")
        val raw = File(root, "source.png")
        val bitmap = Bitmap.createBitmap(20, 20, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.GREEN) }
        raw.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        try {
            database().inTest { source ->
                source.inventory().save(tree)
                source.inventory().save(station)
                assertTrue(source.inventory().photoStationsDue(today()))
                PhotoFiles(context, source).add(Uri.fromFile(raw), photo, 85, station.id)
                assertFalse(source.inventory().photoStationsDue(today()))
                assertTrue(PhotoFiles(context, source).thumbnail(photo.id).exists())
                PortableData(context, source).backup(Uri.fromFile(backup), true, "test password".toCharArray())
            }
            database().inTest { destination ->
                val transfer = PortableData(context, destination)
                val wrong = runCatching { transfer.restore(Uri.fromFile(backup), "wrong password".toCharArray()) }
                assertTrue(wrong.isFailure)
                assertEquals(emptyList<Tree>(), destination.inventory().allTrees())
                assertEquals(1 to 0, transfer.restore(Uri.fromFile(backup), "test password".toCharArray()))
                assertEquals(0 to 1, transfer.restore(Uri.fromFile(backup), "test password".toCharArray()))
                assertEquals(tree, destination.inventory().tree(tree.id))
                assertEquals(photo, destination.inventory().allPhotos().single())
                assertEquals(photo, destination.inventory().stationPhotos(station.id, 0).single())
                assertEquals(LocalDate.now().plusDays(7).toString(), destination.inventory().photoStation(station.id)?.nextDue)
                val geojson = File(root, "trees.geojson")
                transfer.export(Uri.fromFile(geojson), ExportFormat.GEOJSON, false, false)
                assertTrue(geojson.readText().contains("\"geometry\":null"))
                assertFalse(geojson.readText().contains("-23.0"))
                val json = File(root, "redacted.json")
                transfer.export(Uri.fromFile(json), ExportFormat.JSON, false, false)
                assertFalse(json.readText().contains("-23.0"))
                assertFalse(json.readText().contains("-46.0"))
                destination.inventory().deleteStation(station.id)
                assertTrue(destination.inventory().stationPhotos(station.id, 0).isEmpty())
                assertEquals(photo, destination.inventory().allPhotos().single())
            }
        } finally {
            database().inTest { PhotoFiles(context, it).delete(photo.id) }
            root.deleteRecursively()
        }
        Unit
    }

    @Test fun openFormatsRoundTripWithoutReplacingInventory() = runBlocking {
        val root = kotlin.io.path.createTempDirectory(context.cacheDir.toPath(), "exchange").toFile()
        val tree = Tree(name = "Elm \"North\"", sequence = 1, latitude = -23.3, longitude = -46.3, notes = "Note\nTwo")
        try {
            database().inTest { source ->
                source.inventory().save(tree)
                for (format in ExportFormat.entries) {
                    val file = File(root, "inventory.${format.extension}")
                    PortableData(context, source).export(Uri.fromFile(file), format, true, true)
                    database().inTest { destination ->
                        val transfer = PortableData(context, destination)
                        assertEquals(1 to 0, transfer.import(Uri.fromFile(file), format))
                        assertEquals(0 to 1, transfer.import(Uri.fromFile(file), format))
                        val imported = destination.inventory().allTrees().single()
                        assertEquals(tree.name, imported.name)
                        assertEquals(tree.point(), imported.point())
                        assertEquals(tree.notes, imported.notes)
                    }
                }
            }
        } finally { root.deleteRecursively() }
        Unit
    }

    @Test fun rejectsTraversalArchiveAndRetainsCurrentRecords() = runBlocking {
        val path = File.createTempFile("untrusted", ".zip", context.cacheDir)
        ZipOutputStream(path.outputStream()).use {
            it.putNextEntry(ZipEntry("../outside"))
            it.write(byteArrayOf(1))
            it.closeEntry()
        }
        try {
            database().inTest { database ->
                val existing = Tree(name = "Retained")
                database.inventory().save(existing)
                val result = runCatching { PortableData(context, database).restore(Uri.fromFile(path), null) }
                assertTrue(result.isFailure)
                assertEquals(existing, database.inventory().allTrees().single())
            }
        } finally { path.delete() }
        Unit
    }
}

private inline fun <T> InventoryDatabase.inTest(block: (InventoryDatabase) -> T): T =
    try { block(this) } finally { close() }
