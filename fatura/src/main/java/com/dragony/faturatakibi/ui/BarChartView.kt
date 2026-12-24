package com.dragony.faturatakibi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.dragony.faturatakibi.R
import kotlin.math.max
import kotlin.math.min

/**
 * Pill-shaped vertical bars on soft tracks, month labels below and value labels above.
 * The highlighted bar (current month) gets the brand gradient. Bars grow in, staggered,
 * the first time data is set.
 */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    data class Bar(val label: String, val value: Float, val valueLabel: String, val highlight: Boolean)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.attrColor(R.attr.fatura_chartTrack)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val inactiveColor = context.attrColor(R.attr.fatura_chartBarInactive)
    private val regular = context.inter(InterWeight.MEDIUM)
    private val bold = context.inter(InterWeight.BOLD)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = context.spf(12f)
        typeface = regular
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = context.inter(InterWeight.SEMIBOLD)
    }
    private val onSurface = context.attrColor(com.google.android.material.R.attr.colorOnSurface)
    private val muted = context.attrColor(R.attr.fatura_textMuted)
    private val brand = context.attrColor(R.attr.fatura_brandColor)
    private val brand2 = context.attrColor(R.attr.fatura_brandColor2)
    private val brandLight = context.attrColor(R.attr.fatura_brandColorLight)

    private var bars: List<Bar> = emptyList()
    private var progress = 1f
    private var animator: ValueAnimator? = null
    private var animatedOnce = false
    private val rect = RectF()

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setData(data: List<Bar>) {
        bars = data
        animator?.cancel()
        if (!animatedOnce && data.any { it.value > 0f } && ValueAnimator.areAnimatorsEnabled()) {
            animatedOnce = true
            progress = 0f
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1000L
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            progress = 1f
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = resolveSize(context.dp(300), widthMeasureSpec)
        val h = resolveSize(context.dp(196), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    private val ease = DecelerateInterpolator(2.4f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val n = bars.size
        if (n == 0) return
        val w = width - paddingLeft - paddingRight
        val h = height - paddingTop - paddingBottom
        if (w <= 0 || h <= 0) return

        val valueTextSize = context.spf(11f)
        valuePaint.textSize = valueTextSize
        val labelArea = context.dpf(26f)
        val valueArea = valueTextSize + context.dpf(10f)
        val chartTop = paddingTop + valueArea
        val chartBottom = paddingTop + h - labelArea
        val chartH = max(1f, chartBottom - chartTop)
        val slot = w.toFloat() / n
        val barW = min(slot * 0.52f, context.dpf(34f))
        val radius = barW / 2f
        val maxV = max(bars.maxOf { it.value }, 0.0001f)
        val stagger = 0.07f
        val span = max(0.3f, 1f - stagger * (n - 1))

        bars.forEachIndexed { i, bar ->
            val cx = paddingLeft + slot * i + slot / 2f
            val left = cx - barW / 2f
            val right = cx + barW / 2f

            // track
            rect.set(left, chartTop, right, chartBottom)
            canvas.drawRoundRect(rect, radius, radius, trackPaint)

            // bar
            val local = ((progress - i * stagger) / span).coerceIn(0f, 1f)
            val p = ease.getInterpolation(local)
            var barTop = chartBottom
            if (bar.value > 0f) {
                val full = max(chartH * (bar.value / maxV), barW * 0.9f)
                barTop = chartBottom - full * p
                rect.set(left, barTop, right, chartBottom)
                if (bar.highlight) {
                    barPaint.shader = LinearGradient(
                        0f, barTop, 0f, chartBottom,
                        intArrayOf(brandLight, brand, brand2), null, Shader.TileMode.CLAMP,
                    )
                } else {
                    barPaint.shader = null
                    barPaint.color = inactiveColor
                }
                if (p > 0f) canvas.drawRoundRect(rect, radius, radius, barPaint)
            }

            // value label above the bar
            if (bar.value > 0f && bar.valueLabel.isNotEmpty() && p > 0f) {
                valuePaint.textSize = valueTextSize
                val tw = valuePaint.measureText(bar.valueLabel)
                if (tw > slot * 0.96f) valuePaint.textSize = valueTextSize * (slot * 0.96f / tw)
                valuePaint.color = if (bar.highlight) onSurface else muted
                valuePaint.alpha = (255 * p).toInt()
                canvas.drawText(bar.valueLabel, cx, barTop - context.dpf(6f), valuePaint)
            }

            // month label
            labelPaint.color = if (bar.highlight) onSurface else muted
            labelPaint.typeface = if (bar.highlight) bold else regular
            val baseline = chartBottom + labelArea / 2f - (labelPaint.descent() + labelPaint.ascent()) / 2f
            canvas.drawText(bar.label, cx, baseline, labelPaint)
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        progress = 1f
        super.onDetachedFromWindow()
    }
}
