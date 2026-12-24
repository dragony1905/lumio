package com.dragony.alisverislistesi.ui.widget

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.Parcelable
import android.util.AttributeSet
import android.view.AbsSavedState
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import com.google.android.material.color.MaterialColors

/** iOS tarzı açma/kapama anahtarı (51dp x 31dp). */
class IosSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density: Float = resources.displayMetrics.density

    private val trackPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint: Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackRect: RectF = RectF()
    private val evaluator: ArgbEvaluator = ArgbEvaluator()

    private var onColor: Int = Color.parseColor("#34C759")
    private var offColor: Int = Color.parseColor("#E9E9EB")

    private var progress: Float = 0f
    private var animator: ValueAnimator? = null
    private var checkedState: Boolean = false

    /** Yalnızca kullanıcı dokunarak değiştirdiğinde çağrılır. */
    var onCheckedChange: ((Boolean) -> Unit)? = null

    var isChecked: Boolean
        get() = checkedState
        set(value) {
            setChecked(value, isAttachedToWindow && isLaidOut)
        }

    init {
        isClickable = true
        isFocusable = true
        thumbPaint.color = Color.WHITE
        shadowPaint.color = Color.argb(46, 0, 0, 0)
        resolveColors()
    }

    private fun dp(v: Float): Float = v * density

    private fun isDark(): Boolean {
        val mode: Int = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return mode == Configuration.UI_MODE_NIGHT_YES
    }

    private fun resolveColors() {
        onColor = MaterialColors.getColor(
            context,
            com.google.android.material.R.attr.colorPrimary,
            Color.parseColor("#34C759")
        )
        offColor = if (isDark()) Color.parseColor("#39393D") else Color.parseColor("#E9E9EB")
    }

    override fun onConfigurationChanged(newConfig: Configuration?) {
        super.onConfigurationChanged(newConfig)
        resolveColors()
        invalidate()
    }

    fun setChecked(checked: Boolean, animate: Boolean) {
        val target: Float = if (checked) 1f else 0f
        if (checked == checkedState) {
            if (!animate) {
                animator?.cancel()
                animator = null
                progress = target
                invalidate()
            }
            return
        }
        checkedState = checked
        animator?.cancel()
        animator = null
        if (animate) {
            val anim: ValueAnimator = ValueAnimator.ofFloat(progress, target)
            anim.duration = 220L
            anim.interpolator = DecelerateInterpolator()
            anim.addUpdateListener { a: ValueAnimator ->
                progress = a.animatedValue as Float
                invalidate()
            }
            animator = anim
            anim.start()
        } else {
            progress = target
            invalidate()
        }
    }

    override fun setEnabled(enabled: Boolean) {
        super.setEnabled(enabled)
        alpha = if (enabled) 1f else 0.45f
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w: Int = dp(51f).toInt()
        val h: Int = dp(31f).toInt()
        setMeasuredDimension(
            resolveSize(w + paddingLeft + paddingRight, widthMeasureSpec),
            resolveSize(h + paddingTop + paddingBottom, heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w: Float = dp(51f)
        val h: Float = dp(31f)
        val left: Float = (width - w) / 2f
        val top: Float = (height - h) / 2f
        trackRect.set(left, top, left + w, top + h)

        val p: Float = progress.coerceIn(0f, 1f)
        trackPaint.color = evaluator.evaluate(p, offColor, onColor) as Int
        val radius: Float = h / 2f
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint)

        val inset: Float = dp(2f)
        val r: Float = radius - inset
        val startX: Float = left + inset + r
        val endX: Float = left + w - inset - r
        val cx: Float = startX + (endX - startX) * p
        val cy: Float = top + radius

        // Yumuşak gölge: hafif aşağı kaydırılmış yarı saydam daire
        canvas.drawCircle(cx, cy + dp(1f), r + dp(0.5f), shadowPaint)
        canvas.drawCircle(cx, cy, r, thumbPaint)
    }

    override fun performClick(): Boolean {
        val newValue: Boolean = !checkedState
        setChecked(newValue, true)
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        onCheckedChange?.invoke(newValue)
        return super.performClick()
    }

    override fun getAccessibilityClassName(): CharSequence {
        return android.widget.Switch::class.java.name
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isCheckable = true
        info.isChecked = checkedState
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        progress = if (checkedState) 1f else 0f
        super.onDetachedFromWindow()
    }

    override fun onSaveInstanceState(): Parcelable? {
        val bundle = Bundle()
        bundle.putParcelable(KEY_SUPER, super.onSaveInstanceState())
        bundle.putBoolean(KEY_CHECKED, checkedState)
        return bundle
    }

    @Suppress("DEPRECATION")
    override fun onRestoreInstanceState(state: Parcelable?) {
        if (state is Bundle) {
            val superState: Parcelable = state.getParcelable<Parcelable>(KEY_SUPER) ?: AbsSavedState.EMPTY_STATE
            super.onRestoreInstanceState(superState)
            setChecked(state.getBoolean(KEY_CHECKED, false), false)
        } else {
            super.onRestoreInstanceState(state)
        }
    }

    private companion object {
        const val KEY_SUPER: String = "super"
        const val KEY_CHECKED: String = "checked"
    }
}
