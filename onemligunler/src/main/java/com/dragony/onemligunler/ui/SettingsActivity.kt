package com.dragony.onemligunler.ui

import android.Manifest
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.dragony.onemligunler.R
import com.dragony.onemligunler.data.GunDates
import com.dragony.onemligunler.data.GunPrefs
import com.dragony.onemligunler.data.GunStore
import com.dragony.onemligunler.remind.GunNotifier
import com.dragony.onemligunler.remind.GunReminders
import kotlin.math.roundToInt

/**
 * Settings, laid out like iOS Settings: grouped Liquid Glass cards for the look
 * (theme mode + accent), reminders, notifications, language, data (backup / restore /
 * delete all) and about.
 */
class SettingsActivity : GunBaseActivity() {

    private var resetDialog: Dialog? = null
    private var timeDialog: Dialog? = null
    private var notificationValue: TextView? = null
    private var remindValue: TextView? = null
    private var recreatePending = false

    /** Android 13+: the notification permission, asked from "Send a test notification". */
    private val notificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            refreshNotificationValue()
            if (granted) sendTestNotification()
        }

    private val backupLauncher =
        registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null) writeBackup(uri)
        }

    private val restoreLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) readBackup(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.gun_activity_settings)

        val content = findViewById<LinearLayout>(R.id.gun_set_content)
        val side = gunDp(20)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.gun_set_root)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            content.setPadding(bars.left + side, bars.top, bars.right + side, bars.bottom + gunDp(28))
            insets
        }

        val back = findViewById<ImageView>(R.id.gun_set_back)
        back.background = GunGlass.circle(this)
        back.gunPressSpring()
        back.setOnClickListener { finish() }

        listOf(
            R.id.gun_set_card_appearance,
            R.id.gun_set_card_reminders,
            R.id.gun_set_card_notifications,
            R.id.gun_set_card_language,
            R.id.gun_set_card_data,
            R.id.gun_set_card_about,
        ).forEach { id ->
            findViewById<View>(id).apply {
                background = GunGlass.card(this@SettingsActivity, CARD_RADIUS)
                clipToOutline = true
            }
        }
        findViewById<View>(R.id.gun_set_appearance_divider).setBackgroundColor(hairlineColor())

        buildThemeTiles()
        buildSwatches()
        buildReminderRows()
        buildNotificationRows()
        buildLanguage()
        buildDataRows()
        buildAboutRows()
    }

    override fun onResume() {
        super.onResume()
        refreshNotificationValue()
    }

    override fun onDestroy() {
        resetDialog?.setOnDismissListener(null)
        resetDialog?.dismiss()
        resetDialog = null
        timeDialog?.setOnDismissListener(null)
        timeDialog?.dismiss()
        timeDialog = null
        super.onDestroy()
    }

    private fun refreshNotificationValue() {
        notificationValue?.setText(if (GunNotifier.canPost(this)) R.string.gun_on else R.string.gun_off)
    }

    /** Remembers that a recreate is on its way (AppCompat may start one for a light/dark switch). */
    override fun recreate() {
        recreatePending = true
        super.recreate()
    }

    /* ---------------- Appearance: theme mode ---------------- */

    private fun themeLabel(mode: String): Int = when (mode) {
        GunPrefs.MODE_LIGHT -> R.string.gun_set_theme_light
        GunPrefs.MODE_DARK -> R.string.gun_set_theme_dark
        GunPrefs.MODE_BLACK -> R.string.gun_set_theme_black
        GunPrefs.MODE_WHITE -> R.string.gun_set_theme_white
        else -> R.string.gun_set_theme_system
    }

    private fun buildThemeTiles() {
        val row = findViewById<LinearLayout>(R.id.gun_set_theme_tiles)
        row.removeAllViews()
        val current = GunPrefs.themeMode(this)
        val accent = gunColor(R.attr.gun_accent, Color.BLUE)
        val accent2 = gunColor(R.attr.gun_accent2, accent)
        val muted = gunColor(R.attr.gun_textMuted, Color.GRAY)
        GunPrefs.modes.forEach { mode ->
            val selected = mode == current
            val tile = layoutInflater.inflate(R.layout.gun_item_theme_tile, row, false)
            tile.findViewById<View>(R.id.gun_set_tile_ring).background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = gunDpf(17f)
                setColor(Color.TRANSPARENT)
                setStroke(gunDp(2), if (selected) accent else Color.TRANSPARENT)
            }
            tile.findViewById<View>(R.id.gun_set_tile_preview).background =
                ThemePreviewDrawable(mode, accent, accent2, gunDpf(14f), gunDpf(1f))
            val name = getString(themeLabel(mode))
            tile.findViewById<TextView>(R.id.gun_set_tile_label).apply {
                text = name
                setTextColor(if (selected) accent else muted)
                typeface = gunFont(if (selected) R.font.inter_semibold else R.font.inter_medium)
            }
            tile.contentDescription = if (selected) getString(R.string.gun_selected, name) else name
            tile.isSelected = selected
            tile.isClickable = true
            tile.isFocusable = true
            announceAsButton(tile)
            tile.gunPressSpring(0.93f)
            tile.setOnClickListener { pickTheme(mode) }
            row.addView(tile)
        }
    }

    private fun pickTheme(mode: String) {
        if (mode == GunPrefs.themeMode(this) || recreatePending) return
        val nightBefore = gunIsNight()
        val nightAfter = when (mode) {
            GunPrefs.MODE_LIGHT, GunPrefs.MODE_WHITE -> false
            GunPrefs.MODE_DARK, GunPrefs.MODE_BLACK -> true
            else -> systemIsNight()
        }
        // Also switches AppCompat's light/dark mode. When that flips, AppCompat recreates the
        // open screens by itself (on Android 9+ through our recreate(), which sets the flag).
        GunPrefs.setThemeMode(this, mode)
        if (recreatePending) return
        if (nightBefore == nightAfter || Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) recreate()
    }

    private fun systemIsNight(): Boolean =
        (Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /* ---------------- Appearance: accent ---------------- */

    private class Swatch(val id: String, @StringRes val label: Int, @ColorInt val c1: Int, @ColorInt val c2: Int)

    private val swatches = listOf(
        Swatch(GunPrefs.ACCENT_OCEAN, R.string.gun_set_accent_ocean, 0xFF2563EB.toInt(), 0xFF06B6D4.toInt()),
        Swatch(GunPrefs.ACCENT_TEAL, R.string.gun_set_accent_teal, 0xFF0D9488.toInt(), 0xFF34D399.toInt()),
        Swatch(GunPrefs.ACCENT_LAVENDER, R.string.gun_set_accent_lavender, 0xFF7C3AED.toInt(), 0xFFEC4899.toInt()),
        Swatch(GunPrefs.ACCENT_ROSE, R.string.gun_set_accent_rose, 0xFFE11D48.toInt(), 0xFFF472B6.toInt()),
        Swatch(GunPrefs.ACCENT_SUNSET, R.string.gun_set_accent_sunset, 0xFFEA580C.toInt(), 0xFFF59E0B.toInt()),
    )

    private fun buildSwatches() {
        val row = findViewById<LinearLayout>(R.id.gun_set_swatches)
        row.removeAllViews()
        val current = GunPrefs.accent(this)
        swatches.firstOrNull { it.id == current }?.let {
            findViewById<TextView>(R.id.gun_set_accent_name).setText(it.label)
        }
        val size = gunDp(44)
        swatches.forEach { s ->
            val selected = s.id == current
            val cell = FrameLayout(this)
            cell.layoutParams = LinearLayout.LayoutParams(0, gunDp(52), 1f)

            val dot = FrameLayout(this)
            dot.layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
            val fill = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(s.c1, s.c2)).apply {
                shape = GradientDrawable.OVAL
                setStroke(gunDp(1), 0x33FFFFFF)
            }
            dot.background = if (selected) {
                val ring = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke(gunDp(2), s.c1)
                }
                LayerDrawable(arrayOf<Drawable>(ring, fill)).apply {
                    val i = gunDp(5)
                    setLayerInset(1, i, i, i, i)
                }
            } else {
                LayerDrawable(arrayOf<Drawable>(fill)).apply {
                    val i = gunDp(3)
                    setLayerInset(0, i, i, i, i)
                }
            }
            if (selected) {
                val tick = ImageView(this)
                tick.layoutParams = FrameLayout.LayoutParams(gunDp(18), gunDp(18), Gravity.CENTER)
                tick.setImageResource(R.drawable.gun_ic_tick)
                tick.imageTintList = ColorStateList.valueOf(Color.WHITE)
                tick.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                dot.addView(tick)
            }
            val name = getString(s.label)
            dot.contentDescription = if (selected) getString(R.string.gun_selected, name) else name
            dot.isSelected = selected
            dot.isClickable = true
            dot.isFocusable = true
            announceAsButton(dot)
            dot.gunPressSpring(0.86f)
            dot.setOnClickListener {
                if (s.id == GunPrefs.accent(this) || recreatePending) return@setOnClickListener
                GunPrefs.setAccent(this, s.id)
                recreate()
            }
            cell.addView(dot)
            row.addView(cell)
        }
    }

    /* ---------------- Reminders ---------------- */

    private fun buildReminderRows() {
        val card = findViewById<LinearLayout>(R.id.gun_set_card_reminders)
        val time = addRow(card, R.drawable.gun_ic_clock, R.string.gun_set_remind_time, R.string.gun_set_remind_time_sub)
        remindValue = time.findViewById<TextView>(R.id.gun_set_row_value).apply {
            text = GunPrefs.formatMinute(GunPrefs.remindMinute(this@SettingsActivity))
            visibility = View.VISIBLE
        }
        showChevron(time)
        makeTappable(time) { showTimeDialog() }

        val test = addRow(card, R.drawable.gun_ic_bell, R.string.gun_set_test, R.string.gun_set_test_sub)
        showChevron(test)
        makeTappable(test) { onTestTapped() }
    }

    private fun onTestTapped() {
        if (GunNotifier.canPost(this)) {
            sendTestNotification()
            return
        }
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        if (!needsPermission) {
            // Permission is there but notifications are switched off for the app.
            openNotificationSettings()
            return
        }
        val askedBefore = GunPrefs.askedNotifications(this)
        if (askedBefore && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            // Denied for good: Android won't show the prompt again, so open the app's settings.
            openNotificationSettings()
        } else {
            GunPrefs.setAskedNotifications(this)
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun sendTestNotification() {
        GunNotifier.createChannels(this)
        val soonest = GunDates.sorted(GunStore.all(this)).firstOrNull { GunDates.daysUntil(it) >= 0 }
        if (soonest == null) {
            Toast.makeText(this, R.string.gun_set_test_none, Toast.LENGTH_SHORT).show()
            return
        }
        if (GunNotifier.showTest(this, soonest)) {
            Toast.makeText(this, R.string.gun_set_test_sent, Toast.LENGTH_SHORT).show()
        } else {
            openNotificationSettings()
        }
    }

    /** Glass sheet with preset pills and two boxes (hour, minute) to type any time. */
    private fun showTimeDialog() {
        if (timeDialog?.isShowing == true) return
        val root = layoutInflater.inflate(R.layout.gun_set_dialog_time, FrameLayout(this), false)
        val card = root.findViewById<View>(R.id.gun_set_time_card)
        val radius = 28f
        val solid = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = gunDpf(radius)
            setColor(gunColor(android.R.attr.colorBackground, Color.WHITE))
        }
        card.background = LayerDrawable(arrayOf(solid, GunGlass.card(this, radius)))
        val accent = gunColor(R.attr.gun_accent, Color.BLUE)
        root.findViewById<View>(R.id.gun_set_time_icon_tile).background = GunGlass.iconTile(this, accent, 26f)
        root.findViewById<ImageView>(R.id.gun_set_time_icon).imageTintList = ColorStateList.valueOf(accent)

        val hourBox = root.findViewById<EditText>(R.id.gun_set_time_hour)
        val minuteBox = root.findViewById<EditText>(R.id.gun_set_time_minute)
        listOf(hourBox, minuteBox).forEach { box ->
            box.background = GunGlass.pill(this)
            box.typeface = gunFont(R.font.inter_semibold)
        }
        val current = GunPrefs.remindMinute(this)
        hourBox.setText(String.format(java.util.Locale.ROOT, "%02d", current / 60))
        minuteBox.setText(String.format(java.util.Locale.ROOT, "%02d", current % 60))

        // Preset pills: two rows of three.
        val presetsBox = root.findViewById<LinearLayout>(R.id.gun_set_time_presets)
        val primary = gunColor(R.attr.gun_textPrimary, Color.BLACK)
        val pills = ArrayList<Pair<Int, TextView>>()
        fun typedMinute(): Int? {
            val h = hourBox.text?.toString()?.trim().orEmpty().toIntOrNull() ?: return null
            val mText = minuteBox.text?.toString()?.trim().orEmpty()
            val m = if (mText.isEmpty()) 0 else (mText.toIntOrNull() ?: return null)
            if (h !in 0..23 || m !in 0..59) return null
            return h * 60 + m
        }
        fun highlight() {
            val typed = typedMinute()
            pills.forEach { (minute, pill) ->
                val on = minute == typed
                pill.background = if (on) GunGlass.accentPill(this) else GunGlass.pill(this)
                pill.setTextColor(if (on) Color.WHITE else primary)
                pill.isSelected = on
                val label = GunPrefs.formatMinute(minute)
                pill.contentDescription = if (on) getString(R.string.gun_selected, label) else label
            }
        }
        GunPrefs.REMIND_PRESETS.chunked(3).forEachIndexed { rowIndex, chunk ->
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { if (rowIndex > 0) topMargin = gunDp(8) }
            chunk.forEachIndexed { i, minute ->
                val pill = TextView(this)
                pill.layoutParams = LinearLayout.LayoutParams(0, gunDp(42), 1f).apply {
                    if (i > 0) marginStart = gunDp(8)
                }
                pill.gravity = Gravity.CENTER
                pill.includeFontPadding = false
                pill.maxLines = 1
                pill.textSize = 15f
                pill.typeface = gunFont(R.font.inter_semibold)
                pill.text = GunPrefs.formatMinute(minute)
                pill.isClickable = true
                pill.isFocusable = true
                announceAsButton(pill)
                pill.gunPressSpring(0.93f)
                pill.setOnClickListener {
                    hourBox.setText(String.format(java.util.Locale.ROOT, "%02d", minute / 60))
                    minuteBox.setText(String.format(java.util.Locale.ROOT, "%02d", minute % 60))
                    highlight()
                }
                pills += minute to pill
                row.addView(pill)
            }
            presetsBox.addView(row)
        }
        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) = highlight()
        }
        hourBox.addTextChangedListener(watcher)
        minuteBox.addTextChangedListener(watcher)
        highlight()

        val cancel = root.findViewById<TextView>(R.id.gun_set_time_cancel)
        cancel.background = GunGlass.pill(this)
        val save = root.findViewById<TextView>(R.id.gun_set_time_save)
        save.background = GunGlass.accentPill(this)
        listOf(cancel, save).forEach {
            announceAsButton(it)
            it.gunPressSpring(0.95f)
        }

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        cancel.setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            val minute = typedMinute()
            if (minute == null) {
                Toast.makeText(this, R.string.gun_set_time_invalid, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            GunPrefs.setRemindMinute(this, minute)
            remindValue?.text = GunPrefs.formatMinute(GunPrefs.remindMinute(this))
            GunReminders.schedule(this)
            dialog.dismiss()
        }
        dialog.setOnDismissListener { timeDialog = null }
        timeDialog = dialog
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.CENTER)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (gunIsNight()) 0.55f else 0.32f)
            // Let the boxes take focus and bring up the keyboard when tapped.
            w.clearFlags(
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
            )
            w.setSoftInputMode(
                WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN or
                    WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            )
        }
        card.alpha = 0f
        card.scaleX = 0.9f
        card.scaleY = 0.9f
        card.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(320L)
            .setInterpolator(OvershootInterpolator(1.3f))
            .start()
    }

    /* ---------------- Notifications ---------------- */

    private fun buildNotificationRows() {
        val card = findViewById<LinearLayout>(R.id.gun_set_card_notifications)
        val row = addRow(
            card, R.drawable.gun_ic_bell, R.string.gun_set_notifications, R.string.gun_set_notifications_sub,
        )
        notificationValue = row.findViewById<TextView>(R.id.gun_set_row_value).apply {
            visibility = View.VISIBLE
        }
        showChevron(row)
        makeTappable(row) { openNotificationSettings() }
    }

    private fun openNotificationSettings() {
        openFirst(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
            Intent(Settings.ACTION_SETTINGS),
        )
    }

    /* ---------------- Language ---------------- */

    private fun buildLanguage() {
        val seg = findViewById<GunSegmentedControl>(R.id.gun_set_language)
        val langs = GunPrefs.languages
        seg.setSegments(
            listOf(
                getString(R.string.gun_set_lang_system),
                getString(R.string.gun_set_lang_tr),
                getString(R.string.gun_set_lang_en),
            )
        )
        seg.setSelectedIndex(langs.indexOf(GunPrefs.language(this)).coerceAtLeast(0))
        seg.setOnSegmentSelectedListener { i ->
            val lang = langs.getOrElse(i) { "" }
            if (lang == GunPrefs.language(this)) return@setOnSegmentSelectedListener
            // Channel names follow the new language right away.
            GunNotifier.createChannels(localized(lang))
            // Let the thumb finish its slide before the screens are recreated.
            seg.postDelayed({
                if (!isFinishing && !isDestroyed) GunPrefs.setLanguage(this, lang)
            }, 260L)
        }
    }

    /** The application context with [lang] ("" = the phone's languages). */
    private fun localized(lang: String): Context {
        val locales = if (lang.isBlank()) Resources.getSystem().configuration.locales
        else LocaleList.forLanguageTags(lang)
        val config = Configuration(applicationContext.resources.configuration)
        config.setLocales(locales)
        return applicationContext.createConfigurationContext(config)
    }

    /* ---------------- Data ---------------- */

    private fun buildDataRows() {
        val card = findViewById<LinearLayout>(R.id.gun_set_card_data)

        val backup = addRow(card, R.drawable.gun_ic_upload, R.string.gun_set_backup, R.string.gun_set_backup_sub)
        showChevron(backup)
        makeTappable(backup) {
            try {
                backupLauncher.launch(BACKUP_FILE_NAME)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.gun_set_open_failed, Toast.LENGTH_SHORT).show()
            }
        }

        val restore = addRow(card, R.drawable.gun_ic_download, R.string.gun_set_restore, R.string.gun_set_restore_sub)
        showChevron(restore)
        makeTappable(restore) {
            try {
                restoreLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(this, R.string.gun_set_open_failed, Toast.LENGTH_SHORT).show()
            }
        }

        val row = addRow(card, R.drawable.gun_ic_trash, R.string.gun_set_reset, 0, RED)
        row.findViewById<TextView>(R.id.gun_set_row_title).setTextColor(RED)
        makeTappable(row) { confirmReset() }
    }

    private fun writeBackup(uri: Uri) {
        val ok = try {
            val bytes = GunStore.exportJson(this).toByteArray(Charsets.UTF_8)
            val out = contentResolver.openOutputStream(uri)
            if (out == null) {
                false
            } else {
                out.use { it.write(bytes) }
                true
            }
        } catch (e: Exception) {
            false
        }
        Toast.makeText(
            this,
            if (ok) R.string.gun_set_backup_done else R.string.gun_set_backup_failed,
            Toast.LENGTH_SHORT,
        ).show()
    }

    private fun readBackup(uri: Uri) {
        val text = try {
            contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
        } catch (e: Exception) {
            null
        }
        if (text == null) {
            Toast.makeText(this, R.string.gun_set_restore_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val n = GunStore.importJson(this, text)
        if (n < 0) {
            Toast.makeText(this, R.string.gun_set_restore_invalid, Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(this, getString(R.string.gun_set_restore_done, n), Toast.LENGTH_SHORT).show()
        }
        GunReminders.schedule(this)
    }

    private fun confirmReset() {
        if (resetDialog?.isShowing == true) return
        val root = layoutInflater.inflate(R.layout.gun_dialog_confirm, FrameLayout(this), false)
        val card = root.findViewById<View>(R.id.gun_set_dialog_card)
        val radius = 28f
        val solid = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = gunDpf(radius)
            setColor(gunColor(android.R.attr.colorBackground, Color.WHITE))
        }
        card.background = LayerDrawable(arrayOf(solid, GunGlass.card(this, radius)))
        root.findViewById<View>(R.id.gun_set_dialog_icon).background = GunGlass.iconTile(this, RED, 26f)
        root.findViewById<TextView>(R.id.gun_set_dialog_title).setText(R.string.gun_set_reset_title)
        root.findViewById<TextView>(R.id.gun_set_dialog_message).setText(R.string.gun_set_reset_message)

        val cancel = root.findViewById<TextView>(R.id.gun_set_dialog_cancel)
        cancel.background = GunGlass.pill(this)
        val delete = root.findViewById<TextView>(R.id.gun_set_dialog_delete)
        delete.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = gunDpf(999f)
            setColor(RED)
        }
        listOf(cancel, delete).forEach {
            announceAsButton(it)
            it.gunPressSpring(0.95f)
        }

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        cancel.setOnClickListener { dialog.dismiss() }
        delete.setOnClickListener {
            GunStore.clearAll(this)
            GunReminders.schedule(this)
            dialog.dismiss()
            Toast.makeText(this, R.string.gun_set_reset_done, Toast.LENGTH_SHORT).show()
        }
        dialog.setOnDismissListener { resetDialog = null }
        resetDialog = dialog
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.CENTER)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (gunIsNight()) 0.55f else 0.32f)
        }
        card.alpha = 0f
        card.scaleX = 0.9f
        card.scaleY = 0.9f
        card.animate()
            .alpha(1f).scaleX(1f).scaleY(1f)
            .setDuration(320L)
            .setInterpolator(OvershootInterpolator(1.3f))
            .start()
    }

    /* ---------------- About ---------------- */

    private fun buildAboutRows() {
        val card = findViewById<LinearLayout>(R.id.gun_set_card_about)
        val version = addRow(card, R.drawable.gun_ic_info, R.string.gun_set_version)
        version.findViewById<TextView>(R.id.gun_set_row_value).apply {
            text = appVersion()
            visibility = View.VISIBLE
        }
        val source = addRow(card, R.drawable.gun_ic_code, R.string.gun_set_source, R.string.gun_set_source_sub)
        showChevron(source)
        makeTappable(source) {
            openFirst(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL)))
        }
    }

    @Suppress("DEPRECATION")
    private fun appVersion(): String =
        try {
            packageManager.getPackageInfo(packageName, 0).versionName ?: ""
        } catch (e: Exception) {
            ""
        }

    /* ---------------- Rows ---------------- */

    private fun hairlineColor(): Int = gunAlpha(gunColor(R.attr.gun_textPrimary, Color.BLACK), 0.10f)

    /** Adds a row (with a hairline above it when it isn't the first) and returns it. */
    private fun addRow(
        card: LinearLayout,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes subtitle: Int = 0,
        @ColorInt tint: Int = gunColor(R.attr.gun_accent, Color.BLUE),
    ): View {
        if (card.childCount > 0) {
            val line = View(this)
            val h = (resources.displayMetrics.density * 0.6f).roundToInt().coerceAtLeast(1)
            line.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply {
                marginStart = gunDp(58)
            }
            line.setBackgroundColor(hairlineColor())
            line.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            card.addView(line)
        }
        val row = layoutInflater.inflate(R.layout.gun_item_setting_row, card, false)
        // iOS Settings look: a solid colored tile with a white glyph, readable in every theme
        row.findViewById<View>(R.id.gun_set_row_tile).background =
            android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = gunDpf(9f)
                setColor(tint)
            }
        row.findViewById<ImageView>(R.id.gun_set_row_icon).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }
        row.findViewById<TextView>(R.id.gun_set_row_title).setText(title)
        if (subtitle != 0) {
            row.findViewById<TextView>(R.id.gun_set_row_subtitle).apply {
                setText(subtitle)
                visibility = View.VISIBLE
            }
        }
        card.addView(row)
        return row
    }

    private fun showChevron(row: View) {
        row.findViewById<View>(R.id.gun_set_row_chevron).visibility = View.VISIBLE
    }

    private fun pressedBackground(): Drawable = StateListDrawable().apply {
        setEnterFadeDuration(60)
        setExitFadeDuration(240)
        addState(
            intArrayOf(android.R.attr.state_pressed),
            ColorDrawable(gunColor(R.attr.gun_glassPressed, 0x14000000)),
        )
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }

    /** Whole-row action: pressed highlight, a soft spring and TalkBack reads it as a button. */
    private fun makeTappable(row: View, onTap: () -> Unit) {
        row.background = pressedBackground()
        row.isClickable = true
        row.isFocusable = true
        announceAsButton(row)
        row.gunPressSpring(0.98f)
        row.setOnClickListener { onTap() }
    }

    /** A row with a trailing [GunSwitch]; tapping anywhere on the row flips it. */
    private fun addSwitchRow(
        card: LinearLayout,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes subtitle: Int,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ) {
        val row = addRow(card, icon, title, subtitle)
        val sw = row.findViewById<GunSwitch>(R.id.gun_set_row_switch)
        sw.visibility = View.VISIBLE
        sw.setChecked(checked, false)
        sw.contentDescription = getString(title)
        sw.onCheckedChange = onChange
        row.background = pressedBackground()
        row.gunPressSpring(0.98f)
        row.setOnClickListener { sw.performClick() }
        // TalkBack goes to the texts and the switch itself, not the row.
        row.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun announceAsButton(v: View) {
        ViewCompat.setAccessibilityDelegate(v, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Button::class.java.name
            }
        })
    }

    /** Starts the first intent some app can handle. */
    private fun openFirst(vararg intents: Intent) {
        for (intent in intents) {
            try {
                startActivity(intent)
                return
            } catch (e: ActivityNotFoundException) {
                // try the next one
            } catch (e: SecurityException) {
                // try the next one
            }
        }
        Toast.makeText(this, R.string.gun_set_open_failed, Toast.LENGTH_SHORT).show()
    }

    /* ---------------- Theme preview tile ---------------- */

    /** A mini phone screen for one theme mode: background, a title line, a card and an accent bar. */
    private class ThemePreviewDrawable(
        private val mode: String,
        @ColorInt private val accent: Int,
        @ColorInt private val accent2: Int,
        private val radius: Float,
        private val unit: Float,
    ) : Drawable() {

        private class Look(val top: Int, val bottom: Int, val card: Int, val line: Int, val border: Int)

        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()
        private val clip = Path()
        private val half = Path()

        private val light = Look(0xFFF5F7FC.toInt(), 0xFFE2E7F2.toInt(), 0xE6FFFFFF.toInt(), 0x330B0C12, 0x1F000000)
        private val dark = Look(0xFF1A1D29.toInt(), 0xFF05060A.toInt(), 0x2EFFFFFF, 0x59FFFFFF, 0x2EFFFFFF)

        private fun look(): Look = when (mode) {
            GunPrefs.MODE_LIGHT -> light
            GunPrefs.MODE_DARK -> dark
            GunPrefs.MODE_BLACK -> Look(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF1C1C1E.toInt(), 0x59FFFFFF, 0x38FFFFFF)
            GunPrefs.MODE_WHITE -> Look(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2F2F7.toInt(), 0x26000000, 0x24000000)
            else -> Look(0, 0, 0x99FFFFFF.toInt(), 0x66808080, 0x24000000)
        }

        override fun draw(canvas: Canvas) {
            val b = bounds
            if (b.isEmpty) return
            val l = b.left.toFloat()
            val t = b.top.toFloat()
            val w = b.width().toFloat()
            val h = b.height().toFloat()
            val lk = look()

            val save = canvas.save()
            rect.set(l, t, l + w, t + h)
            clip.reset()
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.clipPath(clip)

            paint.style = Paint.Style.FILL
            if (mode == GunPrefs.MODE_SYSTEM) {
                // Light in the upper-left half, dark in the lower-right half.
                paint.shader = LinearGradient(l, t, l, t + h, light.top, light.bottom, Shader.TileMode.CLAMP)
                canvas.drawRect(rect, paint)
                paint.shader = LinearGradient(l, t, l, t + h, dark.top, dark.bottom, Shader.TileMode.CLAMP)
                half.reset()
                half.moveTo(l + w, t)
                half.lineTo(l + w, t + h)
                half.lineTo(l, t + h)
                half.close()
                canvas.drawPath(half, paint)
            } else {
                paint.shader = LinearGradient(l, t, l, t + h, lk.top, lk.bottom, Shader.TileMode.CLAMP)
                canvas.drawRect(rect, paint)
            }
            paint.shader = null

            val pad = 7f * unit
            // Title line
            paint.color = lk.line
            rect.set(l + pad, t + 11f * unit, l + pad + w * 0.42f, t + 15f * unit)
            canvas.drawRoundRect(rect, 2f * unit, 2f * unit, paint)
            // Card
            paint.color = lk.card
            rect.set(l + pad - unit, t + h * 0.32f, l + w - pad + unit, t + h * 0.62f)
            canvas.drawRoundRect(rect, 6f * unit, 6f * unit, paint)
            // Accent button
            paint.shader = LinearGradient(l + pad, t, l + w - pad, t, accent, accent2, Shader.TileMode.CLAMP)
            rect.set(l + pad, t + h - pad - 10f * unit, l + w - pad, t + h - pad)
            canvas.drawRoundRect(rect, 5f * unit, 5f * unit, paint)
            paint.shader = null
            canvas.restoreToCount(save)

            // Hairline border so every preview stands out on any background
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = unit
            paint.color = lk.border
            val i = unit / 2f
            rect.set(l + i, t + i, l + w - i, t + h - i)
            canvas.drawRoundRect(rect, radius - i, radius - i, paint)
            paint.style = Paint.Style.FILL
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    private companion object {
        const val CARD_RADIUS = 22f
        const val RED = 0xFFFF3B30.toInt()
        const val SOURCE_URL = "https://github.com/dragony1905/onemli-gunler"
        const val BACKUP_FILE_NAME = "onemli-gunler-yedek.json"
    }
}
