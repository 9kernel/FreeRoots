package org.freeroots.core

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.*

data class Point(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0 && longitude in -180.0..180.0)
    }

    fun distanceTo(other: Point): Double {
        val lat = Math.toRadians(other.latitude - latitude)
        val lon = Math.toRadians(other.longitude - longitude)
        val a = sin(lat / 2).pow(2) + cos(Math.toRadians(latitude)) *
            cos(Math.toRadians(other.latitude)) * sin(lon / 2).pow(2)
        return 12_742_017.6 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }

    fun bearingTo(other: Point): Double {
        val from = Math.toRadians(latitude)
        val to = Math.toRadians(other.latitude)
        val difference = Math.toRadians(other.longitude - longitude)
        val y = sin(difference) * cos(to)
        val x = cos(from) * sin(to) - sin(from) * cos(to) * cos(difference)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }
}

data class SearchBounds(val south: Double, val north: Double, val west: Double, val east: Double)

fun Point.bounds(radiusMetres: Double): SearchBounds {
    require(radiusMetres.isFinite() && radiusMetres >= 0)
    val angular = radiusMetres / 6_371_008.8
    val south = (latitude - Math.toDegrees(angular)).coerceAtLeast(-90.0)
    val north = (latitude + Math.toDegrees(angular)).coerceAtMost(90.0)
    if (south == -90.0 || north == 90.0) return SearchBounds(south, north, -180.0, 180.0)
    val delta = Math.toDegrees(asin((sin(angular) / cos(Math.toRadians(latitude))).coerceIn(-1.0, 1.0)))
    fun wrap(value: Double) = (value + 540) % 360 - 180
    return SearchBounds(south, north, wrap(longitude - delta), wrap(longitude + delta))
}

data class Stop(val id: String, val point: Point)

fun routeLength(origin: Point, stops: List<Stop>, roundTrip: Boolean): Double {
    val points = listOf(origin) + stops.map(Stop::point)
    return points.zipWithNext { a, b -> a.distanceTo(b) }.sum() +
        if (roundTrip) points.last().distanceTo(origin) else 0.0
}

fun optimizeRoute(origin: Point, stops: List<Stop>, roundTrip: Boolean): List<Stop> {
    val remaining = stops.toMutableList()
    val ordered = ArrayList<Stop>(stops.size)
    var previous = origin
    while (remaining.isNotEmpty()) {
        val closest = remaining.minBy { previous.distanceTo(it.point) }
        remaining.remove(closest)
        ordered.add(closest)
        previous = closest.point
    }
    repeat(8) {
        var improved = false
        for (first in 0 until ordered.lastIndex) {
            for (last in first + 1..ordered.lastIndex) {
                val before = ordered.getOrNull(first - 1)?.point ?: origin
                val start = ordered[first].point
                val end = ordered[last].point
                val after = ordered.getOrNull(last + 1)?.point ?: origin.takeIf { roundTrip }
                val old = before.distanceTo(start) + (after?.distanceTo(end) ?: 0.0)
                val new = before.distanceTo(end) + (after?.distanceTo(start) ?: 0.0)
                if (new + 0.01 < old) {
                    ordered.subList(first, last + 1).reverse()
                    improved = true
                }
            }
        }
        if (!improved) return ordered
    }
    return ordered
}

data class WaterRule(
    val intervalDays: Long,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val end: LocalDate? = null,
    val suspendedUntil: LocalDate? = null
) {
    init { require(intervalDays > 0) }

    fun nextAfter(date: LocalDate): LocalDate? {
        val first = if (weekdays.isEmpty()) date.plusDays(intervalDays) else date.plusDays(1)
        var next = maxOf(first, suspendedUntil ?: first)
        while (weekdays.isNotEmpty() && next.dayOfWeek !in weekdays) next = next.plusDays(1)
        return next.takeIf { end == null || it <= end }
    }
}

fun survivalRate(alive: Int, dead: Int): Double? {
    require(alive >= 0 && dead >= 0)
    val known = alive.toLong() + dead
    return if (known == 0L) null else alive.toDouble() / known
}
