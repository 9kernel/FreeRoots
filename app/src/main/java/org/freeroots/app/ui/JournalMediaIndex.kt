package org.freeroots.app.ui

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.freeroots.app.R
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.InventoryDao
import org.freeroots.app.data.Photo

internal data class JournalMediaIndex(
    val ancestors: Map<String, List<String>>, val photos: Map<String?, List<Photo>>, val audio: Set<String>
) {
    fun photo(id: String) = ancestors[id].orEmpty().firstNotNullOfOrNull { photos[it]?.firstOrNull() }
    fun hasAudio(id: String) = ancestors[id].orEmpty().any { it in audio }
}

private suspend fun InventoryDao.ancestors(event: CareEvent): List<String> {
    val ids = linkedSetOf<String>()
    var current: CareEvent? = event
    while (current != null && ids.add(current.id)) {
        current = current.corrects?.let { this.event(it) }
    }
    return ids.toList()
}

internal suspend fun InventoryDao.journalMedia(entries: List<CareEvent>): JournalMediaIndex {
    val lineages = mutableMapOf<String, List<String>>()
    for (entry in entries) lineages[entry.id] = ancestors(entry)
    val ids = lineages.values.flatten().distinct().chunked(500)
    val photos = ids.flatMap { photosForEvents(it) }.groupBy(Photo::eventId)
    val audio = ids.flatMap { audioForEvents(it) }.map { it.eventId }.toSet()
    return JournalMediaIndex(lineages, photos, audio)
}

internal fun MainActivity.openJournalMedia(entry: CareEvent, photo: Boolean, back: () -> Unit) {
    act {
        val index = dao.journalMedia(listOf(entry))
        val ids = index.ancestors[entry.id].orEmpty().filter { id ->
            if (photo) !index.photos[id].isNullOrEmpty() else id in index.audio
        }
        fun open(id: String) {
            if (photo) galleryScreen(entry.treeId, entry.areaId, id, returnTo = back)
            else audioScreen(id, back)
        }
        when (ids.size) {
            0 -> message(R.string.empty_items)
            1 -> open(ids.first())
            else -> MaterialAlertDialogBuilder(this@openJournalMedia).setTitle(if (photo) R.string.photos else R.string.audio)
                .setItems(ids.mapIndexed { indexNumber, _ -> count(indexNumber + 1) }.toTypedArray()) { _, position ->
                    open(ids[position])
                }.setNegativeButton(R.string.cancel, null).show()
        }
    }
}
