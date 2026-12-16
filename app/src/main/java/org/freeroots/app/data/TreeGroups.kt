package org.freeroots.app.data

import androidx.room.withTransaction
import org.freeroots.core.WaterRule
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

fun TreeGroup.waterRule(): WaterRule? {
    val days = wateringWeekdays.split(',').filter(String::isNotBlank).map { DayOfWeek.of(it.toInt()) }.toSet()
    val interval = waterDays ?: if (days.isEmpty()) return null else 1
    return WaterRule(interval, days, waterEnd?.let(LocalDate::parse), waterSuspendedUntil?.let(LocalDate::parse))
}

fun validate(group: TreeGroup) {
    require(group.name.isNotBlank() && group.name.length <= 500)
    require(group.waterDays == null || group.waterDays in 1..36500)
    require(group.litres == null || group.litres.isFinite() && group.litres >= 0)
    require(group.reminderAdvance in 0..30)
    listOfNotNull(group.nextWater, group.waterEnd, group.waterSuspendedUntil).forEach(LocalDate::parse)
    group.waterTime?.let(LocalTime::parse)
    group.waterRule()
}

suspend fun InventoryDatabase.addTreeGroupMembers(groupId: String, ids: Set<String>) = withTransaction {
    require(ids.isNotEmpty())
    val dao = inventory()
    require(dao.treeGroup(groupId)?.archived == false)
    val trees = ids.chunked(500).flatMap { dao.treesByIds(it) }
    require(trees.size == ids.size && trees.none(Tree::archived))
    trees.chunked(500).forEach { page -> dao.addGroupMembers(page.map { TreeGroupMember(groupId, it.id) }) }
}

internal suspend fun InventoryDao.refreshGroupWater(groupId: String) {
    val group = treeGroup(groupId) ?: return
    val latest = latestGroupWatering(groupId) ?: return
    val date = Instant.ofEpochMilli(latest).atZone(ZoneId.systemDefault()).toLocalDate()
    save(group.copy(nextWater = group.waterRule()?.nextAfter(date)?.toString()))
}

suspend fun InventoryDatabase.recordTreeGroupWatering(groupId: String, timestamp: Long, litres: Double?, notes: String) =
    withTransaction {
        val dao = inventory()
        val group = requireNotNull(dao.treeGroup(groupId))
        require(!group.archived)
        val ids = dao.activeGroupTreeIds(groupId).toSet()
        require(ids.isNotEmpty())
        recordGroupWatering(ids, timestamp, litres, notes, groupId)
        dao.refreshGroupWater(groupId)
    }
