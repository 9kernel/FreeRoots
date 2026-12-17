package org.freeroots.app.ui

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import org.freeroots.app.R

internal fun MainActivity.surface(color: Int = R.color.card, radius: Int = 18, stroke: Boolean = true): GradientDrawable =
    GradientDrawable().apply {
        setColor(getColor(color))
        cornerRadius = dp(radius).toFloat()
        if (stroke) setStroke(dp(1), getColor(R.color.line))
    }

internal fun MainActivity.fieldCard(parent: LinearLayout = content, color: Int = R.color.card): LinearLayout =
    stack().apply {
        background = surface(color)
        setPadding(dp(16), dp(14), dp(16), dp(14))
        parent.addView(this, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
    }

internal fun MainActivity.clickableSurface(view: View, color: Int = R.color.card) {
    view.background = RippleDrawable(ColorStateList.valueOf(0x334F9B55), surface(color), null)
    view.isFocusable = true
}

internal fun MainActivity.fieldLabel(text: String, parent: LinearLayout = content): TextView =
    paragraph(text, parent, 14f).apply { setTextColor(getColor(R.color.muted_ink)) }
