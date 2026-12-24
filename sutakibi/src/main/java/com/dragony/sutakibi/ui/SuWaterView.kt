package com.dragony.sutakibi.ui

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
import android.view.View
import android.view.animation.LinearInterpolator
import android.view.animation.PathInterpolator
import com.dragony.sutakibi.R
import com.dragony.sutakibi.data.SuUnits
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The hero of the screen: a glass circle that fills with gently moving water as the day's
 * total grows. Two waves (a lighter one behind), a few rising bubbles, and the total, the goal
 * and the percentage in the middle. Text that sits under the water turns white.
 */
class SuWaterView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    private val accent = context.attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
    private val accent2 = context.attrColor(R.attr.su_accent2, accent)
    private val textPrimary = context.attrColor(R.attr.su_textPrimary, Color.BLACK)
    private val textMuted = context.attrColor(R.attr.su_textMuted, Color.GRAY)

    private val glassPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.attrColor(R.attr.su_glassFill, Color.TRANSPARENT)
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.dpf(1f)
        color = context.attrColor(R.attr.su_glassStroke, Color.TRANSPARENT)
    }
    private val innerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.attrColor(R.attr.su_trackFill, 0x12000000)
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backWavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = withAlpha(accent2, 0.45f) }
    private val frontWavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubblePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x40FFFFFF }

    private val bigText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_bold)
        textSize = context.spf(46f)
        textAlign = Paint.Align.CENTER
        letterSpacing = -0.03f
    }
    private val smallText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_medium)
        textSize = context.spf(15f)
        textAlign = Paint.Align.CENTER
    }
    private val pctText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = context.interFont(R.font.inter_semibold)
        textSize = context.spf(15f)
        textAlign = Paint.Align.CENTER
    }
    private val pctPill = Paint(Paint.ANTI_ALIAS_FLAG)

    private val innerClip = Path()
    private val backWave = Path()
    private val frontWave = Path()
    private val rect = RectF()

    private var total = 0
    private var goal = 2000
    private var unit = "ml"
    private var ofGoalLabel = ""

    private var level = 0f
    private var shownTotal = 0f
    private var phase = 0f
    private var levelAnimator: ValueAnimator? = null
    private var waveAnimator: ValueAnimator? = null

    private val bubbles = listOf(
        floatArrayOf(0.22f, 0.00f, 2.6f), floatArrayOf(0.38f, 0.35f, 1.8f),
        floatArrayOf(0.55f, 0.62f, 3.0f), floatArrayOf(0.70f, 0.18f, 2.0f),
        floatArrayOf(0.82f, 0.80f, 1.6f), floatArrayOf(0.46f, 0.90f, 2.2f),
    )

    init {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
    }

    /** [ofGoal] is the already formatted "of 2,000 ml" line. */
    fun setValues(total: Int, goal: Int, unit: String, ofGoal: String, animate: Boolean) {
        this.total = total
        this.goal = goal.coerceAtLeast(1)
        this.unit = unit
        this.ofGoalLabel = ofGoal
        val targetLevel = (total.toFloat() / this.goal).coerceIn(0f, 1f)
        levelAnimator?.cancel()
        if (animate && isLaidOut && ValueAnimator.areAnimatorsEnabled()) {
            val fromLevel = level
            val fromTotal = shownTotal
            levelAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 900L
                interpolator = PathInterpolator(0.25f, 0.9f, 0.3f, 1f)
                addUpdateListener {
                    val f = it.animatedValue as Float
                    level = fromLevel + (targetLevel - fromLevel) * f
                    shownTotal = fromTotal + (total - fromTotal) * f
                    invalidate()
                }
                start()
            }
        } else {
            level = targetLevel
            shownTotal = total.toFloat()
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val want = context.dp(260)
        val w = resolveSize(want, widthMeasureSpec)
        val h = resolveSize(min(w, want), heightMeasureSpec)
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val size = min(w, h).toFloat()
        val top = (h - size) / 2f
        frontWavePaint.shader = LinearGradient(0f, top, 0f, top + size, accent2, accent, Shader.TileMode.CLAMP)
        sheenPaint.shader = LinearGradient(
            0f, top, 0f, top + size * 0.5f,
            context.attrColor(R.attr.su_glassSheen, Color.TRANSPARENT), Color.TRANSPARENT, Shader.TileMode.CLAMP,
        )
        pctPill.color = withAlpha(accent, 0.16f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val size = min(w, h)
        if (size <= 0f) return
        val cx = w / 2f
        val cy = h / 2f
        val outer = size / 2f - strokePaint.strokeWidth
        val inner = outer - context.dpf(9f)

        // Glass ring
        canvas.drawCircle(cx, cy, outer, glassPaint)
        canvas.drawCircle(cx, cy, outer, sheenPaint)
        canvas.drawCircle(cx, cy, outer, strokePaint)
        canvas.drawCircle(cx, cy, inner, innerPaint)

        innerClip.reset()
        innerClip.addCircle(cx, cy, inner, Path.Direction.CW)

        // Water
        val waterTop = cy + inner - 2f * inner * level
        val ampBase = context.dpf(7f)
        val amp = when {
            level <= 0f -> 0f
            level >= 1f -> context.dpf(2.5f)
            else -> ampBase * min(1f, min(level * 6f, (1f - level) * 6f + 0.3f))
        }
        if (level > 0f) {
            buildWave(backWave, cx - inner, cx + inner, waterTop - amp * 0.4f, amp * 0.8f, inner * 1.5f, -phase + 1.7f, cy + inner)
            buildWave(frontWave, cx - inner, cx + inner, waterTop, amp, inner * 1.25f, phase, cy + inner)
            canvas.save()
            canvas.clipPath(innerClip)
            canvas.drawPath(backWave, backWavePaint)
            canvas.drawPath(frontWave, frontWavePaint)
            // Bubbles rising through the water
            val waterH = (cy + inner) - waterTop
            if (waterH > context.dpf(24f)) {
                for (b in bubbles) {
                    val t = (phase / (2f * PI.toFloat()) + b[1]) % 1f
                    val by = cy + inner - t * waterH
                    if (by < waterTop + context.dpf(6f)) continue
                    val bx = cx - inner + 2f * inner * b[0] + context.dpf(3f) * sin(t * 12f)
                    canvas.drawCircle(bx, by, context.dpf(b[2]), bubblePaint)
                }
            }
            canvas.restore()
        }

        // Text: normal colors above the water, white where the water covers it
        val number = SuUnits.number(shownTotal.roundToInt(), unit)
        val pct = ((total.toFloat() / goal) * 100f).roundToInt()
        val pctLabel = "$pct%"
        val bigFm = bigText.fontMetrics
        val smallFm = smallText.fontMetrics
        val pctFm = pctText.fontMetrics
        val bigH = bigFm.descent - bigFm.ascent
        val smallH = smallFm.descent - smallFm.ascent
        val pctH = pctFm.descent - pctFm.ascent + context.dpf(10f)
        val gap = context.dpf(6f)
        val blockH = bigH + smallH + gap + pctH
        var y = cy - blockH / 2f
        val bigBase = y - bigFm.ascent
        y += bigH
        val smallBase = y - smallFm.ascent
        y += smallH + gap
        val pillTop = y
        val pillW = pctText.measureText(pctLabel) + context.dpf(22f)
        rect.set(cx - pillW / 2f, pillTop, cx + pillW / 2f, pillTop + pctH)
        val pctBase = pillTop + pctH / 2f - (pctFm.ascent + pctFm.descent) / 2f

        val inWater = level > 0f
        canvas.save()
        if (inWater) canvas.clipOutPath(frontWave)
        drawLabels(canvas, cx, number, bigBase, smallBase, pctLabel, pctBase, textPrimary, textMuted, pctPill.color, accent)
        canvas.restore()
        if (inWater) {
            canvas.save()
            canvas.clipPath(innerClip)
            canvas.clipPath(frontWave)
            drawLabels(canvas, cx, number, bigBase, smallBase, pctLabel, pctBase, Color.WHITE, 0xD9FFFFFF.toInt(), 0x33FFFFFF, Color.WHITE)
            canvas.restore()
        }
    }

    private fun drawLabels(
        canvas: Canvas, cx: Float, number: String, bigBase: Float, smallBase: Float,
        pctLabel: String, pctBase: Float, big: Int, small: Int, pill: Int, pct: Int,
    ) {
        bigText.color = big
        canvas.drawText(number, cx, bigBase, bigText)
        smallText.color = small
        canvas.drawText(ofGoalLabel, cx, smallBase, smallText)
        val save = pctPill.color
        pctPill.color = pill
        val r = rect.height() / 2f
        canvas.drawRoundRect(rect, r, r, pctPill)
        pctPill.color = save
        pctText.color = pct
        canvas.drawText(pctLabel, cx, pctBase, pctText)
    }

    private fun buildWave(
        path: Path, left: Float, right: Float, baseY: Float, amp: Float,
        wavelength: Float, ph: Float, bottom: Float,
    ) {
        path.reset()
        path.moveTo(left, bottom)
        val step = context.dpf(4f)
        var x = left
        while (x <= right + step) {
            val y = baseY + amp * sin((2f * PI.toFloat() * (x - left) / wavelength) + ph)
            path.lineTo(x, y)
            x += step
        }
        path.lineTo(right + step, bottom)
        path.close()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startWaves()
    }

    override fun onDetachedFromWindow() {
        waveAnimator?.cancel()
        waveAnimator = null
        levelAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        val a = waveAnimator ?: return
        if (visibility == VISIBLE) {
            if (a.isPaused) a.resume()
        } else if (a.isRunning) {
            a.pause()
        }
    }

    private fun startWaves() {
        if (waveAnimator != null || !ValueAnimator.areAnimatorsEnabled()) return
        waveAnimator = ValueAnimator.ofFloat(0f, 2f * PI.toFloat()).apply {
            duration = 2_800L
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            interpolator = LinearInterpolator()
            addUpdateListener {
                phase = it.animatedValue as Float
                if (level > 0f) invalidate()
            }
            start()
        }
    }
}
