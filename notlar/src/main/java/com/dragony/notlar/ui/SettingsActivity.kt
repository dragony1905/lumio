package com.dragony.notlar.ui

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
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
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.dragony.notlar.R
import com.dragony.notlar.data.NotlarPrefs
import com.dragony.notlar.data.NotlarStore
import com.dragony.notlar.alarm.NotlarNotifier
import com.dragony.notlar.alarm.NotlarReminders
import androidx.activity.result.contract.ActivityResultContracts
import kotlin.math.roundToInt

/**
 * Notlar's settings, laid out like iOS Settings: grouped Liquid Glass cards for the look
 * (theme mode + accent), tasks, notifications, language, data (backup, restore, delete) and about.
 */
class SettingsActivity : NotlarBaseActivity() {

    private var resetDialog: Dialog? = null
    private var notificationValue: TextView? = null
    private var exactValue: TextView? = null

    private val exportLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@registerForActivityResult
        try {
            contentResolver.openOutputStream(uri, "wt")?.use { it.write(NotlarStore.exportJson(this).toByteArray()) }
            Toast.makeText(this, R.string.notlar_set_backup_done, Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.notlar_set_backup_failed, Toast.LENGTH_LONG).show()
        }
    }

    private val importLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        val count = try {
            val text = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            NotlarStore.importJson(this, text)
        } catch (e: Exception) {
            -1
        }
        if (count < 0) {
            Toast.makeText(this, R.string.notlar_set_restore_failed, Toast.LENGTH_LONG).show()
        } else {
            NotlarReminders.syncAll(this)
            Toast.makeText(this, resources.getQuantityString(R.plurals.notlar_set_restore_done, count, count), Toast.LENGTH_SHORT).show()
        }
    }
    private var recreatePending = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.notlar_activity_settings)

        val content = findViewById<LinearLayout>(R.id.notlar_set_content)
        val side = notlarDp(20)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.notlar_set_root)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            content.setPadding(bars.left + side, bars.top, bars.right + side, bars.bottom + notlarDp(28))
            insets
        }

        val back = findViewById<ImageView>(R.id.notlar_set_back)
        back.background = NotlarGlass.circle(this)
        back.notlarPressSpring()
        back.setOnClickListener { finish() }

        listOf(
            R.id.notlar_set_card_appearance,
            R.id.notlar_set_card_tasks,
            R.id.notlar_set_card_notifications,
            R.id.notlar_set_card_language,
            R.id.notlar_set_card_data,
            R.id.notlar_set_card_about,
        ).forEach { id ->
            findViewById<View>(id).apply {
                background = NotlarGlass.card(this@SettingsActivity, CARD_RADIUS)
                clipToOutline = true
            }
        }
        findViewById<View>(R.id.notlar_set_appearance_divider).setBackgroundColor(hairlineColor())

        buildThemeTiles()
        buildSwatches()
        buildTaskRows()
        buildNotificationRows()
        buildLanguage()
        buildDataRows()
        buildAboutRows()
    }

    override fun onResume() {
        super.onResume()
        notificationValue?.setText(if (NotlarNotifier.canPost(this)) R.string.notlar_on else R.string.notlar_off)
        exactValue?.setText(if (exactAllowed()) R.string.notlar_on else R.string.notlar_off)
    }

    override fun onDestroy() {
        resetDialog?.setOnDismissListener(null)
        resetDialog?.dismiss()
        resetDialog = null
        super.onDestroy()
    }

    /** Remembers that a recreate is on its way (AppCompat may start one for a light/dark switch). */
    override fun recreate() {
        recreatePending = true
        super.recreate()
    }

    /* ---------------- Appearance: theme mode ---------------- */

    private fun themeLabel(mode: String): Int = when (mode) {
        NotlarPrefs.MODE_LIGHT -> R.string.notlar_set_theme_light
        NotlarPrefs.MODE_DARK -> R.string.notlar_set_theme_dark
        NotlarPrefs.MODE_BLACK -> R.string.notlar_set_theme_black
        NotlarPrefs.MODE_WHITE -> R.string.notlar_set_theme_white
        else -> R.string.notlar_set_theme_system
    }

    private fun buildThemeTiles() {
        val row = findViewById<LinearLayout>(R.id.notlar_set_theme_tiles)
        row.removeAllViews()
        val current = NotlarPrefs.themeMode(this)
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)
        val accent2 = notlarColor(R.attr.notlar_accent2, accent)
        val muted = notlarColor(R.attr.notlar_textMuted, Color.GRAY)
        NotlarPrefs.modes.forEach { mode ->
            val selected = mode == current
            val tile = layoutInflater.inflate(R.layout.notlar_item_theme_tile, row, false)
            tile.findViewById<View>(R.id.notlar_set_tile_ring).background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = notlarDpf(17f)
                setColor(Color.TRANSPARENT)
                setStroke(notlarDp(2), if (selected) accent else Color.TRANSPARENT)
            }
            tile.findViewById<View>(R.id.notlar_set_tile_preview).background =
                ThemePreviewDrawable(mode, accent, accent2, notlarDpf(14f), notlarDpf(1f))
            val name = getString(themeLabel(mode))
            tile.findViewById<TextView>(R.id.notlar_set_tile_label).apply {
                text = name
                setTextColor(if (selected) accent else muted)
                typeface = notlarFont(if (selected) R.font.inter_semibold else R.font.inter_medium)
            }
            tile.contentDescription = if (selected) getString(R.string.notlar_selected, name) else name
            tile.isSelected = selected
            tile.isClickable = true
            tile.isFocusable = true
            announceAsButton(tile)
            tile.notlarPressSpring(0.93f)
            tile.setOnClickListener { pickTheme(mode) }
            row.addView(tile)
        }
    }

    private fun pickTheme(mode: String) {
        if (mode == NotlarPrefs.themeMode(this) || recreatePending) return
        val nightBefore = notlarIsNight()
        val nightAfter = when (mode) {
            NotlarPrefs.MODE_LIGHT, NotlarPrefs.MODE_WHITE -> false
            NotlarPrefs.MODE_DARK, NotlarPrefs.MODE_BLACK -> true
            else -> systemIsNight()
        }
        // Also switches AppCompat's light/dark mode. When that flips, AppCompat recreates the
        // open screens by itself (on Android 9+ through our recreate(), which sets the flag).
        NotlarPrefs.setThemeMode(this, mode)
        if (recreatePending) return
        if (nightBefore == nightAfter || Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) recreate()
    }

    private fun systemIsNight(): Boolean =
        (Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /* ---------------- Appearance: accent ---------------- */

    private class Swatch(val id: String, @StringRes val label: Int, @ColorInt val c1: Int, @ColorInt val c2: Int)

    private val swatches = listOf(
        Swatch(NotlarPrefs.ACCENT_OCEAN, R.string.notlar_set_accent_ocean, 0xFF2563EB.toInt(), 0xFF06B6D4.toInt()),
        Swatch(NotlarPrefs.ACCENT_TEAL, R.string.notlar_set_accent_teal, 0xFF0D9488.toInt(), 0xFF34D399.toInt()),
        Swatch(NotlarPrefs.ACCENT_LAVENDER, R.string.notlar_set_accent_lavender, 0xFF7C3AED.toInt(), 0xFFEC4899.toInt()),
        Swatch(NotlarPrefs.ACCENT_ROSE, R.string.notlar_set_accent_rose, 0xFFE11D48.toInt(), 0xFFF472B6.toInt()),
        Swatch(NotlarPrefs.ACCENT_SUNSET, R.string.notlar_set_accent_sunset, 0xFFEA580C.toInt(), 0xFFF59E0B.toInt()),
    )

    private fun buildSwatches() {
        val row = findViewById<LinearLayout>(R.id.notlar_set_swatches)
        row.removeAllViews()
        val current = NotlarPrefs.accent(this)
        swatches.firstOrNull { it.id == current }?.let {
            findViewById<TextView>(R.id.notlar_set_accent_name).setText(it.label)
        }
        val size = notlarDp(44)
        swatches.forEach { s ->
            val selected = s.id == current
            val cell = FrameLayout(this)
            cell.layoutParams = LinearLayout.LayoutParams(0, notlarDp(52), 1f)

            val dot = FrameLayout(this)
            dot.layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
            val fill = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(s.c1, s.c2)).apply {
                shape = GradientDrawable.OVAL
                setStroke(notlarDp(1), 0x33FFFFFF)
            }
            dot.background = if (selected) {
                val ring = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke(notlarDp(2), s.c1)
                }
                LayerDrawable(arrayOf<Drawable>(ring, fill)).apply {
                    val i = notlarDp(5)
                    setLayerInset(1, i, i, i, i)
                }
            } else {
                LayerDrawable(arrayOf<Drawable>(fill)).apply {
                    val i = notlarDp(3)
                    setLayerInset(0, i, i, i, i)
                }
            }
            if (selected) {
                val tick = ImageView(this)
                tick.layoutParams = FrameLayout.LayoutParams(notlarDp(18), notlarDp(18), Gravity.CENTER)
                tick.setImageResource(R.drawable.notlar_ic_tick)
                tick.imageTintList = ColorStateList.valueOf(Color.WHITE)
                tick.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                dot.addView(tick)
            }
            val name = getString(s.label)
            dot.contentDescription = if (selected) getString(R.string.notlar_selected, name) else name
            dot.isSelected = selected
            dot.isClickable = true
            dot.isFocusable = true
            announceAsButton(dot)
            dot.notlarPressSpring(0.86f)
            dot.setOnClickListener {
                if (s.id == NotlarPrefs.accent(this) || recreatePending) return@setOnClickListener
                NotlarPrefs.setAccent(this, s.id)
                recreate()
            }
            cell.addView(dot)
            row.addView(cell)
        }
    }

    /* ---------------- Tasks ---------------- */

    private fun buildTaskRows() {
        val card = findViewById<LinearLayout>(R.id.notlar_set_card_tasks)
        addSwitchRow(
            card, R.drawable.notlar_ic_eye, R.string.notlar_set_show_done, R.string.notlar_set_show_done_sub,
            NotlarPrefs.showDone(this),
        ) { NotlarPrefs.setShowDone(this, it) }
    }

    /* ---------------- Notifications ---------------- */

    private fun buildNotificationRows() {
        val card = findViewById<LinearLayout>(R.id.notlar_set_card_notifications)
        val row = addRow(
            card, R.drawable.notlar_ic_bell, R.string.notlar_set_notifications, R.string.notlar_set_notifications_sub,
        )
        notificationValue = row.findViewById<TextView>(R.id.notlar_set_row_value).apply {
            visibility = View.VISIBLE
        }
        showChevron(row)
        makeTappable(row) {
            openFirst(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
                Intent(Settings.ACTION_SETTINGS),
            )
        }
        // Android 12 / 12L ask the user for exact alarms; newer versions grant them with the app.
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.S..Build.VERSION_CODES.S_V2) {
            val alarms = addRow(card, R.drawable.notlar_ic_clock, R.string.notlar_set_exact, R.string.notlar_set_exact_sub)
            exactValue = alarms.findViewById<TextView>(R.id.notlar_set_row_value).apply { visibility = View.VISIBLE }
            showChevron(alarms)
            makeTappable(alarms) {
                openFirst(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", packageName, null)),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
                )
            }
        }
    }

    private fun exactAllowed(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return getSystemService(android.app.AlarmManager::class.java)?.canScheduleExactAlarms() ?: true
    }

    /* ---------------- Language ---------------- */

    private fun buildLanguage() {
        val seg = findViewById<NotlarSegmentedControl>(R.id.notlar_set_language)
        val langs = NotlarPrefs.languages
        seg.setSegments(
            listOf(
                getString(R.string.notlar_set_lang_system),
                getString(R.string.notlar_set_lang_tr),
                getString(R.string.notlar_set_lang_en),
            )
        )
        seg.setSelectedIndex(langs.indexOf(NotlarPrefs.language(this)).coerceAtLeast(0))
        seg.setOnSegmentSelectedListener { i ->
            val lang = langs.getOrElse(i) { "" }
            if (lang == NotlarPrefs.language(this)) return@setOnSegmentSelectedListener
            // Channel names follow the new language right away.
            NotlarNotifier.createChannels(localized(lang), localize = false)
            // Let the thumb finish its slide before the screens are recreated.
            seg.postDelayed({
                if (!isFinishing && !isDestroyed) NotlarPrefs.setLanguage(this, lang)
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
        val card = findViewById<LinearLayout>(R.id.notlar_set_card_data)
        val backup = addRow(card, R.drawable.notlar_ic_upload, R.string.notlar_set_backup, R.string.notlar_set_backup_sub)
        makeTappable(backup) {
            val stamp = java.time.LocalDate.now().toString()
            try {
                exportLauncher.launch("notlar-yedek-$stamp.json")
            } catch (e: Exception) {
                Toast.makeText(this, R.string.notlar_set_open_failed, Toast.LENGTH_SHORT).show()
            }
        }
        val restore = addRow(card, R.drawable.notlar_ic_download, R.string.notlar_set_restore, R.string.notlar_set_restore_sub)
        makeTappable(restore) {
            try {
                importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream"))
            } catch (e: Exception) {
                Toast.makeText(this, R.string.notlar_set_open_failed, Toast.LENGTH_SHORT).show()
            }
        }
        val row = addRow(card, R.drawable.notlar_ic_trash, R.string.notlar_set_reset, 0, RED)
        row.findViewById<TextView>(R.id.notlar_set_row_title).setTextColor(RED)
        makeTappable(row) { confirmReset() }
    }

    private fun confirmReset() {
        if (resetDialog?.isShowing == true) return
        val root = layoutInflater.inflate(R.layout.notlar_dialog_confirm, FrameLayout(this), false)
        val card = root.findViewById<View>(R.id.notlar_set_dialog_card)
        val radius = 28f
        val solid = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = notlarDpf(radius)
            setColor(notlarColor(android.R.attr.colorBackground, Color.WHITE))
        }
        card.background = LayerDrawable(arrayOf(solid, NotlarGlass.card(this, radius)))
        root.findViewById<View>(R.id.notlar_set_dialog_icon).background = NotlarGlass.iconTile(this, RED, 26f)

        val cancel = root.findViewById<TextView>(R.id.notlar_set_dialog_cancel)
        cancel.background = NotlarGlass.pill(this)
        val delete = root.findViewById<TextView>(R.id.notlar_set_dialog_delete)
        delete.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = notlarDpf(999f)
            setColor(RED)
        }
        listOf(cancel, delete).forEach {
            announceAsButton(it)
            it.notlarPressSpring(0.95f)
        }

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        cancel.setOnClickListener { dialog.dismiss() }
        delete.setOnClickListener {
            NotlarStore.all(this).forEach {
                NotlarReminders.cancel(this, it.id)
                NotlarNotifier.cancel(this, it.id)
            }
            NotlarStore.clearAll(this)
            dialog.dismiss()
            Toast.makeText(this, R.string.notlar_set_reset_done, Toast.LENGTH_SHORT).show()
        }
        dialog.setOnDismissListener { resetDialog = null }
        resetDialog = dialog
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.CENTER)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (notlarIsNight()) 0.55f else 0.32f)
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
        val card = findViewById<LinearLayout>(R.id.notlar_set_card_about)
        val version = addRow(card, R.drawable.notlar_ic_info, R.string.notlar_set_version)
        version.findViewById<TextView>(R.id.notlar_set_row_value).apply {
            text = appVersion()
            visibility = View.VISIBLE
        }
        val source = addRow(card, R.drawable.notlar_ic_code, R.string.notlar_set_source, R.string.notlar_set_source_sub)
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

    private fun hairlineColor(): Int = notlarAlpha(notlarColor(R.attr.notlar_textPrimary, Color.BLACK), 0.10f)

    /** Adds a row (with a hairline above it when it isn't the first) and returns it. */
    private fun addRow(
        card: LinearLayout,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes subtitle: Int = 0,
        @ColorInt tint: Int = notlarColor(R.attr.notlar_accent, Color.BLUE),
    ): View {
        if (card.childCount > 0) {
            val line = View(this)
            val h = (resources.displayMetrics.density * 0.6f).roundToInt().coerceAtLeast(1)
            line.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply {
                marginStart = notlarDp(58)
            }
            line.setBackgroundColor(hairlineColor())
            line.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            card.addView(line)
        }
        val row = layoutInflater.inflate(R.layout.notlar_item_setting_row, card, false)
        row.findViewById<View>(R.id.notlar_set_row_tile).background = NotlarGlass.iconTile(this, tint, 9f)
        row.findViewById<ImageView>(R.id.notlar_set_row_icon).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(tint)
        }
        row.findViewById<TextView>(R.id.notlar_set_row_title).setText(title)
        if (subtitle != 0) {
            row.findViewById<TextView>(R.id.notlar_set_row_subtitle).apply {
                setText(subtitle)
                visibility = View.VISIBLE
            }
        }
        card.addView(row)
        return row
    }

    private fun showChevron(row: View) {
        row.findViewById<View>(R.id.notlar_set_row_chevron).visibility = View.VISIBLE
    }

    private fun pressedBackground(): Drawable = StateListDrawable().apply {
        setEnterFadeDuration(60)
        setExitFadeDuration(240)
        addState(
            intArrayOf(android.R.attr.state_pressed),
            ColorDrawable(notlarColor(R.attr.notlar_glassPressed, 0x14000000)),
        )
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }

    /** Whole-row action: pressed highlight, a soft spring and TalkBack reads it as a button. */
    private fun makeTappable(row: View, onTap: () -> Unit) {
        row.background = pressedBackground()
        row.isClickable = true
        row.isFocusable = true
        announceAsButton(row)
        row.notlarPressSpring(0.98f)
        row.setOnClickListener { onTap() }
    }

    /** A row with a trailing [NotlarSwitch]; tapping anywhere on the row flips it. */
    private fun addSwitchRow(
        card: LinearLayout,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes subtitle: Int,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ) {
        val row = addRow(card, icon, title, subtitle)
        val sw = row.findViewById<NotlarSwitch>(R.id.notlar_set_row_switch)
        sw.visibility = View.VISIBLE
        sw.setChecked(checked, false)
        sw.contentDescription = getString(title)
        sw.onCheckedChange = onChange
        row.background = pressedBackground()
        row.notlarPressSpring(0.98f)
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
        Toast.makeText(this, R.string.notlar_set_open_failed, Toast.LENGTH_SHORT).show()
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
            NotlarPrefs.MODE_LIGHT -> light
            NotlarPrefs.MODE_DARK -> dark
            NotlarPrefs.MODE_BLACK -> Look(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF1C1C1E.toInt(), 0x59FFFFFF, 0x38FFFFFF)
            NotlarPrefs.MODE_WHITE -> Look(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2F2F7.toInt(), 0x26000000, 0x24000000)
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
            if (mode == NotlarPrefs.MODE_SYSTEM) {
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
        const val SOURCE_URL = "https://github.com/dragony1905/notlar"
    }
}
