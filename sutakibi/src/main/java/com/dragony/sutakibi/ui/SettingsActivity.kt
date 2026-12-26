package com.dragony.sutakibi.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.dragony.sutakibi.R
import com.dragony.sutakibi.alarm.SuNotifier
import com.dragony.sutakibi.alarm.SuReminders
import com.dragony.sutakibi.data.AppPrefs
import com.dragony.sutakibi.data.SuSettings
import com.dragony.sutakibi.data.SuStore
import com.dragony.sutakibi.data.SuUnits
import java.util.Locale

/** iOS-style grouped settings: look, language, goal, glass sizes, reminders and unit. */
class SettingsActivity : SuActivity() {

    private lateinit var content: LinearLayout
    private val updaters = mutableListOf<() -> Unit>()
    private var reminderSwitch: SuSwitch? = null
    private var notifNotice: View? = null

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            SuSettings.setRemindersOn(this, true)
            SuReminders.schedule(this)
        } else {
            SuSettings.setRemindersOn(this, false)
        }
        reminderSwitch?.setChecked(SuSettings.remindersOn(this), animate = true)
        updateAll()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this)
        root.addView(SuBlobsView(this), FrameLayout.LayoutParams(MATCH, MATCH))
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        content = vertical { setPadding(dp(20), dp(12), dp(20), dp(40)) }
        scroll.addView(content, FrameLayout.LayoutParams(MATCH, WRAP))
        root.addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        build()
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            content.setPadding(dp(20) + bars.left, bars.top + dp(12), dp(20) + bars.right, bars.bottom + dp(40))
            insets
        }
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        updateAll()
    }

    private fun updateAll() = updaters.forEach { it() }

    /* ---------------- Building blocks ---------------- */

    private fun section(title: Int) {
        content.addView(label(R.style.Su_Text_Section, getString(title)), lp(MATCH, WRAP) {
            topMargin = dp(26)
            bottomMargin = dp(8)
            marginStart = dp(16)
        })
    }

    private fun group(): LinearLayout {
        val g = vertical { background = SuGlass.card(this@SettingsActivity, 22f) }
        content.addView(g, lp(MATCH, WRAP))
        return g
    }

    private fun hint(text: String): TextView {
        val t = label(R.style.Su_Text_Caption, text)
        content.addView(t, lp(MATCH, WRAP) {
            topMargin = dp(8)
            marginStart = dp(16)
            marginEnd = dp(16)
        })
        return t
    }

    private fun LinearLayout.divider() {
        if (childCount > 0) addView(hairline(60))
    }

    /** A row: icon tile, title and a trailing view. */
    private fun LinearLayout.row(iconRes: Int?, title: String, trailing: View?, onClick: (() -> Unit)? = null): LinearLayout {
        divider()
        val r = horizontal {
            minimumHeight = dp(54)
            setPadding(dp(16), dp(8), dp(14), dp(8))
            if (iconRes != null) addView(iconTile(iconRes, 30), lp(dp(30), dp(30)) { marginEnd = dp(14) })
            addView(label(R.style.Su_Text_Body, title), lp(0, WRAP) { weight = 1f })
            if (trailing != null) addView(trailing)
            if (onClick != null) {
                background = android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(attrColor(R.attr.su_glassPressed, 0x14000000)),
                    null,
                    android.graphics.drawable.ColorDrawable(Color.WHITE),
                )
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    onClick()
                }
            }
        }
        addView(r, lp(MATCH, WRAP))
        return r
    }

    /** − value + */
    private fun stepper(desc: String, minus: () -> Unit, plus: () -> Unit, value: () -> String): LinearLayout {
        val text = label(R.style.Su_Text_Value).apply {
            gravity = Gravity.CENTER
            minWidth = dp(78)
        }
        updaters += { text.text = value() }
        return horizontal {
            addView(circleButton(R.drawable.su_ic_minus, 32, getString(R.string.su_decrease, desc)) { minus(); updateAll() })
            addView(text, lp(WRAP, WRAP) {
                marginStart = dp(4)
                marginEnd = dp(4)
            })
            addView(circleButton(R.drawable.su_ic_plus, 32, getString(R.string.su_increase, desc)) { plus(); updateAll() })
        }
    }

    private fun segmented(labels: List<String>, selected: () -> Int, onPick: (Int) -> Unit): SuSegmentedControl =
        SuSegmentedControl(this).apply {
            setSegments(labels)
            setSelectedIndex(selected())
            setOnSegmentSelectedListener { onPick(it) }
        }

    /* ---------------- The screen ---------------- */

    private fun build() {
        val unit = { SuSettings.unit(this) }

        // Top bar
        content.addView(horizontal {
            addView(circleButton(R.drawable.su_ic_back, 40, getString(R.string.su_back)) { finish() })
        }, lp(MATCH, WRAP))
        content.addView(label(R.style.Su_Text_LargeTitle, getString(R.string.su_settings)), lp(MATCH, WRAP) {
            topMargin = dp(14)
            marginStart = dp(4)
        })

        // Appearance
        section(R.string.su_section_appearance)
        val look = group()
        look.addView(themeTiles(), lp(MATCH, WRAP))
        look.addView(hairline(16))
        look.addView(accentDots(), lp(MATCH, WRAP))

        // Language
        section(R.string.su_section_language)
        val langs = AppPrefs.languages
        val lang = segmented(
            listOf(getString(R.string.su_lang_system), getString(R.string.su_lang_tr), getString(R.string.su_lang_en)),
            { langs.indexOf(AppPrefs.language(this)).coerceAtLeast(0) },
        ) { i -> AppPrefs.setLanguage(this, langs[i]) }
        content.addView(lang, lp(MATCH, dp(40)))

        // Daily goal
        section(R.string.su_section_goal)
        val goal = group()
        goal.row(R.drawable.su_ic_target, getString(R.string.su_goal), stepper(getString(R.string.su_goal),
            minus = { changeGoal(-1) }, plus = { changeGoal(+1) },
        ) { SuUnits.format(SuSettings.goal(this), unit()) }) {
            AmountDialog.show(
                this, getString(R.string.su_goal), SuSettings.goal(this), getString(R.string.su_save),
                minMl = SuSettings.GOAL_MIN, maxMl = SuSettings.GOAL_MAX, quickMl = listOf(1500, 2000, 2500, 3000),
            ) { ml ->
                SuSettings.setGoal(this, ml)
                SuStore.goalChanged(this)
                updateAll()
            }
        }
        goal.row(R.drawable.su_ic_scale, getString(R.string.su_weight), stepper(getString(R.string.su_weight),
            minus = {
                val w = SuSettings.weight(this)
                SuSettings.setWeight(this, if (w <= SuSettings.WEIGHT_MIN) 0 else w - 1)
            },
            plus = {
                val w = SuSettings.weight(this)
                SuSettings.setWeight(this, if (w == 0) 60 else (w + 1).coerceAtMost(SuSettings.WEIGHT_MAX))
            },
        ) {
            val w = SuSettings.weight(this)
            if (w == 0) getString(R.string.su_weight_unset) else getString(R.string.su_weight_value, w)
        }) { askWeight() }
        val suggestionText = label(R.style.Su_Text_Caption)
        val useButton = pill(getString(R.string.su_use_suggestion), primary = true) {
            val s = SuSettings.suggestedGoal(SuSettings.weight(this))
            SuSettings.setGoal(this, s)
            SuStore.goalChanged(this)
            updateAll()
        }.apply { setPadding(dp(14), dp(6), dp(14), dp(6)); minimumHeight = dp(32) }
        goal.divider()
        val suggestionRow = horizontal {
            setPadding(dp(16), dp(10), dp(14), dp(10))
            addView(suggestionText, lp(0, WRAP) { weight = 1f; marginEnd = dp(10) })
            addView(useButton)
        }
        goal.addView(suggestionRow, lp(MATCH, WRAP))
        updaters += {
            val w = SuSettings.weight(this)
            val s = if (w > 0) SuSettings.suggestedGoal(w) else 0
            suggestionRow.visibility = if (w > 0) View.VISIBLE else View.GONE
            suggestionText.text = getString(R.string.su_suggestion, SuUnits.format(s, unit()))
            useButton.visibility = if (w > 0 && s != SuSettings.goal(this)) View.VISIBLE else View.GONE
        }

        // Glass sizes
        section(R.string.su_section_glasses)
        val glasses = group()
        for (i in 0 until SuSettings.defaultGlasses.size) {
            val value = label(R.style.Su_Text_Value).apply {
                setTextColor(attrColor(R.attr.su_accent, 0xFF2563EB.toInt()))
            }
            updaters += { value.text = SuUnits.format(SuSettings.glasses(this)[i], unit()) }
            glasses.row(R.drawable.su_ic_glass, getString(R.string.su_glass_n, i + 1), value) {
                AmountDialog.show(this, getString(R.string.su_dialog_glass_title), SuSettings.glasses(this)[i],
                    getString(R.string.su_save)) { ml ->
                    SuSettings.setGlass(this, i, ml)
                    SuStore.touch()
                    updateAll()
                }
            }
        }
        hint(getString(R.string.su_glasses_hint))

        // Reminders
        section(R.string.su_section_reminders)
        val rem = group()
        val sw = SuSwitch(this).apply {
            setChecked(SuSettings.remindersOn(this@SettingsActivity))
            setOnCheckedChangeListener { on -> setReminders(on) }
        }
        reminderSwitch = sw
        rem.row(R.drawable.su_ic_bell, getString(R.string.su_reminders), sw)
        val intervals = SuSettings.intervals
        rem.divider()
        val intervalBox = vertical { setPadding(dp(16), dp(10), dp(16), dp(12)) }
        intervalBox.addView(label(R.style.Su_Text_Body, getString(R.string.su_interval)))
        intervalBox.addView(segmented(
            listOf(
                getString(R.string.su_interval_60), getString(R.string.su_interval_90),
                getString(R.string.su_interval_120), getString(R.string.su_interval_180),
            ),
            { intervals.indexOf(SuSettings.interval(this)).coerceAtLeast(0) },
        ) { i ->
            SuSettings.setInterval(this, intervals[i])
            SuReminders.schedule(this)
        }, lp(MATCH, dp(38)) { topMargin = dp(10) })
        rem.addView(intervalBox, lp(MATCH, WRAP))
        fun hour(h: Int) = String.format(Locale.ROOT, "%02d:00", h)
        rem.row(R.drawable.su_ic_clock, getString(R.string.su_from), stepper(getString(R.string.su_from),
            minus = { setHours(SuSettings.startHour(this) - 1, SuSettings.endHour(this)) },
            plus = { setHours(SuSettings.startHour(this) + 1, SuSettings.endHour(this)) },
        ) { hour(SuSettings.startHour(this)) })
        rem.row(R.drawable.su_ic_clock, getString(R.string.su_until), stepper(getString(R.string.su_until),
            minus = { setHours(SuSettings.startHour(this), SuSettings.endHour(this) - 1) },
            plus = { setHours(SuSettings.startHour(this), SuSettings.endHour(this) + 1) },
        ) { hour(SuSettings.endHour(this)) })
        hint(getString(R.string.su_reminders_hint))
        val notice = horizontal {
            background = SuGlass.card(this@SettingsActivity, 18f)
            setPadding(dp(16), dp(10), dp(12), dp(10))
            addView(label(R.style.Su_Text_Caption, getString(R.string.su_notifications_off)), lp(0, WRAP) {
                weight = 1f
                marginEnd = dp(10)
            })
            addView(pill(getString(R.string.su_open_settings), primary = true) { openNotificationSettings() }
                .apply { setPadding(dp(14), dp(6), dp(14), dp(6)); minimumHeight = dp(32) })
        }
        content.addView(notice, lp(MATCH, WRAP) { topMargin = dp(10) })
        notifNotice = notice
        updaters += {
            notice.visibility = if (SuSettings.remindersOn(this) && !SuNotifier.canNotify(this)) View.VISIBLE else View.GONE
        }

        // Unit
        section(R.string.su_section_unit)
        content.addView(segmented(
            listOf(getString(R.string.su_unit_ml), getString(R.string.su_unit_oz)),
            { if (SuSettings.unit(this) == "oz") 1 else 0 },
        ) { i ->
            SuSettings.setUnit(this, if (i == 1) "oz" else "ml")
            SuStore.touch()
            updateAll()
        }, lp(MATCH, dp(40)))

        // About
        section(R.string.su_section_about)
        val about = group()
        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }
        about.addView(vertical {
            setPadding(dp(16), dp(14), dp(16), dp(14))
            addView(label(R.style.Su_Text_Title, getString(R.string.su_app_name)))
            addView(label(R.style.Su_Text_Caption, getString(R.string.su_version, version)), lp(WRAP, WRAP) {
                topMargin = dp(2)
            })
            addView(label(R.style.Su_Text_Caption, getString(R.string.su_about_text)), lp(MATCH, WRAP) {
                topMargin = dp(8)
            })
        }, lp(MATCH, WRAP))

        updateAll()
    }

    /* ---------------- Theme pickers ---------------- */

    private fun themeTiles(): LinearLayout {
        val modes = AppPrefs.modes
        val names = listOf(
            R.string.su_theme_system, R.string.su_theme_light, R.string.su_theme_dark,
            R.string.su_theme_black, R.string.su_theme_white,
        )
        val accent = attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
        val current = AppPrefs.themeMode(this)
        val row = horizontal {
            gravity = Gravity.TOP
            setPadding(dp(10), dp(14), dp(10), dp(12))
        }
        modes.forEachIndexed { i, mode ->
            val selected = mode == current
            val preview = View(this).apply {
                background = previewDrawable(mode, selected, accent)
            }
            val name = getString(names[i])
            val tile = vertical {
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
                contentDescription = if (selected) getString(R.string.su_selected, name) else name
                addView(preview, lp(dp(46), dp(64)))
                addView(label(R.style.Su_Text_Caption, name).apply {
                    textSize = 12f
                    gravity = Gravity.CENTER
                    if (selected) setTextColor(accent)
                }, lp(WRAP, WRAP) { topMargin = dp(6) })
                pressSpring(0.92f)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    if (mode == AppPrefs.themeMode(this@SettingsActivity)) return@setOnClickListener
                    val before = AppCompatDelegate.getDefaultNightMode()
                    AppPrefs.setThemeMode(this@SettingsActivity, mode)
                    // A change between light and dark recreates the screen by itself; black / white need a push.
                    if (AppCompatDelegate.getDefaultNightMode() == before) recreate()
                }
            }
            row.addView(tile, lp(0, WRAP) { weight = 1f })
        }
        return row
    }

    private fun previewDrawable(mode: String, selected: Boolean, accent: Int): android.graphics.drawable.Drawable {
        val (top, bottom) = when (mode) {
            "light" -> 0xFFF5F7FC.toInt() to 0xFFE8ECF5.toInt()
            "dark" -> 0xFF1A1D2A.toInt() to 0xFF05060A.toInt()
            "black" -> 0xFF000000.toInt() to 0xFF000000.toInt()
            "white" -> 0xFFFFFFFF.toInt() to 0xFFFFFFFF.toInt()
            else -> 0xFFF5F7FC.toInt() to 0xFF0C0E16.toInt()
        }
        return GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(top, bottom)).apply {
            cornerRadius = dpf(12f)
            if (selected) {
                setStroke(dp(2), accent)
            } else {
                setStroke(dp(1), attrColor(R.attr.su_glassStroke, 0x33000000).let { if (Color.alpha(it) < 0x30) 0x33888888 else it })
            }
        }
    }

    private fun accentDots(): LinearLayout {
        val current = SuTheme.accent(this).id
        val row = horizontal {
            setPadding(dp(16), dp(12), dp(16), dp(14))
            addView(label(R.style.Su_Text_Body, getString(R.string.su_color)), lp(0, WRAP) { weight = 1f })
        }
        SuTheme.accents.forEach { a ->
            val selected = a.id == current
            val dot = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(a.primary)
                    if (selected) setStroke(dp(3), attrColor(R.attr.su_thumbFill, Color.WHITE))
                }
                val name = getString(a.label)
                contentDescription = if (selected) getString(R.string.su_selected, name) else name
                isClickable = true
                isFocusable = true
                if (selected) {
                    // Outer ring in the accent itself
                    foreground = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setStroke(dp(2), a.primary)
                    }
                }
                pressSpring(0.88f)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    if (a.id != SuTheme.accent(this@SettingsActivity).id) {
                        AppPrefs.setAccent(this@SettingsActivity, a.id)
                        recreate()
                    }
                }
            }
            row.addView(dot, lp(dp(30), dp(30)) { marginStart = dp(8) })
        }
        return row
    }

    /* ---------------- Actions ---------------- */

    /** Weight is typed in one go, with a few common values to tap. */
    private fun askWeight() {
        val w = SuSettings.weight(this)
        AmountDialog.showWhole(
            this, getString(R.string.su_weight), if (w > 0) w else null, "kg",
            SuSettings.WEIGHT_MIN, SuSettings.WEIGHT_MAX, listOf(50, 60, 70, 80), getString(R.string.su_save),
        ) { kg ->
            SuSettings.setWeight(this, kg)
            updateAll()
        }
    }

    private fun changeGoal(direction: Int) {
        val unit = SuSettings.unit(this)
        val step = if (unit == "oz") SuUnits.fromUnit(4.0, "oz") else 100
        val g = SuSettings.goal(this)
        val next = if (unit == "oz") g + direction * step else ((g / 100) + direction) * 100
        SuSettings.setGoal(this, next)
        SuStore.goalChanged(this)
    }

    private fun setHours(start: Int, end: Int) {
        val s = start.coerceIn(0, 22)
        val e = end.coerceIn(s + 1, 23)
        SuSettings.setHours(this, s, e)
        SuReminders.schedule(this)
    }

    private fun setReminders(on: Boolean) {
        if (on && Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        SuSettings.setRemindersOn(this, on)
        SuReminders.schedule(this)
        if (!on) SuNotifier.cancel(this)
        updateAll()
    }

    private fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:$packageName")))
        }
    }
}
