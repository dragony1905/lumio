package com.dragony.tarifdefteri.ui

import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.SpannableString
import android.text.Spanned
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.dragony.tarifdefteri.R
import com.dragony.tarifdefteri.data.TarifIngredient
import com.dragony.tarifdefteri.data.TarifIngredients
import com.dragony.tarifdefteri.data.TarifPrefs
import com.dragony.tarifdefteri.data.TarifRecipe
import com.dragony.tarifdefteri.data.TarifStore
import com.dragony.tarifdefteri.data.TarifTimes
import java.util.Locale

/**
 * "Pişirme modu": the recipe one step at a time, big text, the screen kept on. Page 0 is an
 * ingredient checklist (scaled to the chosen servings), pages 1..n are the steps. A step that
 * mentions a time offers a timer; one timer runs at a time and keeps running on other steps.
 */
class CookActivity : TarifBaseActivity() {

    companion object {
        const val EXTRA_ID = "recipe_id"
        const val EXTRA_SERVINGS = "servings"

        fun intent(ctx: Context, id: String, servings: Int): Intent =
            Intent(ctx, CookActivity::class.java)
                .putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_SERVINGS, servings)

        private const val K_PAGE = "tarif_cook_page"
        private const val K_CHECKED = "tarif_cook_checked"
        private const val K_TIMER_PAGE = "tarif_cook_timer_page"
        private const val K_TIMER_TOTAL = "tarif_cook_timer_total"
        private const val K_TIMER_END = "tarif_cook_timer_end"
        private const val K_TIMER_LEFT = "tarif_cook_timer_left"
        private const val K_TIMER_PAUSED = "tarif_cook_timer_paused"
        private const val K_TIMER_DONE = "tarif_cook_timer_done"

        private const val TICK_MS = 200L
        private const val ALARM_MS = 8000L
        private const val MINUTE_MS = 60_000L
    }

    private lateinit var recipe: TarifRecipe
    private var servings = 1
    private var factor = 1.0
    private var locale: Locale = Locale.getDefault()
    private var ingredients: List<TarifIngredient> = emptyList()
    private var steps: List<String> = emptyList()
    private val pageCount: Int get() = 1 + maxOf(steps.size, 1)
    private var page = 0
    private val checked = HashSet<Int>()
    private var ready = false
    private var finishingCook = false

    // Views
    private lateinit var content: LinearLayout
    private lateinit var progress: LinearLayout
    private lateinit var counter: TextView
    private lateinit var chip: TextView
    private lateinit var card: FrameLayout
    private lateinit var scroll: TarifCookSwipeScrollView
    private lateinit var stepNum: TextView
    private lateinit var stepText: TextView
    private lateinit var stepHint: TextView
    private lateinit var checklist: LinearLayout
    private lateinit var timerPill: TextView
    private lateinit var panel: View
    private lateinit var ring: TarifCookTimerRing
    private lateinit var timeText: TextView
    private lateinit var timerStatus: TextView
    private lateinit var pauseBtn: ImageView
    private lateinit var prevBtn: TextView
    private lateinit var nextBtn: TextView
    private lateinit var celebrate: View

    // Timer: one at a time, measured against SystemClock.elapsedRealtime()
    private var timerPage = -1
    private var timerTotal = 0L
    private var timerEnd = 0L
    private var timerLeft = 0L
    private var timerPaused = false
    private var timerDone = false
    private var chipDoneStyle: Boolean? = null

    private val handler = Handler(Looper.getMainLooper())
    private val tick = Runnable { onTick() }
    private val stopAlarmRunnable = Runnable { stopAlarm() }
    private val finishRunnable = Runnable { if (!isFinishing && !isDestroyed) finish() }
    private var ringtone: Ringtone? = null
    private var pulse: ValueAnimator? = null
    private var sheet: Dialog? = null
    private var replaceDialog: Dialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = this.intent.getStringExtra(EXTRA_ID)
        val r = if (id.isNullOrBlank()) null else TarifStore.get(this, id)
        if (r == null) {
            finish()
            return
        }
        recipe = r
        val wanted = this.intent.getIntExtra(EXTRA_SERVINGS, r.servings)
        servings = if (wanted in 1..999) wanted else r.servings.coerceAtLeast(1)
        factor = TarifIngredients.factor(r.servings, servings)
        locale = TarifText.locale(this)
        ingredients = TarifIngredients.parseAll(r.ingredients)
        steps = r.steps.map { it.trim() }.filter { it.isNotEmpty() }

        if (TarifPrefs.keepScreenOn(this)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        setContentView(R.layout.tarif_activity_cook)
        bindViews()
        restore(savedInstanceState)
        setUpChrome()
        ready = true

        buildProgress()
        bindChrome()
        bindCard()
        updateTimerUi(animate = false)
        if (timerPage >= 0 && !timerPaused && !timerDone) startTicking()
        if (timerPage >= 0 && timerDone) renderTimerValues()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                stopAlarm()
                finish()
            }
        })
    }

    private fun bindViews() {
        content = findViewById(R.id.tarif_cook_content)
        progress = findViewById(R.id.tarif_cook_progress)
        counter = findViewById(R.id.tarif_cook_counter)
        chip = findViewById(R.id.tarif_cook_timer_chip)
        card = findViewById(R.id.tarif_cook_card)
        scroll = findViewById(R.id.tarif_cook_scroll)
        stepNum = findViewById(R.id.tarif_cook_step_num)
        stepText = findViewById(R.id.tarif_cook_step_text)
        stepHint = findViewById(R.id.tarif_cook_step_hint)
        checklist = findViewById(R.id.tarif_cook_checklist)
        timerPill = findViewById(R.id.tarif_cook_timer)
        panel = findViewById(R.id.tarif_cook_timer_panel)
        ring = findViewById(R.id.tarif_cook_timer_ring)
        timeText = findViewById(R.id.tarif_cook_timer_time)
        timerStatus = findViewById(R.id.tarif_cook_timer_status)
        pauseBtn = findViewById(R.id.tarif_cook_timer_pause)
        prevBtn = findViewById(R.id.tarif_cook_prev)
        nextBtn = findViewById(R.id.tarif_cook_next)
        celebrate = findViewById(R.id.tarif_cook_celebrate)
    }

    private fun restore(state: Bundle?) {
        if (state == null) return
        page = state.getInt(K_PAGE, 0).coerceIn(0, pageCount - 1)
        state.getIntArray(K_CHECKED)?.forEach { if (it in ingredients.indices) checked += it }
        val tp = state.getInt(K_TIMER_PAGE, -1)
        if (tp >= 1 && tp < pageCount && steps.isNotEmpty()) {
            timerPage = tp
            timerTotal = state.getLong(K_TIMER_TOTAL, 0L).coerceAtLeast(1L)
            timerEnd = state.getLong(K_TIMER_END, 0L)
            timerLeft = state.getLong(K_TIMER_LEFT, 0L).coerceAtLeast(0L)
            timerPaused = state.getBoolean(K_TIMER_PAUSED, false)
            timerDone = state.getBoolean(K_TIMER_DONE, false)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!ready) return
        outState.putInt(K_PAGE, page)
        outState.putIntArray(K_CHECKED, checked.toIntArray())
        outState.putInt(K_TIMER_PAGE, timerPage)
        if (timerPage >= 0) {
            outState.putLong(K_TIMER_TOTAL, timerTotal)
            outState.putLong(K_TIMER_END, timerEnd)
            outState.putLong(K_TIMER_LEFT, remainingMs())
            outState.putBoolean(K_TIMER_PAUSED, timerPaused)
            outState.putBoolean(K_TIMER_DONE, timerDone)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopSound()
        pulse?.cancel()
        pulse = null
        sheet?.setOnDismissListener(null)
        sheet?.dismiss()
        sheet = null
        replaceDialog?.dismiss()
        replaceDialog = null
        super.onDestroy()
    }

    /* ---------------- Static chrome ---------------- */

    private fun setUpChrome() {
        val side = tarifDp(20)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.tarif_cook_root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            content.setPadding(bars.left + side, bars.top, bars.right + side, bars.bottom + tarifDp(16))
            insets
        }

        findViewById<TextView>(R.id.tarif_cook_title).text = recipe.title
        findViewById<TextView>(R.id.tarif_cook_servings).text =
            TarifText.servings(this, servings) + " · " + getString(R.string.tarif_cook_screen)

        val close = findViewById<ImageView>(R.id.tarif_cook_close)
        close.background = TarifGlass.circle(this)
        close.tarifPressSpring(0.9f)
        close.setOnClickListener {
            stopAlarm()
            finish()
        }
        val ingredientsBtn = findViewById<ImageView>(R.id.tarif_cook_ingredients)
        ingredientsBtn.background = TarifGlass.circle(this)
        ingredientsBtn.tarifPressSpring(0.9f)
        ingredientsBtn.setOnClickListener { showIngredients() }

        card.background = TarifGlass.card(this, 30f)
        card.clipToOutline = true
        scroll.onSwipe = { dir -> goTo(page + dir) }

        stepNum.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(accent(), accent2()),
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(tarifDp(1), 0x40FFFFFF)
        }

        timerPill.background = TarifGlass.pill(this)
        timerPill.setCompoundDrawablesRelative(icon(R.drawable.tarif_ic_timer, accent(), 22), null, null, null)
        timerPill.tarifPressSpring(0.95f)
        timerPill.setOnClickListener { onTimerPill() }

        chip.tarifPressSpring(0.92f)
        chip.setOnClickListener {
            stopAlarm()
            if (timerPage >= 0) goTo(timerPage)
        }

        panel.background = TarifGlass.card(this, 26f)
        panel.setOnClickListener { stopAlarm() }
        pauseBtn.background = TarifGlass.circle(this)
        pauseBtn.tarifPressSpring(0.9f)
        pauseBtn.setOnClickListener { togglePause() }
        findViewById<TextView>(R.id.tarif_cook_timer_plus).apply {
            background = TarifGlass.pill(this@CookActivity)
            tarifPressSpring(0.93f)
            setOnClickListener { addMinute() }
        }
        findViewById<ImageView>(R.id.tarif_cook_timer_stop).apply {
            background = TarifGlass.circle(this@CookActivity)
            tarifPressSpring(0.9f)
            setOnClickListener { stopTimer() }
        }

        prevBtn.background = TarifGlass.pill(this)
        prevBtn.tarifPressSpring(0.95f)
        prevBtn.setCompoundDrawablesRelative(icon(R.drawable.tarif_ic_chevron_left, textPrimary(), 18), null, null, null)
        prevBtn.setOnClickListener { goTo(page - 1) }
        nextBtn.background = TarifGlass.accentPill(this)
        nextBtn.tarifPressSpring(0.95f)
        nextBtn.setOnClickListener {
            if (page >= pageCount - 1) finishCooking() else goTo(page + 1)
        }

    }

    private fun buildProgress() {
        progress.removeAllViews()
        progress.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        val gap = tarifDp(if (pageCount > 12) 3 else 5)
        for (i in 0 until pageCount) {
            val v = View(this)
            v.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                if (i > 0) marginStart = gap
            }
            progress.addView(v)
        }
    }

    private fun paintProgress() {
        val a1 = accent()
        val a2 = accent2()
        val track = tarifColor(R.attr.tarif_trackFill, 0x22000000)
        for (i in 0 until progress.childCount) {
            val on = i <= page
            progress.getChildAt(i).background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                if (on) intArrayOf(a1, a2) else intArrayOf(track, track),
            ).apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = tarifDpf(3f)
            }
        }
    }

    /** Progress, counter and the Back / Next pills for [page]. */
    private fun bindChrome() {
        paintProgress()
        counter.text = when {
            page == 0 -> getString(R.string.tarif_cook_prep_counter)
            steps.isEmpty() -> getString(R.string.tarif_cook_ready_counter)
            else -> getString(R.string.tarif_cook_step_counter, page, steps.size)
        }
        val first = page == 0
        prevBtn.isEnabled = !first
        prevBtn.alpha = if (first) 0.35f else 1f
        val last = page >= pageCount - 1
        nextBtn.text = getString(if (last) R.string.tarif_cook_finish else R.string.tarif_cook_next)
        nextBtn.setCompoundDrawablesRelative(
            null, null,
            if (last) null else icon(R.drawable.tarif_ic_chevron_right, Color.WHITE, 18),
            null,
        )
    }

    /* ---------------- The card ---------------- */

    private fun bindCard() {
        scroll.scrollTo(0, 0)
        checklist.removeAllViews()
        val big = TarifPrefs.cookBigText(this)
        when {
            page == 0 -> {
                stepNum.text = "🧺"
                stepNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
                stepText.typeface = tarifFont(R.font.inter_semibold)
                stepText.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) 26f else 21f)
                stepText.text = getString(R.string.tarif_cook_prep_title)
                ViewCompat.setAccessibilityHeading(stepText, true)
                stepHint.visibility = View.VISIBLE
                stepHint.text = getString(
                    if (ingredients.isEmpty()) R.string.tarif_cook_prep_none else R.string.tarif_cook_prep_hint
                )
                if (ingredients.isNotEmpty()) {
                    checklist.visibility = View.VISIBLE
                    buildChecklist(big)
                } else {
                    checklist.visibility = View.GONE
                }
            }
            steps.isEmpty() -> {
                stepNum.text = "✓"
                stepNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
                stepText.typeface = tarifFont(R.font.inter_medium)
                stepText.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) 27f else 21f)
                stepText.text = getString(R.string.tarif_cook_no_steps)
                ViewCompat.setAccessibilityHeading(stepText, false)
                stepHint.visibility = View.GONE
                checklist.visibility = View.GONE
            }
            else -> {
                stepNum.text = page.toString()
                stepNum.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (page > 99) 18f else 24f)
                stepText.typeface = tarifFont(R.font.inter_medium)
                stepText.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) 27f else 21f)
                stepText.text = steps[page - 1]
                ViewCompat.setAccessibilityHeading(stepText, false)
                stepHint.visibility = View.GONE
                checklist.visibility = View.GONE
            }
        }
        updateTimerPill()
    }

    private fun buildChecklist(big: Boolean) {
        val textSp = if (big) 19f else 16f
        ingredients.forEachIndexed { i, ing ->
            if (ing.isHeading) {
                val tv = TextView(this)
                tv.setTextAppearance(R.style.Tarif_Text_Section)
                tv.text = ing.name
                ViewCompat.setAccessibilityHeading(tv, true)
                tv.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    topMargin = tarifDp(if (i == 0) 4 else 18)
                    bottomMargin = tarifDp(4)
                }
                checklist.addView(tv)
                return@forEachIndexed
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = tarifDp(52)
                setPadding(0, tarifDp(8), 0, tarifDp(8))
                isClickable = true
                isFocusable = true
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }
            val box = ImageView(this).apply {
                setImageResource(R.drawable.tarif_ic_tick)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(tarifDp(5), tarifDp(5), tarifDp(5), tarifDp(5))
                imageTintList = ColorStateList.valueOf(Color.WHITE)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(tarifDp(28), tarifDp(28))
            }
            val tv = TextView(this).apply {
                text = ingredientText(ing)
                typeface = tarifFont(R.font.inter_medium)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                includeFontPadding = false
                setLineSpacing(0f, 1.25f)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = tarifDp(14)
                }
            }
            row.addView(box)
            row.addView(tv)
            styleCheck(row, box, tv, i in checked, animate = false)
            row.setOnClickListener {
                val on = i !in checked
                if (on) checked += i else checked -= i
                styleCheck(row, box, tv, on, animate = true)
            }
            ViewCompat.setAccessibilityDelegate(row, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = android.widget.CheckBox::class.java.name
                    info.isCheckable = true
                    info.isChecked = i in checked
                }
            })
            checklist.addView(row)
        }
    }

    private fun styleCheck(row: View, box: ImageView, tv: TextView, on: Boolean, animate: Boolean) {
        box.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            if (on) {
                orientation = GradientDrawable.Orientation.TL_BR
                colors = intArrayOf(accent(), accent2())
            } else {
                setColor(Color.TRANSPARENT)
                setStroke(tarifDp(2), tarifAlpha(textMuted(), 0.7f))
            }
        }
        box.imageAlpha = if (on) 255 else 0
        tv.setTextColor(if (on) textMuted() else textPrimary())
        tv.paintFlags = if (on) tv.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else tv.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        setCheckState(row, on)
        if (animate) {
            box.scaleX = 0.7f
            box.scaleY = 0.7f
            box.animate().scaleX(1f).scaleY(1f).setDuration(320L)
                .setInterpolator(OvershootInterpolator(3f)).start()
        }
    }

    private fun setCheckState(row: View, on: Boolean) {
        ViewCompat.setStateDescription(
            row,
            getString(if (on) R.string.tarif_cook_checked else R.string.tarif_cook_unchecked),
        )
    }

    /** The scaled line with its amount in bold ("**1 ½ su bardağı** pirinç"). */
    private fun ingredientText(ing: TarifIngredient): CharSequence {
        val line = TarifIngredients.lineText(ing, factor, locale)
        val amount = TarifIngredients.amountText(ing, factor, locale)
        if (amount.isEmpty() || !line.startsWith(amount)) return line
        val s = SpannableString(line)
        s.setSpan(StyleSpan(Typeface.BOLD), 0, amount.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return s
    }

    /* ---------------- Paging ---------------- */

    private fun goTo(target: Int) {
        if (finishingCook) return
        val t = target.coerceIn(0, pageCount - 1)
        if (t == page) return
        val dir = if (t > page) 1 else -1
        page = t
        bindChrome()
        updateTimerUi(animate = true)
        val w = (if (card.width > 0) card.width else resources.displayMetrics.widthPixels).toFloat()
        val shift = w * 0.22f
        card.animate().cancel()
        card.animate()
            .translationX(-dir * shift)
            .alpha(0f)
            .setDuration(130L)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                bindCard()
                card.translationX = dir * shift
                card.animate()
                    .translationX(0f)
                    .alpha(1f)
                    .setDuration(260L)
                    .setInterpolator(DecelerateInterpolator(1.6f))
                    .start()
            }
            .start()
    }

    private fun finishCooking() {
        if (finishingCook) return
        finishingCook = true
        TarifStore.markCooked(this, recipe.id)
        stopAlarm()
        handler.removeCallbacks(tick)
        sheet?.dismiss()
        prevBtn.isEnabled = false
        nextBtn.isEnabled = false

        val emoji = findViewById<View>(R.id.tarif_cook_celebrate_emoji)
        val text = findViewById<View>(R.id.tarif_cook_celebrate_text)
        celebrate.background = ColorDrawable(
            tarifAlpha(tarifColor(android.R.attr.colorBackground, Color.WHITE), 0.82f)
        )
        celebrate.alpha = 0f
        celebrate.visibility = View.VISIBLE
        celebrate.animate().alpha(1f).setDuration(180L).start()
        emoji.scaleX = 0.3f
        emoji.scaleY = 0.3f
        emoji.rotation = -18f
        emoji.animate().scaleX(1f).scaleY(1f).rotation(0f)
            .setDuration(560L).setInterpolator(OvershootInterpolator(3f)).start()
        text.alpha = 0f
        text.translationY = tarifDpf(16f)
        text.animate().alpha(1f).translationY(0f).setStartDelay(160L)
            .setDuration(320L).setInterpolator(DecelerateInterpolator()).start()
        handler.postDelayed(finishRunnable, 1150L)
    }

    /* ---------------- Timer ---------------- */

    private fun onTimerPill() {
        if (page < 1 || steps.isEmpty()) return
        val p = page
        val minutes = TarifTimes.minutesIn(steps[p - 1])
        if (minutes <= 0) return
        if (timerPage >= 0 && timerPage != p && !timerDone) {
            if (replaceDialog?.isShowing == true) return
            replaceDialog = TarifDialogs.confirm(
                this,
                getString(R.string.tarif_cook_timer_replace_title),
                getString(R.string.tarif_cook_timer_replace_msg),
                getString(R.string.tarif_cook_timer_replace_ok),
                false,
            ) { startTimer(p, minutes) }
        } else {
            startTimer(p, minutes)
        }
    }

    private fun startTimer(p: Int, minutes: Int) {
        stopAlarm()
        timerPage = p
        timerTotal = minutes * MINUTE_MS
        timerEnd = SystemClock.elapsedRealtime() + timerTotal
        timerLeft = timerTotal
        timerPaused = false
        timerDone = false
        updateTimerUi(animate = true)
        updateTimerPill()
        startTicking()
    }

    private fun stopTimer() {
        stopAlarm()
        handler.removeCallbacks(tick)
        timerPage = -1
        timerPaused = false
        timerDone = false
        updateTimerUi(animate = false)
        updateTimerPill()
    }

    private fun togglePause() {
        if (timerPage < 0 || timerDone) return
        val now = SystemClock.elapsedRealtime()
        if (timerPaused) {
            timerEnd = now + timerLeft
            timerPaused = false
            startTicking()
        } else {
            timerLeft = (timerEnd - now).coerceAtLeast(0L)
            timerPaused = true
            handler.removeCallbacks(tick)
        }
        renderTimerValues()
    }

    private fun addMinute() {
        if (timerPage < 0) return
        when {
            timerDone -> {
                stopAlarm()
                timerDone = false
                timerPaused = false
                timerTotal = MINUTE_MS
                timerLeft = MINUTE_MS
                timerEnd = SystemClock.elapsedRealtime() + MINUTE_MS
                startTicking()
            }
            timerPaused -> {
                timerLeft += MINUTE_MS
                timerTotal += MINUTE_MS
            }
            else -> {
                timerEnd += MINUTE_MS
                timerTotal += MINUTE_MS
            }
        }
        renderTimerValues()
    }

    private fun remainingMs(): Long = when {
        timerPage < 0 || timerDone -> 0L
        timerPaused -> timerLeft
        else -> (timerEnd - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
    }

    private fun startTicking() {
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    private fun onTick() {
        if (timerPage < 0 || timerPaused || timerDone) return
        val left = timerEnd - SystemClock.elapsedRealtime()
        if (left <= 0L) {
            timerDone = true
            timerLeft = 0L
            renderTimerValues()
            playAlarm()
            startPulse()
        } else {
            renderTimerValues()
            handler.postDelayed(tick, TICK_MS)
        }
    }

    /** Shows the panel on the timer's own step and the small chip on every other page. */
    private fun updateTimerUi(animate: Boolean) {
        val active = timerPage >= 0
        val panelHere = active && page == timerPage
        if (panelHere) {
            if (panel.visibility != View.VISIBLE) {
                panel.visibility = View.VISIBLE
                if (animate) {
                    panel.alpha = 0f
                    panel.translationY = tarifDpf(14f)
                    panel.animate().alpha(1f).translationY(0f).setDuration(260L)
                        .setInterpolator(DecelerateInterpolator(1.6f)).start()
                }
            }
        } else {
            panel.animate().cancel()
            panel.alpha = 1f
            panel.translationY = 0f
            panel.visibility = View.GONE
        }
        val chipShown = active && !panelHere
        if (chipShown && chip.visibility != View.VISIBLE) {
            chip.visibility = View.VISIBLE
            if (animate) {
                chip.alpha = 0f
                chip.animate().alpha(1f).setDuration(200L).start()
            }
        } else if (!chipShown) {
            chip.visibility = View.GONE
        }
        renderTimerValues()
    }

    private fun renderTimerValues() {
        if (!ready || timerPage < 0) return
        val total = timerTotal.coerceAtLeast(1L)
        val left = remainingMs()
        val clock = formatClock(left)
        timeText.text = clock
        ring.progress = left.toFloat() / total
        timerStatus.text = getString(
            when {
                timerDone -> R.string.tarif_cook_timer_done
                timerPaused -> R.string.tarif_cook_timer_paused
                else -> R.string.tarif_cook_timer_running
            }
        )
        timerStatus.setTextColor(if (timerDone) accent() else textPrimary())
        pauseBtn.visibility = if (timerDone) View.GONE else View.VISIBLE
        pauseBtn.setImageResource(if (timerPaused) R.drawable.tarif_ic_play else R.drawable.tarif_ic_pause)
        pauseBtn.contentDescription = getString(
            if (timerPaused) R.string.tarif_cook_timer_resume else R.string.tarif_cook_timer_pause
        )

        if (chipDoneStyle != timerDone) {
            chipDoneStyle = timerDone
            chip.background = if (timerDone) TarifGlass.accentPill(this) else TarifGlass.pill(this)
            chip.setTextColor(if (timerDone) Color.WHITE else textPrimary())
        }
        chip.text = if (timerDone) getString(R.string.tarif_cook_timer_chip_done)
        else getString(R.string.tarif_cook_timer_chip, clock)
        chip.contentDescription = getString(R.string.tarif_cook_timer_chip_a11y, clock)
    }

    private fun updateTimerPill() {
        if (page < 1 || steps.isEmpty()) {
            timerPill.visibility = View.GONE
            return
        }
        val minutes = TarifTimes.minutesIn(steps[page - 1])
        if (minutes <= 0 || timerPage == page) {
            timerPill.visibility = View.GONE
        } else {
            timerPill.visibility = View.VISIBLE
            timerPill.text = getString(R.string.tarif_cook_timer_start, TarifText.duration(this, minutes))
            timerPill.contentDescription = timerPill.text
        }
    }

    private fun formatClock(ms: Long): String {
        val s = (ms + 999L) / 1000L
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, sec)
        else String.format(Locale.ROOT, "%02d:%02d", m, sec)
    }

    /* ---------------- Sound and pulse ---------------- */

    private fun playAlarm() {
        stopSound()
        val rt = ringtoneFor(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM))
            ?: ringtoneFor(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
        if (rt != null) {
            try {
                rt.audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) rt.isLooping = true
                rt.play()
                ringtone = rt
            } catch (e: Exception) {
                ringtone = null
            }
        }
        handler.removeCallbacks(stopAlarmRunnable)
        handler.postDelayed(stopAlarmRunnable, ALARM_MS)
    }

    private fun ringtoneFor(uri: Uri?): Ringtone? {
        if (uri == null) return null
        return try {
            RingtoneManager.getRingtone(applicationContext, uri)
        } catch (e: Exception) {
            null
        }
    }

    private fun stopSound() {
        try {
            ringtone?.stop()
        } catch (e: Exception) {
            // already released
        }
        ringtone = null
    }

    /** Stops the sound and the pulse; the timer itself stays (shows "Süre doldu!"). */
    private fun stopAlarm() {
        handler.removeCallbacks(stopAlarmRunnable)
        stopSound()
        stopPulse()
    }

    private fun startPulse() {
        stopPulse()
        pulse = ValueAnimator.ofFloat(1f, 1.04f).apply {
            duration = 420L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = AccelerateDecelerateInterpolator()
            addUpdateListener {
                val s = it.animatedValue as Float
                panel.scaleX = s
                panel.scaleY = s
                chip.scaleX = s
                chip.scaleY = s
            }
            start()
        }
    }

    private fun stopPulse() {
        pulse?.cancel()
        pulse = null
        if (!ready) return
        panel.scaleX = 1f
        panel.scaleY = 1f
        chip.scaleX = 1f
        chip.scaleY = 1f
    }

    /* ---------------- Ingredients sheet ---------------- */

    private fun showIngredients() {
        if (sheet?.isShowing == true || finishingCook) return
        val root = layoutInflater.inflate(R.layout.tarif_cook_sheet, FrameLayout(this), false)
        val sheetCard = root.findViewById<LinearLayout>(R.id.tarif_cook_sheet_card)
        val radius = 30f
        val solid = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = tarifDpf(radius)
            setColor(tarifColor(android.R.attr.colorBackground, Color.WHITE))
        }
        sheetCard.background = LayerDrawable(arrayOf<Drawable>(solid, TarifGlass.card(this, radius)))
        root.findViewById<TextView>(R.id.tarif_cook_sheet_sub).text = TarifText.servings(this, servings)
        val sheetScroll = root.findViewById<TarifCookMaxHeightScrollView>(R.id.tarif_cook_sheet_scroll)
        sheetScroll.maxHeightPx = (resources.displayMetrics.heightPixels * 0.62f).toInt()
        fillSheetList(root.findViewById(R.id.tarif_cook_sheet_list))
        val close = root.findViewById<ImageView>(R.id.tarif_cook_sheet_close)
        close.background = TarifGlass.circle(this)
        close.tarifPressSpring(0.9f)

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        close.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener { if (sheet === dialog) sheet = null }
        sheet = dialog
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.BOTTOM)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (tarifIsNight()) 0.55f else 0.32f)
        }
        sheetCard.alpha = 0f
        sheetCard.translationY = tarifDpf(60f)
        sheetCard.animate().alpha(1f).translationY(0f).setDuration(300L)
            .setInterpolator(DecelerateInterpolator(2f)).start()
    }

    private fun fillSheetList(list: LinearLayout) {
        if (ingredients.isEmpty()) {
            val tv = TextView(this)
            tv.setTextAppearance(R.style.Tarif_Text_Muted)
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            tv.text = getString(R.string.tarif_cook_prep_none)
            tv.setPadding(0, tarifDp(8), 0, tarifDp(8))
            list.addView(tv)
            return
        }
        val textSp = if (TarifPrefs.cookBigText(this)) 18f else 16f
        ingredients.forEachIndexed { i, ing ->
            if (ing.isHeading) {
                val tv = TextView(this)
                tv.setTextAppearance(R.style.Tarif_Text_Section)
                tv.text = ing.name
                ViewCompat.setAccessibilityHeading(tv, true)
                tv.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    topMargin = tarifDp(if (i == 0) 4 else 16)
                    bottomMargin = tarifDp(2)
                }
                list.addView(tv)
                return@forEachIndexed
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, tarifDp(9), 0, tarifDp(9))
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                )
            }
            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(if (i in checked) tarifAlpha(textMuted(), 0.6f) else accent())
                }
                layoutParams = LinearLayout.LayoutParams(tarifDp(7), tarifDp(7))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val tv = TextView(this).apply {
                text = ingredientText(ing)
                typeface = tarifFont(R.font.inter_medium)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                includeFontPadding = false
                setLineSpacing(0f, 1.2f)
                setTextColor(textPrimary())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = tarifDp(14)
                }
            }
            row.addView(dot)
            row.addView(tv)
            list.addView(row)
        }
    }

    /* ---------------- Small helpers ---------------- */

    @ColorInt
    private fun accent(): Int = tarifColor(R.attr.tarif_accent, Color.BLUE)

    @ColorInt
    private fun accent2(): Int = tarifColor(R.attr.tarif_accent2, accent())

    @ColorInt
    private fun textPrimary(): Int = tarifColor(R.attr.tarif_textPrimary, Color.BLACK)

    @ColorInt
    private fun textMuted(): Int = tarifColor(R.attr.tarif_textMuted, Color.GRAY)

    private fun icon(@DrawableRes res: Int, @ColorInt color: Int, sizeDp: Int): Drawable? =
        ContextCompat.getDrawable(this, res)?.mutate()?.apply {
            setTint(color)
            setBounds(0, 0, tarifDp(sizeDp), tarifDp(sizeDp))
        }
}
