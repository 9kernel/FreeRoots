package org.freeroots.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import org.freeroots.app.R
import org.freeroots.app.data.CareEvent
import org.freeroots.app.data.GrowthMonth
import org.freeroots.app.data.Tree
import org.freeroots.app.storage.ReportKind
import org.freeroots.app.storage.ReportSelection
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.DateTimeFormatter

internal fun MainActivity.growthSpeciesScreen() {
    page(R.string.growth_by_species) { statistics() }
    val list = stack()
    content.addView(list)
    var offset = 0
    fun append() {
        load {
            val species = dao.growthSpecies(offset)
            if (offset == 0 && species.isEmpty()) paragraph(getString(R.string.empty_items), list)
            species.forEach { name -> button(name, list) { growthDetails(name) } }
            offset += species.size
            if (species.size == 100) {
                val more = button(R.string.next_page, list) {}
                more.setOnClickListener { list.removeView(more); append() }
            }
        }
    }
    append()
}

private fun MainActivity.growthDetails(species: String, offset: Int = 0) {
    page(R.string.growth_by_species) {
        if (offset == 0) growthSpeciesScreen() else growthDetails(species, offset - 120)
    }
    heading(species, size = 24f)
    paragraph(getString(R.string.growth_mean_explain))
    load {
        val months = dao.growthMonths(species, offset).reversed()
        if (months.isEmpty()) {
            paragraph(getString(R.string.empty_items))
            return@load
        }
        val unit = units().height
        growthCharts(months)
        for (month in months) {
            heading(YearMonth.parse(month.month).format(DateTimeFormatter.ofPattern("LLLL uuuu", resources.configuration.locales[0])),
                size = 18f)
            listOf(R.string.height_label to month.meanHeight, R.string.diameter_label to month.meanDiameter).forEach { (label, value) ->
                if (value != null) paragraph(getString(R.string.stat_line, labelUnit(label, unit), count(unit.measure.fromBase(value))))
            }
            paragraph(getString(R.string.growth_counts, month.heightCount, month.diameterCount))
        }
        if (months.size == 120) button(R.string.next_page) { growthDetails(species, offset + 120) }
    }
}

private fun MainActivity.growthCharts(months: List<GrowthMonth>) {
    val unit = units().height
    fun chart(title: Int, value: (GrowthMonth) -> Double?) {
        subheading(title)
        paragraph(getString(unit.label))
        val points = months.mapNotNull { row -> value(row)?.let { YearMonth.parse(row.month) to unit.measure.fromBase(it) } }
        if (points.isNotEmpty()) {
            content.addView(GrowthChart(this, points), android.widget.LinearLayout.LayoutParams(-1, dp(220)))
        } else paragraph(getString(R.string.none))
    }
    chart(R.string.growth_mean_height, GrowthMonth::meanHeight)
    chart(R.string.growth_mean_diameter, GrowthMonth::meanDiameter)
}

internal fun MainActivity.treeGrowthScreen(tree: Tree, monthOffset: Int = 0, returnTo: () -> Unit) {
    page(R.string.growth_by_tree) {
        if (monthOffset == 0) returnTo() else treeGrowthScreen(tree, monthOffset - 120, returnTo)
    }
    heading(tree.name)
    button(R.string.export_report) {
        reportScreen(ReportSelection(ReportKind.MEASUREMENTS, tree = tree.id)) { treeGrowthScreen(tree, monthOffset, returnTo) }
    }
    paragraph(getString(R.string.growth_compare_help))
    val selected = linkedSetOf<CareEvent>()
    val compare = button(R.string.compare) {
        if (selected.size == 2) compareMeasurements(selected.sortedWith(compareBy(CareEvent::timestamp, CareEvent::id)))
    }.apply { isEnabled = false }
    load {
        val months = dao.treeGrowthMonths(tree.id, monthOffset).reversed()
        if (months.isEmpty()) paragraph(getString(R.string.empty_items))
        else {
            growthCharts(months)
            months.forEach { month ->
                val name = YearMonth.parse(month.month).format(DateTimeFormatter.ofPattern("LLLL uuuu", resources.configuration.locales[0]))
                paragraph(getString(R.string.stat_line, name, getString(R.string.growth_counts, month.heightCount, month.diameterCount)))
            }
        }
        if (months.size == 120) button(R.string.next_page) { treeGrowthScreen(tree, monthOffset + 120, returnTo) }
        subheading(R.string.event_measurement)
        measurementRows(tree, selected, compare)
    }
}

private suspend fun MainActivity.measurementRows(tree: Tree, selected: MutableSet<CareEvent>, compare: android.widget.Button) {
    val rows = stack()
    content.addView(rows)
    var offset = 0
    fun show(records: List<CareEvent>) {
        val unit = units().height
        for (record in records) {
            val label = listOfNotNull(
                record.heightCm?.let { getString(R.string.stat_line, labelUnit(R.string.height_label, unit), count(unit.measure.fromBase(it))) },
                record.diameterCm?.let { getString(R.string.stat_line, labelUnit(R.string.diameter_label, unit), count(unit.measure.fromBase(it))) }
            ).joinToString("\n")
            val box = android.widget.CheckBox(this).apply {
                text = datetime(record.timestamp) + "\n" + label
                minHeight = dp(48)
                setOnCheckedChangeListener { _, checked ->
                    if (!checked) selected.remove(record)
                    else if (selected.size < 2) selected.add(record)
                    else isChecked = false
                    compare.isEnabled = selected.size == 2
                }
            }
            rows.addView(box)
        }
        offset += records.size
        if (records.size == 50) {
            val more = button(R.string.next_page, rows) {}
            more.setOnClickListener {
                rows.removeView(more)
                load { show(dao.treeMeasurements(tree.id, offset)) }
            }
        }
    }
    show(dao.treeMeasurements(tree.id, 0))
}

private fun MainActivity.compareMeasurements(records: List<CareEvent>) {
    val unit = units().height
    val body = stack()
    for (record in records) {
        heading(datetime(record.timestamp), body, 21f)
        listOf(R.string.height_label to record.heightCm, R.string.diameter_label to record.diameterCm).forEach { (label, value) ->
            val shown = value?.let { count(unit.measure.fromBase(it)) + " " + getString(unit.label) } ?: getString(R.string.none)
            paragraph(getString(R.string.stat_line, getString(label), shown), body)
        }
    }
    subheading(R.string.growth_change, body)
    listOf(R.string.height_label to (records.first().heightCm to records.last().heightCm),
        R.string.diameter_label to (records.first().diameterCm to records.last().diameterCm)).forEach { (label, values) ->
        val difference = values.first?.let { first -> values.second?.let { it - first } }
        val shown = difference?.let { count(unit.measure.fromBase(it)) + " " + getString(unit.label) } ?: getString(R.string.none)
        paragraph(getString(R.string.stat_line, getString(label), shown), body)
    }
    MaterialAlertDialogBuilder(this).setTitle(R.string.compare).setView(body).setPositiveButton(R.string.close, null).show()
}

private class GrowthChart(context: Context, private val points: List<Pair<YearMonth, Double>>) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ink = context.getColor(R.color.ink)
    private val accent = context.getColor(R.color.accent)
    private val density = resources.displayMetrics.density
    private fun dp(value: Int) = value * density

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val max = points.maxOf { it.second }.coerceAtLeast(1.0)
        val first = points.first().first
        val span = java.time.temporal.ChronoUnit.MONTHS.between(first, points.last().first)
        val left = dp(48)
        val right = width - dp(12)
        val top = dp(14)
        val bottom = height - dp(32)
        val format = NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply { maximumFractionDigits = 1 }
        paint.textSize = dp(12)
        paint.strokeWidth = dp(1)
        for (step in 0..4) {
            val y = bottom - (bottom - top) * step / 4
            paint.color = (ink and 0x00ffffff) or 0x44000000
            canvas.drawLine(left, y, right, y, paint)
            paint.color = ink
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(format.format(max * step / 4), left - dp(5), y + dp(4), paint)
        }
        fun position(month: YearMonth, value: Double): Pair<Float, Float> {
            val fraction = if (span == 0L) 0.5 else java.time.temporal.ChronoUnit.MONTHS.between(first, month).toDouble() / span
            val x = left + (right - left) * fraction.toFloat()
            val y = bottom - (bottom - top) * (value / max).toFloat()
            return x to y
        }
        paint.color = accent
        paint.strokeWidth = dp(2)
        paint.style = Paint.Style.STROKE
        points.zipWithNext().filter { (a, b) -> java.time.temporal.ChronoUnit.MONTHS.between(a.first, b.first) == 1L }
            .forEach { (a, b) ->
                val (ax, ay) = position(a.first, a.second)
                val (bx, by) = position(b.first, b.second)
                canvas.drawLine(ax, ay, bx, by, paint)
            }
        paint.style = Paint.Style.FILL
        points.forEach { (month, value) ->
            val (x, y) = position(month, value)
            canvas.drawCircle(x, y, dp(3), paint)
        }
        paint.color = ink
        val dateFormat = DateTimeFormatter.ofPattern("MMM uuuu", resources.configuration.locales[0])
        paint.textAlign = Paint.Align.LEFT
        canvas.drawText(first.format(dateFormat), left, height - dp(8), paint)
        if (span > 0) {
            paint.textAlign = Paint.Align.RIGHT
            canvas.drawText(points.last().first.format(dateFormat), right, height - dp(8), paint)
        }
    }
}
