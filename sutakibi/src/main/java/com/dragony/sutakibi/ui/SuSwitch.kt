package com.dragony.sutakibi.ui

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import com.dragony.sutakibi.R

/**
 * iOS-style switch drawn on a canvas: a pill track that fills with the accent and a white thumb
 * that slides across with a soft shadow. Tapping toggles it; [setOnCheckedChangeListener] hears
 * only the user's changes, [setChecked] with notify = false changes it silently.
 */
class SuSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val offColor = context.attrColor(R.attr.su_trackFill, 0x22000000)
    private val onColor = context.attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
    private val evaluator = ArgbEvaluator()

    private var checked = false
    private var pos = 0f
    private var animator: ValueAnimator? = null
    private var listener: ((Boolean) -> Unit)? = null

    val isChecked: Boolean get() = checked

    init {
        isClickable = true
        isFocusable = true
        strokePaint.style = Paint.Style.STROKE
        strokePaint.strokeWidth = context.dpf(1f)
        strokePaint.color = context.attrColor(R.attr.su_glassStroke, Color.TRANSPARENT)
        thumbPaint.color = Color.WHITE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            thumbPaint.setShadowLayer(context.dpf(3f), 0f, context.dpf(1.5f), 0x40000000)
        }
        setOnClickListener {
            setChecked(!checked, animate = true, notify = true)
            performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    fun setOnCheckedChangeListener(l: ((Boolean) -> Unit)?) {
        listener = l
    }

    fun setChecked(value: Boolean, animate: Boolean = false, notify: Boolean = false) {
        if (value == checked) {
            if (animator?.isRunning != true) {
                pos = if (value) 1f else 0f
                invalidate()
            }
            return
        }
        checked = value
        animator?.cancel()
        animator = null
        val target = if (value) 1f else 0f
        if (animate && isLaidOut && ValueAnimator.areAnimatorsEnabled()) {
            animator = ValueAnimator.ofFloat(pos, target).apply {
                duration = 260L
                interpolator = PathInterpolator(0.32f, 0.72f, 0f, 1f)
                addUpdateListener {
                    pos = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else {
            pos = target
            invalidate()
        }
        if (notify) listener?.invoke(value)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(context.dp(52), widthMeasureSpec),
            resolveSize(context.dp(32), heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val half = strokePaint.strokeWidth / 2f
        rect.set(half, half, w - half, h - half)
        val r = rect.height() / 2f
        trackPaint.color = evaluator.evaluate(pos, offColor, onColor) as Int
        canvas.drawRoundRect(rect, r, r, trackPaint)
        if (pos < 0.5f) canvas.drawRoundRect(rect, r, r, strokePaint)
        val pad = context.dpf(2.5f)
        val tr = h / 2f - pad
        val cx = pad + tr + (w - 2 * pad - 2 * tr) * pos
        canvas.drawCircle(cx, h / 2f, tr, thumbPaint)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = "android.widget.Switch"
        info.isCheckable = true
        info.isChecked = checked
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }
}
