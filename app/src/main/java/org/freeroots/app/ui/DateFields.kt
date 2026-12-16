package org.freeroots.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.text.format.DateFormat
import android.widget.LinearLayout
import org.freeroots.app.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

internal class DateField(
    private val activity: MainActivity, private val label: Int, initial: LocalDate?,
    parent: LinearLayout, private val optional: Boolean
) {
    var onChange: (() -> Unit)? = null
    private var date = initial
    private val control = activity.button("", parent) { choose() }

    init { render() }

    fun value(): String = date?.toString().orEmpty()

    private fun render() {
        control.text = activity.getString(R.string.tree_summary, activity.getString(label),
            date?.let { activity.dates(it.toString()) } ?: activity.getString(R.string.none))
    }

    private fun choose() {
        val current = date ?: LocalDate.now()
        val dialog = DatePickerDialog(activity, { _, year, month, day ->
            date = LocalDate.of(year, month + 1, day)
            render()
            onChange?.invoke()
        }, current.year, current.monthValue - 1, current.dayOfMonth)
        if (optional) dialog.setButton(android.content.DialogInterface.BUTTON_NEUTRAL,
            activity.getString(R.string.none)) { _, _ -> date = null; render(); onChange?.invoke() }
        dialog.show()
    }
}

internal fun MainActivity.dateField(label: Int, initial: String?, parent: LinearLayout = content,
    optional: Boolean = false) = DateField(this, label, initial?.takeIf(String::isNotBlank)?.let(LocalDate::parse), parent, optional)

internal class TimeField(
    private val activity: MainActivity, private val label: Int, initial: LocalTime?,
    parent: LinearLayout, private val optional: Boolean
) {
    var onChange: (() -> Unit)? = null
    private var time = initial
    private val control = activity.button("", parent) { choose() }

    init { render() }

    fun value(): LocalTime? = time

    private fun render() {
        val format = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
            .withLocale(activity.resources.configuration.locales[0])
        control.text = activity.getString(R.string.tree_summary, activity.getString(label),
            time?.format(format) ?: activity.getString(R.string.none))
    }

    private fun choose() {
        val current = time ?: LocalTime.now()
        val dialog = TimePickerDialog(activity, { _, hour, minute ->
            time = LocalTime.of(hour, minute)
            render()
            onChange?.invoke()
        }, current.hour, current.minute, DateFormat.is24HourFormat(activity))
        if (optional) dialog.setButton(android.content.DialogInterface.BUTTON_NEUTRAL,
            activity.getString(R.string.none)) { _, _ -> time = null; render(); onChange?.invoke() }
        dialog.show()
    }
}

internal class DateTimeField(activity: MainActivity, timestamp: Long, parent: LinearLayout) {
    private val zone = ZoneId.systemDefault()
    private val initial = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDateTime()
    private val date = activity.dateField(R.string.date_label, initial.toLocalDate().toString(), parent)
    private val time = TimeField(activity, R.string.time_label, initial.toLocalTime().withSecond(0).withNano(0), parent, false)

    fun onChange(action: (Long) -> Unit) {
        date.onChange = { action(millis()) }
        time.onChange = { action(millis()) }
    }

    fun millis(): Long = LocalDateTime.of(LocalDate.parse(date.value()), requireNotNull(time.value()))
        .atZone(zone).toInstant().toEpochMilli()
}
