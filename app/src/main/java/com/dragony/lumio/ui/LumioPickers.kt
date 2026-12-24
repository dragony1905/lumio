package com.dragony.lumio.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator
import androidx.annotation.ColorInt
import com.dragony.lumio.R
import com.dragony.lumio.core.LumioPrefs

/* Shared touch handling: a tap (not a scroll) picks the cell under the finger; a click that
   doesn't come from touch (TalkBack, keyboard) moves to the next cell. */
abstract class LumioCellPicker @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    protected abstract val count: Int
    protected var selected = 0
    private var clickFromTouch = false
    private var listener: ((Int) -> Unit)? = null

    /** 0..1, plays when the selection changes. */
    protected var pop = 1f
    private var popAnimator: ValueAnimator? = null

    init {
        isClickable = true
        isFocusable = true
    }

    protected abstract fun cellAt(x: Float): Int

    protected abstract fun labelOf(index: Int): String

    fun setSelectedIndex(index: Int) {
        selected = index.coerceIn(0, (count - 1).coerceAtLeast(0))
        updateDescription()
        invalidate()
    }

    protected fun setOnPickedListener(l: ((Int) -> Unit)?) {
        listener = l
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled || count == 0) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val i = cellAt(event.x).coerceIn(0, count - 1)
                clickFromTouch = true
                performClick()
                clickFromTouch = false
                pick(i)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        val handled = super.performClick()
        if (!clickFromTouch && count > 0) pick((selected + 1) % count)
        return handled
    }

    private fun pick(i: Int) {
        if (i == selected) return
        selected = i
        updateDescription()
        performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        popAnimator?.cancel()
        popAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 360L
            interpolator = OvershootInterpolator(2.2f)
            addUpdateListener {
                pop = it.animatedValue as Float
                invalidate()
            }
            start()
        }
        listener?.invoke(i)
    }

    protected fun updateDescription() {
        if (count == 0) return
        contentDescription = context.getString(R.string.lumio_selected, labelOf(selected))
    }

    override fun onDetachedFromWindow() {
        popAnimator?.cancel()
        super.onDetachedFromWindow()
    }
}

/**
 * Five small preview tiles: System (half light, half dark), Light, Dark, Pure black, Pure white.
 * The selected tile gets a ring in the accent color.
 */
class LumioThemeModePicker @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LumioCellPicker(context, attrs, defStyleAttr) {

    private class Preview(@ColorInt val bg: Int, @ColorInt val card: Int, @ColorInt val line: Int)

    private val light = Preview(0xFFF1F3F9.toInt(), 0xFFFFFFFF.toInt(), 0xFFD3D8E3.toInt())
    private val dark = Preview(0xFF161821.toInt(), 0xFF2B2E39.toInt(), 0xFF464A59.toInt())
    private val black = Preview(0xFF000000.toInt(), 0xFF1C1C1E.toInt(), 0xFF3A3A3C.toInt())
    private val white = Preview(0xFFFFFFFF.toInt(), 0xFFF2F2F7.toInt(), 0xFFDEDEE4.toInt())

    private val labels: List<String> = listOf(
        R.string.lumio_mode_system,
        R.string.lumio_mode_light,
        R.string.lumio_mode_dark,
        R.string.lumio_mode_black,
        R.string.lumio_mode_white,
    ).map { context.getString(it) }

    override val count: Int get() = labels.size

    /** Ring and dot color. */
    @ColorInt
    var accentColor: Int = context.attrColor(R.attr.lumio_accent, Color.BLUE)
        set(value) {
            field = value
            ringPaint.color = value
            invalidate()
        }

    private val ringPad = context.dpf(6f)
    private val gap = context.dpf(10f)
    private val tileRadius = context.dpf(14f)
    private val labelGap = context.dpf(8f)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1f)
        val t = context.attrColor(R.attr.lumio_textPrimary, Color.BLACK)
        color = (t and 0x00FFFFFF) or (0x26 shl 24)
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(2f)
        color = accentColor
    }
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_medium)
        textSize = context.spf(12f)
        textAlign = Paint.Align.CENTER
        color = context.attrColor(R.attr.lumio_textMuted, Color.GRAY)
    }
    private val textPaintSelected = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_semibold)
        textSize = context.spf(12f)
        textAlign = Paint.Align.CENTER
        color = context.attrColor(R.attr.lumio_textPrimary, Color.BLACK)
    }
    private val rect = RectF()
    private val inner = RectF()
    private val clip = Path()

    /** Called with the picked mode id ("system", "light", "dark", "black", "white"). */
    fun setOnModePickedListener(l: (String) -> Unit) {
        setOnPickedListener { i -> l(LumioPrefs.modes[i]) }
    }

    fun setMode(mode: String) = setSelectedIndex(LumioPrefs.modes.indexOf(mode).coerceAtLeast(0))

    override fun labelOf(index: Int): String = labels[index]

    private fun tileWidth(w: Float): Float = (w - 2 * ringPad - gap * (count - 1)) / count

    override fun cellAt(x: Float): Int = ((x - ringPad + gap / 2f) / (tileWidth(width.toFloat()) + gap)).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = resolveSize(context.dp(320), widthMeasureSpec)
        val tileH = tileWidth(w.toFloat()) * 1.32f
        val fm = textPaint.fontMetrics
        val h = (2 * ringPad + tileH + labelGap + (fm.descent - fm.ascent) + context.dpf(2f)).toInt()
        setMeasuredDimension(w, resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val tileW = tileWidth(width.toFloat())
        val tileH = tileW * 1.32f
        val fm = textPaint.fontMetrics
        val baseline = ringPad + tileH + labelGap - fm.ascent
        for (i in 0 until count) {
            val x0 = ringPad + i * (tileW + gap)
            rect.set(x0, ringPad, x0 + tileW, ringPad + tileH)

            canvas.save()
            clip.reset()
            clip.addRoundRect(rect, tileRadius, tileRadius, Path.Direction.CW)
            canvas.clipPath(clip)
            when (LumioPrefs.modes[i]) {
                "system" -> {
                    drawPreview(canvas, rect, light)
                    canvas.clipRect(rect.centerX(), rect.top, rect.right, rect.bottom)
                    drawPreview(canvas, rect, dark)
                }
                "light" -> drawPreview(canvas, rect, light)
                "dark" -> drawPreview(canvas, rect, dark)
                "black" -> drawPreview(canvas, rect, black)
                else -> drawPreview(canvas, rect, white)
            }
            canvas.restore()
            canvas.drawRoundRect(rect, tileRadius, tileRadius, outline)

            if (i == selected) {
                val grow = context.dpf(4f) * (0.4f + 0.6f * pop)
                inner.set(rect.left - grow, rect.top - grow, rect.right + grow, rect.bottom + grow)
                canvas.drawRoundRect(inner, tileRadius + grow, tileRadius + grow, ringPaint)
            }

            val p = if (i == selected) textPaintSelected else textPaint
            drawFittedLabel(canvas, labels[i], rect.centerX(), baseline, tileW + gap - context.dpf(2f), p)
        }
    }

    /** A tiny mock screen: status line, a card with an accent dot, two text lines. */
    private fun drawPreview(canvas: Canvas, r: RectF, p: Preview) {
        val w = r.width()
        val h = r.height()
        fill.color = p.bg
        canvas.drawRect(r, fill)

        fill.color = p.line
        val bar = context.dpf(3f)
        inner.set(r.left + w * 0.14f, r.top + h * 0.12f, r.left + w * 0.44f, r.top + h * 0.12f + bar)
        canvas.drawRoundRect(inner, bar, bar, fill)

        fill.color = p.card
        inner.set(r.left + w * 0.14f, r.top + h * 0.26f, r.right - w * 0.14f, r.top + h * 0.60f)
        val cr = context.dpf(6f)
        canvas.drawRoundRect(inner, cr, cr, fill)

        fill.color = accentColor
        canvas.drawCircle(r.left + w * 0.32f, r.top + h * 0.43f, w * 0.08f, fill)

        fill.color = p.line
        inner.set(r.left + w * 0.14f, r.top + h * 0.72f, r.right - w * 0.24f, r.top + h * 0.72f + bar)
        canvas.drawRoundRect(inner, bar, bar, fill)
        inner.set(r.left + w * 0.14f, r.top + h * 0.82f, r.left + w * 0.52f, r.top + h * 0.82f + bar)
        canvas.drawRoundRect(inner, bar, bar, fill)
    }

    private fun drawFittedLabel(canvas: Canvas, text: String, cx: Float, y: Float, max: Float, p: TextPaint) {
        val base = p.textSize
        val width = p.measureText(text)
        if (width > max && width > 0f) p.textSize = (base * max / width).coerceAtLeast(context.spf(9f))
        canvas.drawText(text, cx, y, p)
        p.textSize = base
    }
}

/** Five round accent swatches (gradient fill); the selected one gets a ring and a check mark. */
class LumioAccentPicker @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : LumioCellPicker(context, attrs, defStyleAttr) {

    private val accents = LumioTheme.accents
    override val count: Int get() = accents.size

    private val radius = context.dpf(17f)
    private val swatch = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shaders = arrayOfNulls<Shader>(accents.size)
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1f)
        color = 0x40FFFFFF
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(2f)
        color = context.attrColor(R.attr.lumio_textPrimary, Color.BLACK)
    }
    private val check = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(2.2f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = Color.WHITE
    }
    private val path = Path()

    /** Called with the picked accent id ("ocean", "teal", ...). */
    fun setOnAccentPickedListener(l: (String) -> Unit) {
        setOnPickedListener { i -> l(accents[i].id) }
    }

    fun setAccent(id: String) = setSelectedIndex(accents.indexOfFirst { it.id == id }.coerceAtLeast(0))

    override fun labelOf(index: Int): String = context.getString(accents[index].label)

    override fun cellAt(x: Float): Int = (x / (width.toFloat() / count)).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize(context.dp(280), widthMeasureSpec),
            resolveSize(context.dp(60), heightMeasureSpec),
        )
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val cell = w.toFloat() / count
        val cy = h / 2f
        accents.forEachIndexed { i, a ->
            val cx = cell * (i + 0.5f)
            shaders[i] = LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                a.primary, a.secondary, Shader.TileMode.CLAMP,
            )
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cell = width.toFloat() / count
        val cy = height / 2f
        accents.forEachIndexed { i, a ->
            val cx = cell * (i + 0.5f)
            val sel = i == selected
            val r = if (sel) radius * (0.92f + 0.08f * pop) else radius
            swatch.shader = shaders[i]
            if (swatch.shader == null) swatch.color = a.primary
            canvas.drawCircle(cx, cy, r, swatch)
            canvas.drawCircle(cx, cy, r - rim.strokeWidth / 2f, rim)
            if (sel) {
                canvas.drawCircle(cx, cy, radius + context.dpf(5f) * pop.coerceAtMost(1.15f), ring)
                path.reset()
                path.moveTo(cx - radius * 0.36f, cy + radius * 0.02f)
                path.lineTo(cx - radius * 0.10f, cy + radius * 0.28f)
                path.lineTo(cx + radius * 0.38f, cy - radius * 0.26f)
                canvas.drawPath(path, check)
            }
        }
    }
}
