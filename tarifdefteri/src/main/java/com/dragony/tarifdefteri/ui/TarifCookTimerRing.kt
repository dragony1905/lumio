package com.dragony.tarifdefteri.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.util.AttributeSet
import android.view.View
import com.dragony.tarifdefteri.R
import kotlin.math.min

/**
 * Cook mode timer ring: a thin track in ?attr/tarif_trackFill and an accent gradient arc for the
 * time that is left (12 o'clock, clockwise). The time text sits on top of it in the layout.
 */
class TarifCookTimerRing @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val stroke = context.tarifDpf(8f)
    private val track = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        color = context.tarifColor(R.attr.tarif_trackFill, 0x22000000)
    }
    private val arc = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = stroke
        strokeCap = Paint.Cap.ROUND
    }
    private val rect = RectF()
    private val colorA = context.tarifColor(R.attr.tarif_accent, Color.BLUE)
    private val colorB = context.tarifColor(R.attr.tarif_accent2, colorA)

    /** Share of the time that is left, 0..1. */
    var progress: Float = 1f
        set(v) {
            val c = v.coerceIn(0f, 1f)
            if (c != field) {
                field = c
                invalidate()
            }
        }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val size = min(w, h).toFloat()
        val half = stroke / 2f + context.tarifDpf(1f)
        val left = (w - size) / 2f
        val top = (h - size) / 2f
        rect.set(left + half, top + half, left + size - half, top + size - half)
        val cx = w / 2f
        val cy = h / 2f
        val shader = SweepGradient(cx, cy, intArrayOf(colorA, colorB, colorA), floatArrayOf(0f, 0.6f, 1f))
        val m = Matrix()
        m.setRotate(-90f, cx, cy)
        shader.setLocalMatrix(m)
        arc.shader = shader
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (rect.isEmpty) return
        canvas.drawArc(rect, 0f, 360f, false, track)
        val sweep = 360f * progress
        if (sweep > 0.5f) canvas.drawArc(rect, -90f, sweep, false, arc)
    }
}
