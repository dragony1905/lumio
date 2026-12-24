package com.dragony.butcetakibi.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.annotation.AttrRes
import androidx.annotation.ColorInt
import androidx.annotation.ColorRes
import androidx.annotation.FontRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.Category
import com.google.android.material.color.MaterialColors

/* ---------------- Units & colors ---------------- */

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

fun Context.dpf(v: Float): Float = v * resources.displayMetrics.density

fun Context.spf(v: Float): Float =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

/** A fixed (non-themed) color resource. For switchable colors use [attrColor]. */
@ColorInt
fun Context.colorOf(@ColorRes id: Int): Int = ContextCompat.getColor(this, id)

/**
 * Resolves a color theme attribute (e.g. R.attr.butce_glassFill, R.attr.butce_brandColor, or
 * com.google.android.material.R.attr.colorOnSurface) against this context's theme.
 */
@ColorInt
fun Context.attrColor(@AttrRes attr: Int, @ColorInt fallback: Int = Color.MAGENTA): Int =
    MaterialColors.getColor(this, attr, fallback)

/** Same as [Context.attrColor], using the view's (possibly themed) context. */
@ColorInt
fun View.attrColor(@AttrRes attr: Int, @ColorInt fallback: Int = Color.MAGENTA): Int =
    MaterialColors.getColor(this.context, attr, fallback)

/** Resolves a boolean theme attribute, e.g. R.attr.butce_showGlassBlobs. */
fun Context.attrBool(@AttrRes attr: Int, fallback: Boolean): Boolean {
    val tv = TypedValue()
    if (!theme.resolveAttribute(attr, tv, true)) return fallback
    return if (tv.type == TypedValue.TYPE_INT_BOOLEAN) tv.data != 0 else fallback
}

/* ---------------- Font ---------------- */

/** Inter weights bundled in res/font, for text drawn on a Canvas. */
enum class InterWeight(@FontRes val res: Int) {
    REGULAR(R.font.inter_regular),
    MEDIUM(R.font.inter_medium),
    SEMIBOLD(R.font.inter_semibold),
    BOLD(R.font.inter_bold),
}

private val interCache = HashMap<InterWeight, Typeface>()

/** Inter in the given weight; falls back to the system sans-serif if the font cannot be loaded. */
fun Context.inter(weight: InterWeight = InterWeight.REGULAR): Typeface {
    interCache[weight]?.let { return it }
    val tf = try {
        ResourcesCompat.getFont(this, weight.res)
    } catch (e: Exception) {
        null
    } ?: Typeface.create(
        Typeface.SANS_SERIF,
        if (weight == InterWeight.BOLD || weight == InterWeight.SEMIBOLD) Typeface.BOLD else Typeface.NORMAL,
    )
    interCache[weight] = tf
    return tf
}

/* ---------------- Edge-to-edge ---------------- */

/**
 * Draws behind transparent system bars. [top] gets the status bar (and cutout) inset added to its
 * top padding, [bottom] the navigation bar / keyboard inset added to its bottom padding. Original
 * paddings are kept. Both may be the same view, or null.
 */
fun applyEdgeToEdge(activity: AppCompatActivity, top: View?, bottom: View?) {
    val window = activity.window
    WindowCompat.setDecorFitsSystemWindows(window, false)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isNavigationBarContrastEnforced = false
        window.isStatusBarContrastEnforced = false
    }
    val light = activity.resources.getBoolean(R.bool.butce_light_bars)
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = light
        isAppearanceLightNavigationBars = light
    }
    if (top != null && top === bottom) {
        padWithInsets(top, padTop = true, padBottom = true)
    } else {
        top?.let { padWithInsets(it, padTop = true, padBottom = false) }
        bottom?.let { padWithInsets(it, padTop = false, padBottom = true) }
    }
}

private fun padWithInsets(view: View, padTop: Boolean, padBottom: Boolean) {
    val l = view.paddingLeft
    val t = view.paddingTop
    val r = view.paddingRight
    val b = view.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        v.setPadding(
            l + bars.left,
            if (padTop) t + bars.top else t,
            r + bars.right,
            if (padBottom) b + maxOf(bars.bottom, ime.bottom) else b,
        )
        insets
    }
    requestInsetsWhenAttached(view)
}

/**
 * For scrolling content inside MainActivity: keeps the view's bottom padding (e.g. @dimen/nav_clearance)
 * and adds the system navigation bar inset, so the last row clears the floating nav pill and FAB.
 * Use with android:clipToPadding="false".
 */
fun padForBottomNav(view: View) {
    val b = view.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(view) { v, insets ->
        val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, b + bars.bottom)
        insets
    }
    requestInsetsWhenAttached(view)
}

internal fun requestInsetsWhenAttached(view: View) {
    if (view.isAttachedToWindow) ViewCompat.requestApplyInsets(view)
    else view.doOnAttach { ViewCompat.requestApplyInsets(it) }
}

/* ---------------- Badges & status ---------------- */

/** Shows the category emoji in a soft circle tinted with the category color (~22% alpha). */
fun categoryBadge(view: TextView, category: Category) {
    val ctx = view.context
    view.text = category.emoji
    view.gravity = Gravity.CENTER
    val bg = ContextCompat.getDrawable(ctx, R.drawable.butce_bg_circle)?.mutate()
    bg?.setTint(ColorUtils.setAlphaComponent(category.color, 56))
    view.background = bg
    view.contentDescription = ctx.getString(category.labelRes)
}

/** Tints a view's background (e.g. a bg_circle dot) with [color]. */
fun tintBackground(view: View, @ColorInt color: Int) {
    val bg = view.background?.mutate() ?: ContextCompat.getDrawable(view.context, R.drawable.butce_bg_circle)?.mutate()
    bg?.setTint(color)
    view.background = bg
}

/** Overdue (<0) red, due soon (0..3 days) amber, later indigo. Follows the theme. */
@ColorInt
fun dueColor(ctx: Context, daysLeft: Long): Int = ctx.attrColor(
    when {
        daysLeft < 0 -> R.attr.butce_statusOverdue
        daysLeft <= 3 -> R.attr.butce_statusDue
        else -> R.attr.butce_statusUpcoming
    },
    when {
        daysLeft < 0 -> 0xFFDC2626.toInt()
        daysLeft <= 3 -> 0xFFD97706.toInt()
        else -> 0xFF4F46E5.toInt()
    },
)

/* ---------------- Motion ---------------- */

fun animationsEnabled(): Boolean = ValueAnimator.areAnimatorsEnabled()

/**
 * Counts a money amount up from 0 to [target]. Returns the running animator (cancel it before
 * starting another on the same view), or null when it set the text immediately.
 */
fun animateMoney(view: TextView, target: Double, animate: Boolean = true): ValueAnimator? {
    val ctx = view.context
    if (!animate || !animationsEnabled() || target <= 0.0) {
        view.text = Money.format(ctx, target)
        return null
    }
    return ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 900L
        interpolator = DecelerateInterpolator(2f)
        addUpdateListener {
            val f = it.animatedValue as Float
            view.text = if (f >= 1f) Money.format(ctx, target)
            else Money.format(ctx, Math.round(target * f).toDouble())
        }
        start()
    }
}

/**
 * Press feedback: shrinks the view slightly while it is held and springs back on release.
 * Does not consume the touch, so clicks, long clicks and ripples keep working.
 * Replaces any OnTouchListener already set on the view.
 */
@SuppressLint("ClickableViewAccessibility")
fun View.pressable(scale: Float = 0.96f) {
    setOnTouchListener { v, event ->
        if (!v.isEnabled || !animationsEnabled()) return@setOnTouchListener false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(scale).scaleY(scale)
                .setDuration(110L).setInterpolator(DecelerateInterpolator()).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f)
                .setDuration(320L).setInterpolator(OvershootInterpolator(2.6f)).start()
        }
        false
    }
}

/** Soft fade + rise used when a screen's content first appears. */
fun View.revealUp(delayMs: Long = 0L) {
    if (!animationsEnabled()) return
    alpha = 0f
    translationY = context.dpf(14f)
    animate().alpha(1f).translationY(0f).setStartDelay(delayMs).setDuration(420L)
        .setInterpolator(DecelerateInterpolator(2f)).start()
}

/* ---------------- Navigation ---------------- */

/**
 * Opens the add/edit transaction screen. [txId] 0 = new. For a new one, [type] picks the
 * expense / income tab and [date] the default date (null = today).
 */
fun openEditTx(ctx: Context, txId: Long = 0L, type: com.dragony.butcetakibi.data.TxType? = null, date: java.time.LocalDate? = null) {
    val i = Intent(ctx, EditTransactionActivity::class.java)
    if (txId > 0) i.putExtra(EditTransactionActivity.EXTRA_TX, txId)
    type?.let { i.putExtra(EditTransactionActivity.EXTRA_TYPE, it.name) }
    date?.let { i.putExtra(EditTransactionActivity.EXTRA_DATE, it.toEpochDay()) }
    ctx.startActivity(i)
}

/** Green for income, red-ish for expense; follows the theme. */
@ColorInt
fun amountColor(ctx: Context, type: com.dragony.butcetakibi.data.TxType): Int =
    if (type == com.dragony.butcetakibi.data.TxType.INCOME) ctx.attrColor(R.attr.butce_statusPaid, 0xFF16A34A.toInt())
    else ctx.attrColor(com.google.android.material.R.attr.colorOnSurface)

/** "+₺1.250" / "−₺85,50" */
fun signedMoney(ctx: Context, tx: com.dragony.butcetakibi.data.Transaction): String =
    (if (tx.type == com.dragony.butcetakibi.data.TxType.INCOME) "+" else "−") + Money.format(ctx, tx.amount)

/** Budget usage color: under the warn % brand/green, near amber, over red. */
@ColorInt
fun usageColor(ctx: Context, used: Float): Int {
    val warn = com.dragony.butcetakibi.data.Settings.warnPercent(ctx) / 100f
    return when {
        used > 1f -> ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt())
        used >= warn -> ctx.attrColor(R.attr.butce_statusDue, 0xFFD97706.toInt())
        else -> ctx.attrColor(R.attr.butce_statusPaid, 0xFF16A34A.toInt())
    }
}
