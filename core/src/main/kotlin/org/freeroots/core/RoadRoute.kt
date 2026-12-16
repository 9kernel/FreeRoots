package org.freeroots.core

data class RoadRoute(val stops: List<Stop>, val shape: List<Point>, val metres: Double, val evaluations: Int)

private fun reversals(stops: List<Stop>): Sequence<List<Stop>> = sequence {
    for (first in 0 until stops.lastIndex) {
        for (last in first + 1..stops.lastIndex) {
            yield(stops.toMutableList().apply { subList(first, last + 1).reverse() })
        }
    }
}

private suspend fun evaluateRoad(
    origin: Point, stops: List<Stop>, roundTrip: Boolean, attempt: Int,
    path: suspend (List<Point>) -> List<Point>?
): RoadRoute? {
    val waypoints = listOf(origin) + stops.map(Stop::point) + if (roundTrip) listOf(origin) else emptyList()
    val shape = path(waypoints)?.takeIf { it.size >= 2 } ?: return null
    val distance = shape.zipWithNext { a, b -> a.distanceTo(b) }.sum()
    return if (distance.isFinite()) RoadRoute(stops, shape, distance, attempt) else null
}

/** Searches stop orders using the provider's route geometry within a bounded request budget. */
suspend fun optimizeRoadRoute(
    origin: Point, stops: List<Stop>, roundTrip: Boolean, maxEvaluations: Int = 24,
    path: suspend (List<Point>) -> List<Point>?
): RoadRoute? {
    require(stops.isNotEmpty() && stops.map(Stop::id).distinct().size == stops.size)
    require(maxEvaluations >= 1)
    var attempts = 1
    var best = evaluateRoad(origin, optimizeRoute(origin, stops, roundTrip), roundTrip, attempts, path) ?: return null
    while (attempts < maxEvaluations) {
        var improved = false
        for (candidate in reversals(best.stops).take(maxEvaluations - attempts)) {
            val route = evaluateRoad(origin, candidate, roundTrip, ++attempts, path) ?: return best.copy(evaluations = attempts)
            if (route.metres + 0.01 < best.metres) {
                best = route
                improved = true
                break
            }
        }
        if (!improved) break
    }
    return best.copy(evaluations = attempts)
}
