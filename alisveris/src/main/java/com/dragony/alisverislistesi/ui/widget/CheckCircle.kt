package com.dragony.alisverislistesi.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.util.AttributeSet
import android.view.View
import android.view.animation.OvershootInterpolator
import com.google.android.material.color.MaterialColors

/** iOS Anımsatıcılar tarzı yuvarlak onay kutusu; işaretlenince dolar ve tik çizilir. */
class CheckCircle @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.8f * density
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xFFFFFFFF.toInt()
    }
    private val tickPath = Path()
    private val partial = Path()
    private var progress = 0f
    private var animator: ValueAnimator? = null

    var color: Int = MaterialColors.getColor(context, com.google.android.material.R.attr.colorPrimary, 0xFF16A34A.toInt())
        set(value) { field = value; invalidate() }

    var isChecked: Boolean = false
        private set

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setChecked(checked: Boolean, animate: Boolean) {
        isChecked = checked
        animator?.cancel()
        val target = if (checked) 1f else 0f
        if (!animate || !isLaidOut) { progress = target; invalidate(); return }
        animator = ValueAnimator.ofFloat(progress, target).apply {
            duration = if (checked) 320 else 180
            interpolator = OvershootInterpolator(1.4f)
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - ring.strokeWidth
        val outline = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOutline, 0xFF8E8E93.toInt())
        ring.color = if (progress > 0.5f) color else outline
        canvas.drawCircle(cx, cy, r, ring)
        val p = progress.coerceIn(0f, 1.2f)
        if (p > 0f) {
            fill.color = color
            canvas.drawCircle(cx, cy, r * minOf(p, 1f), fill)
            tickPath.reset()
            tickPath.moveTo(cx - r * 0.42f, cy + r * 0.02f)
            tickPath.lineTo(cx - r * 0.1f, cy + r * 0.34f)
            tickPath.lineTo(cx + r * 0.45f, cy - r * 0.3f)
            val pm = PathMeasure(tickPath, false)
            partial.reset()
            pm.getSegment(0f, pm.length * minOf(p, 1f), partial, true)
            canvas.drawPath(partial, tick)
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
