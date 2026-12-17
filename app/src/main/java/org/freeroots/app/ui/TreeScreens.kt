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
    val query = input(R.string.search)
    val filters = stack()
    expandSection(R.string.more) { options ->
        button(R.string.sequence_planting, options) {
            openSequencePlanting()
        }
        button(R.string.filters, options) {
            filters.visibility = if (filters.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE
        }
    }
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
        val buttons = LinearLayout(this@treeList).apply { orientation = LinearLayout.HORIZONTAL }
        bar.addView(buttons)
        button(R.string.search_action, buttons) { selected.clear(); updateSelection(); refresh(true) }
            .layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
        val selectButton = button(R.string.select, buttons) {}
        selectButton.layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) }
        val selectionActions = selectionControls(bar, selectButton, toggle = {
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
        button(R.string.archive, selectionActions) {
            if (selected.isNotEmpty()) act {
                model.database.withTransaction {
                    selected.toList().chunked(500).forEach { dao.archive(it, !archived.isChecked) }
                }
                selected.clear()
                updateSelection()
                refresh(true)
            }
        }
        button(R.string.export, selectionActions) { if (selected.isNotEmpty()) exportScreen(selected.toSet()) { treeList() } }
        button(R.string.routes, selectionActions) { routeSelectedTrees(selected) }
        refresh(true)
    }
}

private fun MainActivity.routeSelectedTrees(selected: Set<String>) {
    if (selected.isNotEmpty()) routeScreen(selected.toList())
}

private fun MainActivity.openSequencePlanting() {
    act {
        val session = plantingSessions().resume()
        if (session == null) treeEditor(sequence = true, returnTo = { treeList() })
        else plantingSessionScreen(session) { treeList() }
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
): LinearLayout {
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
    return actions
}

internal fun MainActivity.treeRow(tree: Tree, parent: LinearLayout = content, open: () -> Unit) {
    val card = fieldCard(parent)
    clickableSurface(card)
    card.setOnClickListener { open() }
    val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
    card.addView(row)
    val image = android.widget.ImageView(this).apply {
        scaleType = android.widget.ImageView.ScaleType.CENTER_CROP
        background = surface(R.color.panel, 12, false)
        clipToOutline = true
        setImageResource(R.drawable.ic_brand_roots)
        contentDescription = null
    }
    row.addView(image, LinearLayout.LayoutParams(dp(72), dp(72)).apply { marginEnd = dp(12) })
    val info = stack()
    row.addView(info, LinearLayout.LayoutParams(0, -2, 1f))
    heading(tree.name, info, 19f)
    val species = tree.scientific.ifBlank { tree.common }
    fieldLabel(when {
        species.isNotBlank() -> species
        tree.recordType == TreeRecordType.PLANTED -> getString(R.string.tree_card_date, dates(tree.date))
        else -> dates(tree.date)
    }, info)
    paragraph(getString(tree.health.label), info, 14f, true)
    load {
        val photo = dao.latestTreePhoto(tree.id) ?: return@load
        val bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            android.graphics.BitmapFactory.decodeFile(photoFiles.thumbnail(photo.id).path)
        }
        if (bitmap != null) {
            image.setImageBitmap(bitmap)
            image.contentDescription = getString(R.string.tree_card_photo, tree.name)
        }
    }
}

internal fun MainActivity.treeEditor(
    tree: Tree? = null, sequence: Boolean = false, defaults: Tree? = null, returnTo: () -> Unit
) {
    page(if (tree == null) if (sequence) R.string.sequence_planting else R.string.add_tree else R.string.edit, returnTo)
    binding.quickAction.visibility = android.view.View.GONE
    val original = tree ?: defaults ?: Tree(name = "")
    fieldLabel(getString(R.string.tree_form_intro))
    load {
        val projects = dao.projects()
        val areas = dao.areas()
        val names = input(R.string.name, tree?.name ?: original.name)
        val type = choices(R.string.record_type, listOf(R.string.planted_tree, R.string.observed_tree).map(::getString),
            original.recordType.ordinal)
        val date = dateField(R.string.date_label, original.date)
        val approximation = check(R.string.approximate, original.approximate)
        val popular = input(R.string.common, original.common)
        val scientific = input(R.string.scientific, original.scientific)
        val health = choices(R.string.health, Health.entries.map { getString(it.label) }, original.health.ordinal)
        val advanced = stack().apply { visibility = android.view.View.GONE }
        val lat = input(R.string.latitude, original.latitude, advanced, DECIMAL)
        val lon = input(R.string.longitude, original.longitude, advanced, DECIMAL)
        val altitude = input(R.string.altitude, original.altitude, advanced, DECIMAL)
        var measured: android.location.Location? = null
        val position = paragraph(original.point()?.let { getString(R.string.coordinates, coordinate(it.latitude), coordinate(it.longitude)) }
            ?: getString(R.string.no_position))
        fun setPoint(point: Point, fix: android.location.Location?) {
            lat.setText(point.latitude.toString())
            lon.setText(point.longitude.toString())
            measured = fix
            altitude.setText(fix?.takeIf { it.hasAltitude() }?.altitude?.toString().orEmpty())
            position.text = getString(R.string.coordinates, coordinate(point.latitude), coordinate(point.longitude))
        }
        button(R.string.gps) { locate { setPoint(it.point(), it) } }
        button(R.string.choose_point) { pickPoint(lat.decimal()?.let { a -> lon.decimal()?.let { Point(a, it) } }, ::setPoint) }
        val units = units()
        val watering = check(R.string.group_water_schedule,
            original.waterDays != null || original.nextWater != null || original.wateringWeekdays.isNotBlank())
        val waterOptions = stack()
        content.addView(waterOptions)
        waterOptions.visibility = if (watering.isChecked) android.view.View.VISIBLE else android.view.View.GONE
        watering.setOnCheckedChangeListener { _, checked ->
            waterOptions.visibility = if (checked) android.view.View.VISIBLE else android.view.View.GONE
        }
        val interval = input(R.string.watering_interval, original.waterDays ?: 7, waterOptions, DECIMAL)
        val litres = input(R.string.litres, units.volume.display(original.litres), waterOptions, DECIMAL,
            labelUnit(R.string.water_label, units.volume))
        button(R.string.details) {
            advanced.visibility = if (advanced.visibility == android.view.View.VISIBLE) android.view.View.GONE else android.view.View.VISIBLE
        }
        content.addView(advanced)
        val height = input(R.string.height, units.height.display(original.heightCm), advanced, DECIMAL, labelUnit(R.string.height_label, units.height))
        val diameter = input(R.string.diameter, units.height.display(original.diameterCm), advanced, DECIMAL, labelUnit(R.string.diameter_label, units.height))
        val origin = input(R.string.origin, original.origin, advanced)
        val reference = input(R.string.reference, original.reference, advanced)
        val address = input(R.string.address, original.address, advanced)
        val project = choices(R.string.project, listOf(getString(R.string.none)) + projects.map(Project::name),
            projects.indexOfFirst { it.id == original.projectId } + 1, advanced)
        val area = choices(R.string.area, listOf(getString(R.string.none)) + areas.map(PlantingArea::name),
            areas.indexOfFirst { it.id == original.areaId } + 1, advanced)
        val soil = input(R.string.soil, original.soil, advanced)
        val light = input(R.string.light, original.light, advanced)
        val selectedDays = original.wateringWeekdays.split(',').mapNotNull(String::toIntOrNull).toMutableSet()
        val weekdays = java.time.DayOfWeek.entries
        fun dayName(day: java.time.DayOfWeek) = day.getDisplayName(java.time.format.TextStyle.FULL, resources.configuration.locales[0])
        val daysButton = button(R.string.days_of_week, advanced) {}
        fun updateDays() {
            val labels = weekdays.filter { it.value in selectedDays }.joinToString(" · ", transform = ::dayName)
            daysButton.text = if (labels.isEmpty()) getString(R.string.days_of_week)
                else getString(R.string.tree_summary, getString(R.string.days_of_week), labels)
        }
        daysButton.setOnClickListener {
            val options = selectedDays.toMutableSet()
            com.google.android.material.dialog.MaterialAlertDialogBuilder(this@treeEditor).setTitle(R.string.days_of_week)
                .setMultiChoiceItems(weekdays.map(::dayName).toTypedArray(), weekdays.map { it.value in options }.toBooleanArray()) { _, index, checked ->
                    if (checked) options.add(weekdays[index].value) else options.remove(weekdays[index].value)
                }.setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.done) { _, _ ->
                    selectedDays.clear(); selectedDays.addAll(options); updateDays()
                }.show()
        }
        updateDays()
        val end = dateField(R.string.watering_end, original.waterEnd, advanced, true)
        val suspended = dateField(R.string.watering_suspended, original.waterSuspendedUntil, advanced, true)
        val time = TimeField(this@treeEditor, R.string.watering_time, original.waterTime?.let(java.time.LocalTime::parse), advanced, true)
        val advance = input(R.string.advance_days, original.reminderAdvance, advanced, DECIMAL)
        val due = dateField(R.string.next_water, original.nextWater, advanced, true)
        val maintenance = dateField(R.string.next_maintenance, original.maintenance, advanced, true)
        val tags = input(R.string.tags, original.tags, advanced)
        val notes = input(R.string.notes, original.notes, advanced, NOTES)
        var saving = false
        fun save(camera: Boolean) {
            if (saving) return
            saving = true
            act {
                try {
                    val pointLat = lat.decimal()
                    val pointLon = lon.decimal()
                    require((pointLat == null) == (pointLon == null))
                    val point = pointLat?.let { Point(it, requireNotNull(pointLon)) }
                    val accuracy = measured?.takeIf { it.point() == point }?.accuracy ?: original.accuracy.takeIf { original.point() == point }
                    val advanceDays = advance.whole() ?: 0
                    require(advanceDays in 0..30)
                    val selectedArea = areas.getOrNull(area.selectedItemPosition - 1)
                    val selectedProject = projects.getOrNull(project.selectedItemPosition - 1)?.id ?: selectedArea?.projectId
                    require(selectedArea?.projectId == null || selectedProject == selectedArea.projectId)
                    var candidate = original.copy(id = tree?.id ?: newId(), name = names.value(),
                        recordType = TreeRecordType.entries[type.selectedItemPosition], common = popular.value(),
                        scientific = scientific.value(), date = date.value(), approximate = approximation.isChecked,
                        heightCm = units.height.read(height.decimal()), diameterCm = units.height.read(diameter.decimal()),
                        origin = origin.value(), latitude = pointLat, longitude = pointLon, altitude = altitude.decimal(), accuracy = accuracy,
                        reference = reference.value(), address = address.value(), projectId = selectedProject, areaId = selectedArea?.id,
                        health = Health.entries[health.selectedItemPosition], soil = soil.value(), light = light.value(),
                        waterDays = interval.whole().takeIf { watering.isChecked }, litres = units.volume.read(litres.decimal()).takeIf { watering.isChecked },
                        nextWater = due.value().ifBlank { null }.takeIf { watering.isChecked },
                        wateringWeekdays = selectedDays.sorted().joinToString(",").takeIf { watering.isChecked }.orEmpty(),
                        waterEnd = end.value().ifBlank { null }.takeIf { watering.isChecked },
                        waterSuspendedUntil = suspended.value().ifBlank { null }.takeIf { watering.isChecked },
                        waterTime = time.value()?.toString().takeIf { watering.isChecked },
                        reminderAdvance = advanceDays.toInt(), maintenance = maintenance.value().ifBlank { null }, tags = tags.value(), notes = notes.value())
                    if (watering.isChecked && candidate.nextWater == null) {
                        val baseline = maxOf(LocalDate.now(), LocalDate.parse(candidate.date).minusDays(1))
                        candidate = candidate.copy(nextWater = candidate.rule()?.nextAfter(baseline)?.toString())
                    }
                    if (sequence) plantingSessions().save(PlantingSession(candidate.sessionTemplate(), pendingId = candidate.id))
                    val saved = model.saveTree(candidate, tree == null)
                    message(R.string.record_saved)
                    val continued = {
                        act { plantingSessions().resume()?.let { plantingSessionScreen(it, returnTo) } ?: returnTo() }
                    }
                    when {
                        camera -> launchCamera(saved.id, null, if (sequence) continued else { { treeDetails(saved.id, returnTo) } })
                        sequence -> continued()
                        else -> treeDetails(saved.id, returnTo)
                    }
                } finally { saving = false }
            }
        }
        val actions = binding.primaryActions
        actions.visibility = android.view.View.VISIBLE
        button(R.string.save, actions, primary = true) { save(false) }.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        if (tree == null) button(R.string.take_photo, actions) { save(true) }.layoutParams =
            LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) }
    }
}

internal fun MainActivity.treeDetails(id: String, returnTo: () -> Unit = { treeList() }) {
    page(R.string.trees, returnTo)
    load {
        val tree = dao.tree(id) ?: return@load
        quickScope = JournalScope(tree = tree)
        heading(tree.name)
        paragraph(getString(R.string.tree_number, tree.sequence))
        paragraph(getString(if (tree.recordType == TreeRecordType.PLANTED) R.string.planted_tree else R.string.observed_tree))
        paragraph(tree.scientific.ifBlank { tree.common.ifBlank { getString(R.string.species_unknown) } })
        paragraph(getString(tree.health.label))
        paragraph(dates(tree.date) + if (tree.approximate) " · " + getString(R.string.approximate) else "")
        treeCover(id)
        tree.nextWater?.let { paragraph(getString(R.string.stat_line, getString(R.string.next_water), dates(it))) }
        fun actions(first: Int, second: Int, a: () -> Unit, b: () -> Unit) {
            val row = LinearLayout(this@treeDetails).apply { orientation = LinearLayout.HORIZONTAL }
            content.addView(row)
            button(first, row, primary = true, action = a).layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            button(second, row, action = b).layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        actions(R.string.event_watering, R.string.quick_note,
            { eventEditor(tree, EventKind.WATERING) { treeDetails(id, returnTo) } },
            { eventEditor(tree, EventKind.NOTE) { treeDetails(id, returnTo) } })
        actions(R.string.take_photo, R.string.event_measurement,
            { eventEditor(tree, EventKind.PHOTO) { treeDetails(id, returnTo) } },
            { eventEditor(tree, EventKind.MEASUREMENT) { treeDetails(id, returnTo) } })
        tree.point()?.let { point ->
            paragraph(getString(R.string.coordinates, coordinate(point.latitude), coordinate(point.longitude)))
            button(R.string.navigation) { compassScreen(tree) { treeDetails(id, returnTo) } }
        } ?: paragraph(getString(R.string.no_position))
        subheading(R.string.recent)
        val entries = dao.journalEvents(id, null, null, null, null, null, "%", 0, 0).take(4)
        if (entries.isEmpty()) paragraph(getString(R.string.empty_items))
        entries.forEach { entry ->
            button(getString(R.string.tree_summary, getString(entry.kind.label), datetime(entry.timestamp))) {
                journalScreen(tree = tree) { treeDetails(id, returnTo) }
            }
        }
        expandSection(R.string.details) { section ->
            button(R.string.timeline, section) { journalScreen(tree = tree) { treeDetails(id, returnTo) } }
            button(R.string.growth_by_tree, section) { treeGrowthScreen(tree) { treeDetails(id, returnTo) } }
            button(R.string.photos, section) { galleryScreen(treeId = id) { treeDetails(id, returnTo) } }
            button(R.string.add_event, section) { eventEditor(tree) { treeDetails(id, returnTo) } }
            button(R.string.edit, section) { treeEditor(tree = tree) { treeDetails(id, returnTo) } }
            if (tree.point() != null) button(R.string.routes, section) { routeScreen(listOf(id)) }
            button(R.string.export, section) { exportScreen(setOf(id)) { treeDetails(id, returnTo) } }
            button(if (tree.archived) R.string.unarchive else R.string.archive, section) {
                act { dao.archive(listOf(id), !tree.archived); returnTo() }
            }
        }
    }
}

private suspend fun MainActivity.treeCover(id: String) {
    val photo = dao.photos(id, null, null, 0).firstOrNull() ?: return
    val image = android.widget.ImageView(this).apply {
        contentDescription = getString(R.string.photo)
        scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
    }
    content.addView(image, LinearLayout.LayoutParams(-1, dp(160)))
    image.setImageBitmap(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        android.graphics.BitmapFactory.decodeFile(photoFiles.thumbnail(photo.id).path)
    })
}
