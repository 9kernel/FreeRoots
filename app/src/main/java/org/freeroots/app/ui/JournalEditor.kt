package org.freeroots.app.ui

import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.AdapterView
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.core.widget.doAfterTextChanged
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.freeroots.app.R
import org.freeroots.app.data.ActivityPlan
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.EventKind
import org.freeroots.app.data.Health
import org.freeroots.app.data.PlantingArea
import org.freeroots.app.data.Project
import org.freeroots.app.data.Tree
import org.freeroots.app.storage.AttachmentKind
import org.freeroots.app.storage.DraftAttachment
import org.freeroots.app.storage.JournalDraft
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

internal fun MainActivity.eventEditor(
    tree: Tree? = null, kind: EventKind = EventKind.NOTE, area: PlantingArea? = null,
    correction: CareEvent? = null, plan: ActivityPlan? = null, clearMaintenance: Boolean = false,
    project: Project? = null, selectedDate: LocalDate? = null, after: () -> Unit
) {
    val selected = correction?.kind ?: plan?.kind ?: kind
    val unit = units()
    val draft = initialJournalDraft(selected, unit, tree, area, project, correction, plan, clearMaintenance, selectedDate)
    act {
        drafts.recover()
        val suggestWater = selected == EventKind.WATERING && correction == null && draft.water.isBlank()
        val suggested = if (suggestWater && tree != null) {
            unit.volume.display(dao.latestWaterAmount(tree.id)).orEmpty()
        } else draft.water
        renderJournalEditor(draft.copy(water = suggested), after)
    }
}

private fun initialJournalDraft(
    kind: EventKind, unit: UnitSystem, tree: Tree?, area: PlantingArea?, project: Project?,
    correction: CareEvent?, plan: ActivityPlan?, clearMaintenance: Boolean, selectedDate: LocalDate?
): JournalDraft {
    val date = selectedDate?.atTime(LocalTime.now())?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
    val base = JournalDraft(kind = kind, timestamp = correction?.timestamp ?: date ?: System.currentTimeMillis(),
        treeId = correction?.treeId ?: tree?.id,
        areaId = if (correction != null) correction.areaId else area?.id ?: tree?.areaId,
        projectId = if (correction != null) correction.projectId else project?.id ?: tree?.projectId ?: area?.projectId,
        corrects = correction?.id, planId = plan?.id ?: correction?.planId, groupId = correction?.groupId,
        clearMaintenance = clearMaintenance, units = unit.name)
    return base.withSourceValues(unit, tree, correction, plan)
}

private fun JournalDraft.withSourceValues(unit: UnitSystem, tree: Tree?, correction: CareEvent?, plan: ActivityPlan?): JournalDraft {
    return copy(notes = correction?.notes ?: plan?.notes.orEmpty(), title = correction?.title ?: plan?.title.orEmpty(),
        latitude = correction?.latitude, longitude = correction?.longitude,
        water = if (kind == EventKind.WATERING) unit.volume.display(correction?.amount ?: tree?.litres).orEmpty() else "",
        amount = if (kind != EventKind.WATERING) correction?.amount?.toString().orEmpty() else "",
        amountUnit = correction?.amountUnit.orEmpty(), height = unit.height.display(correction?.heightCm).orEmpty(),
        diameter = unit.height.display(correction?.diameterCm).orEmpty(), duration = correction?.durationMinutes?.toString().orEmpty())
}

internal fun MainActivity.resumeJournalDraft(id: String, after: () -> Unit) {
    act {
        drafts.recover()
        drafts.load(id)?.let { renderJournalEditor(it, after) } ?: after()
    }
}

internal fun MainActivity.expandSection(label: Int, parent: LinearLayout = content, build: (LinearLayout) -> Unit): LinearLayout {
    val body = stack().apply { visibility = View.GONE }
    val toggle = button(label, parent) {}
    parent.addView(body)
    toggle.setOnClickListener {
        body.visibility = if (body.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        toggle.isSelected = body.visibility == View.VISIBLE
    }
    build(body)
    return body
}

private fun MainActivity.renderJournalEditor(initial: JournalDraft, after: () -> Unit) {
    page(if (initial.corrects != null) R.string.correct else initial.kind.label) { after() }
    binding.quickAction.visibility = View.GONE
    activeDraftId = initial.id
    var draft = initial
    fun update(next: JournalDraft) {
        draft = next
        drafts.save(next)
    }
    update(draft)
    draftRefresh = { drafts.load(initial.id)?.let { renderJournalEditor(it, after) } }

    val unit = UnitSystem.entries.firstOrNull { it.name == draft.units } ?: units()
    val note = input(R.string.notes, draft.notes, mode = NOTES)
    note.doAfterTextChanged { update(draft.copy(notes = it.toString())) }
    val fields = stack()
    content.addView(fields)
    val title = input(R.string.activity_title, draft.title, fields)
    title.doAfterTextChanged { update(draft.copy(title = it.toString())) }
    val waterControls = waterEditor(draft.water, unit, fields) { update(draft.copy(water = it)) }
    val waterFields = waterControls.view
    val unknown = waterControls.unknown
    val water = waterControls.water

    val measureFields = stack()
    fields.addView(measureFields)
    val height = input(R.string.height, draft.height, measureFields, DECIMAL, labelUnit(R.string.height_label, unit.height))
    val diameter = input(R.string.diameter, draft.diameter, measureFields, DECIMAL, labelUnit(R.string.diameter_label, unit.height))
    height.doAfterTextChanged { update(draft.copy(height = it.toString())) }
    diameter.doAfterTextChanged { update(draft.copy(diameter = it.toString())) }
    val materialFields = stack()
    fields.addView(materialFields)
    val material = input(R.string.material, draft.title, materialFields)
    val amount = input(R.string.amount, draft.amount, materialFields, DECIMAL)
    val amountUnit = input(R.string.quantity_unit, draft.amountUnit, materialFields)
    material.doAfterTextChanged { update(draft.copy(title = it.toString())) }
    amount.doAfterTextChanged { update(draft.copy(amount = it.toString())) }
    amountUnit.doAfterTextChanged { update(draft.copy(amountUnit = it.toString())) }
    val health = choices(R.string.health, listOf(getString(R.string.none)) + Health.entries.map { getString(it.label) },
        Health.entries.indexOfFirst { it.name == draft.health } + 1, fields)
    health.onItemSelectedListener = selectionListener { index ->
        update(draft.copy(health = Health.entries.getOrNull(index - 1)?.name.orEmpty()))
    }
    var widgets: JournalWidgets? = null
    val advanced = expandSection(R.string.details) { body ->
        val type = choices(R.string.event_type, EventKind.entries.map { getString(it.label) }, draft.kind.ordinal, body)
        if (draft.planId != null) type.isEnabled = false
        type.onItemSelectedListener = selectionListener { index ->
            update(draft.copy(kind = EventKind.entries[index]))
            widgets?.render(draft)
        }
    }
    val dateTime = DateTimeField(this, draft.timestamp, advanced)
    dateTime.onChange { update(draft.copy(timestamp = it)) }
    journalLocation(advanced, { draft }) { latitude, longitude ->
        update(draft.copy(latitude = latitude, longitude = longitude))
    }
    val duration = input(R.string.care_duration, draft.duration, advanced, DECIMAL)
    duration.doAfterTextChanged { update(draft.copy(duration = it.toString())) }
    val related = button(R.string.related_record, advanced) {
        if (draft.corrects == null && draft.planId == null) chooseDraftLink(draft) { next ->
            update(next)
            renderJournalEditor(next, after)
        }
    }
    related.isEnabled = draft.corrects == null && draft.planId == null
    val media = draftMedia({ draft }, ::update, after)
    val controls = JournalWidgets(title, material, waterFields, measureFields, materialFields, health, duration, media)
    widgets = controls
    controls.render(draft)
    val values = JournalValues(unit, unknown, water, amount, height, diameter, duration)
    val actions = binding.primaryActions
    actions.visibility = View.VISIBLE
    var saving = false
    val save = button(R.string.save, actions, primary = true) {
        if (!saving) {
            if (draft.missingContent()) {
                message(R.string.no_note_content)
            } else {
                saving = true
                act {
                    try {
                        saveJournalDraft(draft, values)
                        message(R.string.record_saved)
                        after()
                    } finally { saving = false }
                }
            }
        }
    }
    save.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    button(R.string.discard_draft, actions) {
        confirm(R.string.discard_draft_confirm, R.string.discard_draft) {
            act { drafts.discard(draft); after() }
        }
    }.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
}

private data class JournalWidgets(
    val title: EditText, val material: EditText, val water: View, val measurements: View,
    val fertilizer: View, val health: View, val duration: View, val media: View
) {
    fun render(draft: JournalDraft) {
        val kind = draft.kind
        if (kind == EventKind.CUSTOM && title.value() != draft.title) title.setText(draft.title)
        if (kind == EventKind.FERTILIZING && material.value() != draft.title) material.setText(draft.title)
        title.showWhen(kind == EventKind.CUSTOM)
        water.showWhen(kind == EventKind.WATERING)
        measurements.showWhen(kind == EventKind.MEASUREMENT)
        fertilizer.showWhen(kind == EventKind.FERTILIZING)
        health.showWhen(kind == EventKind.INSPECTION)
        duration.showWhen(kind in setOf(EventKind.PRUNING, EventKind.CUSTOM))
        media.showWhen(kind in mediaKinds || draft.attachments.isNotEmpty())
    }

    private fun View.showWhen(condition: Boolean) {
        visibility = if (condition) View.VISIBLE else View.GONE
    }

    companion object {
        private val mediaKinds = setOf(EventKind.NOTE, EventKind.PHOTO, EventKind.MEASUREMENT, EventKind.INSPECTION,
            EventKind.PRUNING, EventKind.FLOWERING, EventKind.FRUITING, EventKind.CUSTOM)
    }
}

private data class JournalValues(
    val unit: UnitSystem, val unknown: android.widget.CheckBox, val water: EditText, val amount: EditText,
    val height: EditText, val diameter: EditText, val duration: EditText
) {
    fun event(draft: JournalDraft): CareEvent {
        val measurement = draft.kind == EventKind.MEASUREMENT
        val fertilizer = draft.kind == EventKind.FERTILIZING
        val amountValue = when (draft.kind) {
            EventKind.WATERING -> if (unknown.isChecked) null else unit.volume.read(water.decimal())
            EventKind.FERTILIZING -> amount.decimal()
            else -> null
        }
        return CareEvent(id = draft.id, treeId = draft.treeId, areaId = draft.areaId, projectId = draft.projectId,
            planId = draft.planId, groupId = draft.groupId, kind = draft.kind, timestamp = draft.timestamp,
            latitude = draft.latitude, longitude = draft.longitude,
            notes = draft.notes.trim(), title = draft.title.trim().takeIf { fertilizer || draft.kind == EventKind.CUSTOM }.orEmpty(),
            amount = amountValue, amountUnit = draft.amountUnit.takeIf { fertilizer && it.isNotBlank() },
            heightCm = if (measurement) unit.height.read(height.decimal()) else null,
            diameterCm = if (measurement) unit.height.read(diameter.decimal()) else null,
            durationMinutes = if (draft.kind in setOf(EventKind.PRUNING, EventKind.CUSTOM)) duration.decimal() else null,
            corrects = draft.corrects)
    }
}

private fun MainActivity.journalLocation(
    parent: LinearLayout, current: () -> JournalDraft, update: (Double?, Double?) -> Unit
) {
    fun label(): String {
        val draft = current()
        val lat = draft.latitude ?: return getString(R.string.no_position)
        val lon = draft.longitude ?: return getString(R.string.no_position)
        return getString(R.string.coordinates, coordinate(lat), coordinate(lon))
    }
    val status = paragraph(label(), parent)
    fun set(lat: Double?, lon: Double?) {
        update(lat, lon)
        status.text = label()
    }
    button(R.string.choose_point, parent) {
        val labels = listOf(R.string.gps, R.string.choose_point, R.string.none)
        MaterialAlertDialogBuilder(this).setTitle(R.string.choose_point).setItems(labels.map(::getString).toTypedArray()) { _, index ->
            when (index) {
                0 -> locate { set(it.latitude, it.longitude) }
                1 -> pickPoint(current().latitude?.let { lat -> current().longitude?.let { lon -> org.freeroots.core.Point(lat, lon) } }) { point, _ ->
                    set(point.latitude, point.longitude)
                }
                2 -> set(null, null)
            }
        }.setNegativeButton(R.string.cancel, null).show()
    }
}

private suspend fun MainActivity.saveJournalDraft(draft: JournalDraft, values: JournalValues) {
    val health = when (draft.kind) {
        EventKind.INSPECTION -> Health.entries.firstOrNull { it.name == draft.health }
        EventKind.DEATH -> Health.DEAD
        EventKind.REMOVAL -> Health.REMOVED
        else -> null
    }
    val plan = draft.planId?.let { requireNotNull(dao.plan(it)) }
    drafts.commit(draft, values.event(draft), health, plan, draft.clearMaintenance)
}

private data class WaterControls(
    val view: LinearLayout, val unknown: android.widget.CheckBox, val water: android.widget.EditText
)

private fun MainActivity.waterEditor(
    initial: String, unit: UnitSystem, parent: LinearLayout, update: (String) -> Unit
): WaterControls {
    val waterFields = stack()
    parent.addView(waterFields)
    val unknown = check(R.string.unknown_amount, initial.isBlank(), waterFields)
    val water = input(R.string.amount, initial, waterFields, DECIMAL, labelUnit(R.string.water_label, unit.volume))
    val quick = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    waterFields.addView(quick)
    fun setWater(value: String) {
        if (unknown.isChecked) unknown.isChecked = false
        water.setText(value)
    }
    val values = quickWaterAmounts()
    values.forEach { litres ->
        val value = requireNotNull(unit.volume.display(litres))
        button(value, quick) { setWater(value) }.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    }
    val steps = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
    waterFields.addView(steps)
    fun step(delta: Double) {
        val value = (water.decimal() ?: 0.0) + delta
        val shown = java.math.BigDecimal.valueOf(value.coerceAtLeast(0.0)).stripTrailingZeros().toPlainString()
        setWater(shown)
    }
    button(R.string.decrease, steps) { step(-1.0) }.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    button(R.string.increase, steps) { step(1.0) }.layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
    fun waterEnabled() {
        water.isEnabled = !unknown.isChecked
        quick.visibility = View.VISIBLE
        steps.visibility = if (unknown.isChecked) View.GONE else View.VISIBLE
    }
    waterEnabled()
    unknown.setOnCheckedChangeListener { _, checked ->
        if (checked) water.setText("")
        update(if (checked) "" else water.value())
        waterEnabled()
    }
    water.doAfterTextChanged { update(it.toString()) }

    return WaterControls(waterFields, unknown, water)
}

private fun MainActivity.draftMedia(
    current: () -> JournalDraft, update: (JournalDraft) -> Unit, after: () -> Unit
): LinearLayout {
    val media = stack()
    content.addView(media)
    subheading(R.string.attachments, media)
    button(R.string.take_photo, media) { captureDraftPhoto(current().id) }
    button(R.string.choose_photos, media) {
        pendingDraftId = current().id
        draftImages.launch(arrayOf("image/*"))
    }
    button(R.string.audio_record, media) { requestDraftAudio(current().id) }
    for (attachment in current().attachments) {
        val row = stack()
        media.addView(row)
        if (attachment.kind == AttachmentKind.PHOTO) {
            val image = ImageView(this).apply {
                contentDescription = getString(R.string.photo)
                scaleType = ImageView.ScaleType.FIT_CENTER
            }
            row.addView(image, LinearLayout.LayoutParams(-1, dp(100)))
            load {
                val bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(drafts.thumbnail(current().id, attachment).path) }
                image.setImageBitmap(bitmap)
            }
        } else button(R.string.audio_play, row) { playDraftAudio(drafts.file(current().id, attachment)) }
        button(R.string.remove_attachment, row) {
            val next = current().copy(attachments = current().attachments - attachment)
            update(next)
            drafts.remove(next.id, attachment)
            renderJournalEditor(next, after)
        }
    }
    return media
}

private fun selectionListener(action: (Int) -> Unit) = object : AdapterView.OnItemSelectedListener {
    override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = action(position)
    override fun onNothingSelected(parent: AdapterView<*>?) = Unit
}

private fun MainActivity.chooseDraftLink(draft: JournalDraft, after: (JournalDraft) -> Unit) {
    val labels = listOf(R.string.none, R.string.trees, R.string.area, R.string.project)
    MaterialAlertDialogBuilder(this).setTitle(R.string.related_record).setItems(labels.map(::getString).toTypedArray()) { _, index ->
        when (index) {
            0 -> after(draft.copy(treeId = null, areaId = null, projectId = null))
            1 -> treePicker { tree ->
                after(if (tree == null) draft else draft.copy(treeId = tree.id, areaId = tree.areaId, projectId = tree.projectId))
            }
            2 -> act {
                val areas = dao.areas()
                MaterialAlertDialogBuilder(this).setTitle(R.string.area).setItems(areas.map(PlantingArea::name).toTypedArray()) { _, i ->
                    val area = areas[i]
                    after(draft.copy(treeId = null, areaId = area.id, projectId = area.projectId))
                }.setNegativeButton(R.string.cancel, null).show()
            }
            3 -> act {
                val projects = dao.projects()
                MaterialAlertDialogBuilder(this).setTitle(R.string.project).setItems(projects.map(Project::name).toTypedArray()) { _, i ->
                    after(draft.copy(treeId = null, areaId = null, projectId = projects[i].id))
                }.setNegativeButton(R.string.cancel, null).show()
            }
        }
    }.setNegativeButton(R.string.cancel, null).show()
}

internal fun MainActivity.receiveDraftPhotos(id: String, uris: List<Uri>, cleanup: () -> Unit = {}) {
    act {
        try {
            drafts.recover()
            for (uri in uris) {
                val current = drafts.load(id) ?: break
                require(current.attachments.size < 12)
                val attachment = drafts.stagePhoto(id, uri)
                val latest = drafts.load(id)
                if (latest == null) drafts.remove(id, attachment)
                else drafts.save(latest.copy(attachments = latest.attachments + attachment), synchronous = true)
            }
        } finally {
            cleanup()
            if (activeDraftId == id) draftRefresh?.invoke()
        }
    }
}

private fun MainActivity.captureDraftPhoto(id: String) {
    val file = File.createTempFile("draft-", ".jpg", File(cacheDir, "camera").apply { mkdirs() })
    val uri = androidx.core.content.FileProvider.getUriForFile(this, "$packageName.files", file)
    pendingDraftId = id
    draftCameraPath = file.path
    try {
        draftCamera.launch(uri)
    } catch (_: android.content.ActivityNotFoundException) {
        file.delete()
        pendingDraftId = null
        draftCameraPath = null
        message(R.string.operation_failed)
    }
}

private fun JournalDraft.missingContent(): Boolean {
    if (corrects != null) return false
    return when (kind) {
        EventKind.NOTE -> notes.isBlank() && attachments.isEmpty()
        EventKind.PHOTO -> attachments.none { it.kind == AttachmentKind.PHOTO }
        else -> false
    }
}
