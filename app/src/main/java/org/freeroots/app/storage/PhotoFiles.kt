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
        var created = false
        try {
            database.withTransaction {
                require(database.inventory().photo(photo.id) == null && !image(photo.id).exists() && !thumbnail(photo.id).exists())
                created = true
                val point = prepare(uri, image(photo.id), thumbnail(photo.id), quality)
                database.inventory().add(photo.copy(latitude = point?.latitude, longitude = point?.longitude))
                if (stationId != null) {
                    val station = requireNotNull(database.inventory().photoStation(stationId))
                    database.inventory().add(StationPhoto(photo.id, stationId))
                    val next = station.intervalDays?.let { interval -> LocalDate.now().plusDays(interval).toString() }
                    database.inventory().save(station.copy(nextDue = next))
                }
            }
        } catch (error: Exception) {
            if (created) {
                image(photo.id).delete()
                thumbnail(photo.id).delete()
            }
            throw error
        }
    }

    suspend fun recreateThumbnail(id: String) = withContext(Dispatchers.IO) {
        val bitmap = decode(Uri.fromFile(image(id)))
        try {
            val ratio = (320.0 / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1.0)
            val thumb = Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
                (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
            try { compress(thumb, thumbnail(id), 78) } finally { if (thumb !== bitmap) thumb.recycle() }
        } finally { bitmap.recycle() }
    }

    suspend fun prepare(uri: Uri, target: File, thumbnail: File, quality: Int) = withContext(Dispatchers.IO) {
        target.parentFile?.mkdirs()
        val source = File.createTempFile("image-", ".tmp", target.parentFile)
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                source.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0L
                    while (true) {
                        val size = input.read(buffer)
                        if (size < 0) break
                        total += size
                        require(total <= 20_000_000L)
                        output.write(buffer, 0, size)
                    }
                }
            } ?: throw IOException("Unreadable image")
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(source.path, bounds)
            require(bounds.outWidth in 1..12000 && bounds.outHeight in 1..12000 &&
                bounds.outWidth.toLong() * bounds.outHeight <= 80_000_000)
            // Only GPS is retained separately. The JPEG is re-encoded without EXIF metadata.
            val point = runCatching {
                @Suppress("DEPRECATION")
                val exif = android.media.ExifInterface(source.path)
                @Suppress("DEPRECATION")
                val coordinates = FloatArray(2).takeIf { exif.getLatLong(it) } ?: return@runCatching null
                org.freeroots.core.Point(coordinates[0].toDouble(), coordinates[1].toDouble())
            }.getOrNull()
            val bitmap = decode(Uri.fromFile(source))
            try {
                compress(bitmap, target, quality)
                val ratio = (320.0 / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1.0)
                val thumb = Bitmap.createScaledBitmap(bitmap, (bitmap.width * ratio).toInt().coerceAtLeast(1),
                    (bitmap.height * ratio).toInt().coerceAtLeast(1), true)
                try { compress(thumb, thumbnail, 78) } finally { if (thumb !== bitmap) thumb.recycle() }
            } finally { bitmap.recycle() }
            point
        } finally { source.delete() }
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
