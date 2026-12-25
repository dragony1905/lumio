package com.dragony.tarifdefteri.ui

import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.dragony.tarifdefteri.R

/** Glass pill chips: plain glass when off, accent gradient with white text when on. */
internal object TarifChips {

    fun make(ctx: Context, label: String, heightDp: Int = 38): TextView = TextView(ctx).apply {
        text = label
        gravity = Gravity.CENTER
        includeFontPadding = false
        textSize = 14f
        maxLines = 1
        minWidth = ctx.tarifDp(44)
        setPadding(ctx.tarifDp(15), 0, ctx.tarifDp(15), 0)
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ctx.tarifDp(heightDp))
        isClickable = true
        isFocusable = true
        tarifPressSpring(0.93f)
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: android.view.View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.CheckBox::class.java.name
                info.isCheckable = true
                info.isChecked = host.isSelected
            }
        })
        style(this, false)
    }

    fun style(v: TextView, on: Boolean) {
        val ctx = v.context
        v.isSelected = on
        v.background = if (on) TarifGlass.accentPill(ctx) else TarifGlass.pill(ctx)
        v.setTextColor(if (on) Color.WHITE else ctx.tarifColor(R.attr.tarif_textPrimary, Color.BLACK))
        v.typeface = ctx.tarifFont(if (on) R.font.inter_semibold else R.font.inter_medium)
    }
}
