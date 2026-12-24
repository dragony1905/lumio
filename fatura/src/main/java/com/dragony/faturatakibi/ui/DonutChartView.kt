package com.dragony.faturatakibi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.annotation.ColorInt
import com.dragony.faturatakibi.R
import kotlin.math.min

/**
 * Donut chart with small gaps between slices and a two-line centre label.
 * Sweeps in clockwise the first time data is set.
 */
class DonutChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    data class Slice(val value: Float, @ColorInt val color: Int)

    private val stroke = context.dpf(24f)
    private val gapDegrees = 2.6f

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = context.attrColor(R.attr.fatura_chartTrack)
    }
    private val slicePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.BUTT
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1.2f)
        color = context.attrColor(R.attr.fatura_glassStroke)
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = context.inter(InterWeight.BOLD)
        letterSpacing = -0.02f
        color = context.attrColor(com.google.android.material.R.attr.colorOnSurface)
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = context.spf(12f)
        typeface = context.inter(InterWeight.MEDIUM)
        color = context.attrColor(R.attr.fatura_textMuted)
    }

    private val oval = RectF()
    private val inner = RectF()
    private val outer = RectF()
    private var slices: List<Slice> = emptyList()
    private var centerText = ""
    private var subText = ""
    private var fraction = 1f
    private var animator: ValueAnimator? = null
    private var animatedOnce = false

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    fun setData(data: List<Slice>, center: String, sub: String) {
        slices = data.filter { it.value > 0f }
        centerText = center
        subText = sub
        animator?.cancel()
        if (!animatedOnce && slices.isNotEmpty() && ValueAnimator.areAnimatorsEnabled()) {
            animatedOnce = true
            fraction = 0f
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1000L
                interpolator = DecelerateInterpolator(2f)
                addUpdateListener {
                    fraction = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            fraction = 1f
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val def = context.dp(200)
        val w = resolveSize(def, widthMeasureSpec)
        val h = resolveSize(def, heightMeasureSpec)
        val s = min(w, h)
        setMeasuredDimension(s, s)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val size = min(w, h).toFloat()
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        val half = stroke / 2f + context.dpf(2f)
        oval.set(left + half, top + half, left + size - half, top + size - half)
        outer.set(oval)
        outer.inset(-stroke / 2f, -stroke / 2f)
        inner.set(oval)
        inner.inset(stroke / 2f, stroke / 2f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val total = slices.sumOf { it.value.toDouble() }.toFloat()
        if (slices.isEmpty() || total <= 0f) {
            canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        } else {
            val gap = if (slices.size > 1) gapDegrees else 0f
            val available = 360f - gap * slices.size
            val drawnTotal = 360f * fraction
            var start = -90f
            var used = 0f
            for (s in slices) {
                val full = available * (s.value / total)
                val remaining = drawnTotal - used
                if (remaining <= 0f) break
                val sweep = min(full, remaining)
                slicePaint.color = s.color
                canvas.drawArc(oval, start + gap / 2f, sweep, false, slicePaint)
                start += full + gap
                used += full + gap
            }
        }
        // thin glass edges on the ring
        canvas.drawOval(outer, sheenPaint)
        canvas.drawOval(inner, sheenPaint)
        drawCenter(canvas)
    }

    private fun drawCenter(canvas: Canvas) {
        val cx = oval.centerX()
        val cy = oval.centerY()
        val maxWidth = inner.width() * 0.78f
        var size = context.spf(22f)
        centerPaint.textSize = size
        while (size > context.spf(12f) && centerPaint.measureText(centerText) > maxWidth) {
            size -= context.spf(1f)
            centerPaint.textSize = size
        }
        if (subText.isEmpty()) {
            canvas.drawText(centerText, cx, cy - (centerPaint.descent() + centerPaint.ascent()) / 2f, centerPaint)
            return
        }
        val gap = context.dpf(2f)
        val ch = centerPaint.descent() - centerPaint.ascent()
        val sh = subPaint.descent() - subPaint.ascent()
        val top = cy - (ch + gap + sh) / 2f
        canvas.drawText(centerText, cx, top - centerPaint.ascent(), centerPaint)
        canvas.drawText(subText, cx, top + ch + gap - subPaint.ascent(), subPaint)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        fraction = 1f
        super.onDetachedFromWindow()
    }
}
