package org.freeroots.app.data

import androidx.room.withTransaction
import org.freeroots.core.nextCareOccurrence
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

suspend fun InventoryDatabase.recordCare(
    event: CareEvent, health: Health? = null, plan: ActivityPlan? = null, clearMaintenance: Boolean = false,
    photos: List<Photo> = emptyList(), audio: List<AudioNote> = emptyList()
) {
    validateCareEvent(event, photos, audio)
    val dao = inventory()
    withTransaction {
        val previous = dao.previousVersion(event)
        if (event.kind == EventKind.NOTE) dao.validateNote(event, previous, photos, audio)
        val saved = dao.linkCareEvent(event, previous, plan)
        dao.add(saved)
        photos.forEach { dao.add(it) }
        audio.forEach { dao.add(it) }
        dao.updateTreeAfterCare(saved, previous, health, clearMaintenance)
        if (saved.kind == EventKind.WATERING || previous?.kind == EventKind.WATERING) {
            saved.groupId?.let { dao.refreshGroupWater(it) }
        }
        if (plan != null) dao.completeCarePlan(requireNotNull(dao.plan(plan.id)), event.timestamp)
    }
}

private fun validateCareEvent(event: CareEvent, photos: List<Photo>, audio: List<AudioNote>) {
    require(event.title.length <= 500)
    require(listOfNotNull(event.amount, event.heightCm, event.diameterCm, event.durationMinutes)
        .all { it.isFinite() && it >= 0 })
    require((event.latitude == null) == (event.longitude == null))
    if (event.latitude != null) org.freeroots.core.Point(event.latitude, requireNotNull(event.longitude))
    require(photos.all { it.eventId == event.id && (it.latitude == null) == (it.longitude == null) })
    photos.forEach { it.point() }
    require(audio.all { it.eventId == event.id })
    if (event.kind == EventKind.CUSTOM) require(event.title.isNotBlank())
}

private suspend fun InventoryDao.previousVersion(event: CareEvent): CareEvent? {
    val id = event.corrects ?: return null
    require(id != event.id && !isSuperseded(id))
    return requireNotNull(this.event(id)).also {
        require(it.treeId == event.treeId && it.areaId == event.areaId && it.groupId == event.groupId)
    }
}

private suspend fun InventoryDao.validateNote(
    event: CareEvent, previous: CareEvent?, photos: List<Photo>, audio: List<AudioNote>
) {
    if (event.notes.isNotBlank() || photos.isNotEmpty() || audio.isNotEmpty()) return
    var ancestor = previous
    val seen = mutableSetOf<String>()
    while (ancestor != null && seen.add(ancestor.id)) {
        if (this.photos(null, null, ancestor.id, 0).isNotEmpty() || audioNotes(ancestor.id).isNotEmpty()) return
        ancestor = ancestor.corrects?.let { this.event(it) }
    }
    throw IllegalArgumentException("A note requires text or an attachment")
}

private suspend fun InventoryDao.linkCareEvent(event: CareEvent, previous: CareEvent?, plan: ActivityPlan?): CareEvent {
    val tree = event.treeId?.let { requireNotNull(tree(it)) }
    val areaId = if (previous != null) event.areaId else event.areaId ?: tree?.areaId
    val area = areaId?.let { requireNotNull(area(it)) }
    val impliedProject = tree?.projectId ?: area?.projectId
    if (previous == null) validateCareLinks(event, tree, area, impliedProject)
    if (plan != null) validateCarePlan(event, plan)
    return event.copy(areaId = areaId,
        projectId = if (previous != null) previous.projectId else event.projectId ?: impliedProject,
        planId = if (previous != null) previous.planId else plan?.id ?: event.planId)
}

private fun validateCareLinks(event: CareEvent, tree: Tree?, area: PlantingArea?, impliedProject: String?) {
    require(tree == null || event.areaId == null || tree.areaId == event.areaId)
    require(tree?.projectId == null || area?.projectId == null || tree.projectId == area.projectId)
    require(event.projectId == null || impliedProject == null || event.projectId == impliedProject)
}

private suspend fun InventoryDao.validateCarePlan(event: CareEvent, plan: ActivityPlan) {
    val saved = requireNotNull(this.plan(plan.id))
    require(!saved.done && saved.kind == event.kind)
    require(saved.treeId == null || saved.treeId == event.treeId)
}

private suspend fun InventoryDao.updateTreeAfterCare(
    event: CareEvent, previous: CareEvent?, health: Health?, clearMaintenance: Boolean
) {
    val tree = event.treeId?.let { tree(it) } ?: return
    var updated = tree
    if (event.kind == EventKind.WATERING || previous?.kind == EventKind.WATERING) {
        val latest = latestWatering(tree.id)
        val date = latest?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() }
            ?: LocalDate.parse(tree.date).minusDays(1)
        updated = updated.copy(nextWater = tree.rule()?.nextAfter(date)?.toString())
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
