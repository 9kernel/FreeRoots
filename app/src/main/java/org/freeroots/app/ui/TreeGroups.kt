package org.freeroots.app.ui

import androidx.room.withTransaction
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.freeroots.app.R
import org.freeroots.app.data.Tree
import org.freeroots.app.data.TreeGroup
import org.freeroots.app.data.addTreeGroupMembers
import org.freeroots.app.data.newId
import org.freeroots.app.data.recordTreeGroupWatering
import org.freeroots.app.data.recordTreeGroupNotes
import org.freeroots.app.data.today
import org.freeroots.app.data.validate
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.TextStyle

internal fun MainActivity.treeGroupsScreen() {
    page(R.string.tree_groups) { dashboard() }
    button(R.string.create_tree_group, primary = true) { treeGroupEditor(null) { treeGroupsScreen() } }
    val archived = check(R.string.archived)
    val rows = stack()
    content.addView(rows)
    fun refresh() {
        rows.removeAllViews()
        load {
            val groups = dao.allTreeGroups().filter { it.archived == archived.isChecked }.sortedBy(TreeGroup::name)
            if (groups.isEmpty()) paragraph(getString(R.string.empty_items), rows)
            groups.forEach { group -> button(group.name, rows) { treeGroupDetails(group.id) { treeGroupsScreen() } } }
        }
    }
    archived.setOnCheckedChangeListener { _, _ -> refresh() }
    refresh()
}

internal fun MainActivity.treeGroupEditor(group: TreeGroup?, ids: Set<String> = emptySet(), after: () -> Unit) {
    val form = stack()
    val name = input(R.string.name, group?.name, form)
    val notes = input(R.string.notes, group?.notes, form, NOTES)
    paragraph(getString(R.string.group_schedule_help), form)
    val due = dateField(R.string.next_water, group?.nextWater, form, optional = true)
    val interval = input(R.string.watering_interval, group?.waterDays, form, DECIMAL)
    val volume = input(R.string.water_per_tree, units().volume.display(group?.litres), form, DECIMAL,
        labelUnit(R.string.water_per_tree, units().volume))
    val end = dateField(R.string.watering_end, group?.waterEnd, form, optional = true)
    val suspended = dateField(R.string.watering_suspended, group?.waterSuspendedUntil, form, optional = true)
    val time = TimeField(this, R.string.watering_time, group?.waterTime?.let(java.time.LocalTime::parse), form, true)
    val advance = input(R.string.advance_days, group?.reminderAdvance ?: 0, form, DECIMAL)
    val days = group?.wateringWeekdays.orEmpty().split(',').mapNotNull(String::toIntOrNull).toMutableSet()
    val dayNames = DayOfWeek.entries
    val dayButton = button(R.string.days_of_week, form) {}
    fun updateDays() {
        val labels = dayNames.filter { it.value in days }.joinToString(" · ") {
            it.getDisplayName(TextStyle.SHORT, resources.configuration.locales[0])
        }
        dayButton.text = if (labels.isEmpty()) getString(R.string.days_of_week)
            else getString(R.string.tree_summary, getString(R.string.days_of_week), labels)
    }
    dayButton.setOnClickListener {
        val selected = days.toMutableSet()
        val labels = dayNames.map { it.getDisplayName(TextStyle.FULL, resources.configuration.locales[0]) }
        MaterialAlertDialogBuilder(this).setTitle(R.string.days_of_week)
            .setMultiChoiceItems(labels.toTypedArray(), dayNames.map { it.value in selected }.toBooleanArray()) { _, index, checked ->
                if (checked) selected.add(dayNames[index].value) else selected.remove(dayNames[index].value)
            }.setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.done) { _, _ ->
                days.clear(); days.addAll(selected); updateDays()
            }.show()
    }
    updateDays()
    formDialog(if (group == null) R.string.create_tree_group else R.string.edit, form) {
        val advanceDays = advance.whole() ?: 0
        require(advanceDays in 0..30)
        val record = TreeGroup(group?.id ?: newId(), name.value(), notes.value(), interval.whole(),
            units().volume.read(volume.decimal()), due.value().ifBlank { null }, days.sorted().joinToString(","),
            end.value().ifBlank { null }, suspended.value().ifBlank { null }, time.value()?.toString(),
            advanceDays.toInt(), group?.archived ?: false)
        validate(record)
        model.database.withTransaction {
            dao.save(record)
            if (ids.isNotEmpty()) model.database.addTreeGroupMembers(record.id, ids)
        }
        after()
        true
    }
}

internal fun MainActivity.treeGroupDetails(id: String, back: () -> Unit) {
    page(R.string.tree_groups, back)
    load {
        val group = dao.treeGroup(id) ?: return@load
        heading(group.name)
        if (group.notes.isNotBlank()) paragraph(group.notes)
        group.nextWater?.let { paragraph(getString(R.string.next_water) + " · " + dates(it)) }
        if (!group.archived) {
            button(R.string.event_watering, primary = true) { recordTreeGroupScreen(group) { treeGroupDetails(id, back) } }
            button(R.string.edit) { treeGroupEditor(group) { treeGroupDetails(id, back) } }
            button(R.string.add_group_members) { groupMemberPicker(group) { treeGroupDetails(id, back) } }
        }
        button(if (group.archived) R.string.unarchive else R.string.archive) {
            act { dao.save(group.copy(archived = !group.archived)); treeGroupDetails(id, back) }
        }
        val rows = stack()
        content.addView(rows)
        suspend fun append(offset: Int) {
            val trees = dao.groupTrees(id, offset)
            if (trees.isEmpty() && offset == 0) paragraph(getString(R.string.empty_items), rows)
            for (tree in trees) {
                button(tree.name, rows) { treeDetails(tree.id) { treeGroupDetails(id, back) } }
                if (!group.archived) button(R.string.remove_group_member, rows) {
                    act { dao.removeGroupMember(id, tree.id); treeGroupDetails(id, back) }
                }
            }
            if (trees.size == 100) {
                val more = button(R.string.next_page, rows) {}
                more.setOnClickListener { rows.removeView(more); load { append(offset + trees.size) } }
            }
        }
        append(0)
    }
}

internal fun MainActivity.groupMemberPicker(group: TreeGroup, back: () -> Unit) {
    page(R.string.add_group_members, back)
    val query = input(R.string.search)
    val selected = linkedSetOf<String>()
    val rows = stack()
    content.addView(rows)
    load {
        val existing = dao.groupMemberIds(group.id).toSet()
        var offset = 0
        var search = ""
        suspend fun append() {
            val escaped = search.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            val trees = dao.search("%$escaped%", false, null, null, null, true, 100, offset)
            for (tree in trees.filterNot { it.id in existing }) {
                val box = android.widget.CheckBox(this).apply {
                    text = tree.name
                    isChecked = tree.id in selected
                    minHeight = dp(48)
                    setOnCheckedChangeListener { _, checked -> if (checked) selected.add(tree.id) else selected.remove(tree.id) }
                }
                rows.addView(box)
            }
            offset += trees.size
            if (trees.size == 100) {
                val more = button(R.string.next_page, rows) {}
                more.setOnClickListener { rows.removeView(more); load { append() } }
            }
        }
        button(R.string.search_action) {
            search = query.value().trim()
            offset = 0
            rows.removeAllViews()
            load { append() }
        }
        button(R.string.save, primary = true) {
            if (selected.isNotEmpty()) act { model.database.addTreeGroupMembers(group.id, selected); back() }
        }
        append()
    }
}

internal fun MainActivity.recordTreeGroupScreen(group: TreeGroup, back: () -> Unit) {
    page(R.string.group_water_record, back)
    heading(group.name)
    paragraph(getString(R.string.group_water_confirm))
    val time = DateTimeField(this, System.currentTimeMillis(), content)
    val volume = input(R.string.water_per_tree, units().volume.display(group.litres), mode = DECIMAL,
        labelText = labelUnit(R.string.water_per_tree, units().volume))
    val notes = input(R.string.notes, mode = NOTES)
    button(R.string.event_watering, primary = true) {
        val note = notes.value()
        val amount = units().volume.read(volume.decimal())
        val timestamp = time.millis()
        confirm(R.string.group_water_confirm, R.string.save) {
            act {
                model.database.recordTreeGroupWatering(group.id, timestamp, amount, note)
                message(R.string.record_saved)
                back()
            }
        }
    }
}

internal fun MainActivity.recordTreeGroupNote(group: TreeGroup, after: () -> Unit) {
    val form = stack()
    heading(group.name, form, 20f)
    paragraph(getString(R.string.group_note_help), form)
    val notes = input(R.string.notes, parent = form, mode = NOTES)
    formDialog(R.string.quick_note, form) {
        model.database.recordTreeGroupNotes(group.id, System.currentTimeMillis(), notes.value())
        message(R.string.record_saved)
        after()
        true
    }
}
