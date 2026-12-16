package org.freeroots.app.ui

import org.freeroots.app.R
import org.freeroots.app.data.EventKind

internal fun MainActivity.moreScreen() {
    page(R.string.more)
    subheading(R.string.trees)
    button(R.string.projects) { projectsScreen() }
    button(R.string.areas) { areasScreen() }
    button(R.string.species) { speciesScreen() }
    button(R.string.tree_groups) { treeGroupsScreen() }
    subheading(R.string.routes)
    button(R.string.routes) { routeScreen() }
    subheading(R.string.journal)
    button(R.string.stats) { statistics() }
    button(R.string.export_report) { reportPicker { openTab(R.string.more) } }
    button(R.string.gallery) { galleryScreen() }
    button(R.string.photo_stations) { photoStationsScreen() }
    subheading(R.string.settings)
    button(R.string.interchange) { exportScreen() }
    button(R.string.backup) { backupScreen() }
    button(R.string.settings) { settingsScreen() }
    button(R.string.help) { helpScreen() }
}

internal fun MainActivity.quickActions(scope: JournalScope) {
    val actions = listOf(
        R.string.add_tree to { treeEditor(defaults = org.freeroots.app.data.Tree(name = "",
            projectId = scope.project?.id, areaId = scope.area?.id)) { openTab(currentTab) } },
        R.string.quick_note to { eventEditor(scope.tree, EventKind.NOTE, scope.area, project = scope.project,
            selectedDate = scope.date) { openTab(currentTab) } },
        R.string.event_watering to { withTree(scope) { tree ->
            eventEditor(tree, EventKind.WATERING, selectedDate = scope.date) { openTab(currentTab) }
        } },
        R.string.event_measurement to { withTree(scope) { tree ->
            eventEditor(tree, EventKind.MEASUREMENT, selectedDate = scope.date) { openTab(currentTab) }
        } },
        R.string.take_photo to { eventEditor(scope.tree, EventKind.PHOTO, scope.area, project = scope.project,
            selectedDate = scope.date) { openTab(currentTab) } },
        R.string.identify to { identificationScreen { openTab(currentTab) } },
        R.string.event_custom to { eventEditor(scope.tree, EventKind.CUSTOM, scope.area, project = scope.project,
            selectedDate = scope.date) { openTab(currentTab) } },
        R.string.agenda_add to { activityEditor(null, scope.tree, scope.date) { openTab(currentTab) } }
    )
    com.google.android.material.dialog.MaterialAlertDialogBuilder(this).setTitle(R.string.quick_record)
        .setItems(actions.map { getString(it.first) }.toTypedArray()) { _, index -> actions[index].second() }
        .setNegativeButton(R.string.cancel, null).show()
}

private fun MainActivity.withTree(scope: JournalScope, action: (org.freeroots.app.data.Tree) -> Unit) {
    scope.tree?.let(action) ?: treePicker { tree -> if (tree != null) action(tree) else openTab(currentTab) }
}

internal fun MainActivity.treePicker(after: (org.freeroots.app.data.Tree?) -> Unit) {
    page(R.string.trees) { after(null) }
    binding.quickAction.visibility = android.view.View.GONE
    val query = input(R.string.search)
    val rows = stack()
    fun search() {
        rows.removeAllViews()
        fun append(offset: Int) {
            load {
                val escaped = query.value().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
                val trees = dao.search("%$escaped%", false, null, null, null, true, 50, offset)
                if (trees.isEmpty() && offset == 0) paragraph(getString(R.string.empty_trees), rows)
                trees.forEach { tree -> button(tree.name, rows) { after(tree) } }
                if (trees.size == 50) {
                    val next = button(R.string.next_page, rows) {}
                    next.setOnClickListener { rows.removeView(next); append(offset + trees.size) }
                }
            }
        }
        append(0)
    }
    button(R.string.search_action) { search() }
    content.addView(rows)
    search()
}

internal fun MainActivity.identificationScreen(back: () -> Unit) {
    page(R.string.identify, back)
    paragraph(getString(R.string.identification_unavailable))
    button(R.string.species, primary = true) { speciesScreen() }
}
