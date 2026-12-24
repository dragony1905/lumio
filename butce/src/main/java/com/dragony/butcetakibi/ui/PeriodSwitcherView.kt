package com.dragony.butcetakibi.ui

import android.content.Context
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.dragony.butcetakibi.R

/**
 * Glass pill: ‹  Aralık 2026  ›. Reads and moves [PeriodState]; tapping the label jumps back to
 * the current period. Put it in a layout as <com.dragony.butcetakibi.ui.PeriodSwitcherView>
 * (wrap_content height, any width) and call [bind] from onViewCreated; it unregisters itself
 * when detached.
 */
class PeriodSwitcherView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : LinearLayout(context, attrs) {

    private val prev = arrow(mirrored = true)
    private val next = arrow(mirrored = false)
    private val label = TextView(context).apply {
        gravity = Gravity.CENTER
        typeface = context.inter(InterWeight.SEMIBOLD)
        textSize = 15f
        setTextColor(context.attrColor(com.google.android.material.R.attr.colorOnSurface))
        setPadding(context.dp(8), 0, context.dp(8), 0)
        maxLines = 1
    }
    private val listener: () -> Unit = { update() }

    init {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        background = Glass.shape(context)
        val p = context.dp(4)
        setPadding(p, p, p, p)
        addView(prev, LayoutParams(context.dp(38), context.dp(38)))
        addView(label, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        addView(next, LayoutParams(context.dp(38), context.dp(38)))
        prev.contentDescription = context.getString(R.string.butce_action_prev_period)
        next.contentDescription = context.getString(R.string.butce_action_next_period)
        prev.setOnClickListener { PeriodState.shift(-1) }
        next.setOnClickListener { PeriodState.shift(1) }
        label.setOnClickListener { PeriodState.set(0) }
        prev.pressable(0.88f)
        next.pressable(0.88f)
        label.pressable(0.97f)
        if (!isInEditMode) update()
    }

    /** Kept for symmetry with other screens; the view already listens while attached. */
    fun bind() = update()

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        PeriodState.addListener(listener)
        update()
    }

    override fun onDetachedFromWindow() {
        PeriodState.removeListener(listener)
        super.onDetachedFromWindow()
    }

    private fun update() {
        val p = PeriodState.period(context)
        label.text = p.label(context)
        label.alpha = if (PeriodState.offset == 0) 1f else 0.85f
        next.isEnabled = PeriodState.offset < 1
        next.alpha = if (next.isEnabled) 1f else 0.3f
    }

    private fun arrow(mirrored: Boolean): ImageView = ImageView(context).apply {
        setImageDrawable(ContextCompat.getDrawable(context, R.drawable.butce_s_ic_chevron)?.mutate()?.also {
            it.setTint(context.attrColor(R.attr.butce_brandColor))
        })
        scaleType = ImageView.ScaleType.CENTER
        if (mirrored) rotation = 180f
        background = Glass.dot(context.attrColor(R.attr.butce_glassFillStrong))
        isClickable = true
        isFocusable = true
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    }
}
