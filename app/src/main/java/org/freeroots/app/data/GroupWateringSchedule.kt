package org.freeroots.app.data

import androidx.room.withTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

data class GroupWateringSchedule(
    val start: LocalDate,
    val intervalDays: Long,
    val litres: Double?,
    val end: LocalDate?,
    val time: LocalTime?,
    val advanceDays: Int
) {
    init {
        require(intervalDays in 1..36500)
        require(litres == null || litres.isFinite() && litres >= 0)
        require(end == null || !end.isBefore(start))
        require(advanceDays in 0..30)
    }

    fun applyTo(tree: Tree): Tree = tree.copy(
        waterDays = intervalDays, litres = litres, nextWater = start.toString(),
        wateringWeekdays = "", waterEnd = end?.toString(), waterSuspendedUntil = null,
        waterTime = time?.toString(), reminderAdvance = advanceDays
    ).also(::validate)
}

private suspend fun InventoryDao.selectedTrees(ids: Set<String>): List<Tree> {
    require(ids.isNotEmpty())
    val trees = ids.chunked(500).flatMap { treesByIds(it) }
    require(trees.size == ids.size && trees.none(Tree::archived))
    return trees
}

suspend fun InventoryDatabase.scheduleGroupWatering(ids: Set<String>, schedule: GroupWateringSchedule) =
    withTransaction {
        val dao = inventory()
        val trees = dao.selectedTrees(ids)
        trees.chunked(500).forEach { page -> dao.saveTrees(page.map(schedule::applyTo)) }
    }

suspend fun InventoryDatabase.recordGroupWatering(
    ids: Set<String>, timestamp: Long, litresPerTree: Double?, notes: String, groupId: String? = null
) = withTransaction {
    require(litresPerTree == null || litresPerTree.isFinite() && litresPerTree >= 0)
    val dao = inventory()
    val trees = dao.selectedTrees(ids)
    for (page in trees.chunked(500)) {
        dao.addEvents(page.map { tree ->
            CareEvent(treeId = tree.id, areaId = tree.areaId, kind = EventKind.WATERING,
                timestamp = timestamp, amount = litresPerTree, notes = notes, groupId = groupId, projectId = tree.projectId)
        })
        val latest = dao.latestWaterings(page.map(Tree::id)).associate { it.treeId to it.timestamp }
        dao.saveTrees(page.map { tree ->
            val date = Instant.ofEpochMilli(latest.getValue(tree.id)).atZone(ZoneId.systemDefault()).toLocalDate()
            tree.copy(nextWater = tree.rule()?.nextAfter(date)?.toString())
        })
    }
}
