package org.freeroots.app

import android.graphics.Bitmap
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.*
import org.freeroots.app.storage.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class JournalV2IntegrationTest {
    private val context get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun database() = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()

    @Test fun journalCorrectionsAndUnknownWaterAreCountedOnce() = runBlocking {
        val db = database()
        try {
            val dao = db.inventory()
            val project = Project(name = "Project", description = "")
            val area = PlantingArea(name = "Area", projectId = project.id)
            val planted = Tree(name = "Planted", projectId = project.id, areaId = area.id, health = Health.ALIVE)
            val observed = Tree(name = "Observed", recordType = TreeRecordType.OBSERVED, health = Health.ALIVE)
            dao.save(project)
            dao.save(area)
            dao.saveTrees(listOf(planted, observed))
            val time = LocalDate.parse("2026-12-16").atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val note = CareEvent(treeId = planted.id, kind = EventKind.NOTE, timestamp = time, notes = "Original")
            assertTrue(runCatching { db.recordCare(note.copy(notes = "")) }.isFailure)
            db.recordCare(note)
            val corrected = requireNotNull(dao.event(note.id)).copy(id = newId(), corrects = note.id, notes = "Corrected")
            db.recordCare(corrected)
            assertTrue(runCatching { db.recordCare(corrected.copy(id = newId(), corrects = note.id)) }.isFailure)
            assertEquals(listOf(corrected.id), dao.journalEvents(null, null, project.id, null, null, null, "%", 0, 0).map { it.id })
            assertEquals(1, dao.noteCount())
            assertEquals(1, dao.careOverview("2026-12-16").planted)
            assertEquals(1, dao.careOverview("2026-12-16").observed)
            val water = CareEvent(treeId = planted.id, kind = EventKind.WATERING, timestamp = time)
            db.recordCare(water)
            assertEquals(1, dao.waterTotals().count)
            assertEquals(0, dao.waterTotals().known)
            db.recordCare(requireNotNull(dao.event(water.id)).copy(id = newId(), corrects = water.id, amount = 3.0))
            assertEquals(1, dao.waterTotals().count)
            assertEquals(1, dao.waterTotals().known)
            assertEquals(3.0, dao.waterTotals().litres, 0.0)
        } finally { db.close() }
    }

    @Test fun groupsAndLinksSurviveBackupAndScopedExport() = runBlocking {
        val source = database()
        val restored = database()
        val scoped = database()
        val archive = File.createTempFile("groups", ".zip", context.cacheDir)
        val json = File.createTempFile("scope", ".json", context.cacheDir)
        try {
            val dao = source.inventory()
            val project = Project(name = "Project", description = "private")
            val first = Tree(name = "One", projectId = project.id, latitude = -23.0, longitude = -46.0)
            val second = Tree(name = "Two", projectId = project.id)
            val group = TreeGroup(name = "Group", notes = "Private", waterDays = 3, nextWater = "2026-12-16")
            dao.save(project)
            dao.saveTrees(listOf(first, second))
            dao.save(group)
            source.addTreeGroupMembers(group.id, setOf(first.id, second.id))
            val timestamp = LocalDate.parse("2026-12-16").atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            source.recordTreeGroupWatering(group.id, timestamp, null, "Field")
            assertEquals(2, dao.waterTotals().count)
            assertEquals(0, dao.waterTotals().known)
            assertEquals("2026-12-19", dao.treeGroup(group.id)?.nextWater)
            assertTrue(dao.groupWaterDue("2026-12-19", "23:59"))
            val transfer = PortableData(context, source)
            transfer.backup(Uri.fromFile(archive), false, null)
            PortableData(context, restored).restore(Uri.fromFile(archive), null)
            assertEquals(group.id, restored.inventory().treeGroup(group.id)?.id)
            assertEquals(setOf(first.id, second.id), restored.inventory().groupMemberIds(group.id).toSet())
            assertEquals(2, restored.inventory().waterTotals().count)
            transfer.export(Uri.fromFile(json), ExportFormat.JSON, false, false, setOf(first.id))
            assertFalse(json.readText().contains("-23.0"))
            assertFalse(json.readText().contains("Private"))
            PortableData(context, scoped).import(Uri.fromFile(json), ExportFormat.JSON)
            assertEquals(listOf(first.id), scoped.inventory().groupMemberIds(group.id))
            assertEquals(1, scoped.inventory().waterTotals().count)
            assertNull(scoped.inventory().tree(first.id)?.latitude)
        } finally {
            source.close()
            restored.close()
            scoped.close()
            archive.delete()
            json.delete()
        }
    }

    @Test fun draftMediaCommitsOnceAndFailedSaveRetainsDraft() = runBlocking {
        val db = database()
        val file = File.createTempFile("draft-source", ".png", context.cacheDir)
        val drafts = JournalDrafts(context, db)
        val tree = Tree(name = "Tree")
        var draft = JournalDraft(treeId = tree.id)
        try {
            val bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            db.inventory().save(tree)
            val photo = drafts.stagePhoto(draft.id, Uri.fromFile(file))
            draft = draft.copy(attachments = listOf(photo))
            drafts.save(draft, synchronous = true)
            val event = CareEvent(id = draft.id, treeId = tree.id, kind = EventKind.NOTE)
            assertTrue(runCatching { drafts.commit(draft, event.copy(treeId = "missing"), null, null, false) }.isFailure)
            assertEquals(draft, drafts.load(draft.id))
            assertNull(db.inventory().event(draft.id))
            drafts.commit(draft, event, null, null, false)
            assertNull(drafts.load(draft.id))
            assertEquals(photo.id, db.inventory().photos(null, null, event.id, 0).single().id)
            drafts.commit(draft, event, null, null, false)
            assertEquals(1, db.inventory().journalEvents(tree.id, null, null, null, null, null, "%", 1, 0).size)
            val correction = event.copy(id = newId(), corrects = event.id, notes = "Updated")
            db.recordCare(correction)
            assertEquals(correction.id, db.inventory().journalEvents(tree.id, null, null, null, null, null, "%", 1, 0).single().id)
            assertTrue(db.inventory().journalEvents(tree.id, null, null, null, null, null, "%", 2, 0).isEmpty())
            val audioEvent = CareEvent(treeId = tree.id, kind = EventKind.NOTE)
            db.recordCare(audioEvent, audio = listOf(AudioNote(eventId = audioEvent.id)))
            val audioCorrection = audioEvent.copy(id = newId(), corrects = audioEvent.id, notes = "Audio")
            db.recordCare(audioCorrection)
            assertEquals(audioCorrection.id, db.inventory().journalEvents(tree.id, null, null, null, null, null, "%", 2, 0).single().id)
        } finally {
            PhotoFiles(context, db).delete(draft.attachments.firstOrNull()?.id ?: newId())
            drafts.discard(draft)
            file.delete()
            db.close()
        }
    }
}
