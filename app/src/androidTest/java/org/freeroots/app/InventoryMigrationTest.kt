package org.freeroots.app

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.MIGRATION_1_2
import org.freeroots.app.data.PhotoStation
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InventoryMigrationTest {
    @Test fun migratesVersionOneWithoutLosingRecords() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val name = "migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("org.freeroots.app.data.InventoryDatabase/1.json").bufferedReader().use {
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
            legacy.version = 1
        }
        val database = Room.databaseBuilder(context, InventoryDatabase::class.java, name).addMigrations(MIGRATION_1_2).build()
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
}
