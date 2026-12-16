package org.freeroots.app.ui

import org.freeroots.app.R
import org.freeroots.app.data.PlantingSession
import org.freeroots.app.data.PlantingSessions
import org.freeroots.app.data.Tree
import org.freeroots.app.data.newId
import org.freeroots.app.data.rule
import java.time.LocalDate

internal fun MainActivity.plantingSessions() = PlantingSessions(this, dao)

internal fun MainActivity.plantingSessionScreen(session: PlantingSession, back: () -> Unit) {
    page(R.string.sequence_planting, back)
    binding.quickAction.visibility = android.view.View.GONE
    paragraph(getString(R.string.sequence_count, session.count), bold = true)
    paragraph(getString(R.string.no_position))
    var saving = false
    fun record(fix: android.location.Location?) {
        if (saving) return
        saving = true
        act {
            try {
                var tree = session.template.copy(id = newId(), name = "", sequence = 0,
                    latitude = fix?.latitude, longitude = fix?.longitude,
                    altitude = fix?.takeIf { it.hasAltitude() }?.altitude, accuracy = fix?.accuracy,
                    nextWater = null)
                val base = maxOf(LocalDate.now(), LocalDate.parse(tree.date).minusDays(1))
                tree = tree.copy(nextWater = tree.rule()?.nextAfter(base)?.toString())
                val store = plantingSessions()
                store.save(session.copy(pendingId = tree.id))
                model.saveTree(tree, true)
                val updated = requireNotNull(store.resume())
                message(R.string.record_saved)
                plantingSessionScreen(updated, back)
            } finally { saving = false }
        }
    }
    button(R.string.next_tree, primary = true) { record(null) }
    button(R.string.gps) { locate { record(it) } }
    session.lastId?.let { id ->
        act {
            dao.tree(id)?.let { last ->
                paragraph(getString(R.string.tree_summary, last.name, getString(R.string.planting_number, last.sequence)))
                button(R.string.undo_last) { treeEditor(last) { plantingSessionScreen(session, back) } }
                button(R.string.take_photo) { launchCamera(last.id, null, { plantingSessionScreen(session, back) }) }
            }
        }
    }
    button(R.string.end_session) { plantingSessions().end(); back() }
}
