package com.dragony.lumio.ui

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.dragony.lumio.R
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/* ---------------- Account look: buttons, fields, avatar ---------------- */

object LumioAccountUi {

    /** The accent gradient behind a primary button. */
    fun gradientButton(ctx: Context, radiusDp: Float = 18f): Drawable =
        GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(
                ctx.attrColor(R.attr.lumio_accent, Color.BLUE),
                ctx.attrColor(R.attr.lumio_accent2, Color.CYAN),
            ),
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpf(radiusDp)
        }

    /** A recessed glass text field; the stroke turns to the accent color while focused. */
    fun field(ctx: Context, focused: Boolean, radiusDp: Float = 16f): Drawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpf(radiusDp)
            setColor(ctx.attrColor(R.attr.lumio_trackFill, 0x12000000))
            if (focused) {
                setStroke(ctx.dp(2), ctx.attrColor(R.attr.lumio_accent, Color.BLUE))
            } else {
                setStroke(ctx.dp(1), ctx.attrColor(R.attr.lumio_glassStroke, Color.TRANSPARENT))
            }
        }

    /** A plain rounded fill, for chips and small buttons. */
    fun pill(ctx: Context, @ColorInt fill: Int, radiusDp: Float = 16f, @ColorInt stroke: Int = Color.TRANSPARENT): Drawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpf(radiusDp)
            setColor(fill)
            if (Color.alpha(stroke) != 0) setStroke(ctx.dp(1), stroke)
        }

    /** The round accent-gradient avatar background. */
    fun avatar(ctx: Context): Drawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                ctx.attrColor(R.attr.lumio_accent, Color.BLUE),
                ctx.attrColor(R.attr.lumio_accent2, Color.CYAN),
            ),
        ).apply { shape = GradientDrawable.OVAL }

    /** A glass card on an opaque base, for surfaces that float over a dimmed screen. */
    fun solidCard(ctx: Context, radiusDp: Float = 28f): Drawable {
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = ctx.dpf(radiusDp)
            setColor(ctx.attrColor(android.R.attr.colorBackground, if (ctx.isNight()) Color.BLACK else Color.WHITE))
        }
        return LayerDrawable(arrayOf<Drawable>(base, LumioGlass.card(ctx, radiusDp)))
    }

    /** A thin hairline color (text color at 10%). */
    @ColorInt
    fun hairline(ctx: Context): Int =
        (ctx.attrColor(R.attr.lumio_textPrimary, Color.BLACK) and 0x00FFFFFF) or (0x1A shl 24)

    /** The first letter of a username, upper-cased in the app language; null when there is none. */
    fun initial(ctx: Context, username: String?): String? {
        val c = username?.trim()?.firstOrNull { it.isLetterOrDigit() } ?: return null
        val locale: Locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()
        return c.toString().uppercase(locale)
    }

    /** Fades a view in from slightly below. */
    fun reveal(view: View) {
        view.alpha = 0f
        view.translationY = view.context.dpf(12f)
        view.animate().alpha(1f).translationY(0f).setDuration(360L)
            .setInterpolator(DecelerateInterpolator(2f)).start()
    }
}

/* ---------------- A small custom progress spinner ---------------- */

/** A rotating arc. Runs only while it is visible on screen. */
class LumioSpinner @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(2.4f)
        strokeCap = Paint.Cap.ROUND
    }
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(2.4f)
    }
    private val rect = RectF()
    private var t = 0f
    private var animator: ValueAnimator? = null

    @get:ColorInt
    var color: Int
        get() = arcPaint.color
        set(value) {
            arcPaint.color = value
            trackPaint.color = (value and 0x00FFFFFF) or (0x33 shl 24)
            invalidate()
        }

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        color = Color.WHITE
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        if (isVisible) startSpin() else stopSpin()
    }

    override fun onDetachedFromWindow() {
        stopSpin()
        super.onDetachedFromWindow()
    }

    private fun startSpin() {
        if (animator?.isRunning == true) return
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 1400L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener {
                t = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopSpin() {
        animator?.cancel()
        animator = null
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val half = arcPaint.strokeWidth / 2f
        rect.set(half, half, width - half, height - half)
        canvas.drawArc(rect, 0f, 360f, false, trackPaint)
        val start = (t * 720f) % 360f - 90f
        val sweep = 40f + 200f * abs(sin(PI * t)).toFloat()
        canvas.drawArc(rect, start, sweep, false, arcPaint)
    }
}

/* ---------------- Confirm dialog in Lumio's look ---------------- */

object LumioConfirmDialog {

    /**
     * Shows a glass confirm dialog. [danger] tints the confirm button red (for sign out, delete).
     * [onConfirm] runs after the dialog closes.
     */
    fun show(
        activity: Activity,
        @StringRes title: Int,
        @StringRes message: Int,
        @StringRes confirm: Int,
        @StringRes cancel: Int,
        danger: Boolean,
        onConfirm: () -> Unit,
    ): Dialog {
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = LayoutInflater.from(activity).inflate(R.layout.lumio_dialog_confirm, null, false)
        dialog.setContentView(view)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            setDimAmount(0.45f)
        }

        val card = view.findViewById<View>(R.id.lumio_dialog_card)
        card.background = LumioAccountUi.solidCard(activity, 28f)
        view.findViewById<TextView>(R.id.lumio_dialog_title).setText(title)
        view.findViewById<TextView>(R.id.lumio_dialog_message).setText(message)
        view.findViewById<TextView>(R.id.lumio_dialog_cancel_label).setText(cancel)
        view.findViewById<TextView>(R.id.lumio_dialog_confirm_label).setText(confirm)

        val cancelButton = view.findViewById<View>(R.id.lumio_dialog_cancel)
        cancelButton.background = LumioAccountUi.pill(
            activity,
            activity.attrColor(R.attr.lumio_trackFill, 0x12000000),
            16f,
            activity.attrColor(R.attr.lumio_glassStroke, Color.TRANSPARENT),
        )
        cancelButton.pressSpring(0.95f)
        cancelButton.setOnClickListener { dialog.dismiss() }

        val confirmButton = view.findViewById<View>(R.id.lumio_dialog_confirm)
        confirmButton.background = if (danger) {
            LumioAccountUi.pill(activity, ContextCompat.getColor(activity, R.color.lumio_danger), 16f)
        } else {
            LumioAccountUi.gradientButton(activity, 16f)
        }
        confirmButton.pressSpring(0.95f)
        confirmButton.setOnClickListener {
            dialog.dismiss()
            onConfirm()
        }

        card.alpha = 0f
        card.scaleX = 0.92f
        card.scaleY = 0.92f
        dialog.setOnShowListener {
            card.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(320L)
                .setInterpolator(OvershootInterpolator(1.4f))
                .start()
        }
        dialog.show()
        return dialog
    }
}
