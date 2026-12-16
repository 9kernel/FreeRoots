package org.freeroots.app.data

import androidx.room.withTransaction
import org.freeroots.core.nextCareOccurrence
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

suspend fun InventoryDatabase.recordCare(
    event: CareEvent, health: Health? = null, plan: ActivityPlan? = null, clearMaintenance: Boolean = false
) {
    require(event.title.length <= 500)
    require(listOfNotNull(event.amount, event.heightCm, event.diameterCm, event.durationMinutes).all { it.isFinite() && it >= 0 })
    val dao = inventory()
    withTransaction {
        val currentPlan = plan?.let {
            requireNotNull(dao.plan(it.id)).also { saved ->
                require(!saved.done && (saved.treeId == null || saved.treeId == event.treeId))
            }
        }
        dao.add(event)
        dao.updateTreeAfterCare(event, health, clearMaintenance)
        event.groupId?.let { dao.refreshGroupWater(it) }
        if (currentPlan != null) dao.completeCarePlan(currentPlan, event.timestamp)
    }
}

private suspend fun InventoryDao.updateTreeAfterCare(event: CareEvent, health: Health?, clearMaintenance: Boolean) {
    val tree = event.treeId?.let { tree(it) } ?: return
    var updated = tree
    if (event.kind == EventKind.WATERING || event.corrects != null) {
        val latest = latestWatering(tree.id)
        if (latest != null) {
            val date = Instant.ofEpochMilli(latest).atZone(ZoneId.systemDefault()).toLocalDate()
            updated = updated.copy(nextWater = tree.rule()?.nextAfter(date)?.toString())
        }
    }
    if (health != null) updated = updated.copy(health = health)
    if (clearMaintenance) updated = updated.copy(maintenance = null)
    if (updated != tree) save(updated)
}

private suspend fun InventoryDao.completeCarePlan(plan: ActivityPlan, timestamp: Long) {
    val series = plan.seriesId ?: plan.id.takeIf { plan.repeatDays != null }
    save(plan.copy(done = true, seriesId = series))
    plan.repeatDays?.let { interval ->
        val completed = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        val next = nextCareOccurrence(LocalDate.parse(plan.date), completed, interval)
        save(plan.copy(id = newId(), date = next.toString(), done = false, seriesId = series))
    }
}
