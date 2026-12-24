package com.dragony.sutakibi.ui

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.dragony.sutakibi.R
import com.dragony.sutakibi.data.SuSettings
import com.dragony.sutakibi.data.SuStore
import com.dragony.sutakibi.data.SuUnits
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

/** Today's water: the filling glass, quick glass buttons, the history chart and today's drinks. */
class MainActivity : SuActivity(), SuStore.Listener {

    private lateinit var root: FrameLayout
    private lateinit var content: LinearLayout
    private lateinit var dateText: TextView
    private lateinit var streakPill: TextView
    private lateinit var water: SuWaterView
    private lateinit var remaining: TextView
    private lateinit var glassRow: LinearLayout
    private lateinit var rangeControl: SuSegmentedControl
    private lateinit var chart: SuHistoryChart
    private lateinit var historyTitle: TextView
    private lateinit var statAvg: TextView
    private lateinit var statStreak: TextView
    private lateinit var statBest: TextView
    private lateinit var listBox: LinearLayout
    private lateinit var fab: FrameLayout
    private lateinit var toast: LinearLayout
    private lateinit var toastText: TextView
    private lateinit var toastAction: TextView

    private var range = 7
    private var firstRefresh = true
    private val handler = Handler(Looper.getMainLooper())
    private val hideToast = Runnable { hideToastNow() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        range = savedInstanceState?.getInt("range", 7) ?: 7
        buildUi()
        setContentView(root)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("range", range)
    }

    override fun onResume() {
        super.onResume()
        SuStore.addListener(this)
        refresh(animate = !firstRefresh)
        firstRefresh = false
    }

    override fun onPause() {
        SuStore.removeListener(this)
        super.onPause()
    }

    override fun onWaterChanged() = refresh(animate = true)

    /* ---------------- Building the screen ---------------- */

    private fun buildUi() {
        val accent = attrColor(R.attr.su_accent, 0xFF2563EB.toInt())

        root = FrameLayout(this)
        root.addView(SuBlobsView(this), FrameLayout.LayoutParams(MATCH, MATCH))

        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            clipToPadding = false
        }
        content = vertical { setPadding(dp(20), dp(12), dp(20), dp(120)) }
        scroll.addView(content, FrameLayout.LayoutParams(MATCH, WRAP))
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))

        // Header: date, title and the settings button
        val header = horizontal {
            val titles = vertical {
                dateText = label(R.style.Su_Text_Section)
                addView(dateText)
                addView(label(R.style.Su_Text_LargeTitle, getString(R.string.su_app_name)), lp(WRAP, WRAP) {
                    topMargin = dp(4)
                })
            }
            addView(titles, lp(0, WRAP) { weight = 1f })
            addView(circleButton(R.drawable.su_ic_sliders, 44, getString(R.string.su_settings)) {
                startActivity(Intent(this@MainActivity, SettingsActivity::class.java))
            })
        }
        content.addView(header, lp(MATCH, WRAP))

        // Streak pill
        streakPill = label(R.style.Su_Text_Body).apply {
            background = SuGlass.tintPill(this@MainActivity)
            setTextColor(accent)
            textSize = 13f
            setPadding(dp(12), dp(6), dp(12), dp(6))
            compoundDrawablePadding = dp(6)
            val flame = getDrawable(R.drawable.su_ic_flame)?.mutate()
            flame?.setTint(accent)
            flame?.setBounds(0, 0, dp(14), dp(14))
            setCompoundDrawablesRelative(flame, null, null, null)
            gravity = Gravity.CENTER_VERTICAL
        }
        content.addView(streakPill, lp(WRAP, WRAP) {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(14)
        })

        // The filling glass
        water = SuWaterView(this).apply {
            isClickable = true
            setOnClickListener { addGlass(SuSettings.glasses(this@MainActivity).getOrElse(1) { 250 }, it) }
        }
        content.addView(water, lp(dp(224), dp(224)) {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(10)
        })
        remaining = label(R.style.Su_Text_Caption).apply {
            gravity = Gravity.CENTER
            textSize = 14f
        }
        content.addView(remaining, lp(MATCH, WRAP) { topMargin = dp(10) })

        // Quick add
        val quickHeader = horizontal {
            addView(label(R.style.Su_Text_Section, getString(R.string.su_quick_add)), lp(0, WRAP) { weight = 1f })
            addView(pill(getString(R.string.su_undo), primary = false, iconRes = R.drawable.su_ic_undo) { undoLast() }
                .apply { setPadding(dp(12), dp(6), dp(14), dp(6)); minimumHeight = dp(32) })
        }
        content.addView(quickHeader, lp(MATCH, WRAP) { topMargin = dp(26) })
        glassRow = horizontal()
        content.addView(glassRow, lp(MATCH, WRAP) { topMargin = dp(10) })

        // History card
        val history = vertical {
            background = SuGlass.card(this@MainActivity, 24f)
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }
        val historyHeader = horizontal {
            historyTitle = label(R.style.Su_Text_Title, getString(R.string.su_history_title))
            addView(historyTitle, lp(0, WRAP) { weight = 1f })
            rangeControl = SuSegmentedControl(this@MainActivity).apply {
                setSegments(listOf(getString(R.string.su_range_7), getString(R.string.su_range_30)))
                setSelectedIndex(if (range == 30) 1 else 0)
                setOnSegmentSelectedListener { i ->
                    range = if (i == 1) 30 else 7
                    refreshHistory(animate = true)
                }
            }
            addView(rangeControl, lp(dp(150), dp(34)))
        }
        history.addView(historyHeader, lp(MATCH, WRAP))
        chart = SuHistoryChart(this).apply { contentDescription = getString(R.string.su_history_desc) }
        history.addView(chart, lp(MATCH, dp(150)) { topMargin = dp(16) })

        val stats = horizontal { gravity = Gravity.TOP }
        fun stat(title: Int): TextView {
            val value = label(R.style.Su_Text_Value)
            val col = vertical {
                gravity = Gravity.CENTER_HORIZONTAL
                addView(value)
                addView(label(R.style.Su_Text_Caption, getString(title)).apply {
                    gravity = Gravity.CENTER
                    textSize = 12f
                }, lp(WRAP, WRAP) { topMargin = dp(3) })
            }
            stats.addView(col, lp(0, WRAP) { weight = 1f })
            return value
        }
        statAvg = stat(R.string.su_average)
        statStreak = stat(R.string.su_streak_label)
        statBest = stat(R.string.su_best_label)
        history.addView(hairline(0), lp(MATCH, 1) { topMargin = dp(14) })
        history.addView(stats, lp(MATCH, WRAP) { topMargin = dp(12) })
        content.addView(history, lp(MATCH, WRAP) { topMargin = dp(22) })

        // Today's drinks
        content.addView(label(R.style.Su_Text_Section, getString(R.string.su_today_list)), lp(MATCH, WRAP) {
            topMargin = dp(24)
            marginStart = dp(4)
        })
        listBox = vertical {
            background = SuGlass.card(this@MainActivity, 22f)
            setPadding(0, dp(4), 0, dp(4))
        }
        content.addView(listBox, lp(MATCH, WRAP) { topMargin = dp(8) })

        // Floating glass + button for a custom amount
        fab = FrameLayout(this).apply {
            background = SuGlass.accentCircle(this@MainActivity)
            elevation = dpf(10f)
            contentDescription = getString(R.string.su_add_custom)
            isClickable = true
            isFocusable = true
            addView(icon(R.drawable.su_ic_plus, 26, Color.WHITE), FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER))
            pressSpring(0.9f)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                AmountDialog.show(
                    this@MainActivity,
                    getString(R.string.su_dialog_add_title),
                    null,
                    getString(R.string.su_add),
                ) { ml -> addGlass(ml, null) }
            }
        }
        root.addView(fab, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END))

        // Small glass toast with an undo action
        toast = horizontal {
            background = SuGlass.card(this@MainActivity, 100f)
            setPadding(dp(18), dp(10), dp(10), dp(10))
            visibility = View.GONE
            elevation = dpf(6f)
            toastText = label(R.style.Su_Text_Body).apply { textSize = 14f }
            addView(toastText, lp(WRAP, WRAP))
            toastAction = label(R.style.Su_Text_Title, getString(R.string.su_undo)).apply {
                textSize = 14f
                setTextColor(accent)
                setPadding(dp(12), dp(6), dp(10), dp(6))
                isClickable = true
                isFocusable = true
            }
            addView(toastAction, lp(WRAP, WRAP) { marginStart = dp(6) })
        }
        root.addView(toast, FrameLayout.LayoutParams(WRAP, WRAP, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            content.setPadding(dp(20) + bars.left, bars.top + dp(12), dp(20) + bars.right, bars.bottom + dp(120))
            (fab.layoutParams as FrameLayout.LayoutParams).apply {
                bottomMargin = bars.bottom + dp(22)
                marginEnd = bars.right + dp(22)
            }
            (toast.layoutParams as FrameLayout.LayoutParams).bottomMargin = bars.bottom + dp(96)
            fab.requestLayout()
            toast.requestLayout()
            insets
        }
    }

    private fun buildGlassButtons() {
        glassRow.removeAllViews()
        val unit = SuSettings.unit(this)
        val accent = attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
        SuSettings.glasses(this).forEachIndexed { i, ml ->
            val button = vertical {
                gravity = Gravity.CENTER
                background = SuGlass.pressableCard(this@MainActivity, 22f)
                setPadding(dp(4), dp(14), dp(4), dp(12))
                isClickable = true
                isFocusable = true
                contentDescription = getString(R.string.su_glass_desc, SuUnits.format(ml, unit))
                val size = 20 + i * 3
                addView(icon(R.drawable.su_ic_glass, size, accent), lp(dp(size), dp(size)))
                addView(label(R.style.Su_Text_Value, SuUnits.number(ml, unit)).apply {
                    gravity = Gravity.CENTER
                }, lp(WRAP, WRAP) { topMargin = dp(8) })
                addView(label(R.style.Su_Text_Caption, SuUnits.label(unit)).apply { textSize = 12f },
                    lp(WRAP, WRAP) { topMargin = dp(2) })
                pressSpring(0.93f)
                setOnClickListener { v -> addGlass(ml, v) }
            }
            glassRow.addView(button, lp(0, WRAP) {
                weight = 1f
                if (i > 0) marginStart = dp(8)
            })
        }
    }

    /* ---------------- Actions ---------------- */

    private fun addGlass(ml: Int, source: View?) {
        (source ?: water).performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        val entry = SuStore.add(this, ml)
        showToast(getString(R.string.su_added, SuUnits.format(this, entry.ml))) {
            SuStore.remove(this, entry.id)
        }
    }

    private fun undoLast() {
        val removed = SuStore.undoLast(this)
        if (removed == null) {
            showToast(getString(R.string.su_nothing_to_undo), null)
        } else {
            showToast(getString(R.string.su_undone, SuUnits.format(this, removed.ml)), null)
        }
    }

    private fun showToast(text: String, undo: (() -> Unit)?) {
        handler.removeCallbacks(hideToast)
        toastText.text = text
        toastAction.visibility = if (undo != null) View.VISIBLE else View.GONE
        toastAction.setOnClickListener {
            undo?.invoke()
            hideToastNow()
        }
        if (toast.visibility != View.VISIBLE) {
            toast.alpha = 0f
            toast.translationY = dpf(16f)
            toast.visibility = View.VISIBLE
        }
        toast.animate().alpha(1f).translationY(0f).setDuration(220L).start()
        handler.postDelayed(hideToast, 3500L)
    }

    private fun hideToastNow() {
        handler.removeCallbacks(hideToast)
        toast.animate().alpha(0f).translationY(dpf(16f)).setDuration(200L)
            .withEndAction { toast.visibility = View.GONE }
            .start()
    }

    /* ---------------- Showing the data ---------------- */

    private fun refresh(animate: Boolean) {
        val unit = SuSettings.unit(this)
        val goal = SuSettings.goal(this)
        val today = SuStore.today()
        val total = SuStore.totalOn(this, today)
        val locale = currentLocale()

        dateText.text = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
            .uppercase(locale)
        water.setValues(total, goal, unit, getString(R.string.su_of_goal, SuUnits.format(goal, unit)), animate)
        water.contentDescription = SuUnits.format(total, unit) + " / " + SuUnits.format(goal, unit)
        remaining.text = if (total >= goal) {
            getString(R.string.su_goal_reached)
        } else {
            getString(R.string.su_remaining, SuUnits.format(goal - total, unit))
        }

        val streak = SuStore.streak(this)
        streakPill.visibility = if (streak > 0) View.VISIBLE else View.GONE
        streakPill.text = resources.getQuantityString(R.plurals.su_streak, streak, streak)

        buildGlassButtons()
        refreshHistory(animate = firstRefresh)
        refreshList()
    }

    private fun refreshHistory(animate: Boolean) {
        val unit = SuSettings.unit(this)
        val today = SuStore.today()
        val locale = currentLocale()
        val days = SuStore.lastDays(this, range)
        val bars = days.mapIndexed { i, (date, day) ->
            val label = if (range == 7) {
                date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
            } else if ((days.size - 1 - i) % 5 == 0) {
                date.dayOfMonth.toString()
            } else {
                ""
            }
            SuHistoryChart.Bar(label, day.total, day.goal, date == today, SuUnits.format(day.total, unit))
        }
        chart.setBars(bars, animate)

        val logged = days.filter { it.second.total > 0 }
        statAvg.text = if (logged.isEmpty()) "–" else SuUnits.format(logged.sumOf { it.second.total } / logged.size, unit)
        val streak = SuStore.streak(this)
        val best = maxOf(SuStore.bestStreak(this), streak)
        statStreak.text = resources.getQuantityString(R.plurals.su_days, streak, streak)
        statBest.text = resources.getQuantityString(R.plurals.su_days, best, best)
    }

    private fun refreshList() {
        listBox.removeAllViews()
        val entries = SuStore.entriesOn(this, SuStore.today())
        if (entries.isEmpty()) {
            listBox.addView(label(R.style.Su_Text_Caption, getString(R.string.su_empty)).apply {
                gravity = Gravity.CENTER
                setPadding(dp(20), dp(18), dp(20), dp(18))
            }, lp(MATCH, WRAP))
            return
        }
        val unit = SuSettings.unit(this)
        val timeFormat = DateFormat.getTimeFormat(this)
        entries.forEachIndexed { i, e ->
            if (i > 0) listBox.addView(hairline(60))
            val time = timeFormat.format(Date(e.time))
            val amount = SuUnits.format(e.ml, unit)
            val row = horizontal {
                setPadding(dp(16), dp(10), dp(10), dp(10))
                addView(iconTile(R.drawable.su_ic_drop, 32))
                addView(label(R.style.Su_Text_Body, amount), lp(0, WRAP) {
                    weight = 1f
                    marginStart = dp(12)
                })
                addView(label(R.style.Su_Text_Caption, time))
                val remove = ImageView(this@MainActivity).apply {
                    setImageResource(R.drawable.su_ic_close)
                    imageTintList = android.content.res.ColorStateList.valueOf(attrColor(R.attr.su_textMuted, Color.GRAY))
                    background = SuGlass.trackPill(this@MainActivity)
                    setPadding(dp(7), dp(7), dp(7), dp(7))
                    contentDescription = getString(R.string.su_delete_entry, amount, time)
                    pressSpring(0.88f)
                    setOnClickListener {
                        it.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        SuStore.remove(this@MainActivity, e.id)
                        showToast(getString(R.string.su_undone, amount), null)
                    }
                }
                addView(remove, lp(dp(30), dp(30)) { marginStart = dp(12) })
            }
            listBox.addView(row, lp(MATCH, WRAP))
        }
    }

    private fun currentLocale(): Locale {
        val locales = resources.configuration.locales
        return if (locales.isEmpty) Locale.getDefault() else locales[0]
    }

    override fun onDestroy() {
        handler.removeCallbacks(hideToast)
        super.onDestroy()
    }
}
