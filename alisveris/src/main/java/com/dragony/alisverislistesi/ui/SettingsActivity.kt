package com.dragony.alisverislistesi.ui

import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.alisverislistesi.R
import com.dragony.alisverislistesi.ThemeHelper
import com.dragony.alisverislistesi.data.Settings
import com.dragony.alisverislistesi.data.Store
import com.dragony.alisverislistesi.ui.widget.IosSwitch
import com.dragony.alisverislistesi.ui.widget.SegmentedControl
import com.dragony.alisverislistesi.ui.widget.haptic
import com.dragony.alisverislistesi.ui.widget.pressable
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors

class SettingsActivity : BaseActivity() {

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.alis_activity_settings)
        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }

        buildThemeTiles()
        buildColorDots()

        val langs = listOf("", "tr", "en")
        val seg = findViewById<SegmentedControl>(R.id.seg_lang)
        seg.setItems(
            listOf(getString(R.string.alis_lang_system), "Türkçe", "English"),
            langs.indexOf(Settings.language(this)).coerceAtLeast(0)
        )
        seg.onSelected = { i ->
            val lang = langs[i]
            if (lang != Settings.language(this)) {
                Settings.setLanguage(this, lang)
                AppCompatDelegate.setApplicationLocales(
                    if (lang.isBlank()) LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(lang)
                )
            }
        }

        val rows = findViewById<LinearLayout>(R.id.rows_list)
        rows.removeAllViews()
        switchRow(rows, R.drawable.alis_ic_sliders, 0xFF0A84FF.toInt(), R.string.alis_opt_group, R.string.alis_opt_group_sub,
            Settings.groupByCategory(this)) { Settings.setGroupByCategory(this, it) }
        switchRow(rows, R.drawable.alis_ic_check, 0xFF34C759.toInt(), R.string.alis_opt_bottom, R.string.alis_opt_bottom_sub,
            Settings.boughtToBottom(this)) { Settings.setBoughtToBottom(this, it) }
        switchRow(rows, R.drawable.alis_ic_sparkle, 0xFFAF52DE.toInt(), R.string.alis_opt_auto_cat, R.string.alis_opt_auto_cat_sub,
            Settings.autoCategory(this)) { Settings.setAutoCategory(this, it) }
        switchRow(rows, R.drawable.alis_ic_cart, 0xFFFF9500.toInt(), R.string.alis_opt_suggest, R.string.alis_opt_suggest_sub,
            Settings.showSuggestions(this)) { Settings.setShowSuggestions(this, it) }
        switchRow(rows, R.drawable.alis_ic_screen, 0xFF5856D6.toInt(), R.string.alis_opt_screen, R.string.alis_opt_screen_sub,
            Settings.keepScreenOn(this)) { Settings.setKeepScreenOn(this, it) }

        val data = findViewById<LinearLayout>(R.id.rows_data)
        data.removeAllViews()
        actionRow(data, R.drawable.alis_ic_trash, 0xFFFF3B30.toInt(), R.string.alis_clear_frequent) {
            Sheets.options(this, getString(R.string.alis_clear_frequent_q), listOf(
                Sheets.Option(R.drawable.alis_ic_trash, getString(R.string.alis_clear_frequent), 0xFFFF3B30.toInt(), destructive = true) {
                    Store.clearFrequent(this)
                    Toast.makeText(this, R.string.alis_frequent_cleared, Toast.LENGTH_SHORT).show()
                }
            ))
        }

        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
        findViewById<TextView>(R.id.about).text = getString(R.string.alis_about_text, version)
    }

    private fun divider(parent: LinearLayout) {
        if (parent.childCount == 0) return
        val div = View(this)
        div.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply { marginStart = dp(60) }
        div.setBackgroundColor(MaterialColors.getColor(parent, R.attr.alis_glassStrokeColor))
        parent.addView(div)
    }

    private fun switchRow(
        parent: LinearLayout, icon: Int, color: Int, title: Int, subtitle: Int,
        value: Boolean, onChange: (Boolean) -> Unit,
    ) {
        divider(parent)
        val row = LayoutInflater.from(this).inflate(R.layout.alis_item_switch_row, parent, false)
        row.findViewById<View>(R.id.tile).backgroundTintList = ColorStateList.valueOf(color)
        row.findViewById<ImageView>(R.id.icon).setImageResource(icon)
        row.findViewById<TextView>(R.id.title).setText(title)
        row.findViewById<TextView>(R.id.subtitle).apply { setText(subtitle); visibility = View.VISIBLE }
        val sw = row.findViewById<IosSwitch>(R.id.toggle)
        sw.setChecked(value, false)
        sw.onCheckedChange = { onChange(it) }
        sw.contentDescription = getString(title)
        row.setOnClickListener { sw.performClick() }
        parent.addView(row)
    }

    private fun actionRow(parent: LinearLayout, icon: Int, color: Int, title: Int, onClick: () -> Unit) {
        divider(parent)
        val row = LayoutInflater.from(this).inflate(R.layout.alis_item_setting_row, parent, false)
        row.findViewById<View>(R.id.tile).backgroundTintList = ColorStateList.valueOf(color)
        row.findViewById<ImageView>(R.id.icon).setImageResource(icon)
        row.findViewById<TextView>(R.id.title).apply { setText(title); setTextColor(color) }
        row.findViewById<View>(R.id.chevron).visibility = View.GONE
        row.setOnClickListener { row.haptic(); onClick() }
        parent.addView(row)
    }

    // ---------- Tema kutucukları ----------

    private data class Preview(val bgTop: Int, val bgBottom: Int, val bar: Int, val labelRes: Int)

    private fun preview(mode: String): Preview = when (mode) {
        "light" -> Preview(0xFFECFBF1.toInt(), 0xFFEEF4FF.toInt(), 0xCCFFFFFF.toInt(), R.string.alis_theme_light)
        "dark" -> Preview(0xFF07150D.toInt(), 0xFF0A1424.toInt(), 0x33FFFFFF, R.string.alis_theme_dark)
        "black" -> Preview(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF1C1C1E.toInt(), R.string.alis_theme_black)
        "white" -> Preview(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2F2F7.toInt(), R.string.alis_theme_white)
        else -> Preview(0xFFECFBF1.toInt(), 0xFF0A1424.toInt(), 0x99FFFFFF.toInt(), R.string.alis_theme_system)
    }

    private fun buildThemeTiles() {
        val row = findViewById<LinearLayout>(R.id.theme_tiles)
        row.removeAllViews()
        val current = Settings.themeMode(this)
        val primary = MaterialColors.getColor(row, com.google.android.material.R.attr.colorPrimary)
        val stroke = MaterialColors.getColor(row, R.attr.alis_glassStrokeColor)
        ThemeHelper.modes.forEach { mode ->
            val tile = LayoutInflater.from(this).inflate(R.layout.alis_item_theme_tile, row, false)
            val p = preview(mode)
            val card = tile.findViewById<MaterialCardView>(R.id.tile_card)
            card.strokeColor = if (mode == current) primary else stroke
            card.strokeWidth = dp(if (mode == current) 3 else 1)
            tile.findViewById<FrameLayout>(R.id.tile_preview).background =
                GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(p.bgTop, p.bgBottom))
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
                val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0); setStroke(dp(2), c) }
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
}
