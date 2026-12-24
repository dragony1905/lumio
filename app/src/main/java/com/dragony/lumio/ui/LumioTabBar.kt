package com.dragony.lumio.ui

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.AttributeSet
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import com.dragony.lumio.R
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/**
 * Floating Liquid Glass tab bar: a translucent rounded pill with a light stroke and a sheen, and
 * one icon + label per tab. An accent-tinted glass "lens" sits behind the selected tab and slides
 * (with a little liquid stretch) to the tapped one; the icon and label colors follow the lens.
 *
 * [setTabs] sets the tabs, [setSelectedIndex] selects without calling the listener,
 * [setOnTabSelectedListener] is called only when the user picks a different tab.
 */
class LumioTabBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : FrameLayout(context, attrs, defStyleAttr) {

    class Tab(@DrawableRes val icon: Int, val label: String)

    private val row = LinearLayout(context)
    private val items = ArrayList<LinearLayout>()
    private val icons = ArrayList<ImageView>()
    private val labels = ArrayList<TextView>()

    private val accent = context.attrColor(R.attr.lumio_accent, Color.BLUE)
    private val muted = context.attrColor(R.attr.lumio_textMuted, Color.GRAY)
    private val lens: Drawable = lensDrawable()
    private val lensInsetV = context.dp(6)
    private val lensInsetH = context.dpf(3f)
    private val maxBarWidth = context.dp(520)
    private val labelRegular = context.interFont(R.font.inter_medium)
    private val labelSelected = context.interFont(R.font.inter_semibold)

    private var selected = 0
    private var lensPos = 0f
    private var stretch = 0f
    private var animator: ValueAnimator? = null
    private var listener: ((Int) -> Unit)? = null
    private var reselectListener: ((Int) -> Unit)? = null

    val selectedIndex: Int get() = selected

    init {
        background = barBackground()
        clipToOutline = true
        row.orientation = LinearLayout.HORIZONTAL
        row.setPadding(context.dp(4), 0, context.dp(4), 0)
        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun setTabs(tabs: List<Tab>) {
        row.removeAllViews()
        items.clear()
        icons.clear()
        labels.clear()
        tabs.forEachIndexed { i, t ->
            val item = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                contentDescription = t.label
                setOnClickListener { pick(i) }
                pressSpring(0.88f)
            }
            val icon = ImageView(context).apply {
                setImageResource(t.icon)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            item.addView(icon, LinearLayout.LayoutParams(context.dp(24), context.dp(24)))
            val label = TextView(context).apply {
                text = t.label
                textSize = 11f
                typeface = labelRegular
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                includeFontPadding = false
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            item.addView(
                label,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = context.dp(4) },
            )
            row.addView(item, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
            items += item
            icons += icon
            labels += label
        }
        selected = selected.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
        lensPos = selected.toFloat()
        stretch = 0f
        applyColors()
        applySelection()
        invalidate()
    }

    fun setSelectedIndex(index: Int, animate: Boolean = false) {
        if (items.isEmpty()) {
            selected = index.coerceAtLeast(0)
            return
        }
        val i = index.coerceIn(0, items.size - 1)
        if (i == selected) {
            // Already there, or already sliding there
            if (animator?.isRunning != true) {
                lensPos = i.toFloat()
                stretch = 0f
                applyColors()
                invalidate()
            }
            return
        }
        selected = i
        applySelection()
        if (animate && isLaidOut) {
            slideTo(i)
        } else {
            animator?.cancel()
            lensPos = i.toFloat()
            stretch = 0f
            applyColors()
            invalidate()
        }
    }

    fun setOnTabSelectedListener(l: ((Int) -> Unit)?) {
        listener = l
    }

    /** Called when the already selected tab is tapped again (for example to scroll to the top). */
    fun setOnTabReselectedListener(l: ((Int) -> Unit)?) {
        reselectListener = l
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // On tablets and in landscape the bar stays a compact pill
        val size = MeasureSpec.getSize(widthMeasureSpec)
        val spec = if (size > maxBarWidth) {
            MeasureSpec.makeMeasureSpec(maxBarWidth, MeasureSpec.EXACTLY)
        } else {
            widthMeasureSpec
        }
        super.onMeasure(spec, heightMeasureSpec)
    }

    override fun dispatchDraw(canvas: Canvas) {
        // The lens goes under the icons and labels
        if (items.isNotEmpty() && width > 0) {
            val i0 = floor(lensPos).toInt().coerceIn(0, items.size - 1)
            val i1 = (i0 + 1).coerceAtMost(items.size - 1)
            val f = (lensPos - i0).coerceIn(0f, 1f)
            val left = lerp(itemLeft(i0), itemLeft(i1), f)
            val right = lerp(itemRight(i0), itemRight(i1), f)
            if (right > left) {
                val cx = (left + right) / 2f
                val cy = height / 2f
                canvas.save()
                canvas.scale(1f + 0.14f * stretch, 1f - 0.06f * stretch, cx, cy)
                lens.setBounds(left.toInt(), lensInsetV, right.toInt(), height - lensInsetV)
                lens.draw(canvas)
                canvas.restore()
            }
        }
        super.dispatchDraw(canvas)
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        super.onDetachedFromWindow()
    }

    private fun itemLeft(i: Int): Float = row.left + items[i].left + lensInsetH

    private fun itemRight(i: Int): Float = row.left + items[i].right - lensInsetH

    private fun lerp(a: Float, b: Float, f: Float): Float = a + (b - a) * f

    private fun pick(i: Int) {
        if (i == selected) {
            reselectListener?.invoke(i)
            return
        }
        selected = i
        applySelection()
        slideTo(i)
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        listener?.invoke(i)
    }

    private fun slideTo(i: Int) {
        animator?.cancel()
        val from = lensPos
        val to = i.toFloat()
        // A longer jump takes a little longer, like a drop of liquid moving across
        val distance = abs(to - from).coerceAtMost(4f)
        animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = (300L + 45L * distance).toLong()
            interpolator = android.view.animation.PathInterpolator(0.32f, 0.72f, 0f, 1f)
            addUpdateListener {
                val t = it.animatedValue as Float
                lensPos = from + (to - from) * t
                stretch = sin(PI * t).toFloat() * (distance / 4f + 0.5f).coerceAtMost(1f)
                applyColors()
                invalidate()
            }
            start()
        }
    }

    /** Icon and label colors follow the lens: the closer it is, the more accent. */
    private fun applyColors() {
        for (i in items.indices) {
            val w = (1f - abs(lensPos - i)).coerceIn(0f, 1f)
            val c = ColorUtils.blendARGB(muted, accent, w)
            icons[i].imageTintList = ColorStateList.valueOf(c)
            labels[i].setTextColor(c)
        }
    }

    private fun applySelection() {
        for (i in items.indices) {
            val on = i == selected
            items[i].isSelected = on
            labels[i].typeface = if (on) labelSelected else labelRegular
        }
    }

    /**
     * The bar: a mostly opaque base of the window color (so cards scrolling underneath stay
     * quiet), the glass fill and 1dp light stroke on top, then a sheen fading from the top edge.
     * In the plain black / white modes the glass fill is already opaque and the sheen transparent.
     */
    private fun barBackground(): Drawable {
        val r = context.dpf(32f)
        val plain = !context.attrBool(R.attr.lumio_showBlobs, true)
        val window = context.attrColor(android.R.attr.colorBackground, Color.WHITE)
        val base = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(if (plain) window else ColorUtils.setAlphaComponent(window, 0xD6))
        }
        val glass = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(context.attrColor(R.attr.lumio_glassFill, Color.TRANSPARENT))
            setStroke(context.dp(1), context.attrColor(R.attr.lumio_glassStroke, Color.TRANSPARENT))
        }
        val sheenColor = context.attrColor(R.attr.lumio_glassSheen, Color.TRANSPARENT)
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(sheenColor, sheenColor and 0x00FFFFFF, sheenColor and 0x00FFFFFF),
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
        }
        return LayerDrawable(arrayOf<Drawable>(base, glass, sheen)).apply {
            val inset = context.dp(1)
            setLayerInset(2, inset, inset, inset, inset)
        }
    }

    /** The accent-tinted glass lens behind the selected tab. */
    private fun lensDrawable(): Drawable {
        val r = context.dpf(26f)
        val night = context.isNight()
        val fill = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
            setColor(ColorUtils.setAlphaComponent(accent, if (night) 0x3D else 0x29))
            setStroke(context.dp(1), ColorUtils.setAlphaComponent(accent, if (night) 0x66 else 0x4D))
        }
        val sheenTop = if (night) 0x33FFFFFF else 0x66FFFFFF
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(sheenTop, 0x00FFFFFF, 0x00FFFFFF),
        ).apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = r
        }
        return LayerDrawable(arrayOf<Drawable>(fill, sheen)).apply {
            val inset = context.dp(1)
            setLayerInset(1, inset, inset, inset, inset)
        }
    }
}
