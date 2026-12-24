package com.dragony.sutakibi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.util.AttributeSet
import android.view.View
import android.view.animation.PathInterpolator
import com.dragony.sutakibi.R
import kotlin.math.max

/**
 * A small 7-day bar chart drawn on a canvas: rounded bars on a soft track, a dashed goal line,
 * a short day label under each bar and the amount above today's bar. Days that reached the goal
 * are drawn in the full accent gradient, the others in a lighter tint.
 */
class SuHistoryChart @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    class Bar(val label: String, val value: Int, val goal: Int, val isToday: Boolean, val valueLabel: String)

    private val accent = context.attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
    private val accent2 = context.attrColor(R.attr.su_accent2, accent)
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.attrColor(R.attr.su_trackFill, 0x12000000)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val softPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent, 0.45f) }
    private val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1.2f)
        color = withAlpha(context.attrColor(R.attr.su_textMuted, Color.GRAY), 0.6f)
        pathEffect = DashPathEffect(floatArrayOf(context.dpf(4f), context.dpf(4f)), 0f)
    }
    private val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_medium)
        textSize = context.spf(12f)
        textAlign = Paint.Align.CENTER
        color = context.attrColor(R.attr.su_textMuted, Color.GRAY)
    }
    private val todayLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_semibold)
        textSize = context.spf(12f)
        textAlign = Paint.Align.CENTER
        color = context.attrColor(R.attr.su_textPrimary, Color.BLACK)
    }
    private val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_semibold)
        textSize = context.spf(11f)
        textAlign = Paint.Align.CENTER
        color = accent
    }
    private val rect = RectF()

    private var bars: List<Bar> = emptyList()
    private var progress = 1f
    private var animator: ValueAnimator? = null

    fun setBars(list: List<Bar>, animate: Boolean) {
        bars = list
        animator?.cancel()
        if (animate && ValueAnimator.areAnimatorsEnabled()) {
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700L
                interpolator = PathInterpolator(0.25f, 0.9f, 0.3f, 1f)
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
        setMeasuredDimension(
            resolveSize(context.dp(300), widthMeasureSpec),
            resolveSize(context.dp(150), heightMeasureSpec),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        barPaint.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), accent2, accent, Shader.TileMode.CLAMP)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (bars.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        val labelFm = labelPaint.fontMetrics
        val labelH = labelFm.descent - labelFm.ascent
        val valueFm = valuePaint.fontMetrics
        val valueH = valueFm.descent - valueFm.ascent
        val top = valueH + context.dpf(4f)
        val bottom = h - labelH - context.dpf(8f)
        val chartH = (bottom - top).coerceAtLeast(1f)
        val maxValue = max(bars.maxOf { max(it.value, it.goal) }, 1).toFloat() * 1.05f

        val n = bars.size
        val slot = w / n
        val barW = (slot * 0.42f).coerceAtMost(context.dpf(26f))
        val r = barW / 2f

        bars.forEachIndexed { i, bar ->
            val cx = slot * (i + 0.5f)
            rect.set(cx - barW / 2f, top, cx + barW / 2f, bottom)
            canvas.drawRoundRect(rect, r, r, trackPaint)
            val hBar = chartH * (bar.value / maxValue) * progress
            if (bar.value > 0) {
                val barTop = (bottom - max(hBar, barW)).coerceAtLeast(top)
                rect.set(cx - barW / 2f, barTop, cx + barW / 2f, bottom)
                val reached = bar.goal > 0 && bar.value >= bar.goal
                canvas.drawRoundRect(rect, r, r, if (reached || bar.isToday) barPaint else softPaint)
                if (bar.isToday) {
                    canvas.drawText(bar.valueLabel, cx, barTop - context.dpf(4f) - valueFm.descent, valuePaint)
                }
            }
            val p = if (bar.isToday) todayLabelPaint else labelPaint
            canvas.drawText(bar.label, cx, h - labelFm.descent, p)
        }

        // Goal line (today's goal)
        val goal = bars.last().goal
        if (goal > 0) {
            val gy = bottom - chartH * (goal / maxValue)
            canvas.drawLine(context.dpf(2f), gy, w - context.dpf(2f), gy, goalPaint)
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
