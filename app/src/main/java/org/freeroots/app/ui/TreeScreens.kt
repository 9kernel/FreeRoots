package org.freeroots.app.ui

import android.widget.LinearLayout
import androidx.room.withTransaction
import org.freeroots.app.R
import org.freeroots.app.data.*
import org.freeroots.app.storage.ReportKind
import org.freeroots.app.storage.ReportSelection
import org.freeroots.core.Point
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal val eventInputFormat = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", java.util.Locale.ROOT)
    .withResolverStyle(java.time.format.ResolverStyle.STRICT)

internal fun MainActivity.treeList() {
    page(R.string.trees)
    button(R.string.add_tree, primary = true) { treeEditor(returnTo = { treeList() }) }
    button(R.string.sequence_planting) { treeEditor(sequence = true, returnTo = { treeList() }) }
    button(R.string.nearby) { nearbyScreen() }
    val query = input(R.string.search)
    val filters = stack()
    content.addView(filters)
    val rows = stack()
    val selected = linkedSetOf<String>()
    var selecting = false
    var offset = 0
    var append: (() -> Unit)? = null
    val bar = stack()
    content.addView(bar)
    content.addView(rows)
    val selectionCount = paragraph(getString(R.string.selected, 0), bar).apply { visibility = android.view.View.GONE }
    fun updateSelection() {
        selectionCount.text = getString(R.string.selected, selected.size)
        selectionCount.visibility = if (selecting) android.view.View.VISIBLE else android.view.View.GONE
    }
    val archived = check(R.string.archived, parent = filters)
    val byName = check(R.string.by_name, parent = filters)
    filters.visibility = android.view.View.GONE
    load {
        val all = getString(R.string.all)
        val health = choices(R.string.health, listOf(all) + Health.entries.map { getString(it.label) }, parent = filters)
        val projects = dao.projects()
        val areas = dao.areas()
        val project = choices(R.string.project, listOf(all) + projects.map(Project::name), parent = filters)
        val area = choices(R.string.area, listOf(all) + areas.map(PlantingArea::name), parent = filters)
        fun refresh(reset: Boolean) {
            if (reset) {
                rows.removeAllViews()
                offset = 0
            }
            append?.invoke()
            load {
                val pattern = query.value().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
                val records = dao.search("%$pattern%", archived.isChecked, Health.entries.getOrNull(health.selectedItemPosition - 1),
                    projects.getOrNull(project.selectedItemPosition - 1)?.id, areas.getOrNull(area.selectedItemPosition - 1)?.id,
                    byName.isChecked, 30, offset)
                appendTreeRows(records, rows, offset == 0, selecting, selected, ::updateSelection)
                offset += records.size
                if (records.size == 30) {
                    val more = button(R.string.next_page, rows) { refresh(false) }
                    append = { rows.removeView(more) }
                }
            }
        }
        button(R.string.filters, bar) { filters.visibility = if (filters.isShown) android.view.View.GONE else android.view.View.VISIBLE }
        button(R.string.search_action, bar) { selected.clear(); updateSelection(); refresh(true) }
        val selectButton = button(R.string.select, bar) {}
        selectionControls(bar, selectButton, toggle = {
            selecting = !selecting
            selected.clear()
            updateSelection()
            refresh(true)
            selecting
        }, selectAll = {
            act {
                val ids = dao.matchingIds(query.value(), archived.isChecked, Health.entries.getOrNull(health.selectedItemPosition - 1),
                    projects.getOrNull(project.selectedItemPosition - 1)?.id, areas.getOrNull(area.selectedItemPosition - 1)?.id,
                    byName.isChecked)
                selected.clear()
                selected.addAll(ids)
                updateSelection()
                refresh(true)
            }
        }, selection = { selected.toSet() })
        button(R.string.archive, bar) {
            if (selected.isNotEmpty()) act {
                model.database.withTransaction {
                    selected.toList().chunked(500).forEach { dao.archive(it, !archived.isChecked) }
                }
                selected.clear()
                updateSelection()
                refresh(true)
            }
        }
        button(R.string.export, bar) { if (selected.isNotEmpty()) exportScreen(selected.toSet()) { treeList() } }
        button(R.string.routes, bar) { if (selected.isNotEmpty()) routeScreen(selected.toList()) }
        refresh(true)
    }
}

private fun MainActivity.appendTreeRows(
    records: List<Tree>, rows: LinearLayout, firstPage: Boolean, selecting: Boolean,
    selected: MutableSet<String>, updateSelection: () -> Unit
) {
    if (records.isEmpty() && firstPage) paragraph(getString(R.string.empty_trees), rows)
    for (tree in records) {
        if (selecting) {
            val selection = android.widget.CheckBox(this).apply {
                text = tree.name
                isChecked = tree.id in selected
                minHeight = dp(48)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(tree.id) else selected.remove(tree.id)
                    updateSelection()
                }
            }
            rows.addView(selection)
        } else treeRow(tree, rows) { treeDetails(tree.id) { treeList() } }
    }
}

private suspend fun InventoryDao.matchingIds(
    query: String, archived: Boolean, health: Health?, project: String?, area: String?, byName: Boolean
): Set<String> {
    val escaped = query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
    val ids = linkedSetOf<String>()
    var offset = 0
    while (true) {
        val page = search("%$escaped%", archived, health, project, area, byName, 250, offset)
        ids.addAll(page.map(Tree::id))
        if (page.size < 250) return ids
        offset += page.size
    }
}

private fun MainActivity.selectionControls(
    parent: LinearLayout, selectButton: com.google.android.material.button.MaterialButton,
    toggle: () -> Boolean, selectAll: () -> Unit, selection: () -> Set<String>
) {
    val actions = stack()
    parent.addView(actions)
    actions.visibility = android.view.View.GONE
    button(R.string.all, actions, action = selectAll)
    button(R.string.group_water_schedule, actions) {
        selection().takeIf(Set<String>::isNotEmpty)?.let { groupWateringScreen(it, schedule = true) }
    }
    button(R.string.group_water_record, actions) {
        selection().takeIf(Set<String>::isNotEmpty)?.let { groupWateringScreen(it, schedule = false) }
    }
    selectButton.setOnClickListener {
        actions.visibility = if (toggle()) android.view.View.VISIBLE else android.view.View.GONE
    }
}

internal fun MainActivity.treeRow(tree: Tree, parent: LinearLayout = content, open: () -> Unit) {
    button(getString(R.string.tree_summary, tree.name, getString(tree.health.label)), parent, action = open)
}

internal fun MainActivity.treeEditor(
    tree: Tree? = null, sequence: Boolean = false, defaults: Tree? = null, returnTo: () -> Unit
) {
    page(if (tree == null) if (sequence) R.string.sequence_planting else R.string.add_tree else R.string.edit, returnTo)
    val original = tree ?: defaults ?: Tree(name = "")
    load {
        val projects = dao.projects()
        val areas = dao.areas()
        val names = input(R.string.name, tree?.name)
        val popular = input(R.string.common, original.common)
        val scientific = input(R.string.scientific, original.scientific)
        val date = input(R.string.planted, original.date)
        val approximation = check(R.string.approximate, original.approximate)
        val units = units()
        val lat = input(R.string.latitude, original.latitude, mode = DECIMAL)
        val lon = input(R.string.longitude, original.longitude, mode = DECIMAL)
        val altitude = input(R.string.altitude, original.altitude, mode = DECIMAL)
        var measured: android.location.Location? = null
        val precision = paragraph(original.accuracy?.let { getString(R.string.accuracy, count(it)) }.orEmpty())
        fun setPoint(point: Point, fix: android.location.Location?) {
            lat.setText(point.latitude.toString())
            lon.setText(point.longitude.toString())
            measured = fix
            altitude.setText(fix?.takeIf { it.hasAltitude() }?.altitude?.toString().orEmpty())
            precision.text = fix?.let { getString(R.string.accuracy, count(it.accuracy)) + "\n" + getString(R.string.gps_fix, datetime(it.time)) }.orEmpty()
        }
        button(R.string.gps) { locate { setPoint(it.point(), it) } }
        button(R.string.choose_point) { pickPoint(lat.decimal()?.let { a -> lon.decimal()?.let { Point(a, it) } }, ::setPoint) }
        val advanced = stack().apply { visibility = android.view.View.GONE }
        button(R.string.details) {
            advanced.visibility = if (advanced.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE
        }
        content.addView(advanced)
        val height = input(R.string.height, units.height.display(original.heightCm), advanced, DECIMAL,
            labelUnit(R.string.height_label, units.height))
        val diameter = input(R.string.diameter, units.height.display(original.diameterCm), advanced, DECIMAL,
            labelUnit(R.string.diameter_label, units.height))
        val origin = input(R.string.origin, original.origin, advanced)
        val reference = input(R.string.reference, original.reference, advanced)
        val address = input(R.string.address, original.address, advanced)
        val project = choices(R.string.project, listOf(getString(R.string.none)) + projects.map(Project::name),
            projects.indexOfFirst { it.id == original.projectId } + 1, advanced)
        val area = choices(R.string.area, listOf(getString(R.string.none)) + areas.map(PlantingArea::name),
            areas.indexOfFirst { it.id == original.areaId } + 1, advanced)
        val health = choices(R.string.health, Health.entries.map { getString(it.label) }, original.health.ordinal, advanced)
        val soil = input(R.string.soil, original.soil, advanced)
        val light = input(R.string.light, original.light, advanced)
        val interval = input(R.string.watering_interval, original.waterDays, advanced, DECIMAL)
        val litres = input(R.string.litres, units.volume.display(original.litres), advanced, DECIMAL,
            labelText = labelUnit(R.string.water_label, units.volume))
        val selectedDays = original.wateringWeekdays.split(',').mapNotNull(String::toIntOrNull).toMutableSet()
        lateinit var daysButton: com.google.android.material.button.MaterialButton
        val weekdays = java.time.DayOfWeek.entries
        fun dayName(day: java.time.DayOfWeek) = day.getDisplayName(java.time.format.TextStyle.SHORT, resources.configuration.locales[0])
        fun updateDays() {
            daysButton.text = if (selectedDays.isEmpty()) getString(R.string.days_of_week)
                else getString(R.string.tree_summary, getString(R.string.days_of_week),
                    weekdays.filter { it.value in selectedDays }.joinToString(" · ", transform = ::dayName))
        }
        daysButton = button(R.string.days_of_week, advanced) {
            val opts = selectedDays.toMutableSet()
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this@treeEditor).setTitle(R.string.days_of_week)
                .setMultiChoiceItems(weekdays.map(::dayName).toTypedArray(), weekdays.map { it.value in opts }.toBooleanArray()) { _, index, checked ->
                    if (checked) opts.add(weekdays[index].value) else opts.remove(weekdays[index].value)
                }.setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.done) { _, _ ->
                    selectedDays.clear()
                    selectedDays.addAll(opts)
                    updateDays()
                }.show()
        }
        updateDays()
        val end = input(R.string.watering_end, original.waterEnd, advanced)
        val suspended = input(R.string.watering_suspended, original.waterSuspendedUntil, advanced)
        val time = input(R.string.watering_time, original.waterTime, advanced)
        val advance = input(R.string.advance_days, original.reminderAdvance, advanced, DECIMAL)
        val due = input(R.string.next_water, original.nextWater, advanced)
        val maintenance = input(R.string.next_maintenance, original.maintenance, advanced)
        val tags = input(R.string.tags, original.tags, advanced)
        val notes = input(R.string.notes, original.notes, advanced, NOTES)
        var saving = false
        suspend fun persist(next: Boolean, camera: Boolean) {
                val days = interval.whole()
                val p = lat.decimal()?.let { a -> lon.decimal()?.let { Point(a, it) } }
                val fixAccuracy = measured?.takeIf { it.point() == p }?.accuracy
                    ?: original.accuracy.takeIf { original.point() == p }
                val advanceDays = advance.whole() ?: 0
                require(advanceDays in 0..30)
                var candidate = original.copy(id = tree?.id ?: newId(), name = names.value(), common = popular.value(),
                    scientific = scientific.value(), date = date.value(), approximate = approximation.isChecked,
                    heightCm = units.height.read(height.decimal()), diameterCm = units.height.read(diameter.decimal()), origin = origin.value(),
                    latitude = lat.decimal(), longitude = lon.decimal(), altitude = altitude.decimal(), accuracy = fixAccuracy,
                    reference = reference.value(), address = address.value(),
                    projectId = projects.getOrNull(project.selectedItemPosition - 1)?.id,
                    areaId = areas.getOrNull(area.selectedItemPosition - 1)?.id,
                    health = Health.entries[health.selectedItemPosition], soil = soil.value(), light = light.value(),
                    waterDays = days, litres = units.volume.read(litres.decimal()), nextWater = due.value().ifBlank { null },
                    wateringWeekdays = selectedDays.sorted().joinToString(","), waterEnd = end.value().ifBlank { null },
                    waterSuspendedUntil = suspended.value().ifBlank { null }, waterTime = time.value().ifBlank { null },
                    reminderAdvance = advanceDays.toInt(), maintenance = maintenance.value().ifBlank { null }, tags = tags.value(), notes = notes.value())
                if (candidate.nextWater == null) {
                    val start = LocalDate.parse(candidate.date)
                    val baseline = maxOf(LocalDate.now(), start.minusDays(1))
                    candidate = candidate.copy(nextWater = candidate.rule()?.nextAfter(baseline)?.toString())
                }
                val saved = model.saveTree(candidate, tree == null)
                message(R.string.record_saved)
                val continued = { treeEditor(sequence = true, defaults = saved.copy(name = "", latitude = null, longitude = null,
                    altitude = null, accuracy = null, reference = "", address = ""), returnTo = returnTo) }
                when {
                    camera -> launchCamera(saved.id, null, if (next) continued else { { treeDetails(saved.id, returnTo) } })
                    next -> continued()
                    else -> treeDetails(saved.id, returnTo)
                }
        }
        fun save(camera: Boolean) {
            if (saving) return
            saving = true
            act {
                try { persist(sequence, camera) } finally { saving = false }
            }
        }
        val actions = binding.primaryActions
        actions.visibility = android.view.View.VISIBLE
        button(R.string.save, actions, primary = true) { save(false) }.layoutParams =
            LinearLayout.LayoutParams(0, -2, 1f)
        if (tree == null) button(R.string.take_photo, actions) { save(true) }.layoutParams =
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) }
    }
}

internal fun MainActivity.treeDetails(id: String, returnTo: () -> Unit = { treeList() }) {
    page(R.string.trees, returnTo)
    load {
        val tree = dao.tree(id) ?: return@load
        heading(tree.name)
        paragraph(getString(R.string.planting_number, tree.sequence))
        paragraph(getString(R.string.tree_summary, dates(tree.date), getString(tree.health.label)))
        if (tree.approximate) paragraph(getString(R.string.approximate))
        paragraph(tree.scientific.ifBlank { tree.common.ifBlank { getString(R.string.species_unknown) } })
        paragraph(tree.point()?.let { getString(R.string.coordinates, coordinate(it.latitude), coordinate(it.longitude)) }
            ?: getString(R.string.no_position))
        tree.accuracy?.let { paragraph(getString(R.string.accuracy, count(it))) }
        listOf(tree.reference, tree.notes).filter(String::isNotBlank).forEach { paragraph(it) }
        button(R.string.event_watering, primary = true) { eventEditor(tree, EventKind.WATERING) { treeDetails(id, returnTo) } }
        button(R.string.add_event) { eventEditor(tree) { treeDetails(id, returnTo) } }
        button(R.string.timeline) { journalScreen(tree = tree) { treeDetails(id, returnTo) } }
        button(R.string.growth_by_tree) { treeGrowthScreen(tree) { treeDetails(id, returnTo) } }
        button(R.string.photos) { galleryScreen(treeId = id) { treeDetails(id, returnTo) } }
        button(R.string.edit) { treeEditor(tree = tree, returnTo = { treeDetails(id, returnTo) }) }
        if (tree.point() != null) {
            button(R.string.navigation) { compassScreen(tree) { treeDetails(id, returnTo) } }
            button(R.string.routes) { routeScreen(listOf(id)) }
        }
        button(R.string.export) { exportScreen(setOf(id)) { treeDetails(id, returnTo) } }
        button(if (tree.archived) R.string.unarchive else R.string.archive) {
            act { dao.archive(listOf(id), !tree.archived); returnTo() }
        }
    }
}

internal fun MainActivity.eventEditor(
    tree: Tree? = null, kind: EventKind = EventKind.NOTE, area: PlantingArea? = null,
    correction: CareEvent? = null, plan: ActivityPlan? = null, clearMaintenance: Boolean = false,
    after: () -> Unit
) {
    val form = stack()
    val type = choices(R.string.event_type, EventKind.entries.map { getString(it.label) }, (correction?.kind ?: kind).ordinal, form)
    val originalTime = correction?.timestamp?.let { java.time.Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDateTime() }
    val time = input(R.string.event_time, eventInputFormat.format(originalTime ?: LocalDateTime.now()), form)
    val title = input(R.string.activity_title, correction?.title ?: plan?.title, form)
    val duration = input(R.string.care_duration, correction?.durationMinutes, form, DECIMAL)
    val note = input(R.string.notes, correction?.notes ?: plan?.notes, form, NOTES)
    val units = units()
    val waterEvent = (correction?.kind ?: kind) == EventKind.WATERING
    val amount = input(R.string.amount,
        if (waterEvent) units.volume.display(correction?.amount ?: tree?.litres) else correction?.amount, form, DECIMAL,
        if (waterEvent) labelUnit(R.string.water_label, units.volume) else getString(R.string.amount))
    val height = input(R.string.height, units.height.display(correction?.heightCm), form, DECIMAL,
        labelUnit(R.string.height_label, units.height))
    val diameter = input(R.string.diameter, units.height.display(correction?.diameterCm), form, DECIMAL,
        labelUnit(R.string.diameter_label, units.height))
    val health = choices(R.string.health, listOf(getString(R.string.none)) + Health.entries.map { getString(it.label) }, parent = form)
    formDialog(if (correction == null) R.string.add_event else R.string.correct, form) {
        require(title.value().length <= 500)
        val minutes = duration.decimal()
        require(minutes == null || minutes.isFinite() && minutes >= 0)
        val selected = EventKind.entries[type.selectedItemPosition]
        require(selected != EventKind.CUSTOM || title.value().isNotBlank())
        val changed = Health.entries.getOrNull(health.selectedItemPosition - 1) ?: when (selected) {
            EventKind.DEATH -> Health.DEAD
            EventKind.REMOVAL -> Health.REMOVED
            else -> null
        }
        val timestamp = LocalDateTime.parse(time.value(), eventInputFormat).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val record = CareEvent(treeId = correction?.treeId ?: tree?.id, areaId = correction?.areaId ?: area?.id ?: tree?.areaId,
            kind = selected, timestamp = timestamp, notes = note.value(), amount = if (selected == EventKind.WATERING && waterEvent) units.volume.read(amount.decimal()) else amount.decimal(),
            heightCm = units.height.read(height.decimal()), diameterCm = units.height.read(diameter.decimal()), corrects = correction?.id,
            title = title.value(), durationMinutes = minutes, groupId = correction?.groupId)
        act {
            model.record(record, changed, plan, clearMaintenance)
            message(R.string.record_saved)
            after()
        }
        true
    }
}

internal fun MainActivity.journalScreen(tree: Tree? = null, area: PlantingArea? = null, project: Project? = null,
    returnTo: () -> Unit = { openTab(R.string.home) }) {
    page(R.string.journal, returnTo)
    listOfNotNull(tree?.name, area?.name, project?.name).firstOrNull()?.let { heading(it, size = 23f) }
    fun redraw() = journalScreen(tree, area, project, returnTo)
    button(R.string.export_report) {
        val selection = when {
            tree != null -> ReportSelection(ReportKind.JOURNAL, tree = tree.id)
            area != null -> ReportSelection(ReportKind.JOURNAL, area = area.id)
            else -> ReportSelection(ReportKind.JOURNAL, project = project?.id)
        }
        reportScreen(selection, ::redraw)
    }
    if (project == null) button(R.string.add_event, primary = true) { eventEditor(tree, area = area) { redraw() } }
    val rows = stack()
    content.addView(rows)
    var offset = 0
    fun next() {
        load {
            val events = dao.events(tree?.id, area?.id, project?.id, offset)
            if (offset == 0 && events.isEmpty()) paragraph(getString(R.string.empty_items), rows)
            for (entry in events) {
                heading(getString(entry.kind.label), rows, 19f)
                if (entry.title.isNotBlank()) paragraph(entry.title, rows)
                entry.durationMinutes?.let { paragraph(getString(R.string.stat_line, getString(R.string.care_duration), count(it)), rows) }
                paragraph(datetime(entry.timestamp), rows)
                if (entry.corrects != null) paragraph(getString(R.string.correction), rows)
                if (tree == null) entry.treeId?.let { dao.tree(it)?.name }?.let { paragraph(it, rows) }
                if (entry.notes.isNotBlank()) paragraph(entry.notes, rows)
                entry.amount?.let { paragraph(getString(R.string.stat_line, if (entry.kind == EventKind.WATERING) labelUnit(R.string.water_label, units().volume) else getString(R.string.amount),
                    count(if (entry.kind == EventKind.WATERING) units().volume.measure.fromBase(it) else it)), rows) }
                listOf(R.string.height_label to entry.heightCm, R.string.diameter_label to entry.diameterCm).forEach { (label, value) ->
                    if (value != null) paragraph(getString(R.string.stat_line, labelUnit(label, units().height), count(units().height.measure.fromBase(value))), rows)
                }
                button(R.string.correct, rows) {
                    act { eventEditor(entry.treeId?.let { dao.tree(it) }, correction = entry, area = area) { redraw() } }
                }
                button(R.string.audio, rows) { audioScreen(entry.id) { redraw() } }
                button(R.string.photos, rows) { galleryScreen(treeId = entry.treeId, areaId = entry.areaId, eventId = entry.id) { redraw() } }
            }
            offset += events.size
            if (events.size == 50) {
                val more = button(R.string.next_page, rows) {}
                more.setOnClickListener { rows.removeView(more); next() }
            }
        }
    }
    next()
}
