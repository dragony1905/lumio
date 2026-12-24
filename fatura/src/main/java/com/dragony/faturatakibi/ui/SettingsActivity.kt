package com.dragony.faturatakibi.ui

import android.Manifest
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
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.alarm.Notifier
import com.dragony.faturatakibi.alarm.Scheduler
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.data.Store
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.LocalDate

/**
 * iOS-style settings: a large title that collapses into the top bar, grouped inset glass cards
 * with colored icon tiles, GlassSwitch toggles, GlassSegmentedControls and the ThemePickerView.
 */
class SettingsActivity : ThemedActivity() {

    companion object {
        private const val REPO_URL = "https://github.com/dragony1905/fatura-takibi"
        private const val DOWNLOAD_URL =
            "https://github.com/dragony1905/fatura-takibi/releases/latest/download/FaturaTakibi.apk"
        private val CURRENCY_SYMBOLS = mapOf("TRY" to "₺", "USD" to "$", "EUR" to "€", "GBP" to "£")

        /** Pil tasarrufu bildirimleri sıkça engelleyen üreticiler. */
        private val AGGRESSIVE_OEMS = setOf(
            "xiaomi", "redmi", "poco", "huawei", "honor", "oppo", "realme", "vivo", "oneplus", "meizu", "tecno", "infinix",
        )

        /** Language tags in the order of the segmented control. */
        private val LANGUAGE_TAGS = listOf("", "tr", "en")

        // iOS-like icon tile colors (fixed, not theme-dependent — like the category colors).
        private const val TILE_BLUE = 0xFF0A84FF.toInt()
        private const val TILE_GREEN = 0xFF30B158.toInt()
        private const val TILE_RED = 0xFFFF3B30.toInt()
        private const val TILE_ORANGE = 0xFFFF9500.toInt()
        private const val TILE_PINK = 0xFFFF2D55.toInt()
        private const val TILE_INDIGO = 0xFF5856D6.toInt()
        private const val TILE_TEAL = 0xFF30B0C7.toInt()
        private const val TILE_YELLOW = 0xFFF2B100.toInt()
        private const val TILE_GRAY = 0xFF8E8E93.toInt()
    }

    private lateinit var kit: SettingsKit
    private lateinit var groups: LinearLayout

    private lateinit var swNotifications: GlassSwitch
    private lateinit var swOverdue: GlassSwitch
    private lateinit var rowTime: SettingsRow
    private lateinit var rowOverdue: SettingsRow

    private val handler = Handler(Looper.getMainLooper())
    private val recreateRunnable = Runnable {
        if (!isFinishing && !isDestroyed) recreate()
    }

    /** İzin sonucu gelince deneme bildirimi gönderilsin mi? */
    private var testAfterGrant = false

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                if (testAfterGrant) sendTest()
            } else {
                showNotificationsOff()
            }
            testAfterGrant = false
        }

    private val exportLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) export(uri)
        }

    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) confirmImport(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.fatura_activity_settings)
        kit = SettingsKit(this)
        groups = findViewById(R.id.s_groups)

        val appBar = findViewById<View>(R.id.app_bar)
        val content = findViewById<View>(R.id.settings_content)
        applyEdgeToEdge(this, appBar, content)
        setupTopBar(appBar)

        setupAppearance()
        setupGeneral()
        setupReminders()
        setupBackup()
        setupBattery()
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
            this, R.attr.fatura_glassDialog, if (GlassWidgetKit.isNight(this)) 0xF21C1830.toInt() else 0xF5FBFAFF.toInt(),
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
        groups.addView(kit.header(getString(R.string.fatura_s_section_appearance)))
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
        groups.addView(kit.footnote(getString(R.string.fatura_s_theme_note)))
    }

    /** Lets the selection animation play, then rebuilds the screen with the new theme. */
    private fun recreateSoon() {
        handler.removeCallbacks(recreateRunnable)
        handler.postDelayed(recreateRunnable, 180L)
    }

    // ---------- Language & currency ----------

    private fun setupGeneral() {
        groups.addView(kit.header(getString(R.string.fatura_s_section_general)))
        val card = kit.card()

        // Language
        val langRow = kit.row(R.drawable.fatura_ic_language, TILE_BLUE, getString(R.string.fatura_b_set_language))
        val langSeg = GlassSegmentedControl(this)
        langSeg.setSegments(
            listOf(getString(R.string.fatura_s_lang_system), getString(R.string.fatura_b_lang_tr), getString(R.string.fatura_b_lang_en))
        )
        langSeg.setSelectedIndex(LANGUAGE_TAGS.indexOf(Settings.language(this)).coerceAtLeast(0), animate = false)
        langSeg.contentDescription = getString(R.string.fatura_b_set_language)
        langSeg.setOnSegmentSelectedListener { index ->
            val tag = LANGUAGE_TAGS.getOrElse(index) { "" }
            if (tag != Settings.language(this)) {
                Settings.setLanguage(this, tag)
                Notifier.ensureChannels(applicationContext)
                // Let the thumb finish sliding; then the app switches language and AppCompat
                // recreates the open screens by itself.
                handler.postDelayed({
                    AppCompatDelegate.setApplicationLocales(
                        if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                        else LocaleListCompat.forLanguageTags(tag)
                    )
                }, 240L)
            }
        }

        // Currency
        val curRow = kit.row(R.drawable.fatura_ic_money, TILE_GREEN, getString(R.string.fatura_b_set_currency))
        val codes = Settings.CURRENCIES
        val curSeg = GlassSegmentedControl(this)
        curSeg.setSegments(codes.map { code -> "${CURRENCY_SYMBOLS[code] ?: ""} $code".trim() })
        curSeg.setSelectedIndex(codes.indexOf(Settings.currency(this)).coerceAtLeast(0), animate = false)
        curSeg.contentDescription = getString(R.string.fatura_b_set_currency)
        curSeg.setOnSegmentSelectedListener { index ->
            codes.getOrNull(index)?.let { Settings.setCurrency(this, it) }
        }

        card.addView(withSegment(langRow, langSeg))
        card.addView(kit.divider())
        card.addView(withSegment(curRow, curSeg))
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.fatura_s_language_note)))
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

    // ---------- Reminders ----------

    private fun setupReminders() {
        groups.addView(kit.header(getString(R.string.fatura_b_set_reminders)))
        val card = kit.card()

        val rowNotifications = kit.row(
            R.drawable.fatura_ic_bell, TILE_RED,
            getString(R.string.fatura_b_set_notifications), getString(R.string.fatura_b_set_notifications_sub),
        )
        swNotifications = GlassSwitch(this)
        swNotifications.contentDescription = getString(R.string.fatura_b_set_notifications)
        kit.setTrailing(rowNotifications, swNotifications)

        rowTime = kit.row(R.drawable.fatura_ic_time, TILE_ORANGE, getString(R.string.fatura_b_set_time))
        kit.pillValue(rowTime, Dates.fmtMinute(Settings.reminderMinute(this)))
        rowTime.chevron.visibility = View.VISIBLE

        rowOverdue = kit.row(
            R.drawable.fatura_b_ic_repeat, TILE_PINK,
            getString(R.string.fatura_b_set_overdue), getString(R.string.fatura_b_set_overdue_sub),
        )
        swOverdue = GlassSwitch(this)
        swOverdue.contentDescription = getString(R.string.fatura_b_set_overdue)
        kit.setTrailing(rowOverdue, swOverdue)

        val rowTest = kit.row(
            R.drawable.fatura_b_ic_send, TILE_INDIGO,
            getString(R.string.fatura_b_set_test), getString(R.string.fatura_s_test_sub),
        )
        rowTest.chevron.visibility = View.VISIBLE

        kit.fill(card, rowNotifications.root, rowTime.root, rowOverdue.root, rowTest.root)
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.fatura_b_set_time_sub)))

        swNotifications.isChecked = Settings.notificationsOn(this)
        swOverdue.isChecked = Settings.overdueDaily(this)
        updateReminderRows(animate = false)

        swNotifications.setOnCheckedChangeListener { _, on ->
            Settings.setNotificationsOn(this, on)
            Scheduler.schedule(this)
            updateReminderRows(animate = true)
            if (on && needsPermission()) {
                testAfterGrant = false
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        rowNotifications.root.setOnClickListener { swNotifications.toggle() }

        swOverdue.setOnCheckedChangeListener { _, on -> Settings.setOverdueDaily(this, on) }
        rowOverdue.root.setOnClickListener { if (swOverdue.isEnabled) swOverdue.toggle() }

        rowTime.root.setOnClickListener { pickTime() }

        rowTest.root.setOnClickListener {
            if (needsPermission()) {
                testAfterGrant = true
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                sendTest()
            }
        }
    }

    private fun updateReminderRows(animate: Boolean) {
        val on = swNotifications.isChecked
        val target = if (on) 1f else 0.45f
        for (row in listOf(rowTime, rowOverdue)) {
            row.root.isEnabled = on
            if (animate) {
                row.root.animate().alpha(target).setDuration(200L).start()
            } else {
                row.root.alpha = target
            }
        }
        swOverdue.isEnabled = on
    }

    private fun pickTime() {
        if (!rowTime.root.isEnabled || supportFragmentManager.isStateSaved) return
        if (supportFragmentManager.findFragmentByTag("time") != null) return
        val minute = Settings.reminderMinute(this)
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(TimeFormat.CLOCK_24H)
            .setHour(minute / 60)
            .setMinute(minute % 60)
            .setTitleText(R.string.fatura_b_set_time)
            .build()
        picker.addOnPositiveButtonClickListener {
            val m = picker.hour * 60 + picker.minute
            Settings.setReminderMinute(this, m)
            rowTime.value.text = Dates.fmtMinute(m)
            Scheduler.schedule(this)
        }
        picker.show(supportFragmentManager, "time")
    }

    private fun needsPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun sendTest() {
        if (!NotificationManagerCompat.from(this).areNotificationsEnabled()) {
            showNotificationsOff()
            return
        }
        Notifier.ensureChannels(this)
        Notifier.test(this)
        Toast.makeText(this, R.string.fatura_b_test_sent, Toast.LENGTH_SHORT).show()
    }

    private fun showNotificationsOff() {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fatura_b_notif_off_title)
            .setMessage(R.string.fatura_b_notif_off_text)
            .setPositiveButton(R.string.fatura_b_open_settings) { _, _ ->
                val i = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                if (!tryStart(i)) openAppDetails()
            }
            .setNegativeButton(R.string.fatura_b_cancel, null)
            .show()
    }

    // ---------- Backup ----------

    private fun setupBackup() {
        groups.addView(kit.header(getString(R.string.fatura_b_set_backup)))
        val card = kit.card()
        val rowExport = kit.row(R.drawable.fatura_ic_export, TILE_TEAL, getString(R.string.fatura_b_export))
        rowExport.chevron.visibility = View.VISIBLE
        val rowImport = kit.row(R.drawable.fatura_ic_import, TILE_BLUE, getString(R.string.fatura_b_import))
        rowImport.chevron.visibility = View.VISIBLE
        kit.fill(card, rowExport.root, rowImport.root)
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.fatura_b_set_backup_sub)))

        rowExport.root.setOnClickListener {
            try {
                exportLauncher.launch("fatura-yedek-${LocalDate.now()}.json")
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.fatura_b_no_app, Toast.LENGTH_SHORT).show()
            }
        }
        rowImport.root.setOnClickListener {
            try {
                importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.fatura_b_no_app, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun export(uri: Uri) {
        val ok = try {
            val out = contentResolver.openOutputStream(uri)
            if (out == null) {
                false
            } else {
                out.use { it.write(Store.exportJson(this).toByteArray(Charsets.UTF_8)) }
                true
            }
        } catch (e: Exception) {
            false
        }
        Toast.makeText(this, if (ok) R.string.fatura_b_export_done else R.string.fatura_b_export_failed, Toast.LENGTH_SHORT).show()
    }

    private fun confirmImport(uri: Uri) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fatura_b_import_title)
            .setMessage(R.string.fatura_b_import_message)
            .setPositiveButton(R.string.fatura_b_import_confirm) { _, _ -> restoreBackup(uri) }
            .setNegativeButton(R.string.fatura_b_cancel, null)
            .show()
    }

    private fun restoreBackup(uri: Uri) {
        val text = try {
            contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
        } catch (e: Exception) {
            null
        }
        val ok = text != null && Store.importJson(this, text)
        if (ok) Scheduler.schedule(this)
        Toast.makeText(this, if (ok) R.string.fatura_b_import_done else R.string.fatura_b_import_failed, Toast.LENGTH_LONG).show()
    }

    // ---------- Battery ----------

    private fun setupBattery() {
        val maker = (Build.MANUFACTURER ?: "").lowercase()
        val brand = (Build.BRAND ?: "").lowercase()
        val show = AGGRESSIVE_OEMS.any { maker.contains(it) || brand.contains(it) }
        if (!show) return

        groups.addView(kit.header(getString(R.string.fatura_b_set_battery)))
        val card = kit.card()
        val row = kit.row(R.drawable.fatura_b_ic_battery, TILE_YELLOW, getString(R.string.fatura_b_battery_open))
        row.chevron.visibility = View.VISIBLE
        row.root.setOnClickListener { openAppDetails() }
        card.addView(row.root)
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.fatura_b_battery_text)))
    }

    private fun openAppDetails() {
        val i = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", packageName, null))
        if (!tryStart(i)) Toast.makeText(this, R.string.fatura_b_no_app, Toast.LENGTH_SHORT).show()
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

        groups.addView(kit.header(getString(R.string.fatura_b_set_about)))
        val card = kit.card()

        // App identity: icon, name, version
        val identity = LinearLayout(this)
        identity.orientation = LinearLayout.HORIZONTAL
        identity.gravity = Gravity.CENTER_VERTICAL
        identity.setPadding(kit.px(15f), kit.px(14f), kit.px(14f), kit.px(14f))

        val icon = ImageView(this)
        icon.setImageResource(R.mipmap.fatura_ic_launcher_round)
        icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        identity.addView(icon, LinearLayout.LayoutParams(kit.px(56f), kit.px(56f)))

        val names = LinearLayout(this)
        names.orientation = LinearLayout.VERTICAL
        val appName = TextView(this)
        appName.setText(R.string.fatura_app_name)
        appName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        appName.typeface = GlassWidgetKit.font(this, GlassWidgetKit.Weight.SEMIBOLD)
        appName.setTextColor(kit.onSurface)
        val versionView = TextView(this)
        versionView.text = getString(R.string.fatura_b_version, version)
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
            R.drawable.fatura_b_ic_download, kit.brand,
            getString(R.string.fatura_b_download), getString(R.string.fatura_s_download_sub),
        )
        rowDownload.chevron.visibility = View.VISIBLE
        rowDownload.root.setOnClickListener { openUrl(DOWNLOAD_URL) }

        val rowGithub = kit.row(R.drawable.fatura_b_ic_code, TILE_GRAY, getString(R.string.fatura_b_github))
        rowGithub.chevron.visibility = View.VISIBLE
        rowGithub.root.setOnClickListener { openUrl(REPO_URL) }

        card.addView(identity)
        card.addView(kit.divider(15f))
        card.addView(rowDownload.root)
        card.addView(kit.divider())
        card.addView(rowGithub.root)
        groups.addView(card)
        groups.addView(kit.footnote(getString(R.string.fatura_b_privacy)))
    }

    private fun openUrl(url: String) {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
        if (!tryStart(i)) Toast.makeText(this, R.string.fatura_b_no_app, Toast.LENGTH_SHORT).show()
    }

    private fun tryStart(i: Intent): Boolean = try {
        startActivity(i)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
