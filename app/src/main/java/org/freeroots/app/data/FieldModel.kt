package org.freeroots.app.data

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONArray
import org.freeroots.core.Point
import org.freeroots.core.WaterRule
import org.freeroots.core.bounds
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeParseException

class FieldModel(application: Application) : AndroidViewModel(application) {
    val database = InventoryDatabase.get(application)
    val dao = database.inventory()
    var routeIds = mutableListOf<String>()
    var skippedIds = mutableListOf<String>()
    var routeOrigin: Point? = null
    var routeShape = emptyList<Point>()
    var routeOnRoads = false
    var paused = false
    var lastPosition: android.location.Location? = null
    private val routePreferences = application.getSharedPreferences("route", android.content.Context.MODE_PRIVATE)

    init {
        val data = routePreferences.getString("active", null)
        if (data != null) runCatching {
            val route = JSONObject(data)
            val ids = route.getJSONArray("ids")
            routeIds = MutableList(ids.length(), ids::getString)
            val path = route.getJSONArray("shape")
            routeShape = List(path.length()) { index ->
                val pair = path.getJSONArray(index)
                Point(pair.getDouble(0), pair.getDouble(1))
            }
            routeOrigin = routeShape.firstOrNull()
            routeOnRoads = route.getBoolean("roads")
            paused = route.getBoolean("paused")
        }
    }

    fun preserveRoute() {
        val edit = routePreferences.edit()
        if (routeIds.isEmpty()) {
            edit.remove("active").apply()
            return
        }
        val step = (routeShape.size / 2000).coerceAtLeast(1)
        val shape = routeShape.filterIndexed { index, _ -> index % step == 0 || index == routeShape.lastIndex }
        val data = JSONObject().put("ids", JSONArray(routeIds)).put("roads", routeOnRoads).put("paused", paused)
            .put("shape", JSONArray(shape.map { JSONArray(listOf(it.latitude, it.longitude)) }))
        edit.putString("active", data.toString()).apply()
    }

    suspend fun saveTree(candidate: Tree, new: Boolean): Tree {
        validate(candidate)
        return database.withTransaction {
            val tree = if (new) candidate.copy(sequence = dao.nextSequence()) else candidate
            val previous = if (new) null else dao.tree(candidate.id)
            dao.save(tree)
            if (new || previous?.point() != tree.point()) {
                val plantedAt = LocalDate.parse(tree.date).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                dao.add(CareEvent(treeId = tree.id, areaId = tree.areaId,
                    timestamp = if (new) plantedAt else Instant.now().toEpochMilli(),
                    kind = if (new) EventKind.PLANTING else EventKind.RELOCATION,
                    latitude = tree.latitude, longitude = tree.longitude))
            }
            tree
        }
    }

    suspend fun record(event: CareEvent, health: Health? = null, plan: ActivityPlan? = null, clearMaintenance: Boolean = false) {
        require(listOfNotNull(event.amount, event.heightCm, event.diameterCm).all { it.isFinite() && it >= 0 })
        database.withTransaction {
            dao.add(event)
            val tree = event.treeId?.let { dao.tree(it) }
            if (tree != null) {
                var updated = tree
                if (event.kind == EventKind.WATERING || event.corrects != null) {
                    val latest = dao.latestWatering(tree.id)
                    if (latest != null) {
                        val date = Instant.ofEpochMilli(latest).atZone(ZoneId.systemDefault()).toLocalDate()
                        updated = updated.copy(nextWater = tree.rule()?.nextAfter(date)?.toString())
                    }
                }
                if (health != null) updated = updated.copy(health = health)
                if (clearMaintenance) updated = updated.copy(maintenance = null)
                if (updated != tree) dao.save(updated)
            }
            if (plan != null) dao.save(plan.copy(done = true))
        }
    }

    suspend fun nearby(center: Point, radius: Double): List<Pair<Tree, Double>> = withContext(Dispatchers.Default) {
        val bounds = center.bounds(radius)
        val closest = java.util.PriorityQueue<Pair<Tree, Double>>(compareByDescending { it.second })
        var offset = 0
        while (true) {
            val page = dao.spatial(bounds.south, bounds.north, bounds.west, bounds.east, 250, offset)
            for (tree in page) {
                val distance = tree.point()?.distanceTo(center) ?: continue
                if (distance <= radius) {
                    closest.add(tree to distance)
                    if (closest.size > 250) closest.remove()
                }
            }
            if (page.size < 250) break
            offset += page.size
        }
        closest.sortedBy { it.second }
    }
}

fun validate(tree: Tree) {
    require(tree.name.isNotBlank() && tree.name.length <= 500)
    require((tree.latitude == null) == (tree.longitude == null))
    tree.point()
    require(listOfNotNull(tree.heightCm, tree.diameterCm, tree.litres, tree.accuracy?.toDouble()).all { it.isFinite() && it >= 0 })
    require(tree.altitude?.isFinite() != false)
    require(tree.waterDays == null || tree.waterDays in 1..36500)
    require(tree.reminderAdvance in 0..30)
    tree.rule()
    tree.waterTime?.let { java.time.LocalTime.parse(it) }
    try {
        listOfNotNull(tree.date, tree.nextWater, tree.maintenance, tree.waterEnd, tree.waterSuspendedUntil).forEach { LocalDate.parse(it) }
    } catch (error: DateTimeParseException) {
        throw IllegalArgumentException("Invalid date", error)
    }
}


fun Tree.rule(): WaterRule? {
    val weekdays = wateringWeekdays.split(',').filter(String::isNotBlank)
        .map { java.time.DayOfWeek.of(it.toInt()) }.toSet()
    val interval = waterDays ?: if (weekdays.isEmpty()) return null else 1
    return WaterRule(interval, weekdays, waterEnd?.let(LocalDate::parse), waterSuspendedUntil?.let(LocalDate::parse))
}
