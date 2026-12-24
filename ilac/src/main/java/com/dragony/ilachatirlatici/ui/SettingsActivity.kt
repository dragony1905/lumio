package com.dragony.ilachatirlatici.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.widget.doAfterTextChanged
import com.dragony.ilachatirlatici.LocaleHelper
import com.dragony.ilachatirlatici.R
import com.dragony.ilachatirlatici.ThemeHelper
import com.dragony.ilachatirlatici.alarm.Notifier
import com.dragony.ilachatirlatici.alarm.Scheduler
import com.dragony.ilachatirlatici.data.Settings
import com.dragony.ilachatirlatici.ui.widget.SegmentedControl
import com.dragony.ilachatirlatici.ui.widget.haptic
import com.dragony.ilachatirlatici.ui.widget.pressable
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.textfield.TextInputEditText

class SettingsActivity : BaseActivity() {

    private var notifValue: TextView? = null
    private var exactValue: TextView? = null

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.ilac_activity_settings)
        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }

        buildThemeTiles()
        buildColorDots()

        // Dil
        val langs = listOf("", "tr", "en")
        segment(
            findViewById(R.id.seg_lang),
            listOf(getString(R.string.ilac_lang_system), "Türkçe", "English"),
            langs.indexOf(Settings.language(this)).coerceAtLeast(0)
        ) { i ->
            val lang = langs[i]
            if (lang == Settings.language(this)) return@segment
            Settings.setLanguage(this, lang)
            Notifier.createChannels(LocaleHelper.wrap(this))
            AppCompatDelegate.setApplicationLocales(
                if (lang.isBlank()) LocaleListCompat.getEmptyLocaleList()
                else LocaleListCompat.forLanguageTags(lang)
            )
        }

        val snooze = listOf(5, 10, 15, 30)
        segment(
            findViewById(R.id.seg_snooze),
            snooze.map { getString(R.string.ilac_minutes_n, it) },
            snooze.indexOf(Settings.snoozeMinutes(this)).coerceAtLeast(0)
        ) { Settings.setSnoozeMinutes(this, snooze[it]) }

        val missed = listOf(30, 60, 120, 240)
        segment(
            findViewById(R.id.seg_missed),
            missed.map { getString(R.string.ilac_minutes_n, it) },
            missed.indexOf(Settings.missedAfterMinutes(this)).coerceAtLeast(0)
        ) { Settings.setMissedAfterMinutes(this, missed[it]) }

        val stock = listOf(3, 5, 10, 15)
        segment(
            findViewById(R.id.seg_stock),
            stock.map { it.toString() },
            stock.indexOf(Settings.lowStock(this)).coerceAtLeast(0)
        ) { Settings.setLowStock(this, stock[it]) }

        val family = findViewById<TextInputEditText>(R.id.family)
        family.setText(Settings.familyName(this))
        family.doAfterTextChanged { Settings.setFamilyName(this, it?.toString().orEmpty()) }

        buildReliabilityRows()

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (e: Exception) { "" }
        findViewById<TextView>(R.id.about).text = getString(R.string.ilac_about_text, version)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        if (Scheduler.canExact(this)) Scheduler.rescheduleAll(this)
    }

    private fun segment(view: SegmentedControl, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        view.setItems(labels, selected)
        view.onSelected = onPick
    }

    // ---------- Tema kutucukları ----------

    private data class Preview(val bgTop: Int, val bgBottom: Int, val bar: Int, val labelRes: Int)

    private fun preview(mode: String): Preview = when (mode) {
        "light" -> Preview(0xFFEAF7F5.toInt(), 0xFFF3E8FF.toInt(), 0xCCFFFFFF.toInt(), R.string.ilac_theme_light)
        "dark" -> Preview(0xFF0A1424.toInt(), 0xFF1E1036.toInt(), 0x33FFFFFF, R.string.ilac_theme_dark)
        "black" -> Preview(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF1C1C1E.toInt(), R.string.ilac_theme_black)
        "white" -> Preview(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2F2F7.toInt(), R.string.ilac_theme_white)
        else -> Preview(0xFFEAF7F5.toInt(), 0xFF0A1424.toInt(), 0x99FFFFFF.toInt(), R.string.ilac_theme_system)
    }

    private fun buildThemeTiles() {
        val row = findViewById<LinearLayout>(R.id.theme_tiles)
        row.removeAllViews()
        val current = Settings.themeMode(this)
        val primary = MaterialColors.getColor(row, com.google.android.material.R.attr.colorPrimary)
        val stroke = MaterialColors.getColor(row, R.attr.ilac_glassStrokeColor)
        ThemeHelper.modes.forEach { mode ->
            val tile = LayoutInflater.from(this).inflate(R.layout.ilac_item_theme_tile, row, false)
            val p = preview(mode)
            val card = tile.findViewById<MaterialCardView>(R.id.tile_card)
            card.strokeColor = if (mode == current) primary else stroke
            card.strokeWidth = dp(if (mode == current) 3 else 1)
            tile.findViewById<FrameLayout>(R.id.tile_preview).background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR, intArrayOf(p.bgTop, p.bgBottom)
            )
            tile.findViewById<View>(R.id.tile_dot).backgroundTintList = ColorStateList.valueOf(primary)
            tile.findViewById<View>(R.id.tile_bar1).backgroundTintList = ColorStateList.valueOf(p.bar)
            tile.findViewById<View>(R.id.tile_bar2).backgroundTintList = ColorStateList.valueOf(p.bar)
            val label = tile.findViewById<TextView>(R.id.tile_label)
            label.setText(p.labelRes)
            label.setTextColor(
                if (mode == current) primary
                else MaterialColors.getColor(label, com.google.android.material.R.attr.colorOnSurfaceVariant)
            )
            tile.contentDescription = getString(p.labelRes)
            tile.pressable()
            tile.setOnClickListener {
                if (mode == Settings.themeMode(this)) return@setOnClickListener
                Settings.setThemeMode(this, mode)
                ThemeHelper.applyNightMode(this)
                recreate()
            }
            row.addView(tile)
        }
    }

    private fun buildColorDots() {
        val row = findViewById<LinearLayout>(R.id.color_dots)
        row.removeAllViews()
        val current = Settings.colorTheme(this)
        findViewById<TextView>(R.id.color_name).setText(ThemeHelper.label(current))
        val size = dp(44)
        ThemeHelper.colorThemes.forEach { key ->
            val c = ThemeHelper.swatch(key)
            val dot = View(this)
            val fill = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }
            dot.background = if (key == current) {
                val ring = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(0)
                    setStroke(dp(2), c)
                }
                LayerDrawable(arrayOf(ring, fill)).apply { setLayerInset(1, dp(6), dp(6), dp(6), dp(6)) }
            } else {
                LayerDrawable(arrayOf(fill)).apply { setLayerInset(0, dp(4), dp(4), dp(4), dp(4)) }
            }
            dot.contentDescription = getString(ThemeHelper.label(key))
            dot.layoutParams = LinearLayout.LayoutParams(0, size, 1f)
            dot.pressable(0.85f)
            dot.setOnClickListener {
                if (key == Settings.colorTheme(this)) return@setOnClickListener
                Settings.setColorTheme(this, key)
                recreate()
            }
            row.addView(dot)
        }
    }

    // ---------- Güvenilirlik satırları ----------

    private fun addRow(
        parent: LinearLayout, icon: Int, tileColor: Int, title: Int,
        chevron: Boolean = true, titleColor: Int? = null, onClick: (() -> Unit)?
    ): TextView {
        if (parent.childCount > 0) {
            val div = View(this)
            div.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                marginStart = dp(60)
            }
            div.setBackgroundColor(MaterialColors.getColor(parent, R.attr.ilac_glassStrokeColor))
            parent.addView(div)
        }
        val row = LayoutInflater.from(this).inflate(R.layout.ilac_item_setting_row, parent, false)
        row.findViewById<View>(R.id.tile).backgroundTintList = ColorStateList.valueOf(tileColor)
        row.findViewById<ImageView>(R.id.icon).setImageResource(icon)
        val t = row.findViewById<TextView>(R.id.title)
        t.setText(title)
        if (titleColor != null) t.setTextColor(titleColor)
        row.findViewById<View>(R.id.chevron).visibility = if (chevron) View.VISIBLE else View.GONE
        if (onClick != null) {
            row.setOnClickListener { row.haptic(); onClick() }
        } else {
            row.isClickable = false
            row.background = null
        }
        parent.addView(row)
        return row.findViewById(R.id.value)
    }

    private fun buildReliabilityRows() {
        val rows = findViewById<LinearLayout>(R.id.rows_reliability)
        rows.removeAllViews()
        val primary = MaterialColors.getColor(rows, com.google.android.material.R.attr.colorPrimary)
        notifValue = addRow(rows, R.drawable.ilac_ic_bell, 0xFFFF3B30.toInt(), R.string.ilac_row_notifications) {
            startActivity(
                Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName)
            )
        }
        val exactClickable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
        exactValue = addRow(
            rows, R.drawable.ilac_ic_time, 0xFF5856D6.toInt(), R.string.ilac_row_exact,
            chevron = exactClickable,
            onClick = if (exactClickable) {
                {
                    startActivity(
                        Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                    )
                }
            } else null
        )
        addRow(rows, R.drawable.ilac_ic_battery, 0xFF34C759.toInt(), R.string.ilac_row_battery) {
            startActivity(
                Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        }
        addRow(
            rows, R.drawable.ilac_ic_snooze, primary, R.string.ilac_row_test,
            chevron = false, titleColor = primary
        ) {
            if (Notifier.canNotify(this)) Notifier.showTest(this)
            else Toast.makeText(this, R.string.ilac_banner_notif_off, Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshStatus() {
        val ok = ContextCompat.getColor(this, R.color.ilac_status_taken)
        val bad = ContextCompat.getColor(this, R.color.ilac_status_missed)
        notifValue?.let {
            val on = Notifier.canNotify(this)
            it.setText(if (on) R.string.ilac_value_on else R.string.ilac_value_off)
            it.setTextColor(if (on) ok else bad)
        }
        exactValue?.let {
            val on = Scheduler.canExact(this)
            it.setText(if (on) R.string.ilac_value_on else R.string.ilac_value_off)
            it.setTextColor(if (on) ok else bad)
        }
    }
}
