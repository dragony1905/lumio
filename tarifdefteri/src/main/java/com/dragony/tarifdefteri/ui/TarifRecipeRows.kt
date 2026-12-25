package com.dragony.tarifdefteri.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import com.dragony.tarifdefteri.R

/** Small views shared by the recipe detail screen and the shopping sheet. */
internal object TarifRecipeRows {

    /** A round check circle (empty ring when off, accent disc with a tick when on). */
    fun checkCircle(ctx: Context, sizeDp: Int = 24): ImageView = ImageView(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(ctx.tarifDp(sizeDp), ctx.tarifDp(sizeDp))
        setPadding(ctx.tarifDp(5), ctx.tarifDp(5), ctx.tarifDp(5), ctx.tarifDp(5))
        scaleType = ImageView.ScaleType.FIT_CENTER
        setImageResource(R.drawable.tarif_ic_check)
        imageTintList = ColorStateList.valueOf(Color.WHITE)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setChecked(this, false, false)
    }

    fun setChecked(iv: ImageView, on: Boolean, animate: Boolean) {
        val ctx = iv.context
        val accent = ctx.tarifColor(R.attr.tarif_accent, Color.BLUE)
        val muted = ctx.tarifColor(R.attr.tarif_textMuted, Color.GRAY)
        iv.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (on) {
                setColor(accent)
            } else {
                setColor(Color.TRANSPARENT)
                setStroke(ctx.tarifDp(2), tarifAlpha(muted, 0.55f))
            }
        }
        iv.imageAlpha = if (on) 255 else 0
        if (animate) {
            iv.animate().cancel()
            iv.scaleX = 0.7f
            iv.scaleY = 0.7f
            iv.animate()
                .scaleX(1f).scaleY(1f)
                .setDuration(320L)
                .setInterpolator(OvershootInterpolator(3f))
                .start()
        }
    }

    /** Strike-through + muted look for a "gathered" ingredient. */
    fun setStruck(tv: TextView, on: Boolean) {
        tv.paintFlags = if (on) tv.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else tv.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
    }

    /** A 1px hairline divider in the text color. */
    fun hairline(ctx: Context, startMarginDp: Int = 0): View = View(ctx).apply {
        setBackgroundColor(tarifAlpha(ctx.tarifColor(R.attr.tarif_textPrimary, Color.BLACK), 0.08f))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ctx.tarifDp(1)).apply {
            marginStart = ctx.tarifDp(startMarginDp)
        }
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /** A non-tappable glass pill label (category chip, badges). */
    fun labelPill(ctx: Context, text: String, @ColorInt tint: Int? = null): TextView = TextView(ctx).apply {
        this.text = text
        textSize = 13.5f
        typeface = ctx.tarifFont(R.font.inter_semibold)
        includeFontPadding = false
        gravity = Gravity.CENTER
        maxLines = 1
        setPadding(ctx.tarifDp(13), 0, ctx.tarifDp(13), 0)
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ctx.tarifDp(32))
        if (tint == null) {
            background = TarifGlass.pill(ctx)
            setTextColor(ctx.tarifColor(R.attr.tarif_textPrimary, Color.BLACK))
        } else {
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = ctx.tarifDpf(999f)
                setColor(tarifAlpha(tint, 0.16f))
                setStroke(ctx.tarifDp(1), tarifAlpha(tint, 0.35f))
            }
            setTextColor(tint)
        }
    }

    /** A small glass chip with an icon and a text ("⏱ 15 dk"). */
    fun iconChip(ctx: Context, @DrawableRes icon: Int, text: String): LinearLayout {
        val accent = ctx.tarifColor(R.attr.tarif_accent, Color.BLUE)
        val chip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = TarifGlass.pill(ctx)
            setPadding(ctx.tarifDp(10), 0, ctx.tarifDp(12), 0)
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ctx.tarifDp(30))
        }
        chip.addView(ImageView(ctx).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(accent)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            layoutParams = LinearLayout.LayoutParams(ctx.tarifDp(15), ctx.tarifDp(15))
        })
        chip.addView(TextView(ctx).apply {
            this.text = text
            textSize = 13f
            typeface = ctx.tarifFont(R.font.inter_semibold)
            includeFontPadding = false
            setTextColor(ctx.tarifColor(R.attr.tarif_textPrimary, Color.BLACK))
            maxLines = 1
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = ctx.tarifDp(6)
            }
        })
        return chip
    }

    /** A round accent disc with a number in it (step numbers). */
    fun numberDisc(ctx: Context, n: Int, sizeDp: Int = 30): FrameLayout {
        val a1 = ctx.tarifColor(R.attr.tarif_accent, Color.BLUE)
        val a2 = ctx.tarifColor(R.attr.tarif_accent2, a1)
        val disc = FrameLayout(ctx).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a1, a2)).apply {
                shape = GradientDrawable.OVAL
            }
            layoutParams = LinearLayout.LayoutParams(ctx.tarifDp(sizeDp), ctx.tarifDp(sizeDp))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        disc.addView(TextView(ctx).apply {
            text = n.toString()
            textSize = 14f
            typeface = ctx.tarifFont(R.font.inter_bold)
            includeFontPadding = false
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER,
            )
        })
        return disc
    }
}
