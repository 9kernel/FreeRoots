package org.freeroots.app.ui

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.customview.widget.ExploreByTouchHelper
import org.freeroots.app.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/** A single drawing surface keeps the year view inexpensive to lay out and draw. */
internal class ActivityHeatmapView(
    private val activity: MainActivity,
    private val first: LocalDate,
    private val today: LocalDate,
    counts: Map<String, Int>,
    private val openDate: (LocalDate) -> Unit
) : View(activity) {
    private val step = activity.dp(18)
    private val inset = activity.dp(2)
    private val cell = step - inset * 2
    private val header = activity.dp(22)
    private val numberOfDays = ChronoUnit.DAYS.between(first, today).toInt() + 1
    private val weeks = (numberOfDays + 6) / 7
    private val dates = Array(numberOfDays) { first.plusDays(it.toLong()) }
    private val dailyCounts = IntArray(numberOfDays) { counts[dates[it].toString()] ?: 0 }
    private val locale = resources.configuration.locales[0]
    private val monthFormat = DateTimeFormatter.ofPattern("MMM", locale)
    private val dayFormat = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val colors = listOf(R.color.heat_empty, R.color.heat_low, R.color.heat_medium,
        R.color.heat_high, R.color.heat_peak).map(activity::getColor)

    private fun date(index: Int) = dates[index]
    private fun count(index: Int) = dailyCounts[index]
    private fun bounds(index: Int): Rect {
        val x = (index / 7) * step + inset
        val y = header + (index % 7) * step + inset
        return Rect(x, y, x + cell, y + cell)
    }
    private fun indexAt(x: Float, y: Float): Int {
        if (x < 0 || x >= weeks * step) return -1
        if (y < header || y >= header + 7 * step) return -1
        val index = (x.toInt() / step) * 7 + (y.toInt() - header) / step
        return index.takeIf { it < numberOfDays && count(it) > 0 } ?: -1
    }
    private fun description(index: Int) = activity.getString(
        R.string.activity_day, date(index).format(dayFormat), count(index))

    private val accessibility = object : ExploreByTouchHelper(this) {
        override fun getVirtualViewAt(x: Float, y: Float) =
            indexAt(x, y).takeIf { it >= 0 } ?: INVALID_ID
        override fun getVisibleVirtualViews(ids: MutableList<Int>) {
            for (index in 0 until numberOfDays) if (count(index) > 0) ids.add(index)
        }
        override fun onPopulateNodeForVirtualView(id: Int, node: AccessibilityNodeInfoCompat) {
            node.contentDescription = description(id)
            node.setBoundsInParent(bounds(id))
            node.className = "android.widget.Button"
            node.isClickable = true
            node.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_CLICK)
        }
        override fun onPerformActionForVirtualView(id: Int, action: Int, arguments: Bundle?): Boolean {
            if (action != android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK || id !in 0 until numberOfDays) return false
            openDate(date(id))
            sendEventForVirtualView(id, android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED)
            return true
        }
    }

    init {
        ViewCompat.setAccessibilityDelegate(this, accessibility)
        isFocusable = true
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(resolveSize(weeks * step, widthMeasureSpec), resolveSize(header + 7 * step, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.color = activity.getColor(R.color.muted_ink)
        paint.textSize = activity.dp(11).toFloat()
        var previousMonth = -1
        for (week in 0 until weeks) {
            val monthDate = date(week * 7)
            val month = monthDate.monthValue
            if (month != previousMonth) {
                canvas.drawText(monthDate.format(monthFormat), (week * step + inset).toFloat(), header.toFloat() - inset, paint)
                previousMonth = month
            }
        }
        for (index in 0 until numberOfDays) {
            val colorIndex = when (count(index)) {
                0 -> 0
                1 -> 1
                2, 3 -> 2
                4, 5 -> 3
                else -> 4
            }
            val rect = bounds(index)
            paint.color = colors[colorIndex]
            canvas.drawRoundRect(rect.left.toFloat(), rect.top.toFloat(), rect.right.toFloat(), rect.bottom.toFloat(),
                inset.toFloat(), inset.toFloat(), paint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val index = indexAt(event.x, event.y)
            if (index >= 0) {
                performClick()
                openDate(date(index))
            }
        }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
    override fun dispatchHoverEvent(event: MotionEvent) = accessibility.dispatchHoverEvent(event) || super.dispatchHoverEvent(event)
    override fun dispatchKeyEvent(event: KeyEvent) = accessibility.dispatchKeyEvent(event) || super.dispatchKeyEvent(event)
    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        accessibility.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
    }
}
