package org.freeroots.app

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.MIGRATION_1_2
import org.freeroots.app.data.MIGRATION_2_3
import org.freeroots.app.data.MIGRATION_3_4
import org.freeroots.app.data.MIGRATION_4_5
import org.freeroots.app.data.PhotoStation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InventoryMigrationTest {
    private fun createLegacy(name: String, version: Int) {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("org.freeroots.app.data.InventoryDatabase/$version.json").bufferedReader().use {
            JSONObject(it.readText()).getJSONObject("database")
        }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { legacy ->
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                legacy.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) for (i in 0 until indices.length()) {
                    legacy.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) legacy.execSQL(setup.getString(index))
            legacy.execSQL("INSERT INTO Project (id, name, description, start) VALUES ('legacy', 'Existing', '', '2026-01-01')")
            legacy.version = version
        }
    }

    @Test fun migratesVersionOneWithoutLosingRecords() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val name = "migration-test.db"
        createLegacy(name, 1)
        val database = Room.databaseBuilder(context, InventoryDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            val dao = database.inventory()
            assertEquals("Existing", dao.projects().single().name)
            val station = PhotoStation(name = "View", projectId = "legacy")
            dao.save(station)
            assertEquals(station, dao.photoStation(station.id))
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test fun migratesVersionTwoPreservingPlans() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val name = "migration-v2-test.db"
        createLegacy(name, 2)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("INSERT INTO ActivityPlan (id, kind, date, notes, done) VALUES ('legacy-plan', 'NOTE', '2026-01-01', 'Existing', 0)")
        }
        val database = Room.databaseBuilder(context, InventoryDatabase::class.java, name).addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            val plan = requireNotNull(database.inventory().plan("legacy-plan"))
            assertEquals("Existing", plan.notes)
            assertEquals("", plan.title)
            assertNull(plan.repeatDays)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
        Unit
    }
    @Test fun migratesVersionThreePreservingTreeAndCorrections() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val name = "migration-v3-test.db"
        createLegacy(name, 3)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("INSERT INTO Tree (id, name, sequence, common, scientific, date, approximate, origin, reference, address, notes, soil, light, health, tags, archived, wateringWeekdays, reminderAdvance) VALUES ('tree', 'Oak', 1, '', '', '2026-01-01', 0, '', '', '', '', '', '', 'ALIVE', '', 0, '', 0)")
            it.execSQL("INSERT INTO CareEvent (id, treeId, kind, timestamp, notes, corrects, title) VALUES ('old', 'tree', 'NOTE', 1, 'old', NULL, '')")
            it.execSQL("INSERT INTO CareEvent (id, treeId, kind, timestamp, notes, corrects, title) VALUES ('new', 'tree', 'NOTE', 2, 'new', 'old', '')")
        }
        val database = Room.databaseBuilder(context, InventoryDatabase::class.java, name).addMigrations(MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            val dao = database.inventory()
            assertEquals(org.freeroots.app.data.TreeRecordType.PLANTED, dao.tree("tree")?.recordType)
            assertEquals("old", dao.event("new")?.corrects)
            assertEquals(1, dao.journalEvents("tree", null, null, null, null, null, "%", 0, 0).size)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
        Unit
    }

    @Test fun migratesVersionFourPhotosWithoutChangingExistingRecords() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val name = "migration-v4-test.db"
        createLegacy(name, 4)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use {
            it.execSQL("INSERT INTO Photo (id, timestamp) VALUES ('old-photo', 123)")
        }
        val database = Room.databaseBuilder(context, InventoryDatabase::class.java, name)
            .addMigrations(MIGRATION_4_5).build()
        try {
            val photo = requireNotNull(database.inventory().photo("old-photo"))
            assertEquals(123L, photo.timestamp)
            assertNull(photo.latitude)
            assertNull(photo.longitude)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
        Unit
    }

}
