package org.freeroots.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.freeroots.app.R
import org.freeroots.app.data.AudioNote
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.Photo
import org.freeroots.app.data.PlantingArea
import org.freeroots.app.data.Project
import org.freeroots.app.data.Tree
import org.freeroots.app.data.today
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private enum class JournalMode(val label: Int) {
    TODAY(R.string.today), CALENDAR(R.string.calendar), TIMELINE(R.string.timeline),
    PENDING(R.string.pending), UPCOMING(R.string.upcoming)
}

private data class JournalFilters(
    val kind: EventKind? = null, val media: Int = 0, val query: String = "",
    val from: String = "", val until: String = ""
)

internal fun MainActivity.journalScreen(
    tree: Tree? = null, area: PlantingArea? = null, project: Project? = null,
    returnTo: () -> Unit = { openTab(R.string.home) }
) {
    val scope = JournalScope(tree, area, project)
    val mode = if (tree == null && area == null && project == null) JournalMode.CALENDAR else JournalMode.TIMELINE
    renderJournal(scope, mode, LocalDate.now(), JournalFilters(), returnTo)
}

internal fun MainActivity.openJournalCalendar(date: LocalDate) =
    renderJournal(JournalScope(), JournalMode.CALENDAR, date, JournalFilters()) { openTab(R.string.home) }

private fun MainActivity.renderJournal(
    scope: JournalScope, mode: JournalMode, selected: LocalDate, filters: JournalFilters, back: () -> Unit
) {
    val root = currentTab == R.string.journal && scope.isGlobal
    page(R.string.journal, if (root) null else back)
    quickScope = scope.copy(date = selected.takeIf { mode == JournalMode.CALENDAR })
    listOfNotNull(scope.tree?.name, scope.area?.name, scope.project?.name).firstOrNull()?.let { heading(it, size = 23f) }
    fun redraw(newScope: JournalScope = scope, newMode: JournalMode = mode, date: LocalDate = selected,
        newFilters: JournalFilters = filters) = renderJournal(newScope, newMode, date, newFilters, back)
    journalNavigation(mode) { redraw(newMode = it) }
    if (mode == JournalMode.CALENDAR) {
        button(R.string.quick_note, primary = true) {
            eventEditor(scope.tree, EventKind.NOTE, scope.area, project = scope.project, selectedDate = selected) { redraw() }
        }
        calendarGrid(scope, selected, filters) { date -> redraw(date = date) }
    } else {
        button(R.string.quick_note, primary = true) {
            eventEditor(scope.tree, EventKind.NOTE, scope.area, project = scope.project) { redraw() }
        }
    }
    if (mode == JournalMode.TIMELINE || mode == JournalMode.CALENDAR) {
        journalFilterPanel(scope, filters, { redraw(newScope = it) }, { redraw(newFilters = it) })
    }
    if (mode == JournalMode.TIMELINE) {
        journalTimeline(scope, filters) { redraw() }
    } else if (mode == JournalMode.PENDING || mode == JournalMode.UPCOMING) {
        val today = LocalDate.now()
        val from = if (mode == JournalMode.UPCOMING) today.plusDays(1) else null
        val until = if (mode == JournalMode.PENDING) today else null
        showScheduled(scope, filters.kind, from, until) { redraw() }
    } else {
        val date = if (mode == JournalMode.TODAY) LocalDate.now() else selected
        heading(dates(date.toString()), size = 21f)
        subheading(R.string.recorded)
        val rows = stack()
        content.addView(rows)
        showJournalEvents(rows, scope, filters, date, date.plusDays(1)) { redraw() }
        subheading(R.string.planned)
        showScheduled(scope, filters.kind, date, date) { redraw() }
    }
}

private fun MainActivity.journalNavigation(mode: JournalMode, select: (JournalMode) -> Unit) {
    val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    content.addView(tabs)
    listOf(JournalMode.CALENDAR to R.string.calendar, JournalMode.TIMELINE to R.string.field_history).forEach { (tab, label) ->
        button(label, tabs, primary = mode == tab) { select(tab) }
            .layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(3), dp(4), dp(3), dp(4)) }
    }
    if (mode != JournalMode.CALENDAR && mode != JournalMode.TIMELINE) {
        paragraph(getString(mode.label))
    }
    expandSection(R.string.planned) { options ->
        button(R.string.today, options) { select(JournalMode.TODAY) }
        button(R.string.pending, options) { select(JournalMode.PENDING) }
        button(R.string.upcoming, options) { select(JournalMode.UPCOMING) }
    }
}

private fun MainActivity.journalFilterPanel(
    scope: JournalScope, filters: JournalFilters, changeScope: (JournalScope) -> Unit, applyFilters: (JournalFilters) -> Unit
) {
        expandSection(R.string.filters) { panel ->
            val kind = choices(R.string.event_type, listOf(getString(R.string.all)) + EventKind.entries.map { getString(it.label) },
                filters.kind?.ordinal?.plus(1) ?: 0, panel)
            val media = choices(R.string.media_filter, listOf(R.string.all, R.string.with_photos, R.string.with_audio, R.string.any_media)
                .map(::getString), filters.media, panel)
            val from = dateField(R.string.date_label, filters.from, panel, true)
            val until = dateField(R.string.date_label, filters.until, panel, true)
            if (scope.tree == null && scope.area == null && scope.project == null) {
                button(R.string.related_record, panel) { chooseJournalScope(scope) { changeScope(it) } }
            } else button(R.string.clear_scope, panel) { changeScope(JournalScope()) }
            button(R.string.apply_filters, panel) {
                if (from.value().isNotBlank() && until.value().isNotBlank() && from.value() > until.value()) {
                    message(R.string.invalid_input)
                } else applyFilters(filters.copy(kind = EventKind.entries.getOrNull(kind.selectedItemPosition - 1),
                    media = media.selectedItemPosition, from = from.value(), until = until.value()))
            }
        }
}

private fun MainActivity.journalTimeline(scope: JournalScope, filters: JournalFilters, back: () -> Unit) {
    val query = input(R.string.journal_search, filters.query)
    val rows = stack()
    content.addView(rows)
    var searchJob: Job? = null
    var resultsJob: Job? = null
    fun refresh(text: String) {
        resultsJob?.cancel()
        rows.removeAllViews()
        resultsJob = showJournalEvents(rows, scope, filters.copy(query = text), null, null, back)
    }
    query.doAfterTextChanged {
        searchJob?.cancel()
        val text = it.toString()
        searchJob = lifecycleScope.launch { delay(250); refresh(text) }
    }
    screenCleanup = { searchJob?.cancel(); resultsJob?.cancel() }
    refresh(filters.query)
    button(R.string.drafts) { draftList(back) }
}

private fun MainActivity.calendarGrid(
    scope: JournalScope, selected: LocalDate, filters: JournalFilters, select: (LocalDate) -> Unit
) {
    val month = YearMonth.from(selected)
    val locale = resources.configuration.locales[0]
    val title = month.format(DateTimeFormatter.ofPattern("LLLL uuuu", locale))
    heading(title, size = 23f)
    val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    content.addView(controls)
    fun control(label: Int, date: LocalDate) {
        button(label, controls) { select(date) }.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    }
    control(R.string.previous_month, selected.minusMonths(1))
    control(R.string.go_today, LocalDate.now())
    control(R.string.next_month, selected.plusMonths(1))
    val start = month.atDay(1)
    val cells = calendarCells(month, selected, select)
    val recorded = mutableMapOf<String, Int>()
    val planned = mutableMapOf<String, Int>()
    load {
        val zone = ZoneId.systemDefault()
        val from = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = month.plusMonths(1).atDay(1)
        val until = end.atStartOfDay(zone).toInstant().toEpochMilli()
        dao.journalDays(from, until, scope.tree?.id, scope.area?.id, scope.project?.id, filters.kind).forEach {
            recorded[it.day] = (recorded[it.day] ?: 0) + it.count
        }
        dao.scheduleDays(start.toString(), end.toString(), scope.tree?.id, scope.area?.id, scope.project?.id, filters.kind).forEach {
            planned[it.day] = (planned[it.day] ?: 0) + it.count
        }
        for ((date, view) in cells) {
            val key = date.toString()
            val done = recorded[key] ?: 0
            val due = planned[key] ?: 0
            val marks = (if (done > 0) " •" else "") + (if (due > 0) if (date < LocalDate.now()) " !" else " ○" else "")
            view.text = date.dayOfMonth.toString() + marks
            view.contentDescription = listOf(dates(key), getString(R.string.recorded) + " " + count(done),
                getString(if (date < LocalDate.now()) R.string.overdue else R.string.planned) + " " + count(due)).joinToString(", ")
        }
    }
}

private fun MainActivity.calendarCells(
    month: YearMonth, selected: LocalDate, select: (LocalDate) -> Unit
): Map<LocalDate, android.widget.TextView> {
    val locale = resources.configuration.locales[0]
    val cells = mutableMapOf<LocalDate, android.widget.TextView>()
    val firstDay = WeekFields.of(locale).firstDayOfWeek
    val start = month.atDay(1)
    val offset = (start.dayOfWeek.value - firstDay.value + 7) % 7
    val grid = fieldCard()
    grid.setPadding(dp(4), dp(8), dp(4), dp(8))
    fun row() = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; grid.addView(this) }
    fun cell(parent: LinearLayout, text: String): android.widget.TextView = android.widget.TextView(this).apply {
        this.text = text
        gravity = android.view.Gravity.CENTER
        textSize = 14f
        minHeight = dp(44)
        setTextColor(getColor(R.color.ink))
        parent.addView(this, LinearLayout.LayoutParams(0, -2, 1f))
    }
    val labels = row()
    for (i in 0..6) {
        val day = DayOfWeek.of((firstDay.value - 1 + i) % 7 + 1)
        cell(labels, day.getDisplayName(TextStyle.SHORT, locale))
    }
    var line = row()
    val total = ((offset + month.lengthOfMonth() + 6) / 7) * 7
    for (i in 0 until total) {
        if (i > 0 && i % 7 == 0) line = row()
        val day = i - offset + 1
        if (day !in 1..month.lengthOfMonth()) cell(line, "")
        else {
            val date = month.atDay(day)
            val view = cell(line, day.toString())
            view.isSelected = date == selected
            view.background = surface(if (date == selected) R.color.accent else R.color.card, 10, date == LocalDate.now())
            if (date == selected) view.setTextColor(getColor(R.color.on_accent))
            view.isFocusable = true
            view.setOnClickListener { select(date) }
            cells[date] = view
        }
    }
    return cells
}

private fun MainActivity.showJournalEvents(
    rows: LinearLayout, scope: JournalScope, filters: JournalFilters, start: LocalDate?, end: LocalDate?, back: () -> Unit
): Job {
    fun append(offset: Int): Job = load {
            val zone = ZoneId.systemDefault()
            val from = start ?: filters.from.takeIf(String::isNotBlank)?.let(LocalDate::parse)
            val until = end ?: filters.until.takeIf(String::isNotBlank)?.let { LocalDate.parse(it).plusDays(1) }
            val escaped = filters.query.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            val entries = dao.journalEvents(scope.tree?.id, scope.area?.id, scope.project?.id, filters.kind,
                from?.atStartOfDay(zone)?.toInstant()?.toEpochMilli(), until?.atStartOfDay(zone)?.toInstant()?.toEpochMilli(),
                "%$escaped%", filters.media, offset)
            if (entries.isEmpty() && offset == 0) paragraph(getString(R.string.empty_items), rows)
            journalEventRows(entries, rows, back)
            if (entries.size == 50) {
                val next = button(R.string.next_page, rows) {}
                next.setOnClickListener { rows.removeView(next); append(offset + entries.size) }
            }
        }
    return append(0)
}

private suspend fun MainActivity.journalEventRows(entries: List<CareEvent>, rows: LinearLayout, back: () -> Unit) {
    val zone = ZoneId.systemDefault()
    val media = dao.journalMedia(entries)
    val trees = entries.mapNotNull(CareEvent::treeId).distinct().takeIf { it.isNotEmpty() }
        ?.let { dao.treesByIds(it).associateBy(Tree::id) }.orEmpty()
    val areas = entries.mapNotNull(CareEvent::areaId).distinct().takeIf { it.isNotEmpty() }
        ?.let { dao.areasByIds(it).associateBy(PlantingArea::id) }.orEmpty()
    val projects = entries.mapNotNull(CareEvent::projectId).distinct().takeIf { it.isNotEmpty() }
        ?.let { dao.projectsByIds(it).associateBy(Project::id) }.orEmpty()
    var lastDay: LocalDate? = null
    for (entry in entries) {
        val instant = Instant.ofEpochMilli(entry.timestamp).atZone(zone)
        val day = instant.toLocalDate()
        if (day != lastDay) { heading(dates(day.toString()), rows, 19f); lastDay = day }
        val related = trees[entry.treeId]?.name ?: areas[entry.areaId]?.name ?: projects[entry.projectId]?.name
        journalEventRow(entry, related, media.photo(entry.id), media.hasAudio(entry.id), rows, back)
    }
}

private suspend fun MainActivity.journalEventRow(
    entry: CareEvent, related: String?, photo: Photo?, hasAudio: Boolean, rows: LinearLayout, back: () -> Unit
) {
    val instant = Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault())
    val clock = instant.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(resources.configuration.locales[0]))
    val label = listOfNotNull(entry.kind.icon() + " " + getString(entry.kind.label), clock, related).joinToString(" · ")
    button(label, rows) { journalEntryMenu(entry, back) }
    if (entry.title.isNotBlank()) paragraph(entry.title, rows, bold = true)
    if (entry.notes.isNotBlank()) paragraph(entry.notes, rows)
    entry.amount?.let { value ->
        val unit = if (entry.kind == EventKind.WATERING) units().volume else null
        val amount = unit?.measure?.fromBase(value) ?: value
        paragraph(getString(R.string.stat_line, unit?.let { labelUnit(R.string.water_label, it) }
            ?: entry.amountUnit ?: getString(R.string.amount), count(amount)), rows)
    }
    listOf(R.string.height_label to entry.heightCm, R.string.diameter_label to entry.diameterCm).forEach { (labelId, value) ->
        value?.let { paragraph(getString(R.string.stat_line, labelUnit(labelId, units().height),
            count(units().height.measure.fromBase(it))), rows) }
    }
    photo?.let { photo ->
        val image = ImageView(this).apply { contentDescription = getString(R.string.photo) }
        rows.addView(image, LinearLayout.LayoutParams(-1, dp(80)))
        image.setImageBitmap(withContext(Dispatchers.IO) { BitmapFactory.decodeFile(photoFiles.thumbnail(photo.id).path) })
    }
    if (hasAudio) paragraph("◉ " + getString(R.string.audio), rows)
}

private fun EventKind.icon(): String = when (this) {
    EventKind.WATERING, EventKind.RAIN -> "💧"
    EventKind.PLANTING, EventKind.REPLANTING, EventKind.GERMINATION -> "🌱"
    EventKind.MEASUREMENT -> "↕"
    EventKind.PHOTO -> "📷"
    EventKind.NOTE -> "✎"
    EventKind.FLOWERING, EventKind.FRUITING -> "✿"
    EventKind.INSPECTION -> "✓"
    else -> "•"
}

private fun MainActivity.showScheduled(
    scope: JournalScope, kind: EventKind?, from: LocalDate?, until: LocalDate?, back: () -> Unit
) {
    val rows = stack()
    content.addView(rows)
    val exclusive = until?.plusDays(1)?.toString()
    fun plans(offset: Int) {
        load {
            val page = dao.plannedRange(from?.toString(), exclusive, scope.tree?.id, scope.area?.id, scope.project?.id, kind, offset)
            page.forEach { plan ->
                val label = getString(plan.kind.label) + " · " + dates(plan.date) +
                    if (plan.date < today()) " · " + getString(R.string.overdue) else ""
                button(label, rows) {
                    act {
                        val tree = plan.treeId?.let { dao.tree(it) }
                        eventEditor(tree, plan.kind, plan = plan) { back() }
                    }
                }
            }
            if (page.size == 100) {
                val more = button(R.string.next_page, rows) {}
                more.setOnClickListener { rows.removeView(more); plans(offset + page.size) }
            }
        }
    }
    plans(0)
    scheduledTreePage(rows, scope, kind, from?.toString(), exclusive, back, 0)
    scheduledGroups(rows, scope, kind, from?.toString(), until?.toString(), back)
}

private fun MainActivity.scheduledTreePage(
    rows: LinearLayout, scope: JournalScope, kind: EventKind?, from: String?, until: String?, back: () -> Unit, offset: Int
) {
    load {
        val trees = dao.scheduledRange(from, until, scope.tree?.id, scope.area?.id, scope.project?.id, kind, offset)
        trees.forEach { tree ->
            scheduledTreeItem(rows, tree, tree.nextWater, EventKind.WATERING, kind, from, until, back)
            scheduledTreeItem(rows, tree, tree.maintenance, EventKind.INSPECTION, kind, from, until, back)
        }
        if (trees.size == 100) {
            val more = button(R.string.next_page, rows) {}
            more.setOnClickListener {
                rows.removeView(more)
                scheduledTreePage(rows, scope, kind, from, until, back, offset + trees.size)
            }
        }
    }
}

private fun MainActivity.scheduledTreeItem(
    rows: LinearLayout, tree: Tree, date: String?, activity: EventKind, kind: EventKind?,
    from: String?, until: String?, back: () -> Unit
) {
    if (date == null || !inRange(date, from, until)) return
    if (kind != null && kind != activity) return
    if (activity == EventKind.WATERING && tree.waterSuspendedUntil != null && date < tree.waterSuspendedUntil) return
    val label = tree.name + " · " + getString(activity.label) + " · " + dates(date) +
        if (date < today()) " · " + getString(R.string.overdue) else ""
    button(label, rows) {
        eventEditor(tree, activity, clearMaintenance = activity == EventKind.INSPECTION) { back() }
    }
}

private fun MainActivity.scheduledGroups(
    rows: LinearLayout, scope: JournalScope, kind: EventKind?, from: String?, until: String?, back: () -> Unit
) {
    if (!scope.isGlobal || kind != null && kind != EventKind.WATERING) return
    load {
        dao.groupsInRange(from, until).forEach { group ->
            button(group.name + " · " + dates(requireNotNull(group.nextWater)), rows) { treeGroupDetails(group.id, back) }
        }
    }
}

private fun inRange(date: String, from: String?, until: String?) =
    (from == null || date >= from) && (until == null || date < until)

private fun MainActivity.journalEntryMenu(entry: CareEvent, back: () -> Unit) {
    val labels = listOf(R.string.related_record, R.string.correct, R.string.history, R.string.attachments, R.string.share)
    MaterialAlertDialogBuilder(this).setTitle(entry.kind.label).setItems(labels.map(::getString).toTypedArray()) { _, index ->
        when (index) {
            0 -> journalEntryDetails(entry, back)
            1 -> act {
                val tree = entry.treeId?.let { dao.tree(it) }
                eventEditor(tree, correction = entry) { back() }
            }
            2 -> correctionHistory(entry)
            3 -> MaterialAlertDialogBuilder(this).setTitle(R.string.attachments)
                .setItems(arrayOf(getString(R.string.photos), getString(R.string.audio))) { _, media ->
                    openJournalMedia(entry, media == 0, back)
                }.show()
            4 -> startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, listOf(getString(entry.kind.label), datetime(entry.timestamp), entry.title, entry.notes)
                    .filter(String::isNotBlank).joinToString("\n"))
            }, getString(R.string.share)))
        }
    }.setNegativeButton(R.string.cancel, null).show()
}

private fun MainActivity.journalEntryDetails(entry: CareEvent, back: () -> Unit) {
    page(entry.kind.label, back)
    paragraph(datetime(entry.timestamp))
    if (entry.title.isNotBlank()) heading(entry.title)
    if (entry.notes.isNotBlank()) paragraph(entry.notes)
    entry.treeId?.let { id -> button(R.string.trees) { treeDetails(id) { journalEntryDetails(entry, back) } } }
    entry.areaId?.let { id -> button(R.string.area) { act { dao.area(id)?.let { areaDetails(it) { journalEntryDetails(entry, back) } } } } }
    entry.projectId?.let { id -> button(R.string.project) {
        act { dao.projectsByIds(listOf(id)).firstOrNull()?.let { projectDetails(it) } }
    } }
    button(R.string.history) { correctionHistory(entry) }
    button(R.string.photos) { openJournalMedia(entry, true) { journalEntryDetails(entry, back) } }
    button(R.string.audio) { openJournalMedia(entry, false) { journalEntryDetails(entry, back) } }
}

private fun MainActivity.correctionHistory(entry: CareEvent) {
    act {
        val history = mutableListOf<CareEvent>()
        val seen = mutableSetOf<String>()
        var current: CareEvent? = entry
        while (current != null && seen.add(current.id)) {
            history.add(current)
            current = current.corrects?.let { dao.event(it) }
        }
        val body = stack()
        history.forEach { paragraph(datetime(it.timestamp) + "\n" + it.notes, body) }
        MaterialAlertDialogBuilder(this).setTitle(R.string.history).setView(body).setPositiveButton(R.string.close, null).show()
    }
}

private fun MainActivity.chooseJournalScope(scope: JournalScope, after: (JournalScope) -> Unit) {
    val options = listOf(R.string.none, R.string.trees, R.string.area, R.string.project)
    MaterialAlertDialogBuilder(this).setTitle(R.string.related_record).setItems(options.map(::getString).toTypedArray()) { _, index ->
        when (index) {
            0 -> after(JournalScope())
            1 -> treePicker { after(if (it == null) scope else JournalScope(tree = it)) }
            2 -> act {
                val areas = dao.areas()
                MaterialAlertDialogBuilder(this).setTitle(R.string.area).setItems(areas.map(PlantingArea::name).toTypedArray()) { _, i ->
                    after(JournalScope(area = areas[i]))
                }.setNegativeButton(R.string.cancel, null).show()
            }
            3 -> act {
                val projects = dao.projects()
                MaterialAlertDialogBuilder(this).setTitle(R.string.project).setItems(projects.map(Project::name).toTypedArray()) { _, i ->
                    after(JournalScope(project = projects[i]))
                }.setNegativeButton(R.string.cancel, null).show()
            }
        }
    }.setNegativeButton(R.string.cancel, null).show()
}

private fun MainActivity.draftList(back: () -> Unit) {
    page(R.string.drafts, back)
    act {
        drafts.recover()
        val items = drafts.list()
        if (items.isEmpty()) paragraph(getString(R.string.empty_items))
        for (draft in items) {
            button(draft.notes.take(60).ifBlank { getString(draft.kind.label) } + " · " + datetime(draft.timestamp)) {
                resumeJournalDraft(draft.id) { draftList(back) }
            }
        }
    }
}
