package com.dragony.sutakibi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.FontRes
import androidx.annotation.RequiresApi
import androidx.core.content.res.ResourcesCompat
import com.dragony.sutakibi.R
import com.google.android.material.color.MaterialColors

/* ---------------- Units, theme values, fonts ---------------- */

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.spf(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

/** Resolves a color theme attribute such as R.attr.su_glassFill. */
@ColorInt
fun Context.attrColor(@AttrRes attr: Int, @ColorInt fallback: Int = Color.MAGENTA): Int =
    MaterialColors.getColor(this, attr, fallback)

/** Resolves a boolean theme attribute such as R.attr.su_showBlobs. */
fun Context.attrBool(@AttrRes attr: Int, fallback: Boolean): Boolean {
    val tv = TypedValue()
    if (!theme.resolveAttribute(attr, tv, true)) return fallback
    return if (tv.type == TypedValue.TYPE_INT_BOOLEAN) tv.data != 0 else fallback
}

fun Context.isNight(): Boolean =
    (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

/** One Inter weight from :core (R.font.inter_regular / _medium / _semibold / _bold). */
fun Context.interFont(@FontRes res: Int): Typeface =
    try {
        ResourcesCompat.getFont(this, res) ?: Typeface.DEFAULT
    } catch (e: Exception) {
        Typeface.DEFAULT
    }

@ColorInt
fun withAlpha(@ColorInt color: Int, alpha: Float): Int {
    val a = (alpha.coerceIn(0f, 1f) * 255).toInt()
    return (a shl 24) or (color and 0x00FFFFFF)
}

/* ---------------- Motion ---------------- */

/** Press feedback: shrinks while held and springs back with a little overshoot. */
@SuppressLint("ClickableViewAccessibility")
fun View.pressSpring(scale: Float = 0.96f) {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate()
                .scaleX(scale).scaleY(scale)
                .setDuration(110L)
                .setInterpolator(DecelerateInterpolator())
                .start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate()
                .scaleX(1f).scaleY(1f)
                .setDuration(420L)
                .setInterpolator(OvershootInterpolator(2.6f))
                .start()
        }
        false
    }
}

/* ---------------- Liquid Glass surfaces ---------------- */

object SuGlass {

    /** A glass card: translucent fill, 1dp light stroke and a sheen fading out towards the middle. */
    fun card(ctx: Context, radiusDp: Float = 26f): Drawable {
        val r = ctx.dpf(radiusDp)
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(ctx.attrColor(R.attr.su_glassFill, Color.TRANSPARENT))
            setStroke(ctx.dp(1), ctx.attrColor(R.attr.su_glassStroke, Color.TRANSPARENT))
        }
        val sheenColor = ctx.attrColor(R.attr.su_glassSheen, Color.TRANSPARENT)
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(sheenColor, sheenColor and 0x00FFFFFF, sheenColor and 0x00FFFFFF),
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
        }
        return LayerDrawable(arrayOf<Drawable>(base, sheen)).apply {
            val inset = ctx.dp(1)
            setLayerInset(1, inset, inset, inset, inset)
        }
    }

    /** A glass card that also shows a soft ripple when pressed. */
    fun pressableCard(ctx: Context, radiusDp: Float = 26f): Drawable {
        val mask = GradientDrawable().apply {
            cornerRadius = ctx.dpf(radiusDp)
            setColor(Color.WHITE)
        }
        val pressed = ctx.attrColor(R.attr.su_glassPressed, 0x14000000)
        return RippleDrawable(ColorStateList.valueOf(pressed), card(ctx, radiusDp), mask)
    }

    /** A round glass button background. */
    fun circle(ctx: Context): Drawable {
        val base = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ctx.attrColor(R.attr.su_glassFill, Color.TRANSPARENT))
            setStroke(ctx.dp(1), ctx.attrColor(R.attr.su_glassStroke, Color.TRANSPARENT))
        }
        val sheenColor = ctx.attrColor(R.attr.su_glassSheen, Color.TRANSPARENT)
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(sheenColor, sheenColor and 0x00FFFFFF),
        ).apply { shape = GradientDrawable.OVAL }
        return LayerDrawable(arrayOf<Drawable>(base, sheen)).apply {
            val inset = ctx.dp(1)
            setLayerInset(1, inset, inset, inset, inset)
        }
    }

    /** The accent-gradient round button (used for the floating + button). */
    fun accentCircle(ctx: Context): Drawable {
        val a1 = ctx.attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
        val a2 = ctx.attrColor(R.attr.su_accent2, a1)
        val base = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a1, a2)).apply {
            shape = GradientDrawable.OVAL
            setStroke(ctx.dp(1), 0x59FFFFFF)
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x4DFFFFFF, 0x00FFFFFF),
        ).apply { shape = GradientDrawable.OVAL }
        return LayerDrawable(arrayOf<Drawable>(base, sheen)).apply {
            val inset = ctx.dp(1)
            setLayerInset(1, inset, inset, inset, ctx.dp(18))
        }
    }

    /** A filled accent pill (primary buttons). */
    fun accentPill(ctx: Context): Drawable {
        val a1 = ctx.attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
        val a2 = ctx.attrColor(R.attr.su_accent2, a1)
        return GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(a1, a2)).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpf(100f)
        }
    }

    /** A recessed pill, the same tone as the segmented control's track. */
    fun trackPill(ctx: Context, radiusDp: Float = 100f): Drawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpf(radiusDp)
            setColor(ctx.attrColor(R.attr.su_trackFill, 0x12000000))
        }

    /** A small accent-tinted pill for counters and badges. */
    fun tintPill(ctx: Context): Drawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpf(100f)
            setColor(withAlpha(ctx.attrColor(R.attr.su_accent, 0xFF2563EB.toInt()), 0.16f))
        }

    /** Blurs the view's own drawing on Android 12+; no-op on older versions. */
    fun blur(view: View, radius: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Api31.blur(view, radius)
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private object Api31 {
        fun blur(view: View, radius: Float) {
            view.setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
        }
    }
}
