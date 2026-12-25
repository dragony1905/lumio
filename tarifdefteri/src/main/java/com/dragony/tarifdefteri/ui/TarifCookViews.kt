package com.dragony.tarifdefteri.ui

import android.content.Context
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.ScrollView
import kotlin.math.abs

/**
 * The cook card's scroll view: scrolls a long step vertically as usual, and reports a clear
 * horizontal fling through [onSwipe] (+1 = to the next page, -1 = to the previous one).
 */
class TarifCookSwipeScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : ScrollView(context, attrs, defStyleAttr) {

    var onSwipe: ((Int) -> Unit)? = null

    private var downX = 0f
    private var downY = 0f
    private val minDistance = context.tarifDpf(56f)
    private val minVelocity = context.tarifDpf(380f)

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val dx = e2.rawX - downX
            val dy = e2.rawY - downY
            if (abs(dx) < minDistance) return false
            if (abs(dx) < abs(dy) * 1.4f) return false
            if (abs(velocityX) < minVelocity || abs(velocityX) < abs(velocityY)) return false
            onSwipe?.invoke(if (dx < 0) 1 else -1)
            return true
        }
    })

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            downX = ev.rawX
            downY = ev.rawY
        }
        detector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }
}

/** A ScrollView that stops growing at [maxHeightPx] (0 = no limit); used in the ingredients sheet. */
class TarifCookMaxHeightScrollView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : ScrollView(context, attrs, defStyleAttr) {

    var maxHeightPx: Int = 0
        set(v) {
            field = v
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        var hSpec = heightMeasureSpec
        if (maxHeightPx > 0) {
            val mode = MeasureSpec.getMode(heightMeasureSpec)
            val size = MeasureSpec.getSize(heightMeasureSpec)
            val limit = if (mode == MeasureSpec.UNSPECIFIED) maxHeightPx else minOf(size, maxHeightPx)
            hSpec = MeasureSpec.makeMeasureSpec(limit, MeasureSpec.AT_MOST)
        }
        super.onMeasure(widthMeasureSpec, hSpec)
    }
}
