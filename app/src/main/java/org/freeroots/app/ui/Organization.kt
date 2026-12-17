package org.freeroots.app.ui

import android.widget.LinearLayout
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.first
import org.freeroots.app.R
import org.freeroots.app.storage.ReportKind
import org.freeroots.app.storage.ReportSelection
import org.freeroots.app.data.*
import org.freeroots.core.Point
import org.freeroots.app.settings
import org.freeroots.core.survivalRate
import java.text.NumberFormat
import java.time.LocalDate

internal val lastBackupPref = longPreferencesKey("last_backup")

internal fun MainActivity.dashboard() {
    page(R.string.dashboard_intro)
    fieldLabel(getString(R.string.dashboard_subtitle))
    val actions = android.widget.LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    content.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    button(R.string.add_tree, actions, primary = true) { treeEditor(returnTo = { dashboard() }) }
        .layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(4) }
    button(R.string.quick_note, actions) { eventEditor { dashboard() } }
        .layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(4) }
    load {
        val totals = dao.totals(today())
        val overview = dao.careOverview(today())
        val metrics = fieldCard(color = R.color.panel)
        val row = LinearLayout(this@dashboard).apply { orientation = LinearLayout.HORIZONTAL }
        metrics.addView(row)
        val survival = survivalLabel(overview.plantedAlive, overview.plantedDead)
        listOf(R.string.total to count(totals.total), R.string.alive to count(totals.alive), R.string.survival to survival)
            .forEach { (label, value) ->
                val cell = stack()
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f))
                heading(value, cell, 25f)
                fieldLabel(getString(label), cell)
            }
        val care = fieldCard()
        subheading(R.string.field_care, care)
        listOf(R.string.planted_tree to overview.planted, R.string.observed_tree to overview.observed,
            R.string.today to overview.waterToday, R.string.late to overview.waterLate,
            R.string.maintenance_due to totals.maintenanceDue).forEach { (label, value) ->
            paragraph(getString(R.string.stat_line, getString(label), count(value)), care)
        }
        care.setOnClickListener { agendaScreen() }
        care.isFocusable = true
        val today = LocalDate.now()
        val first = today.minusWeeks(51).with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        val zone = java.time.ZoneId.systemDefault()
        val from = first.atStartOfDay(zone).toInstant().toEpochMilli()
        val until = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val kinds = setOf(EventKind.PLANTING.name, EventKind.WATERING.name, EventKind.NOTE.name, EventKind.PHOTO.name)
        val days = (dao.journalDays(from, until, null, null, null, null).filter { it.kind in kinds } +
            dao.photoActivityDays(from, until)).groupBy { it.day }.mapValues { (_, items) -> items.sumOf { it.count } }
        activityHeatmap(first, today, days)
        subheading(R.string.upcoming)
        val plans = dao.agenda(false, today(), today.plusDays(14).toString(), 0).take(4)
        if (plans.isEmpty()) fieldLabel(getString(R.string.empty_items))
        for (plan in plans) button(getString(R.string.tree_summary, dates(plan.date), plan.title.ifBlank { getString(plan.kind.label) })) { agendaScreen() }
        subheading(R.string.recent)
        val events = dao.journalEvents(null, null, null, null, null, null, "%", 0, 0).take(4)
        if (events.isEmpty()) fieldLabel(getString(R.string.empty_items))
        events.forEach { event ->
            button(getString(R.string.tree_summary, getString(event.kind.label), datetime(event.timestamp))) { openTab(R.string.journal) }
        }
        plantingSessions().resume()?.let { session ->
            button(R.string.resume_planting) { plantingSessionScreen(session) { dashboard() } }
        }
    }
}

private fun MainActivity.activityHeatmap(first: LocalDate, today: LocalDate, days: Map<String, Int>) {
    val card = fieldCard()
    subheading(R.string.activity_heatmap, card)
    fieldLabel(getString(R.string.activity_heatmap_help), card)
    val scroll = android.widget.HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        isFillViewport = false
    }
    card.addView(scroll, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
    val grid = ActivityHeatmapView(this, first, today, days) { date -> openJournalCalendar(date) }
    scroll.addView(grid)
    grid.post { scroll.scrollTo(grid.width, 0) }
    val legend = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
    }
    card.addView(legend)
    fieldLabel(getString(R.string.activity_less), legend).layoutParams = LinearLayout.LayoutParams(-2, -2)
    for (color in listOf(R.color.heat_empty, R.color.heat_low, R.color.heat_medium, R.color.heat_high, R.color.heat_peak)) {
        val square = android.view.View(this).apply {
            background = surface(color, 3, false)
            importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        legend.addView(square, LinearLayout.LayoutParams(dp(12), dp(12)).apply { setMargins(dp(2), 0, dp(2), 0) })
    }
    fieldLabel(getString(R.string.activity_more), legend).layoutParams = LinearLayout.LayoutParams(-2, -2)
}

private fun MainActivity.rowValue(label: Int, value: String) = paragraph(getString(R.string.stat_line, getString(label), value))

private fun MainActivity.survivalLabel(alive: Int, dead: Int): String =
    survivalRate(alive, dead)?.let { NumberFormat.getPercentInstance(resources.configuration.locales[0]).format(it) }
        ?: getString(R.string.none)

internal fun MainActivity.statistics() {
    page(R.string.stats) { dashboard() }
    button(R.string.export_report) { reportScreen(ReportSelection(ReportKind.STATISTICS)) { statistics() } }
    button(R.string.growth_by_species) { growthSpeciesScreen() }
    load {
        val totals = dao.totals(today())
        val water = dao.waterTotals()
        val overview = dao.careOverview(today())
        rowValue(R.string.care_duration, count(dao.careMinutes()))
        listOf(R.string.total to totals.total, R.string.alive to totals.alive, R.string.dead to totals.dead,
            R.string.removed to totals.removed, R.string.missing to totals.missing, R.string.unknown to totals.unknown,
            R.string.different_species to totals.species, R.string.watering_count to water.count)
            .forEach { (label, value) -> rowValue(label, count(value)) }
        val volume = units().volume
        rowValue(R.string.total_water, if (water.known == 0) getString(R.string.none)
            else getString(R.string.stat_line, count(volume.measure.fromBase(water.litres)), getString(volume.label)))
        val batches = dao.batchTotals()
        rowValue(R.string.stats_batch_count, count(batches.seedlings))
        if (batches.estimatedGroups > 0) rowValue(R.string.stats_estimated, count(batches.estimate))
        rowValue(R.string.planted_tree, count(overview.planted))
        rowValue(R.string.observed_tree, count(overview.observed))
        rowValue(R.string.survival, survivalRate(overview.plantedAlive, overview.plantedDead)?.let {
            NumberFormat.getPercentInstance(resources.configuration.locales[0]).format(it)
        } ?: getString(R.string.none))
        subheading(R.string.stats_planting_month)
        val months = dao.plantingMonths()
        val maximum = months.maxOfOrNull { it.count } ?: 1
        for (month in months) {
            val label = java.time.YearMonth.parse(month.label).format(java.time.format.DateTimeFormatter.ofPattern("LLLL uuuu",
                resources.configuration.locales[0]))
            paragraph(getString(R.string.stat_line, label, count(month.count)))
            val graph = android.widget.ProgressBar(this@statistics, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = maximum
                progress = month.count
                importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            content.addView(graph, LinearLayout.LayoutParams(-1, dp(10)))
        }
        subheading(R.string.stats_care)
        for (entry in dao.careKinds()) rowValue(EventKind.valueOf(entry.label).label, count(entry.count))
        button(R.string.export) { exportScreen(returnTo = { statistics() }) }
    }
}

internal fun MainActivity.agendaScreen(index: Int = 0) {
    page(R.string.agenda)
    button(R.string.agenda_add, primary = true) { activityEditor(null) { agendaScreen(index) } }
    val labels = listOf(R.string.today, R.string.upcoming, R.string.week, R.string.month, R.string.late, R.string.completed)
    val display = choices(R.string.filters, labels.map(::getString), index)
    button(R.string.search_action) { agendaScreen(display.selectedItemPosition) }
    val now = LocalDate.now()
    val (from, until) = when (index) {
        0 -> now to now
        1 -> now to now.plusDays(14)
        2 -> now.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY)).let { it to it.plusDays(6) }
        3 -> now.withDayOfMonth(1) to now.withDayOfMonth(now.lengthOfMonth())
        4 -> null to now.minusDays(1)
        else -> null to null
    }
    val rows = stack()
    content.addView(rows)
    val routeIds = linkedSetOf<String>()
    button(R.string.routes) { routeScreen(routeIds.toList()) }
    var offset = 0
    fun append() {
        load {
            val plans = dao.agenda(index == 5, from?.toString(), until?.toString(), offset)
            val stations = if (offset == 0 && index != 5) {
                photoStationAgenda(from?.toString(), until?.toString(), rows, index)
            } else false
            for (plan in plans) {
                val tree = plan.treeId?.let { dao.tree(it) }
                if (index != 5 && tree?.point() != null) routeIds.add(tree.id)
                heading(getString(R.string.tree_summary, getString(plan.kind.label), dates(plan.date)), rows, 18f)
                if (plan.title.isNotBlank()) paragraph(plan.title, rows)
                tree?.let { paragraph(it.name, rows) }
                if (plan.notes.isNotBlank()) paragraph(plan.notes, rows)
                if (!plan.done) {
                    button(R.string.complete_activity, rows) { eventEditor(tree, plan.kind, plan = plan) { agendaScreen(index) } }
                    button(R.string.edit, rows) { activityEditor(plan) { agendaScreen(index) } }
                }
            }
            if (offset == 0 && index != 5) {
                val due = dao.scheduled(from?.toString(), until?.toString(), 100)
                for (tree in due) {
                    if (tree.point() != null) routeIds.add(tree.id)
                    fun visible(date: String) = (from == null || date >= from.toString()) && (until == null || date <= until.toString())
                    tree.nextWater?.takeIf(::visible)?.let {
                        button(getString(R.string.tree_summary, tree.name, getString(R.string.event_watering) + " · " + dates(it)), rows) {
                            eventEditor(tree, EventKind.WATERING) { agendaScreen(index) }
                        }
                    }
                    tree.maintenance?.takeIf(::visible)?.let {
                        button(getString(R.string.tree_summary, tree.name, dates(it)), rows) {
                            eventEditor(tree, EventKind.INSPECTION, clearMaintenance = true) { agendaScreen(index) }
                        }
                    }
                }
                if (plans.isEmpty() && due.isEmpty() && !stations) paragraph(getString(R.string.empty_items), rows)
            } else if (offset == 0 && plans.isEmpty()) paragraph(getString(R.string.empty_items), rows)
            offset += plans.size
            if (plans.size == 100) {
                val more = button(R.string.next_page, rows) {}
                more.setOnClickListener { rows.removeView(more); append() }
            }
        }
    }
    append()
}

internal fun MainActivity.activityEditor(existing: ActivityPlan?, contextTree: Tree? = null, selectedDate: LocalDate? = null, after: () -> Unit) {
    act {
        val trees = dao.search("%", false, null, null, null, true, 250, 0).toMutableList()
        existing?.treeId?.let { id ->
            if (trees.none { it.id == id }) dao.tree(id)?.let(trees::add)
        }
        val form = stack()
        val tree = choices(R.string.trees, listOf(getString(R.string.none)) + trees.map(Tree::name),
            trees.indexOfFirst { it.id == (existing?.treeId ?: contextTree?.id) } + 1, form)
        val type = choices(R.string.event_type, EventKind.entries.map { getString(it.label) }, existing?.kind?.ordinal ?: 0, form)
        val date = dateField(R.string.schedule_date, existing?.date ?: selectedDate?.toString() ?: today(), form)
        val title = input(R.string.activity_title, existing?.title, form)
        val repeat = input(R.string.repeat_days, existing?.repeatDays, form, DECIMAL)
        paragraph(getString(R.string.repeat_help), form)
        val notes = input(R.string.notes, existing?.notes, form, NOTES)
        formDialog(if (existing == null) R.string.agenda_add else R.string.edit, form) {
            val days = repeat.whole()
            require(days == null || days in 1..3650)
            require(title.value().length <= 500)
            val id = existing?.id ?: newId()
            val series = existing?.seriesId ?: id.takeIf { days != null }
            val kind = EventKind.entries[type.selectedItemPosition]
            require(kind != EventKind.CUSTOM || title.value().isNotBlank())
            val candidate = ActivityPlan(id = id, treeId = trees.getOrNull(tree.selectedItemPosition - 1)?.id,
                kind = kind, date = LocalDate.parse(date.value()).toString(), notes = notes.value(),
                title = title.value(), repeatDays = days, seriesId = series)
            dao.save(candidate)
            after()
            true
        }
    }
}

internal fun MainActivity.projectsScreen() {
    page(R.string.projects) { dashboard() }
    button(R.string.create_project, primary = true) { projectEditor(null) { projectsScreen() } }
    load {
        val projects = dao.projects()
        if (projects.isEmpty()) paragraph(getString(R.string.empty_items))
        projects.forEach { button(it.name) { projectDetails(it) } }
    }
}

private fun MainActivity.projectEditor(project: Project?, after: (Project) -> Unit) {
    val form = stack()
    val name = input(R.string.name, project?.name, form)
    val notes = input(R.string.description, project?.description, form, NOTES)
    val date = input(R.string.schedule_date, project?.start ?: today(), form)
    formDialog(if (project == null) R.string.create_project else R.string.edit, form) {
        require(name.value().isNotBlank())
        val record = Project(project?.id ?: newId(), name.value(), notes.value(), LocalDate.parse(date.value()).toString())
        dao.save(record)
        after(record)
        true
    }
}

internal fun MainActivity.projectDetails(project: Project) {
    page(R.string.project) { projectsScreen() }
    heading(project.name, size = 25f)
    paragraph(dates(project.start))
    if (project.description.isNotBlank()) paragraph(project.description)
    button(R.string.edit) { projectEditor(project) { projectDetails(it) } }
    button(R.string.export_report) {
        reportScreen(ReportSelection(ReportKind.PROJECT, project = project.id)) { projectDetails(project) }
    }
    button(R.string.journal) { journalScreen(project = project) { projectDetails(project) } }
    button(R.string.areas) { areasScreen(project) { projectDetails(project) } }
    button(R.string.photo_stations) { photoStationsScreen(projectId = project.id) { projectDetails(project) } }
    button(R.string.add_tree) { treeEditor(defaults = Tree(name = "", projectId = project.id), returnTo = { projectDetails(project) }) }
    scopedTrees(project = project.id) { projectDetails(project) }
}

internal fun MainActivity.areasScreen(project: Project? = null, returnTo: () -> Unit = { dashboard() }) {
    page(R.string.areas, returnTo)
    button(R.string.create_area, primary = true) { areaEditor(null, project) { areasScreen(project, returnTo) } }
    load {
        val areas = dao.areas().filter { project == null || it.projectId == project.id }
        if (areas.isEmpty()) paragraph(getString(R.string.empty_items))
        areas.forEach { area -> button(area.name) { areaDetails(area) { areasScreen(project, returnTo) } } }
    }
}

internal fun areaPoints(text: String): List<Point> = text.lineSequence().filter(String::isNotBlank).map { line ->
    val pair = line.split(',')
    require(pair.size == 2)
    Point(pair[0].trim().toDouble(), pair[1].trim().toDouble())
}.toList()

private fun MainActivity.areaEditor(area: PlantingArea?, selected: Project?, after: (PlantingArea) -> Unit) {
    act {
        val projects = dao.projects()
        val others = dao.areas()
        val excluded = mutableSetOf(area?.id)
        var next = excluded.size
        do {
            val previous = next
            others.filter { it.parentId != null && it.parentId in excluded }.mapTo(excluded, PlantingArea::id)
            next = excluded.size
        } while (previous != next)
        val possible = others.filter { it.id !in excluded }
        val form = stack()
        val name = input(R.string.name, area?.name, form)
        val project = choices(R.string.project, listOf(getString(R.string.none)) + projects.map(Project::name),
            projects.indexOfFirst { it.id == (area?.projectId ?: selected?.id) } + 1, form)
        val parent = choices(R.string.parent_area, listOf(getString(R.string.none)) + possible.map(PlantingArea::name),
            possible.indexOfFirst { it.id == area?.parentId } + 1, form)
        val geometry = input(R.string.area_geometry, area?.geometry, form, NOTES)
        val notes = input(R.string.notes, area?.notes, form, NOTES)
        formDialog(if (area == null) R.string.create_area else R.string.edit, form) {
            require(name.value().isNotBlank())
            val points = areaPoints(geometry.value())
            require(points.size == 0 || points.size == 1 || points.size in 3..1000)
            val record = PlantingArea(id = area?.id ?: newId(), name = name.value(),
                projectId = projects.getOrNull(project.selectedItemPosition - 1)?.id,
                parentId = possible.getOrNull(parent.selectedItemPosition - 1)?.id, geometry = geometry.value(), notes = notes.value())
            dao.save(record)
            after(record)
            true
        }
    }
}

internal fun MainActivity.areaDetails(area: PlantingArea, back: () -> Unit) {
    page(R.string.area, back)
    heading(area.name, size = 25f)
    if (area.notes.isNotBlank()) paragraph(area.notes)
    button(R.string.edit) { areaEditor(area, null) { areaDetails(it, back) } }
    button(R.string.export_report) {
        reportScreen(ReportSelection(ReportKind.AREA, area = area.id)) { areaDetails(area, back) }
    }
    button(R.string.create_batch) { batchEditor(area) { areaDetails(area, back) } }
    button(R.string.photos) { galleryScreen(areaId = area.id) { areaDetails(area, back) } }
    button(R.string.photo_stations) { photoStationsScreen(area.projectId, area.id) { areaDetails(area, back) } }
    button(R.string.journal) { journalScreen(area = area) { areaDetails(area, back) } }
    fun individual(batch: PlantingBatch?) {
        treeEditor(defaults = Tree(name = "", areaId = area.id, projectId = area.projectId,
            batchId = batch?.id, scientific = batch?.species.orEmpty(), date = batch?.date ?: today()),
            returnTo = { areaDetails(area, back) })
    }
    button(R.string.add_tree) { individual(null) }
    act {
        for (batch in dao.batches(area.id)) {
            button(resources.getQuantityString(R.plurals.batch_plants, batch.count, batch.count, batch.species)) {
                confirm(R.string.individualize, R.string.add_tree) { individual(batch) }
            }
            batch.survivors?.let { rowValue(R.string.survivor_estimate, count(it)) }
        }
    }
    scopedTrees(area = area.id) { areaDetails(area, back) }
}

private fun MainActivity.batchEditor(area: PlantingArea, after: () -> Unit) {
    val form = stack()
    val quantity = input(R.string.seedling_count, parent = form, mode = DECIMAL)
    val species = input(R.string.scientific, parent = form)
    val date = input(R.string.planted, today(), form)
    val survivors = input(R.string.survivor_estimate, parent = form, mode = DECIMAL)
    formDialog(R.string.create_batch, form) {
        val count = requireNotNull(quantity.whole())
        val estimate = survivors.whole()
        require(count in 1..Int.MAX_VALUE && (estimate == null || estimate in 0..count))
        val batch = PlantingBatch(areaId = area.id, count = count.toInt(), species = species.value(),
            date = LocalDate.parse(date.value()).toString(), survivors = estimate?.toInt())
        dao.save(batch)
        after()
        true
    }
}

private fun MainActivity.scopedTrees(project: String? = null, area: String? = null, back: () -> Unit) {
    val rows = stack()
    content.addView(rows)
    button(R.string.export) {
        act {
            val ids = mutableSetOf<String>()
            var offset = 0
            while (true) {
                val page = dao.search("%", false, null, project, area, false, 250, offset)
                page.mapTo(ids, Tree::id)
                if (page.size < 250) break
                offset += page.size
            }
            exportScreen(ids, back)
        }
    }
    var offset = 0
    fun append() {
        load {
            val trees = dao.search("%", false, null, project, area, false, 30, offset)
            for (tree in trees) treeRow(tree, rows) { treeDetails(tree.id, back) }
            offset += trees.size
            if (trees.size == 30) {
                val more = button(R.string.next_page, rows) {}
                more.setOnClickListener { rows.removeView(more); append() }
            }
        }
    }
    append()
}

internal fun MainActivity.speciesScreen() {
    page(R.string.species) { dashboard() }
    button(R.string.create_species, primary = true) { speciesEditor(null) }
    button(R.string.species_lookup) {
        val form = stack()
        val name = input(R.string.scientific, parent = form)
        paragraph(getString(R.string.species_lookup_prompt), form)
        formDialog(R.string.species_lookup, form, R.string.search_action) {
            val query = name.value()
            require(query.length in 2..120)
            require(settings.data.first()[networkDisabledPref] != true)
            val results = org.freeroots.app.field.GbifCatalog.suggest(query)
            if (results.isEmpty()) message(R.string.no_results)
            else com.google.android.material.dialog.MaterialAlertDialogBuilder(this@speciesScreen).setTitle(R.string.species_source)
                .setItems(results.map(Species::scientific).toTypedArray()) { _, index -> speciesEditor(results[index]) }
                .setNegativeButton(R.string.cancel, null).show()
            true
        }
    }
    val list = stack()
    content.addView(list)
    var offset = 0
    fun next() {
        load {
            val species = dao.catalog(offset)
            if (species.isEmpty() && offset == 0) paragraph(getString(R.string.empty_items), list)
            species.forEach { item ->
                button(if (item.common.isBlank()) item.scientific else getString(R.string.tree_summary, item.scientific, item.common), list) {
                    speciesEditor(item)
                }
            }
            offset += species.size
            if (species.size == 100) {
                val more = button(R.string.next_page, list) {}
                more.setOnClickListener { list.removeView(more); next() }
            }
        }
    }
    next()
}

private fun MainActivity.speciesEditor(existing: Species?) {
    val form = stack()
    val scientific = input(R.string.scientific, existing?.scientific, form)
    val common = input(R.string.common, existing?.common, form)
    val family = input(R.string.family, existing?.family, form)
    val genus = input(R.string.genus, existing?.genus, form)
    val origin = input(R.string.native_origin, existing?.origin, form)
    val synonyms = input(R.string.synonyms, existing?.synonyms, form)
    existing?.source?.let { paragraph(getString(R.string.species_source), form) }
    formDialog(if (existing == null) R.string.create_species else R.string.edit, form) {
        require(scientific.value().isNotBlank())
        val item = Species(existing?.id ?: newId(), scientific.value(), common.value(), family.value(),
            genus.value(), origin.value(), synonyms.value(), existing?.source)
        dao.save(item)
        speciesScreen()
        true
    }
}
