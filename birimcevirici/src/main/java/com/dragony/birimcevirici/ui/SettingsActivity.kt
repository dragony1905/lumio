package com.dragony.birimcevirici.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.graphics.ColorUtils
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import com.dragony.birimcevirici.Num
import com.dragony.birimcevirici.R
import com.dragony.birimcevirici.data.Currencies
import com.dragony.birimcevirici.data.Rates
import com.dragony.birimcevirici.data.Saved
import com.dragony.birimcevirici.data.Settings
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * iOS-style settings: a large title that collapses into the top bar, grouped inset glass cards
 * with colored icon tiles, GlassSwitch toggles, GlassSegmentedControls and the ThemePickerView.
 */
class SettingsActivity : ThemedActivity() {

    companion object {
        private const val REPO_URL = "https://github.com/dragony1905/birim-cevirici"
        private const val DOWNLOAD_URL =
            "https://github.com/dragony1905/birim-cevirici/releases/latest/download/BirimCevirici.apk"

        /** Language tags in the order of the segmented control. */
        private val LANGUAGE_TAGS = listOf("", "tr", "en")

        private const val TILE_BLUE = 0xFF0A84FF.toInt()
        private const val TILE_GREEN = 0xFF30B158.toInt()
        private const val TILE_RED = 0xFFFF3B30.toInt()
        private const val TILE_ORANGE = 0xFFFF9500.toInt()
        private const val TILE_PINK = 0xFFFF2D55.toInt()
        private const val TILE_INDIGO = 0xFF5856D6.toInt()
        private const val TILE_TEAL = 0xFF30B0C7.toInt()
        private const val TILE_GRAY = 0xFF8E8E93.toInt()
    }

    private lateinit var kit: SettingsKit
    private lateinit var groups: LinearLayout
    private lateinit var rowHome: SettingsRow
    private lateinit var rowRefresh: SettingsRow

    private val handler = Handler(Looper.getMainLooper())
    private val recreateRunnable = Runnable {
        if (!isFinishing && !isDestroyed) recreate()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.birim_activity_settings)
        kit = SettingsKit(this)
        groups = findViewById(R.id.s_groups)

        val appBar = findViewById<View>(R.id.app_bar)
        val content = findViewById<View>(R.id.settings_content)
        applyEdgeToEdge(this, appBar, content)
        setupTopBar(appBar)

        setupAppearance()
        setupGeneral()
        setupNumbers()
        setupCurrency()
        setupData()
        setupAbout()
    }

    override fun onDestroy() {
        handler.removeCallbacks(recreateRunnable)
        super.onDestroy()
    }

    // ---------- Top bar: the large title collapses into a small one ----------

    private fun setupTopBar(appBar: View) {
        val spacer = findViewById<View>(R.id.s_top_spacer)
        val largeTitle = findViewById<TextView>(R.id.s_large_title)
        val smallTitle = findViewById<TextView>(R.id.s_small_title)
        val line = findViewById<View>(R.id.s_bar_line)
        val back = findViewById<ImageView>(R.id.s_btn_back)
        val scroll = findViewById<NestedScrollView>(R.id.settings_scroll)

        back.background = kit.roundGlass()
        back.setOnClickListener { finish() }
        kit.pressFeedback(back, 0.9f)

        line.setBackgroundColor(kit.hairline)
        val barColor = GlassWidgetKit.color(
            this, R.attr.birim_glassDialog, if (GlassWidgetKit.isNight(this)) 0xF21C1830.toInt() else 0xF5FBFAFF.toInt(),
        )
        val barBg = ColorDrawable(ColorUtils.setAlphaComponent(barColor, maxOf(0xE6, Color.alpha(barColor))))
        barBg.alpha = 0
        appBar.background = barBg

        // Spacer = status bar + bar height, so the large title starts right under the bar.
        val barHeight = kit.px(56f)
        ViewCompat.setOnApplyWindowInsetsListener(spacer) { v, insets ->
            val top = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            ).top
            val lp = v.layoutParams
            if (lp.height != top + barHeight) {
                lp.height = top + barHeight
                v.layoutParams = lp
            }
            insets
        }

        fun update(y: Int) {
            val h = largeTitle.height.coerceAtLeast(1)
            val f = (y.toFloat() / h).coerceIn(0f, 1f)
            barBg.alpha = (255 * f).toInt()
            line.alpha = f
            smallTitle.alpha = ((f - 0.55f) / 0.45f).coerceIn(0f, 1f)
            // The large title fades and shrinks a little as it slides under the bar.
            largeTitle.alpha = 1f - f * 0.9f
            largeTitle.pivotX = 0f
            largeTitle.pivotY = largeTitle.height.toFloat()
            val s = 1f - 0.06f * f
            largeTitle.scaleX = s
            largeTitle.scaleY = s
        }
        scroll.setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { _, _, scrollY, _, _ -> update(scrollY) }
        )
        scroll.post { update(scroll.scrollY) }
    }

    // ---------- Appearance ----------

    private fun setupAppearance() {
        groups.addView(kit.header(getString(R.string.birim_s_section_appearance)))
        val card = kit.card()
        val picker = ThemePickerView(this)
        picker.setPadding(kit.px(12f), kit.px(16f), kit.px(12f), kit.px(14f))
        picker.mode = ThemeManager.mode(this)
        picker.accent = ThemeManager.accent(this)
        picker.setOnModeSelectedListener { m ->
            ThemeManager.setMode(this, m)
            recreateSoon()
        }
        picker.setOnAccentSelectedListener { a ->
            ThemeManager.setAccent(this, a)
            recreateSoon()
        }
        card.addView(
            picker,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT),
        )
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.birim_s_theme_note)))
    }

    /** Lets the selection animation play, then rebuilds the screen with the new theme. */
    private fun recreateSoon() {
        handler.removeCallbacks(recreateRunnable)
        handler.postDelayed(recreateRunnable, 180L)
    }

    // ---------- Language ----------

    private fun setupGeneral() {
        groups.addView(kit.header(getString(R.string.birim_s_section_general)))
        val card = kit.card()

        val langRow = kit.row(R.drawable.birim_ic_language, TILE_BLUE, getString(R.string.birim_b_set_language))
        val langSeg = GlassSegmentedControl(this)
        langSeg.setSegments(
            listOf(getString(R.string.birim_s_lang_system), getString(R.string.birim_b_lang_tr), getString(R.string.birim_b_lang_en))
        )
        langSeg.setSelectedIndex(LANGUAGE_TAGS.indexOf(Settings.language(this)).coerceAtLeast(0), animate = false)
        langSeg.contentDescription = getString(R.string.birim_b_set_language)
        langSeg.setOnSegmentSelectedListener { index ->
            val tag = LANGUAGE_TAGS.getOrElse(index) { "" }
            if (tag != Settings.language(this)) {
                Settings.setLanguage(this, tag)
                handler.postDelayed({
                    AppCompatDelegate.setApplicationLocales(
                        if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                        else LocaleListCompat.forLanguageTags(tag)
                    )
                }, 240L)
            }
        }
        card.addView(withSegment(langRow, langSeg))

        card.addView(kit.divider())
        val rowHaptics = kit.row(R.drawable.birim_ic_vibrate, TILE_PINK, getString(R.string.birim_st_haptics), getString(R.string.birim_st_haptics_sub))
        val swHaptics = GlassSwitch(this)
        swHaptics.setChecked(Settings.haptics(this), animate = false)
        swHaptics.contentDescription = getString(R.string.birim_st_haptics)
        swHaptics.setOnCheckedChangeListener { _, on -> Settings.setHaptics(this, on) }
        kit.setTrailing(rowHaptics, swHaptics)
        rowHaptics.root.setOnClickListener { swHaptics.toggle() }
        card.addView(rowHaptics.root)

        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.birim_st_language_note)))
    }

    // ---------- Numbers ----------

    private fun setupNumbers() {
        groups.addView(kit.header(getString(R.string.birim_st_section_numbers)))
        val card = kit.card()

        val decRow = kit.row(R.drawable.birim_ic_decimal, TILE_INDIGO, getString(R.string.birim_st_decimals))
        val steps = Settings.DECIMAL_STEPS
        val decSeg = GlassSegmentedControl(this)
        decSeg.setSegments(steps.map { if (it < 0) getString(R.string.birim_st_decimals_auto) else it.toString() })
        decSeg.setSelectedIndex(steps.indexOf(Settings.decimals(this)).coerceAtLeast(0), animate = false)
        decSeg.contentDescription = getString(R.string.birim_st_decimals)
        val sample = kit.footnote("")
        decSeg.setOnSegmentSelectedListener { i ->
            Settings.setDecimals(this, steps.getOrElse(i) { -1 })
            sample.text = sampleText()
        }
        card.addView(withSegment(decRow, decSeg))

        card.addView(kit.divider())
        val rowGroup = kit.row(R.drawable.birim_ic_grouping, TILE_TEAL, getString(R.string.birim_st_grouping), getString(R.string.birim_st_grouping_sub))
        val swGroup = GlassSwitch(this)
        swGroup.setChecked(Settings.grouping(this), animate = false)
        swGroup.contentDescription = getString(R.string.birim_st_grouping)
        swGroup.setOnCheckedChangeListener { _, on ->
            Settings.setGrouping(this, on)
            sample.text = sampleText()
        }
        kit.setTrailing(rowGroup, swGroup)
        rowGroup.root.setOnClickListener { swGroup.toggle() }
        card.addView(rowGroup.root)

        groups.addView(card)
        sample.text = sampleText()
        groups.addView(sample)
    }

    private fun sampleText(): String =
        getString(R.string.birim_st_sample, Num.format(this, 1234567.891234), Num.format(this, 2.0 / 3.0))

    // ---------- Currency ----------

    private fun setupCurrency() {
        groups.addView(kit.header(getString(R.string.birim_st_section_currency)))
        val card = kit.card()

        rowHome = kit.row(R.drawable.birim_ic_home_currency, TILE_GREEN, getString(R.string.birim_st_home_currency), getString(R.string.birim_st_home_currency_sub))
        rowHome.chevron.visibility = View.VISIBLE
        updateHomeRow()
        rowHome.root.setOnClickListener {
            val items = Currencies.available(Rates.current(this).perUsd).map {
                PickItem(it.code, it.label(this), it.code, it.flag, it.name.tr + " " + it.name.en)
            }
            PickerSheet.show(this, getString(R.string.birim_st_home_currency), items, Settings.homeCurrency(this)) { item ->
                Settings.setHomeCurrency(this, item.id)
                updateHomeRow()
            }
        }
        card.addView(rowHome.root)

        card.addView(kit.divider())
        val rowAuto = kit.row(R.drawable.birim_ic_refresh, TILE_BLUE, getString(R.string.birim_st_auto_rates), getString(R.string.birim_st_auto_rates_sub))
        val swAuto = GlassSwitch(this)
        swAuto.setChecked(Settings.autoRates(this), animate = false)
        swAuto.contentDescription = getString(R.string.birim_st_auto_rates)
        swAuto.setOnCheckedChangeListener { _, on -> Settings.setAutoRates(this, on) }
        kit.setTrailing(rowAuto, swAuto)
        rowAuto.root.setOnClickListener { swAuto.toggle() }
        card.addView(rowAuto.root)

        card.addView(kit.divider())
        rowRefresh = kit.row(R.drawable.birim_ic_globe, TILE_ORANGE, getString(R.string.birim_st_refresh_now), "")
        updateRefreshRow()
        rowRefresh.root.setOnClickListener {
            rowRefresh.subtitle.text = getString(R.string.birim_cu_loading)
            Rates.refresh(this) { r ->
                if (isFinishing || isDestroyed) return@refresh
                Toast.makeText(
                    this,
                    if (r is Rates.Result.Ok) R.string.birim_cu_refresh_done else R.string.birim_cu_refresh_failed,
                    Toast.LENGTH_SHORT,
                ).show()
                updateRefreshRow()
            }
        }
        card.addView(rowRefresh.root)

        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.birim_st_rates_note)))
    }

    private fun updateHomeRow() {
        val code = Settings.homeCurrency(this)
        val info = Currencies.info(code)
        kit.pillValue(rowHome, ((info?.flag ?: "") + " " + code).trim())
    }

    private fun updateRefreshRow() {
        val snap = Rates.current(this)
        rowRefresh.subtitle.visibility = View.VISIBLE
        rowRefresh.subtitle.text = if (snap.isEmpty) getString(R.string.birim_cu_no_rates)
        else getString(
            R.string.birim_st_last_update,
            DateUtils.getRelativeTimeSpanString(snap.fetchedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS),
            snap.source,
        )
    }

    // ---------- Data ----------

    private fun setupData() {
        groups.addView(kit.header(getString(R.string.birim_st_section_data)))
        val card = kit.card()
        val rowHistory = kit.row(R.drawable.birim_ic_history, TILE_GRAY, getString(R.string.birim_st_clear_history))
        rowHistory.root.setOnClickListener {
            confirm(R.string.birim_fv_clear_title, R.string.birim_fv_clear_message) {
                Saved.clearHistory(this)
                getSharedPreferences("calc", MODE_PRIVATE).edit().remove("history").apply()
                Toast.makeText(this, R.string.birim_st_cleared, Toast.LENGTH_SHORT).show()
            }
        }
        val rowAll = kit.row(R.drawable.birim_ic_clear_all, TILE_RED, getString(R.string.birim_st_clear_all))
        rowAll.title.setTextColor(GlassWidgetKit.color(this, R.attr.birim_statusOverdue, 0xFFDC2626.toInt()))
        rowAll.root.setOnClickListener {
            confirm(R.string.birim_st_clear_all_title, R.string.birim_st_clear_all_message) {
                Saved.clearAll(this)
                getSharedPreferences("calc", MODE_PRIVATE).edit().clear().apply()
                Toast.makeText(this, R.string.birim_st_cleared, Toast.LENGTH_SHORT).show()
            }
        }
        kit.fill(card, rowHistory.root, rowAll.root)
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.birim_st_data_note)))
    }

    private fun confirm(title: Int, message: Int, action: () -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setNegativeButton(R.string.birim_b_cancel, null)
            .setPositiveButton(R.string.birim_app_clear) { _, _ -> action() }
            .show()
    }

    /** A row title with its segmented control underneath, as one block. */
    private fun withSegment(row: SettingsRow, seg: GlassSegmentedControl): View {
        // The title row itself isn't tappable here; only the segments are.
        row.root.background = null
        row.root.setOnTouchListener(null)
        row.root.minimumHeight = kit.px(48f)
        row.root.setPadding(kit.px(15f), kit.px(10f), kit.px(14f), kit.px(2f))
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(row.root)
            addView(
                seg,
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                    .apply {
                        marginStart = kit.px(14f)
                        marginEnd = kit.px(14f)
                        topMargin = kit.px(6f)
                        bottomMargin = kit.px(14f)
                    },
            )
        }
    }

    // ---------- About ----------

    private fun setupAbout() {
        val version = try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(packageName, 0)
            }
            info.versionName ?: ""
        } catch (e: Exception) {
            ""
        }

        groups.addView(kit.header(getString(R.string.birim_b_set_about)))
        val card = kit.card()

        // App identity: icon, name, version
        val identity = LinearLayout(this)
        identity.orientation = LinearLayout.HORIZONTAL
        identity.gravity = Gravity.CENTER_VERTICAL
        identity.setPadding(kit.px(15f), kit.px(14f), kit.px(14f), kit.px(14f))

        val icon = ImageView(this)
        icon.setImageResource(R.mipmap.birim_ic_launcher_round)
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        identity.addView(icon, LinearLayout.LayoutParams(kit.px(56f), kit.px(56f)))

        val names = LinearLayout(this)
        names.orientation = LinearLayout.VERTICAL
        val appName = TextView(this)
        appName.setText(R.string.birim_app_name)
        appName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        appName.typeface = GlassWidgetKit.font(this, GlassWidgetKit.Weight.SEMIBOLD)
        appName.setTextColor(kit.onSurface)
        val versionView = TextView(this)
        versionView.text = getString(R.string.birim_b_version, version)
        versionView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        versionView.typeface = GlassWidgetKit.font(this, GlassWidgetKit.Weight.REGULAR)
        versionView.setTextColor(kit.muted)
        versionView.setPadding(0, kit.px(2f), 0, 0)
        names.addView(appName)
        names.addView(versionView)
        identity.addView(
            names,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = kit.px(14f) },
        )

        val rowDownload = kit.row(
            R.drawable.birim_b_ic_download, kit.brand,
            getString(R.string.birim_b_download), getString(R.string.birim_s_download_sub),
        )
        rowDownload.chevron.visibility = View.VISIBLE
        rowDownload.root.setOnClickListener { openUrl(DOWNLOAD_URL) }

        val rowGithub = kit.row(R.drawable.birim_b_ic_code, TILE_GRAY, getString(R.string.birim_b_github))
        rowGithub.chevron.visibility = View.VISIBLE
        rowGithub.root.setOnClickListener { openUrl(REPO_URL) }

        card.addView(identity)
        card.addView(kit.divider(15f))
        card.addView(rowDownload.root)
        card.addView(kit.divider())
        card.addView(rowGithub.root)
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.birim_st_privacy)))
    }

    private fun openUrl(url: String) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        if (!tryStart(i)) Toast.makeText(this, R.string.birim_b_no_app, Toast.LENGTH_SHORT).show()
    }

    private fun tryStart(i: Intent): Boolean = try {
        startActivity(i)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
