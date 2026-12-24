package com.dragony.sutakibi.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StyleRes
import com.dragony.sutakibi.R

/* Small builders so the screens can be written in code with the same glass look everywhere. */

fun Context.label(@StyleRes style: Int, text: CharSequence = ""): TextView =
    TextView(this, null, 0, style).apply { this.text = text }

fun lp(w: Int, h: Int, block: LinearLayout.LayoutParams.() -> Unit = {}): LinearLayout.LayoutParams =
    LinearLayout.LayoutParams(w, h).apply(block)

const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

fun Context.vertical(block: LinearLayout.() -> Unit = {}): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        block()
    }

fun Context.horizontal(block: LinearLayout.() -> Unit = {}): LinearLayout =
    LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        block()
    }

/** A thin-line icon tinted with [color]. */
fun Context.icon(@DrawableRes res: Int, sizeDp: Int, color: Int): ImageView =
    ImageView(this).apply {
        setImageResource(res)
        imageTintList = ColorStateList.valueOf(color)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

/** A round glass button holding one icon. */
fun Context.circleButton(@DrawableRes res: Int, sizeDp: Int, desc: String, onClick: () -> Unit): FrameLayout =
    FrameLayout(this).apply {
        background = SuGlass.circle(this@circleButton)
        contentDescription = desc
        isClickable = true
        isFocusable = true
        val iconSize = (sizeDp * 0.46f).toInt()
        addView(
            icon(res, iconSize, attrColor(R.attr.su_textPrimary, Color.BLACK)),
            FrameLayout.LayoutParams(dp(iconSize), dp(iconSize), Gravity.CENTER),
        )
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
        pressSpring(0.9f)
        setOnClickListener {
            performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

/** A pill button. [primary] fills it with the accent gradient. */
fun Context.pill(text: String, primary: Boolean, @DrawableRes iconRes: Int? = null, onClick: () -> Unit): LinearLayout =
    horizontal {
        gravity = Gravity.CENTER
        background = if (primary) SuGlass.accentPill(this@pill) else SuGlass.trackPill(this@pill)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        minimumHeight = dp(36)
        val color = if (primary) Color.WHITE else attrColor(R.attr.su_textPrimary, Color.BLACK)
        if (iconRes != null) {
            addView(icon(iconRes, 16, color), lp(dp(16), dp(16)) { marginEnd = dp(6) })
        }
        addView(label(R.style.Su_Text_Body, text).apply {
            setTextColor(color)
            textSize = 14f
        })
        isClickable = true
        isFocusable = true
        contentDescription = text
        pressSpring(0.94f)
        setOnClickListener {
            performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            onClick()
        }
    }

/** A thin separator inside a grouped card, inset from the start like iOS lists. */
fun Context.hairline(startInsetDp: Int = 16): View =
    View(this).apply {
        setBackgroundColor(attrColor(R.attr.su_trackFill, 0x12000000))
        layoutParams = lp(MATCH, maxOf(1, dp(1) / 2 + 1)) { marginStart = dp(startInsetDp) }
    }

/** A small round tile with a tinted icon, used at the start of list rows. */
fun Context.iconTile(@DrawableRes res: Int, sizeDp: Int = 32): FrameLayout =
    FrameLayout(this).apply {
        val accent = attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(withAlpha(accent, 0.15f))
        }
        val iconSize = (sizeDp * 0.56f).toInt()
        addView(icon(res, iconSize, accent), FrameLayout.LayoutParams(dp(iconSize), dp(iconSize), Gravity.CENTER))
        layoutParams = lp(dp(sizeDp), dp(sizeDp))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
