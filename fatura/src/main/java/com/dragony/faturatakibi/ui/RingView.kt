package com.dragony.faturatakibi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.dragony.faturatakibi.R
import kotlin.math.min

/**
 * Progress ring (Apple Activity style): soft track, gradient arc with round caps,
 * big percent in the middle and a small label below it. Animates the first time it gets a value.
 */
class RingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val stroke = context.dpf(13f)

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
        color = context.attrColor(R.attr.fatura_chartTrack)
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = context.inter(InterWeight.BOLD)
        textSize = context.spf(24f)
        letterSpacing = -0.02f
        color = context.attrColor(com.google.android.material.R.attr.colorOnSurface)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = context.spf(12f)
        typeface = context.inter(InterWeight.MEDIUM)
        color = context.attrColor(R.attr.fatura_textMuted)
    }

    private val oval = RectF()
    private var target = 0f
    private var shown = 0f
    private var animator: ValueAnimator? = null
    private var hasValue = false

    /** Text in the middle (e.g. "42%"). */
    var centerText: String = ""
        set(value) { field = value; invalidate() }

    /** Small text under the centre text (e.g. "paid"). */
    var label: String = ""
        set(value) { field = value; invalidate() }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    /** [progress] 0..1. The first value animates; later ones animate from the current position. */
    fun setProgress(progress: Float, animate: Boolean = true) {
        val p = progress.coerceIn(0f, 1f)
        target = p
        animator?.cancel()
        if (!animate || !ValueAnimator.areAnimatorsEnabled() || (hasValue && p == shown)) {
            shown = p
            hasValue = true
            updateShader()
            invalidate()
            return
        }
        val from = if (hasValue) shown else 0f
        hasValue = true
        updateShader()
        animator = ValueAnimator.ofFloat(from, p).apply {
            duration = if (from == 0f) 1100L else 600L
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener {
                shown = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val def = context.dp(116)
        val w = resolveSize(def, widthMeasureSpec)
        val h = resolveSize(def, heightMeasureSpec)
        val s = min(w, h)
        setMeasuredDimension(s, s)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val half = stroke / 2f + context.dpf(1f)
        val size = min(w, h).toFloat()
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        oval.set(left + half, top + half, left + size - half, top + size - half)
        updateShader()
    }

    private fun updateShader() {
        if (width == 0 || height == 0) return
        val c = context
        val colors = if (target >= 1f) {
            val paid = c.attrColor(R.attr.fatura_statusPaid)
            intArrayOf(paid, 0xFF22D3EE.toInt(), paid)
        } else {
            val brand2 = c.attrColor(R.attr.fatura_brandColor2)
            intArrayOf(
                brand2,
                c.attrColor(R.attr.fatura_brandColor),
                c.attrColor(R.attr.fatura_brandColorLight),
                brand2,
            )
        }
        val sweep = SweepGradient(oval.centerX(), oval.centerY(), colors, null)
        // Start the gradient at 12 o'clock, slightly before the round cap
        val m = Matrix()
        m.preRotate(-95f, oval.centerX(), oval.centerY())
        sweep.setLocalMatrix(m)
        arcPaint.shader = sweep
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        if (shown > 0f) {
            val sweep = (360f * shown).coerceAtLeast(1f)
            canvas.drawArc(oval, -90f, sweep, false, arcPaint)
        }
        val cx = oval.centerX()
        val cy = oval.centerY()
        if (label.isEmpty()) {
            canvas.drawText(centerText, cx, cy - (valuePaint.descent() + valuePaint.ascent()) / 2f, valuePaint)
        } else {
            val gap = context.dpf(2f)
            val valueH = valuePaint.descent() - valuePaint.ascent()
            val labelH = labelPaint.descent() - labelPaint.ascent()
            val top = cy - (valueH + gap + labelH) / 2f
            canvas.drawText(centerText, cx, top - valuePaint.ascent(), valuePaint)
            canvas.drawText(label, cx, top + valueH + gap - labelPaint.ascent(), labelPaint)
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }
}
