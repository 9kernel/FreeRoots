package org.freeroots.app.field

import org.freeroots.core.Point

interface MapProvider {
    fun style(dark: Boolean): String
}

interface OfflineMapProvider {
    fun localStyle(dark: Boolean): String
}

interface RoutingProvider {
    suspend fun path(points: List<Point>, mode: TravelMode): List<Point>
}

interface GeocodingProvider {
    suspend fun search(query: String): List<Point>
}

enum class TravelMode(val kilometricSpeed: Double) {
    WALKING(4.0), CYCLING(14.0), DRIVING(30.0)
}

object OpenFreeMap : MapProvider {
    override fun style(dark: Boolean) = "https://tiles.openfreemap.org/styles/" + if (dark) "dark" else "liberty"
}

object LocalMap : OfflineMapProvider {
    override fun localStyle(dark: Boolean): String {
        val paper = if (dark) "#192a21" else "#eae5d5"
        return """{"version":8,"sources":{},"layers":[{"id":"paper","type":"background","paint":{"background-color":"$paper"}}]}"""
    }
}
