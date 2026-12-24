package com.dragony.alisverislistesi.ui.widget

import android.annotation.SuppressLint
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator

/**
 * iOS benzeri "basınca küçül, bırakınca yaylanarak geri gel" efekti.
 * Dinleyici false döndürür, böylece normal tıklama olayları çalışmaya devam eder.
 */
@SuppressLint("ClickableViewAccessibility")
fun View.pressable(scale: Float = 0.95f, haptic: Boolean = true) {
    setOnTouchListener { v: View, event: MotionEvent ->
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                v.animate().cancel()
                v.animate()
                    .scaleX(scale)
                    .scaleY(scale)
                    .setDuration(90L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
                if (haptic) {
                    v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                v.animate().cancel()
                v.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(OvershootInterpolator(2f))
                    .start()
            }
            else -> Unit
        }
        false
    }
}

/** Kısa dokunsal geri bildirim. */
fun View.haptic() {
    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
}
