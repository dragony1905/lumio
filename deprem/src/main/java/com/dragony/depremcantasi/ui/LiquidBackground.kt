package com.dragony.depremcantasi.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import com.google.android.material.color.MaterialColors
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.ThemeHelper
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/**
 * Camın arkasında yavaşça süzülen yumuşak renk lekeleri.
 * Kartlar yarı saydam olduğu için bu renkler camın içinden görünür.
 */
class LiquidBackground @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    private class Blob(val color: Int, val x: Float, val y: Float, val r: Float, val phase: Float, val drift: Float) {
        var shader: Shader? = null
    }

    private val blobs = listOf(
        Blob(MaterialColors.getColor(context, R.attr.deprem_blobColor1, ContextCompat.getColor(context, R.color.deprem_blob_1)), 0.15f, 0.12f, 0.55f, 0.00f, 0.10f),
        Blob(MaterialColors.getColor(context, R.attr.deprem_blobColor2, ContextCompat.getColor(context, R.color.deprem_blob_2)), 0.90f, 0.30f, 0.50f, 0.25f, 0.12f),
        Blob(MaterialColors.getColor(context, R.attr.deprem_blobColor3, ContextCompat.getColor(context, R.color.deprem_blob_3)), 0.20f, 0.72f, 0.48f, 0.50f, 0.09f),
        Blob(MaterialColors.getColor(context, R.attr.deprem_blobColor4, ContextCompat.getColor(context, R.color.deprem_blob_4)), 0.85f, 0.92f, 0.45f, 0.75f, 0.11f),
    )
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pure = ThemeHelper.isPure(context)

    init {
        if (pure) visibility = GONE
        // Android 12 ve üstünde gerçek bulanıklık; eski sürümlerde yumuşak degrade yeterli
        if (!pure && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setRenderEffect(RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.CLAMP))
        }
    }
    private var t = 0f
    private var animator: ValueAnimator? = null

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val size = max(w, h).toFloat()
        blobs.forEach { b ->
            val radius = max(1f, size * b.r)
            b.shader = RadialGradient(
                0f, 0f, radius,
                intArrayOf(b.color, b.color and 0x00FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val size = max(w, h)
        blobs.forEach { b ->
            val shader = b.shader ?: return@forEach
            val a = (2 * PI * (t + b.phase)).toFloat()
            val cx = w * (b.x + b.drift * sin(a))
            val cy = h * (b.y + b.drift * 0.6f * cos(a))
            paint.shader = shader
            canvas.save()
            canvas.translate(cx, cy)
            canvas.drawCircle(0f, 0f, size * b.r, paint)
            canvas.restore()
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (pure || !ValueAnimator.areAnimatorsEnabled()) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 24_000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                t = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }
}
