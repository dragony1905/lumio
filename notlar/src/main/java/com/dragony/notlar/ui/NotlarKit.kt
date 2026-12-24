package com.dragony.notlar.ui

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.dragony.notlar.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/* ---------------- Color labels ---------------- */

internal object NotlarLabels {
    /** 0 = no label; 1..6 red, orange, yellow, green, blue, purple (iOS system colors). */
    val colors = intArrayOf(
        0,
        0xFFFF3B30.toInt(),
        0xFFFF9500.toInt(),
        0xFFFFCC00.toInt(),
        0xFF34C759.toInt(),
        0xFF0A84FF.toInt(),
        0xFFAF52DE.toInt(),
    )
    val names = intArrayOf(
        R.string.notlar_color_none,
        R.string.notlar_color_red,
        R.string.notlar_color_orange,
        R.string.notlar_color_yellow,
        R.string.notlar_color_green,
        R.string.notlar_color_blue,
        R.string.notlar_color_purple,
    )

    @ColorInt
    fun color(i: Int): Int = colors.getOrElse(i) { 0 }
}

/* ---------------- Dates ---------------- */

internal object NotlarDates {

    private fun zone(): ZoneId = ZoneId.systemDefault()

    fun toLocal(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone())

    fun toMillis(t: LocalDateTime): Long = t.atZone(zone()).toInstant().toEpochMilli()

    fun locale(ctx: Context): Locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()

    fun time(ctx: Context, t: LocalDateTime): String {
        val pattern = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a"
        return t.format(DateTimeFormatter.ofPattern(pattern, locale(ctx)))
    }

    /** "Today", "Tomorrow", "Yesterday", a weekday within a week, else "27 Dec" (+ year if not this year). */
    fun day(ctx: Context, d: LocalDate): String {
        val today = LocalDate.now(zone())
        return when (d) {
            today -> ctx.getString(R.string.notlar_today)
            today.plusDays(1) -> ctx.getString(R.string.notlar_tomorrow)
            today.minusDays(1) -> ctx.getString(R.string.notlar_yesterday)
            else -> {
                val loc = locale(ctx)
                if (d.isAfter(today) && d.isBefore(today.plusDays(7))) {
                    d.dayOfWeek.getDisplayName(TextStyle.FULL, loc)
                } else {
                    val p = if (d.year == today.year) "d MMM" else "d MMM yyyy"
                    d.format(DateTimeFormatter.ofPattern(p, loc))
                }
            }
        }
    }

    /** "Tomorrow 09:00". */
    fun label(ctx: Context, ms: Long): String {
        val t = toLocal(ms)
        return ctx.getString(R.string.notlar_day_time, day(ctx, t.toLocalDate()), time(ctx, t))
    }

    /** Short day names for the date sheet's pills: "Fri 27". */
    fun pill(ctx: Context, d: LocalDate): Pair<String, String> {
        val today = LocalDate.now(zone())
        val top = when (d) {
            today -> ctx.getString(R.string.notlar_today)
            today.plusDays(1) -> ctx.getString(R.string.notlar_tomorrow)
            else -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, locale(ctx))
        }
        val bottom = d.format(DateTimeFormatter.ofPattern("d MMM", locale(ctx)))
        return top to bottom
    }

    fun today(): LocalDate = LocalDate.now(zone())

    /** Quick picks. */
    fun thisEvening(): LocalDateTime {
        val now = LocalDateTime.now(zone())
        val six = now.toLocalDate().atTime(18, 0)
        return if (now.isBefore(six.minusMinutes(30))) six
        else now.plusHours(1).withMinute(0).withSecond(0).withNano(0)
    }

    fun tomorrowMorning(): LocalDateTime = today().plusDays(1).atTime(9, 0)

    fun nextWeek(): LocalDateTime {
        var d = today().plusDays(1)
        while (d.dayOfWeek != DayOfWeek.MONDAY) d = d.plusDays(1)
        return d.atTime(9, 0)
    }
}

/* ---------------- Small helpers ---------------- */

internal fun Context.notlarHairline(): Int =
    notlarAlpha(notlarColor(R.attr.notlar_textPrimary, Color.BLACK), 0.10f)

/** Pads [content] by the system bars and the cutout, plus extra space. */
internal fun View.notlarApplyInsets(content: View, side: Int, top: Int, bottom: Int) {
    ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
        content.setPadding(
            bars.left + side,
            bars.top + top,
            bars.right + side,
            maxOf(bars.bottom, ime.bottom) + bottom,
        )
        insets
    }
}

internal fun View.notlarAsButton() {
    ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
        override fun onInitializeAccessibilityNodeInfo(
            host: View,
            info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat,
        ) {
            super.onInitializeAccessibilityNodeInfo(host, info)
            info.className = android.widget.Button::class.java.name
        }
    })
}

/** A round glass icon button (44dp), like the back / settings buttons. */
internal fun Context.notlarCircleButton(@DrawableRes icon: Int, desc: Int, tint: Int? = null): ImageView =
    ImageView(this).apply {
        layoutParams = LinearLayout.LayoutParams(notlarDp(44), notlarDp(44))
        background = NotlarGlass.circle(this@notlarCircleButton)
        setPadding(notlarDp(11), notlarDp(11), notlarDp(11), notlarDp(11))
        setImageResource(icon)
        imageTintList = ColorStateList.valueOf(tint ?: notlarColor(R.attr.notlar_textPrimary, Color.BLACK))
        contentDescription = getString(desc)
        isClickable = true
        isFocusable = true
        notlarPressSpring(0.9f)
    }

/** A small rounded chip, filled with [color] at a low alpha and its text in [color]. */
internal fun Context.notlarChip(text: String, @ColorInt color: Int, @DrawableRes icon: Int = 0): TextView =
    TextView(this).apply {
        this.text = text
        typeface = notlarFont(R.font.inter_semibold)
        textSize = 12f
        includeFontPadding = false
        setTextColor(color)
        gravity = Gravity.CENTER_VERTICAL
        setPadding(notlarDp(9), notlarDp(5), notlarDp(10), notlarDp(5))
        background = GradientDrawable().apply {
            cornerRadius = notlarDpf(999f)
            setColor(notlarAlpha(color, 0.14f))
        }
        if (icon != 0) {
            val d = getDrawable(icon)?.mutate()
            d?.setTint(color)
            d?.setBounds(0, 0, notlarDp(13), notlarDp(13))
            setCompoundDrawablesRelative(d, null, null, null)
            compoundDrawablePadding = notlarDp(4)
        }
    }

/** The accent call-to-action pill (white text on the accent gradient). */
internal fun Context.notlarAccentPill(text: String): TextView = TextView(this).apply {
    this.text = text
    typeface = notlarFont(R.font.inter_semibold)
    textSize = 16f
    includeFontPadding = false
    gravity = Gravity.CENTER
    setTextColor(Color.WHITE)
    background = NotlarGlass.accentPill(this@notlarAccentPill)
    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, notlarDp(52))
    isClickable = true
    isFocusable = true
    notlarAsButton()
    notlarPressSpring(0.96f)
}

/** A glass pill with plain text (secondary button). */
internal fun Context.notlarGlassPill(text: String): TextView = TextView(this).apply {
    this.text = text
    typeface = notlarFont(R.font.inter_semibold)
    textSize = 15f
    includeFontPadding = false
    gravity = Gravity.CENTER
    setTextColor(notlarColor(R.attr.notlar_textPrimary, Color.BLACK))
    background = NotlarGlass.pill(this@notlarGlassPill)
    setPadding(notlarDp(16), 0, notlarDp(16), 0)
    isClickable = true
    isFocusable = true
    notlarAsButton()
    notlarPressSpring(0.94f)
}

/* ---------------- Round check box ---------------- */

/**
 * iOS Reminders style round check: an empty ring, filled with the accent and a tick when done.
 * The fill pops with a little spring.
 */
class NotlarCheck @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.notlarDpf(1.8f)
    }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.notlarDpf(2.2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val path = Path()
    private var progress = 0f
    private var anim: ValueAnimator? = null

    @ColorInt
    var accent: Int = context.notlarColor(R.attr.notlar_accent, Color.BLUE)
        set(v) {
            field = v
            invalidate()
        }

    var checked = false
        private set

    init {
        ring.color = notlarAlpha(context.notlarColor(R.attr.notlar_textMuted, Color.GRAY), 0.7f)
        isClickable = true
        isFocusable = true
    }

    fun setChecked(v: Boolean, animate: Boolean) {
        if (v == checked && !animate) {
            progress = if (v) 1f else 0f
            invalidate()
            return
        }
        checked = v
        anim?.cancel()
        if (!animate) {
            progress = if (v) 1f else 0f
            invalidate()
            return
        }
        anim = ValueAnimator.ofFloat(progress, if (v) 1f else 0f).apply {
            duration = if (v) 380L else 200L
            interpolator = if (v) OvershootInterpolator(2.2f) else DecelerateInterpolator()
            addUpdateListener {
                progress = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val s = context.notlarDp(24)
        setMeasuredDimension(resolveSize(s, widthMeasureSpec), resolveSize(s, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val r = minOf(width, height) / 2f - context.notlarDpf(2f)
        canvas.drawCircle(cx, cy, r, ring)
        if (progress > 0.001f) {
            fill.color = accent
            canvas.drawCircle(cx, cy, r * progress.coerceAtMost(1.15f), fill)
            tick.alpha = (255 * progress.coerceIn(0f, 1f)).toInt()
            path.reset()
            path.moveTo(cx - r * 0.42f, cy + r * 0.02f)
            path.lineTo(cx - r * 0.1f, cy + r * 0.34f)
            path.lineTo(cx + r * 0.45f, cy - r * 0.3f)
            canvas.drawPath(path, tick)
        }
    }

    override fun getAccessibilityClassName(): CharSequence = android.widget.CheckBox::class.java.name

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.isCheckable = true
        info.isChecked = checked
    }

    override fun onDetachedFromWindow() {
        anim?.cancel()
        super.onDetachedFromWindow()
    }
}

/* ---------------- Glass sheet ---------------- */

/**
 * A bottom sheet made of one glass card that slides up, used for the "new" menu,
 * the long-press actions, the color picker and the date picker.
 */
internal class NotlarSheet(private val activity: Activity) {

    val dialog = Dialog(activity)
    val card: LinearLayout = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(activity.notlarDp(10), activity.notlarDp(10), activity.notlarDp(10), activity.notlarDp(10))
    }

    init {
        val radius = 30f
        val solid = GradientDrawable().apply {
            cornerRadius = activity.notlarDpf(radius)
            setColor(activity.notlarColor(android.R.attr.colorBackground, Color.WHITE))
        }
        card.background = LayerDrawable(arrayOf<Drawable>(solid, NotlarGlass.card(activity, radius)))
        card.clipToOutline = true
        val frame = FrameLayout(activity)
        val side = activity.notlarDp(10)
        frame.setPadding(side, 0, side, side)
        frame.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        frame.notlarApplyInsets(frame, side, 0, side)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(frame)
        dialog.setCanceledOnTouchOutside(true)
    }

    fun title(text: String): NotlarSheet {
        card.addView(TextView(activity).apply {
            this.text = text
            typeface = activity.notlarFont(R.font.inter_semibold)
            textSize = 13f
            letterSpacing = 0.06f
            isAllCaps = true
            includeFontPadding = false
            setTextColor(activity.notlarColor(R.attr.notlar_textMuted, Color.GRAY))
            setPadding(activity.notlarDp(12), activity.notlarDp(8), activity.notlarDp(12), activity.notlarDp(10))
            ViewCompat.setAccessibilityHeading(this, true)
        })
        return this
    }

    /** One tappable row with an icon tile. Closes the sheet and runs [onTap]. */
    @SuppressLint("ClickableViewAccessibility")
    fun action(
        @DrawableRes icon: Int,
        text: String,
        @ColorInt tint: Int = activity.notlarColor(R.attr.notlar_accent, Color.BLUE),
        destructive: Boolean = false,
        subtitle: String? = null,
        onTap: () -> Unit,
    ): NotlarSheet {
        val row = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = activity.notlarDp(56)
            setPadding(activity.notlarDp(12), activity.notlarDp(8), activity.notlarDp(12), activity.notlarDp(8))
            background = pressed()
            isClickable = true
            isFocusable = true
            notlarAsButton()
            notlarPressSpring(0.97f)
        }
        val color = if (destructive) RED else tint
        val tile = FrameLayout(activity).apply {
            background = NotlarGlass.iconTile(activity, color, 11f)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        tile.addView(ImageView(activity).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(color)
        }, FrameLayout.LayoutParams(activity.notlarDp(20), activity.notlarDp(20), Gravity.CENTER))
        row.addView(tile, LinearLayout.LayoutParams(activity.notlarDp(36), activity.notlarDp(36)))
        val texts = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(TextView(activity).apply {
            this.text = text
            typeface = activity.notlarFont(R.font.inter_medium)
            textSize = 16f
            includeFontPadding = false
            setTextColor(if (destructive) RED else activity.notlarColor(R.attr.notlar_textPrimary, Color.BLACK))
        })
        if (subtitle != null) {
            texts.addView(TextView(activity).apply {
                this.text = subtitle
                typeface = activity.notlarFont(R.font.inter_regular)
                textSize = 13f
                includeFontPadding = false
                setTextColor(activity.notlarColor(R.attr.notlar_textMuted, Color.GRAY))
                setPadding(0, activity.notlarDp(4), 0, 0)
            })
        }
        row.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = activity.notlarDp(14)
        })
        row.setOnClickListener {
            dismiss()
            onTap()
        }
        card.addView(row)
        return this
    }

    fun add(v: View, lp: LinearLayout.LayoutParams? = null): NotlarSheet {
        if (lp != null) card.addView(v, lp) else card.addView(v)
        return this
    }

    private fun pressed(): Drawable = android.graphics.drawable.StateListDrawable().apply {
        setExitFadeDuration(220)
        addState(
            intArrayOf(android.R.attr.state_pressed),
            GradientDrawable().apply {
                cornerRadius = activity.notlarDpf(16f)
                setColor(activity.notlarColor(R.attr.notlar_glassPressed, 0x14000000))
            },
        )
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }

    fun show(): NotlarSheet {
        if (activity.isFinishing || activity.isDestroyed) return this
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.BOTTOM)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (activity.notlarIsNight()) 0.55f else 0.3f)
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(w, false)
        }
        card.translationY = activity.notlarDpf(260f)
        card.alpha = 0f
        card.animate()
            .translationY(0f).alpha(1f)
            .setDuration(340L)
            .setInterpolator(OvershootInterpolator(0.9f))
            .start()
        return this
    }

    fun dismiss() {
        if (dialog.isShowing) dialog.dismiss()
    }

    companion object {
        const val RED = 0xFFFF3B30.toInt()
    }
}
