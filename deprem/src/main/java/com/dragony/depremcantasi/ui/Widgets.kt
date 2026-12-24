package com.dragony.depremcantasi.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.core.graphics.ColorUtils
import com.google.android.material.color.MaterialColors
import com.dragony.depremcantasi.R
import kotlin.math.roundToInt

internal fun View.dp(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

internal fun View.sp(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

internal object Colors {
    fun primary(v: View) = MaterialColors.getColor(v, androidx.appcompat.R.attr.colorPrimary)
    fun onPrimary(v: View) = MaterialColors.getColor(v, com.google.android.material.R.attr.colorOnPrimary)
    fun onSurface(v: View) = MaterialColors.getColor(v, com.google.android.material.R.attr.colorOnSurface)
    fun onSurfaceVariant(v: View) = MaterialColors.getColor(v, com.google.android.material.R.attr.colorOnSurfaceVariant)
    fun glassFill(v: View) = MaterialColors.getColor(v, R.attr.deprem_glassFill)
    fun glassFillStrong(v: View) = MaterialColors.getColor(v, R.attr.deprem_glassFillStrong)
    fun glassStroke(v: View) = MaterialColors.getColor(v, R.attr.deprem_glassStroke)
}

/** Dokununca hafifçe küçülüp geri yaylanan basma animasyonu. */
object Press {
    @SuppressLint("ClickableViewAccessibility")
    fun attach(vararg views: View) {
        views.forEach { v ->
            v.setOnTouchListener { view, e ->
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN ->
                        view.animate().scaleX(0.95f).scaleY(0.95f).setDuration(90).start()
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        view.animate().scaleX(1f).scaleY(1f).setDuration(260)
                            .setInterpolator(OvershootInterpolator(3f)).start()
                }
                false
            }
        }
    }
}

/** iOS tarzı bölümlü seçici: kayan renkli "hap" ile seçenekler arasında geçiş. */
class SegmentedControl @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var items: List<String> = emptyList()
        set(value) {
            field = value
            if (selected >= value.size) selected = 0
            thumb = selected.toFloat()
            requestLayout()
            invalidate()
        }

    var selected = 0
        private set

    var onSelect: ((Int) -> Unit)? = null

    private var thumb = 0f
    private var anim: ValueAnimator? = null
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()

    init {
        isClickable = true
        isFocusable = true
        text.textSize = sp(13.5f)
        try {
            text.typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.inter_medium)
        } catch (e: Exception) { }
        text.isFakeBoldText = false
        stroke.strokeWidth = dp(1f)
    }

    fun select(index: Int, animate: Boolean = true) {
        if (index !in items.indices) return
        selected = index
        anim?.cancel()
        if (!animate) {
            thumb = index.toFloat()
            invalidate()
            return
        }
        anim = ValueAnimator.ofFloat(thumb, index.toFloat()).apply {
            duration = 320
            interpolator = OvershootInterpolator(1.2f)
            addUpdateListener { thumb = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = dp(42f).roundToInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (items.isEmpty()) return
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2f
        val pad = dp(3f)
        track.color = Colors.glassFill(this)
        stroke.color = Colors.glassStroke(this)
        rect.set(stroke.strokeWidth, stroke.strokeWidth, w - stroke.strokeWidth, h - stroke.strokeWidth)
        canvas.drawRoundRect(rect, r, r, track)
        canvas.drawRoundRect(rect, r, r, stroke)

        val seg = (w - pad * 2) / items.size
        val primary = Colors.primary(this)
        thumbPaint.color = primary
        rect.set(pad + thumb * seg, pad, pad + thumb * seg + seg, h - pad)
        canvas.drawRoundRect(rect, r - pad, r - pad, thumbPaint)
        // camın üst kenarında ince parlama
        thumbPaint.color = ColorUtils.setAlphaComponent(Color.WHITE, 46)
        rect.set(rect.left + dp(4f), rect.top + dp(1.5f), rect.right - dp(4f), rect.top + (h - pad * 2) / 2f)
        canvas.drawRoundRect(rect, r, r, thumbPaint)

        val onP = Colors.onPrimary(this)
        val onS = Colors.onSurface(this)
        val baseline = h / 2f - (text.descent() + text.ascent()) / 2f
        items.forEachIndexed { i, label ->
            val closeness = (1f - kotlin.math.abs(thumb - i)).coerceIn(0f, 1f)
            text.color = ColorUtils.blendARGB(onS, onP, closeness)
            text.isFakeBoldText = closeness > 0.5f
            val maxW = seg - dp(8f)
            var s = label
            while (s.length > 1 && text.measureText(s) > maxW) s = s.dropLast(1)
            if (s != label) s = s.dropLast(1) + "…"
            canvas.drawText(s, pad + seg * i + seg / 2f, baseline, text)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (items.isEmpty()) return false
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            val seg = width.toFloat() / items.size
            val i = (event.x / seg).toInt().coerceIn(0, items.size - 1)
            if (i != selected) {
                select(i)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onSelect?.invoke(i)
            }
            performClick()
        }
        return true
    }

    override fun performClick(): Boolean = super.performClick()
}

/** iOS tarzı aç/kapa düğmesi. */
class GlassSwitch @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : View(context, attrs) {

    var isChecked = false
        private set

    var onChange: ((Boolean) -> Unit)? = null

    private var pos = 0f
    private var anim: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    init {
        isClickable = true
        isFocusable = true
        setOnClickListener { toggle(true) }
    }

    fun setChecked(checked: Boolean, animate: Boolean = false) {
        isChecked = checked
        anim?.cancel()
        val target = if (checked) 1f else 0f
        if (!animate) {
            pos = target
            invalidate()
            return
        }
        anim = ValueAnimator.ofFloat(pos, target).apply {
            duration = 260
            interpolator = OvershootInterpolator(1.4f)
            addUpdateListener { pos = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun toggle(fromUser: Boolean) {
        setChecked(!isChecked, true)
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (fromUser) onChange?.invoke(isChecked)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(dp(52f).roundToInt(), dp(32f).roundToInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val p = pos.coerceIn(0f, 1f)
        val off = ColorUtils.setAlphaComponent(Colors.onSurfaceVariant(this), 70)
        paint.color = ColorUtils.blendARGB(off, Colors.primary(this), p)
        rect.set(0f, 0f, w, h)
        canvas.drawRoundRect(rect, h / 2f, h / 2f, paint)
        val inset = dp(2.5f)
        val knob = h - inset * 2
        val x = inset + (w - inset * 2 - knob) * pos
        paint.color = ColorUtils.setAlphaComponent(Color.BLACK, 30)
        canvas.drawCircle(x + knob / 2f, inset + knob / 2f + dp(1f), knob / 2f, paint)
        paint.color = Color.WHITE
        canvas.drawCircle(x + knob / 2f, inset + knob / 2f, knob / 2f, paint)
    }
}
