package org.freeroots.app.storage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.freeroots.app.data.InventoryDatabase
import org.freeroots.app.data.Photo
import org.freeroots.app.data.StationPhoto
import java.io.File
import java.io.IOException
import java.time.LocalDate

class PhotoFiles(private val context: Context, private val database: InventoryDatabase) {
    private val directory = File(context.filesDir, "photos")
    fun image(id: String) = File(directory, "$id.jpg")
    fun thumbnail(id: String) = File(directory, "$id.thumb.jpg")

    suspend fun add(uri: Uri, photo: Photo, quality: Int, stationId: String? = null) = withContext(Dispatchers.IO) {
        directory.mkdirs()
        val bitmap = decode(uri)
        try {
            database.withTransaction {
                compress(bitmap, image(photo.id), quality)
                val ratio = (320.0 / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1.0)
                val thumb = Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
                try {
                    compress(thumb, thumbnail(photo.id), 78)
                } finally {
                    if (thumb !== bitmap) thumb.recycle()
                }
                database.inventory().add(photo)
                if (stationId != null) {
                    val station = requireNotNull(database.inventory().photoStation(stationId))
                    database.inventory().add(StationPhoto(photo.id, stationId))
                    val next = station.intervalDays?.let { interval -> LocalDate.now().plusDays(interval).toString() }
                    database.inventory().save(station.copy(nextDue = next))
                }
            }
        } catch (error: Exception) {
            image(photo.id).delete()
            thumbnail(photo.id).delete()
            throw error
        } finally {
            bitmap.recycle()
        }
    }

    @Suppress("DEPRECATION")
    private fun decode(uri: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val scale = (2048.0 / maxOf(info.size.width, info.size.height)).coerceAtMost(1.0)
                decoder.setTargetSize((scale * info.size.width).toInt().coerceAtLeast(1),
                    (scale * info.size.height).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val options = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, options) }
        require(options.outWidth > 0 && options.outHeight > 0)
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 2048) options.inSampleSize *= 2
        return context.contentResolver.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, options)
        } ?: throw IOException("Invalid image")
    }

    private fun compress(bitmap: Bitmap, file: File, quality: Int) {
        file.outputStream().use { if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it)) throw IOException() }
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        database.inventory().deletePhoto(id)
        image(id).delete()
        thumbnail(id).delete()
    }
}
