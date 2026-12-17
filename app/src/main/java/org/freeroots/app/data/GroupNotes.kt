package org.freeroots.app.data

import androidx.room.withTransaction

suspend fun InventoryDatabase.recordTreeGroupNotes(groupId: String, timestamp: Long, notes: String) = withTransaction {
    require(notes.isNotBlank())
    val dao = inventory()
    require(dao.treeGroup(groupId)?.archived == false)
    val ids = dao.activeGroupTreeIds(groupId)
    require(ids.isNotEmpty())
    for (page in ids.chunked(500)) {
        val trees = dao.treesByIds(page)
        require(trees.size == page.size && trees.none(Tree::archived))
        dao.addEvents(trees.map { tree ->
            CareEvent(treeId = tree.id, areaId = tree.areaId, projectId = tree.projectId,
                groupId = groupId, kind = EventKind.NOTE, timestamp = timestamp, notes = notes)
        })
    }
}
