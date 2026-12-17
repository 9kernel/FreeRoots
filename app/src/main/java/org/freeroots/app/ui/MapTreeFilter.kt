package org.freeroots.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import org.freeroots.app.data.Tree
import org.maplibre.android.maps.Style
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point

internal fun treeFeatures(trees: List<Tree>, labels: Map<String, Long>, selected: Set<String> = emptySet()): FeatureCollection =
    FeatureCollection.fromFeatures(trees.mapNotNull { tree ->
        val point = tree.point() ?: return@mapNotNull null
        val number = labels[tree.id] ?: tree.sequence
        Feature.fromGeometry(Point.fromLngLat(point.longitude, point.latitude), null, tree.id).apply {
            addStringProperty("marker", (if (tree.id in selected) "selected-" else "number-") + number)
        }
    })

/** Bitmap labels also work with an offline style that has no font glyphs. */
internal class NumberedMarkers(private val style: Style) {
    private val installed = mutableSetOf<String>()

    fun update(trees: List<Tree>, labels: Map<String, Long>, selected: Set<String> = emptySet()) {
        val needed = trees.map {
            (if (it.id in selected) "selected-" else "number-") + (labels[it.id] ?: it.sequence)
        }.toSet()
        val images = hashMapOf<String, Bitmap>()
        for (key in needed - installed) images[key] = marker(key.substringAfter('-').toLong(), key.startsWith("selected-"))
        if (images.isNotEmpty()) {
            style.addImages(images)
            images.values.forEach { it.recycle() }
        }
        for (key in installed - needed) style.removeImage(key)
        installed.clear()
        installed.addAll(needed)
    }

    private fun marker(number: Long, selected: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(42, 48, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val pin = Path().apply {
            moveTo(21f, 46f)
            cubicTo(17f, 38f, 2f, 27f, 2f, 20f)
            cubicTo(2f, -4f, 40f, -4f, 40f, 20f)
            cubicTo(40f, 27f, 25f, 38f, 21f, 46f)
            close()
        }
        paint.color = android.graphics.Color.WHITE
        canvas.drawPath(pin, paint)
        canvas.save()
        canvas.scale(0.88f, 0.88f, 21f, 20f)
        paint.color = if (selected) 0xffa45b10.toInt() else 0xff246b40.toInt()
        canvas.drawPath(pin, paint)
        canvas.restore()
        val label = number.toString()
        paint.color = android.graphics.Color.WHITE
        paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
        paint.textAlign = Paint.Align.CENTER
        paint.textSize = minOf(18f, 32f / label.length.coerceAtLeast(1))
        canvas.drawText(label, 21f, 24f - (paint.ascent() + paint.descent()) / 2, paint)
        return bitmap
    }
}
