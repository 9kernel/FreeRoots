package org.freeroots.app.ui

import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.freeroots.app.R
import org.freeroots.app.data.GroupWateringSchedule
import org.freeroots.app.data.recordGroupWatering
import org.freeroots.app.data.scheduleGroupWatering
import org.freeroots.app.data.today
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

internal fun MainActivity.groupWateringScreen(ids: Set<String>, schedule: Boolean) {
    require(ids.isNotEmpty())
    page(if (schedule) R.string.group_water_schedule else R.string.group_water_record) { treeList() }
    paragraph(getString(R.string.selected, ids.size))
    if (schedule) paragraph(getString(R.string.group_water_explain))
    val units = units()
    if (schedule) {
        val start = input(R.string.next_water, today())
        val interval = input(R.string.watering_interval, mode = DECIMAL)
        val amount = input(R.string.water_per_tree, mode = DECIMAL, labelText = labelUnit(R.string.water_per_tree, units.volume))
        val end = input(R.string.watering_end)
        val time = input(R.string.watering_time)
        val advance = input(R.string.advance_days, 0, mode = DECIMAL)
        button(R.string.save, primary = true) {
            act {
                val days = requireNotNull(interval.whole())
                val advanceDays = advance.whole() ?: 0
                require(advanceDays in 0..30)
                val rule = GroupWateringSchedule(
                    LocalDate.parse(start.value()), days, units.volume.read(amount.decimal()),
                    end.value().takeIf(String::isNotBlank)?.let(LocalDate::parse),
                    time.value().takeIf(String::isNotBlank)?.let(LocalTime::parse), advanceDays.toInt()
                )
                model.database.scheduleGroupWatering(ids, rule)
                message(R.string.record_saved)
                treeList()
            }
        }
    } else {
        paragraph(getString(R.string.group_water_confirm))
        val time = input(R.string.event_time, eventInputFormat.format(LocalDateTime.now()))
        val amount = input(R.string.water_per_tree, mode = DECIMAL, labelText = labelUnit(R.string.water_per_tree, units.volume))
        val notes = input(R.string.notes, mode = NOTES)
        button(R.string.event_watering, primary = true) {
            act {
                val timestamp = LocalDateTime.parse(time.value(), eventInputFormat).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val litres = units.volume.read(amount.decimal())
                val note = notes.value()
                MaterialAlertDialogBuilder(this).setMessage(R.string.group_water_confirm)
                    .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save) { _, _ ->
                        act {
                            model.database.recordGroupWatering(ids, timestamp, litres, note)
                            message(R.string.record_saved)
                            treeList()
                        }
                    }.show()
            }
        }
    }
}
