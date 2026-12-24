package com.dragony.alisverislistesi.ui.widget

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import androidx.core.content.res.ResourcesCompat
import com.dragony.alisverislistesi.R
import com.google.android.material.color.MaterialColors
import kotlin.math.abs

/** iOS tarzı bölümlü seçici (segmented control), tamamen canvas ile çizilir. */
class SegmentedControl @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density: Float = resources.displayMetrics.density

    private val trackPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint: TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)

    private val trackRect: RectF = RectF()
    private val thumbRect: RectF = RectF()
    private val shadowRect: RectF = RectF()

    private var items: List<String> = emptyList()
    private var selected: Int = 0
    private var thumbPos: Float = 0f
    private var animator: ValueAnimator? = null
    private var labelColor: Int = Color.BLACK

    /** Yalnızca kullanıcı dokunarak seçim değiştirdiğinde çağrılır. */
    var onSelected: ((Int) -> Unit)? = null

    var selectedIndex: Int
        get() = selected
        set(value) {
            applySelection(value, isAttachedToWindow && isLaidOut)
        }

    init {
        isClickable = true
        isFocusable = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeWidth = dp(1f)
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            14f,
            resources.displayMetrics
        )
        textPaint.typeface = loadTypeface()
        resolveColors()
    }

    private fun dp(v: Float): Float = v * density

    private fun loadTypeface(): Typeface {
        val tf: Typeface? = try {
            ResourcesCompat.getFont(context, R.font.inter_semibold)
        } catch (e: Exception) {
            null
        }
        return tf ?: Typeface.DEFAULT_BOLD
    }

    private fun isDark(): Boolean {
        val mode: Int = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun resolveColors() {
        val dark: Boolean = isDark()
        trackPaint.color = if (dark) Color.parseColor("#2C2C2E") else Color.parseColor("#E9E9EE")
        thumbPaint.color = if (dark) Color.parseColor("#636366") else Color.WHITE
        shadowPaint.color = if (dark) Color.argb(70, 0, 0, 0) else Color.argb(30, 0, 0, 0)
        strokePaint.color = MaterialColors.getColor(
            context,
            R.attr.alis_glassStrokeColor,
            Color.argb(30, 0, 0, 0)
        )
        labelColor = MaterialColors.getColor(
            context,
            com.google.android.material.R.attr.colorOnSurface,
            if (dark) Color.WHITE else Color.BLACK
        )
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        resolveColors()
        invalidate()
    }

    fun setItems(labels: List<String>, selected: Int) {
        animator?.cancel()
        animator = null
        items = labels.toList()
        this.selected = if (items.isEmpty()) 0 else selected.coerceIn(0, items.size - 1)
        thumbPos = this.selected.toFloat()
        updateContentDescription()
        invalidate()
    }

    private fun applySelection(index: Int, animate: Boolean) {
        if (items.isEmpty()) {
            selected = 0
            thumbPos = 0f
            invalidate()
            return
        }
        val target: Int = index.coerceIn(0, items.size - 1)
        selected = target
        animator?.cancel()
        animator = null
        if (animate) {
            val anim: ValueAnimator = ValueAnimator.ofFloat(thumbPos, target.toFloat())
            anim.duration = 250L
            anim.interpolator = DecelerateInterpolator()
            anim.addUpdateListener { a: ValueAnimator ->
                thumbPos = a.animatedValue as Float
                invalidate()
            }
            animator = anim
            anim.start()
        } else {
            thumbPos = target.toFloat()
            invalidate()
        }
        updateContentDescription()
    }

    private fun updateContentDescription() {
        contentDescription = items.getOrNull(selected)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredH: Int = dp(40f).toInt()
        val wMode: Int = MeasureSpec.getMode(widthMeasureSpec)
        val wSize: Int = MeasureSpec.getSize(widthMeasureSpec)
        val w: Int = if (wMode == MeasureSpec.UNSPECIFIED || wSize == 0) dp(240f).toInt() else wSize
        val h: Int = resolveSize(desiredH, heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w: Float = width.toFloat()
        val h: Float = height.toFloat()
        val half: Float = strokePaint.strokeWidth / 2f
        val trackRadius: Float = dp(12f)
        trackRect.set(half, half, w - half, h - half)
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, trackPaint)
        canvas.drawRoundRect(trackRect, trackRadius, trackRadius, strokePaint)

        val n: Int = items.size
        if (n == 0) return

        val inset: Float = dp(3f)
        val segW: Float = (w - inset * 2f) / n
        val thumbRadius: Float = dp(10f)
        val tl: Float = inset + segW * thumbPos
        thumbRect.set(tl, inset, tl + segW, h - inset)
        shadowRect.set(thumbRect)
        shadowRect.offset(0f, dp(1f))
        canvas.drawRoundRect(shadowRect, thumbRadius, thumbRadius, shadowPaint)
        canvas.drawRoundRect(thumbRect, thumbRadius, thumbRadius, thumbPaint)

        val fm: Paint.FontMetrics = textPaint.fontMetrics
        val baseline: Float = h / 2f - (fm.ascent + fm.descent) / 2f
        val avail: Float = (segW - dp(12f)).coerceAtLeast(0f)
        val baseAlpha: Int = Color.alpha(labelColor)
        for (i in 0 until n) {
            val cx: Float = inset + segW * i + segW / 2f
            val dist: Float = abs(thumbPos - i.toFloat()).coerceIn(0f, 1f)
            val factor: Float = 1f - 0.3f * dist
            textPaint.color = labelColor
            textPaint.alpha = (baseAlpha * factor).toInt().coerceIn(0, 255)
            val label: String = TextUtils.ellipsize(
                items[i],
                textPaint,
                avail,
                TextUtils.TruncateAt.END
            ).toString()
            canvas.drawText(label, cx, baseline, textPaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || items.isEmpty()) return false
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            run {
                val inset: Float = dp(3f)
                val n: Int = items.size
                val segW: Float = (width.toFloat() - inset * 2f) / n
                if (segW > 0f) {
                    val idx: Int = ((event.x - inset) / segW).toInt().coerceIn(0, n - 1)
                    if (idx != selected) {
                        applySelection(idx, true)
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onSelected?.invoke(idx)
                    }
                }
            }
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean {
        return super.performClick()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        thumbPos = selected.toFloat()
        super.onDetachedFromWindow()
    }
}
