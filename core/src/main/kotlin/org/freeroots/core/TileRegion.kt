package org.freeroots.core

import kotlin.math.*

data class Tile(val zoom: Int, val x: Int, val y: Int)

data class TileRegion(val bounds: SearchBounds, val minZoom: Int, val maxZoom: Int) {
    init {
        require(minZoom in 0..14 && maxZoom in minZoom..14)
        require(bounds.south in -90.0..90.0 && bounds.north in bounds.south..90.0 &&
            bounds.west in -180.0..180.0 && bounds.east in -180.0..180.0)
    }

    fun tiles(): Sequence<Tile> = sequence {
        for (zoom in minZoom..maxZoom) {
            val width = 1 shl zoom
            fun x(lon: Double): Int = floor((lon + 180) / 360 * width).toInt().coerceIn(0, width - 1)
            fun y(lat: Double): Int {
                val angle = Math.toRadians(lat.coerceIn(-85.05112878, 85.05112878))
                return floor((1 - asinh(tan(angle)) / PI) / 2 * width).toInt().coerceIn(0, width - 1)
            }
            val west = x(bounds.west)
            val east = x(bounds.east)
            val columns = if (bounds.west <= bounds.east) sequenceOf(west..east) else if (west == east) {
                sequenceOf(0 until width)
            } else sequenceOf(west until width, 0..east)
            for (range in columns) for (column in range) {
                for (row in y(bounds.north)..y(bounds.south)) yield(Tile(zoom, column, row))
            }
        }
    }
}
