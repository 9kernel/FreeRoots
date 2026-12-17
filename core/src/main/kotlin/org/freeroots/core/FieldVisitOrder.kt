package org.freeroots.core

import kotlin.math.cos
import kotlin.math.sin

/** Orders stops by the nearest remaining stop using distances on the sphere. */
fun fieldVisitOrder(origin: Point, stops: List<Stop>): List<Stop> {
    fun vector(point: Point): DoubleArray {
        val lat = Math.toRadians(point.latitude)
        val lon = Math.toRadians(point.longitude)
        return doubleArrayOf(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat))
    }
    val points = stops.map { vector(it.point) }
    val indices = stops.indices.toMutableList()
    val left = IntArray(stops.size) { -1 }
    val right = IntArray(stops.size) { -1 }
    val parent = IntArray(stops.size) { -1 }
    val axis = IntArray(stops.size)
    val remaining = IntArray(stops.size)
    fun build(start: Int, end: Int, depth: Int, above: Int): Int {
        if (start == end) return -1
        val dimension = depth % 3
        indices.subList(start, end).sortWith(compareBy<Int> { points[it][dimension] }.thenBy { it })
        val middle = (start + end) / 2
        val node = indices[middle]
        axis[node] = dimension
        parent[node] = above
        remaining[node] = end - start
        left[node] = build(start, middle, depth + 1, node)
        right[node] = build(middle + 1, end, depth + 1, node)
        return node
    }
    val root = build(0, indices.size, 0, -1)
    val visited = BooleanArray(stops.size)
    val result = ArrayList<Stop>(stops.size)
    var current = vector(origin)
    repeat(stops.size) {
        var closest = -1
        var best = Double.POSITIVE_INFINITY
        fun search(node: Int) {
            if (node < 0 || remaining[node] == 0 || best == 0.0) return
            val point = points[node]
            val x = current[0] - point[0]
            val y = current[1] - point[1]
            val z = current[2] - point[2]
            val distance = x * x + y * y + z * z
            if (!visited[node] && distance < best) {
                best = distance
                closest = node
            }
            val split = current[axis[node]] - point[axis[node]]
            val near = if (split <= 0) left[node] else right[node]
            val far = if (split <= 0) right[node] else left[node]
            search(near)
            if (split * split < best) search(far)
        }
        search(root)
        check(closest >= 0)
        visited[closest] = true
        var node = closest
        while (node >= 0) {
            remaining[node]--
            node = parent[node]
        }
        result.add(stops[closest])
        current = points[closest]
    }
    return result
}
