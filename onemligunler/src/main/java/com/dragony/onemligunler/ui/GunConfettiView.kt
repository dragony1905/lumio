package com.dragony.onemligunler.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.sin
import kotlin.random.Random

/** A short burst of falling confetti over the hero card when a day is today. Draws nothing otherwise. */
class GunConfettiView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private class Bit(val x: Float, val delay: Float, val speed: Float, val size: Float,
                      val color: Int, val spin: Float, val sway: Float)

    private val colors = intArrayOf(
        0xFFF472B6.toInt(), 0xFFA78BFA.toInt(), 0xFFFBBF24.toInt(),
        0xFF34D399.toInt(), 0xFF60A5FA.toInt(), 0xFFF87171.toInt(),
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var bits: List<Bit> = emptyList()
    private var t = -1f
    private var animator: ValueAnimator? = null

    init {
        isClickable = false
        isFocusable = false
    }

    fun burst() {
        if (width == 0) {
            post { if (isAttachedToWindow) burst() }
            return
        }
        val r = Random(System.nanoTime())
        bits = List(46) {
            Bit(
                x = r.nextFloat(), delay = r.nextFloat() * 0.35f, speed = 0.6f + r.nextFloat() * 0.6f,
                size = context.gunDpf(4f + r.nextFloat() * 4f), color = colors[r.nextInt(colors.size)],
                spin = r.nextFloat() * 720f - 360f, sway = context.gunDpf(6f + r.nextFloat() * 14f),
            )
        }
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 2600L
            interpolator = LinearInterpolator()
            addUpdateListener { t = it.animatedValue as Float; invalidate() }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    t = -1f
                    invalidate()
                }
            })
            start()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (t < 0f) return
        val h = height.toFloat()
        val w = width.toFloat()
        for (b in bits) {
            val p = ((t - b.delay) / (1f - b.delay)).coerceIn(0f, 1f) * b.speed * 1.4f
            if (p <= 0f) continue
            val y = -b.size + p * (h + b.size * 2)
            if (y > h + b.size) continue
            val x = b.x * w + sin(p * 9f) * b.sway
            paint.color = b.color
            paint.alpha = (255 * (1f - (t - 0.75f).coerceAtLeast(0f) * 4f)).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.rotate(b.spin * p, x, y)
            canvas.drawRoundRect(x - b.size / 2, y - b.size / 4, x + b.size / 2, y + b.size / 4, 2f, 2f, paint)
            canvas.restore()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
