package org.freeroots.app

import android.graphics.Bitmap
import android.media.ExifInterface
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import kotlinx.coroutines.runBlocking
import org.freeroots.app.data.*
import org.freeroots.app.storage.PhotoFiles
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class FieldMapIntegrationTest {
    @Test fun mapsTreeCoordinatesBeforePhotoCoordinatesAndFiltersGroups() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val database = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        try {
            val dao = database.inventory()
            val first = Tree(name = "First", sequence = 1, latitude = -23.0, longitude = -46.0)
            val second = Tree(name = "Second", sequence = 2)
            val third = Tree(name = "Third", sequence = 3)
            listOf(first, second, third).forEach { dao.save(it) }
            dao.add(Photo(treeId = first.id, latitude = -22.0, longitude = -45.0))
            dao.add(Photo(treeId = second.id, latitude = -23.1, longitude = -46.1))
            val group = TreeGroup(name = "Field")
            dao.save(group)
            database.addTreeGroupMembers(group.id, setOf(second.id, third.id))
            val all = dao.mappedInBounds(-24.0, -22.5, -47.0, -45.5, null, 100).map { it.positioned() }
            assertEquals(listOf(first.id, second.id), all.map { it.id })
            assertEquals(-23.0, all.first().latitude!!, 0.0)
            assertEquals(-23.1, all.last().latitude!!, 0.0)
            assertEquals(listOf(second.id), dao.mappedInBounds(-24.0, -22.5, -47.0, -45.5, group.id, 100).map { it.tree.id })
            database.recordTreeGroupNotes(group.id, 1234L, "Field note")
            assertEquals(1, dao.journalEvents(second.id, null, null, EventKind.NOTE, null, null, "%", 0, 0).size)
            assertEquals(1, dao.journalEvents(third.id, null, null, EventKind.NOTE, null, null, "%", 0, 0).size)
            assertTrue(dao.journalEvents(first.id, null, null, EventKind.NOTE, null, null, "%", 0, 0).isEmpty())
        } finally { database.close() }
        Unit
    }

    @SdkSuppress(minSdkVersion = 28)
    @Test fun extractsGpsAndRemovesOriginalExifFromStoredJpeg() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        val database = Room.inMemoryDatabaseBuilder(context, InventoryDatabase::class.java).build()
        val folder = File(context.cacheDir, "photo-gps-test").apply { mkdirs() }
        try {
            val source = File(folder, "source.jpg")
            val output = File(folder, "output.jpg")
            val thumb = File(folder, "thumb.jpg")
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            source.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            bitmap.recycle()
            ExifInterface(source.path).apply {
                setAttribute(ExifInterface.TAG_GPS_LATITUDE, "23/1,30/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE, "46/1,36/1,0/1")
                setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF, "W")
                saveAttributes()
            }
            val point = PhotoFiles(context, database).prepare(Uri.fromFile(source), output, thumb, 85)
            assertNotNull(point)
            assertEquals(-23.5, point!!.latitude, 0.0001)
            assertEquals(-46.6, point.longitude, 0.0001)
            assertFalse(ExifInterface(output.path).getLatLong(FloatArray(2)))
        } finally {
            folder.deleteRecursively()
            database.close()
        }
        Unit
    }
}
