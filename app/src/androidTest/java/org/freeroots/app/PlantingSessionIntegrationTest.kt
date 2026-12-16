package org.freeroots.app

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.PlantingSession
import org.freeroots.app.data.PlantingSessions
import org.freeroots.app.data.Tree
import org.freeroots.app.data.newId
import org.freeroots.app.data.sessionTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlantingSessionIntegrationTest {
    @Test fun resumesCommittedPlantingOnceAndDropsUncommittedId() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val db = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        val sessions = PlantingSessions(context, db.inventory())
        try {
            sessions.end()
            val tree = Tree(name = "First", latitude = -23.0, longitude = -46.0, altitude = 800.0, accuracy = 5f)
            val template = tree.sessionTemplate()
            assertNull(template.latitude)
            assertNull(template.longitude)
            assertNull(template.altitude)
            assertNull(template.accuracy)
            sessions.save(PlantingSession(template, pendingId = tree.id))
            db.inventory().save(tree)
            val resumed = requireNotNull(sessions.resume())
            assertEquals(1, resumed.count)
            assertEquals(tree.id, resumed.lastId)
            assertEquals(resumed, sessions.resume())
            sessions.save(resumed.copy(pendingId = newId()))
            val interrupted = requireNotNull(sessions.resume())
            assertEquals(1, interrupted.count)
            assertNull(interrupted.pendingId)
            assertEquals(tree.id, interrupted.lastId)
        } finally {
            sessions.end()
            db.close()
        }
        Unit
    }
}
