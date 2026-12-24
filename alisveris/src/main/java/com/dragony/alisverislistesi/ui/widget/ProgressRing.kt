package com.dragony.alisverislistesi.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import com.dragony.alisverislistesi.R
import com.google.android.material.color.MaterialColors

/** Küçük ilerleme halkası: alınan / toplam. Ekranı kaplamayan sade sayaç. */
class ProgressRing @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.5f * density
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeWidth = 3.5f * density
    }
    private val rect = RectF()
    private var shown = 0f
    private var animator: ValueAnimator? = null

    var color: Int = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimary, 0xFF16A34A.toInt())
        set(value) { field = value; invalidate() }

    init {
        track.color = MaterialColors.getColor(context, R.attr.alis_glassStrokeColor, 0x33888888)
    }

    fun setProgress(fraction: Float, animate: Boolean = true) {
        val target = fraction.coerceIn(0f, 1f)
        animator?.cancel()
        if (!animate || !isLaidOut) { shown = target; invalidate(); return }
        animator = ValueAnimator.ofFloat(shown, target).apply {
            duration = 450
            interpolator = DecelerateInterpolator()
            addUpdateListener { shown = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val pad = arc.strokeWidth / 2 + density
        rect.set(pad, pad, width - pad, height - pad)
        track.color = MaterialColors.getColor(this, R.attr.alis_glassStrokeColor, 0x33888888)
        canvas.drawOval(rect, track)
        arc.color = color
        if (shown > 0f) canvas.drawArc(rect, -90f, 360f * shown, false, arc)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
