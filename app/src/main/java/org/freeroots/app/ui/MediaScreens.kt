package org.freeroots.app.ui

import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import androidx.core.content.FileProvider
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.freeroots.app.R
import org.freeroots.app.data.Photo
import java.io.File

internal fun MainActivity.storePhotos(uris: List<Uri>, treeId: String?, areaId: String?, eventId: String?,
    beforeDelete: File? = null, stationId: String? = null, after: () -> Unit) {
    val quality = getSharedPreferences("display", MODE_PRIVATE_VALUE).getInt("photo_quality", 85)
    act {
        try {
            for (uri in uris) photoFiles.add(uri, Photo(treeId = treeId, eventId = eventId, areaId = areaId), quality, stationId)
            message(R.string.record_saved)
        } finally {
            beforeDelete?.delete()
            after()
        }
    }
}

internal fun MainActivity.launchCamera(treeId: String?, areaId: String?, after: () -> Unit, eventId: String? = null,
    stationId: String? = null) {
    val file = File.createTempFile("capture-", ".jpg", File(cacheDir, "camera").apply { mkdirs() })
    val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
    cameraFile = file
    cameraUri = uri
    photosCallback = { storePhotos(it, treeId, areaId, eventId, file, stationId, after) }
    try {
        takePicture.launch(uri)
    } catch (error: android.content.ActivityNotFoundException) {
        file.delete()
        message(R.string.operation_failed)
        after()
    }
}

internal fun MainActivity.galleryScreen(
    treeId: String? = null, areaId: String? = null, eventId: String? = null, stationId: String? = null,
    returnTo: () -> Unit = { openTab(R.string.home) }
) {
    page(R.string.gallery, returnTo)
    fun redraw() = galleryScreen(treeId, areaId, eventId, stationId, returnTo)
    button(R.string.take_photo, primary = true) { launchCamera(treeId, areaId, { redraw() }, eventId, stationId) }
    button(R.string.choose_photos) {
        photosCallback = { storePhotos(it, treeId, areaId, eventId, stationId = stationId, after = { redraw() }) }
        chooseImages.launch(arrayOf("image/*"))
    }
    val selection = linkedSetOf<Photo>()
    button(R.string.compare) {
        if (selection.size == 2) comparePhotos(selection.sortedBy(Photo::timestamp))
    }
    val rows = stack()
    content.addView(rows)
    var offset = 0
    fun next() {
        load {
            val records = if (stationId == null) dao.photos(treeId, areaId, eventId, offset) else dao.stationPhotos(stationId, offset)
            if (records.isEmpty() && offset == 0) paragraph(getString(R.string.empty_items), rows)
            for (photo in records) {
                val time = datetime(photo.timestamp)
                val image = imageView(getString(R.string.tree_summary, getString(R.string.photo), time))
                rows.addView(image, LinearLayout.LayoutParams(-1, dp(140)))
                val bitmap = withContext(Dispatchers.IO) {
                    val thumb = photoFiles.thumbnail(photo.id)
                    if (thumb.exists()) BitmapFactory.decodeFile(thumb.path) else BitmapFactory.decodeFile(photoFiles.image(photo.id).path,
                        BitmapFactory.Options().apply { inSampleSize = 6 })
                }
                image.setImageBitmap(bitmap)
                image.setOnClickListener { showPhoto(photo) { redraw() } }
                val box = check(R.string.select, photo in selection, rows)
                box.contentDescription = getString(R.string.tree_summary, getString(R.string.select), time)
                box.setOnCheckedChangeListener { _, checked ->
                    if (!checked) selection.remove(photo) else if (selection.size < 2) selection.add(photo) else box.isChecked = false
                }
                paragraph(time, rows)
            }
            offset += records.size
            if (records.size == 50) {
                val more = button(R.string.next_page, rows) {}
                more.setOnClickListener { rows.removeView(more); next() }
            }
        }
    }
    next()
}

private fun MainActivity.imageView(label: String) = ImageView(this).apply {
    contentDescription = label
    scaleType = ImageView.ScaleType.FIT_CENTER
    setBackgroundColor(getColor(R.color.panel))
}

private fun MainActivity.showPhoto(photo: Photo, after: () -> Unit) {
    act {
        val image = imageView(getString(R.string.photo)).apply { minimumHeight = dp(340) }
        image.setImageBitmap(withContext(Dispatchers.IO) { BitmapFactory.decodeFile(photoFiles.image(photo.id).path) })
        MaterialAlertDialogBuilder(this).setTitle(datetime(photo.timestamp)).setView(image).setPositiveButton(R.string.close, null)
            .setNeutralButton(R.string.remove_photo) { _, _ ->
                confirm(R.string.photo_delete_confirm, R.string.remove_photo) { act { photoFiles.delete(photo.id); after() } }
            }.show()
    }
}

private fun MainActivity.comparePhotos(photos: List<Photo>) {
    act {
        val bitmaps = withContext(Dispatchers.IO) { photos.map { BitmapFactory.decodeFile(photoFiles.image(it.id).path,
            BitmapFactory.Options().apply { inSampleSize = 2 }) } }
        val root = stack()
        val pair = LinearLayout(this)
        bitmaps.forEachIndexed { index, bitmap ->
            pair.addView(imageView(datetime(photos[index].timestamp)).apply { setImageBitmap(bitmap) },
                LinearLayout.LayoutParams(0, dp(140), 1f))
        }
        root.addView(pair)
        val overlays = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        bitmaps.forEachIndexed { index, bitmap ->
            overlays.addView(imageView(datetime(photos[index].timestamp)).apply { setImageBitmap(bitmap) },
                FrameLayout.LayoutParams(-1, -1))
        }
        root.addView(overlays, LinearLayout.LayoutParams(-1, dp(220)))
        val after = overlays.getChildAt(1)
        val slider = SeekBar(this).apply {
            max = 100
            progress = 50
            contentDescription = getString(R.string.compare_slider)
        }
        fun clip(progress: Int) {
            after.clipBounds = android.graphics.Rect(0, 0, after.width * progress / 100, after.height)
        }
        slider.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) = clip(progress)
            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })
        root.addView(slider)
        MaterialAlertDialogBuilder(this).setTitle(R.string.compare).setView(root).setPositiveButton(R.string.close, null).show()
        after.post { clip(slider.progress) }
    }
}

internal const val MODE_PRIVATE_VALUE = android.content.Context.MODE_PRIVATE
