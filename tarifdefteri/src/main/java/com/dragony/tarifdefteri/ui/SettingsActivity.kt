package com.dragony.tarifdefteri.ui

import android.app.Dialog
import android.content.ActivityNotFoundException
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
import android.text.format.Formatter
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
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import com.dragony.tarifdefteri.R
import com.dragony.tarifdefteri.data.TarifPhotos
import com.dragony.tarifdefteri.data.TarifPrefs
import com.dragony.tarifdefteri.data.TarifStore
import java.io.File
import kotlin.math.roundToInt

/**
 * Settings, laid out like iOS Settings: grouped Liquid Glass cards for the look
 * (theme mode + accent), cook mode, the shopping list, language, data (backup / restore /
 * ready-made recipes / delete all) and about.
 */
class SettingsActivity : TarifBaseActivity() {

    private var resetDialog: Dialog? = null
    private var recreatePending = false
    private var storageLine: TextView? = null

    /** True while a backup or restore runs on its thread, so a second tap waits for it. */
    private var busy = false

    private val storeListener = TarifStore.Listener { refreshStorage() }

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
        setContentView(R.layout.tarif_activity_settings)

        val content = findViewById<LinearLayout>(R.id.tarif_set_content)
        val side = tarifDp(20)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.tarif_set_root)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            content.setPadding(bars.left + side, bars.top, bars.right + side, bars.bottom + tarifDp(28))
            insets
        }

        val back = findViewById<ImageView>(R.id.tarif_set_back)
        back.background = TarifGlass.circle(this)
        back.tarifPressSpring()
        back.setOnClickListener { finish() }

        listOf(
            R.id.tarif_set_card_appearance,
            R.id.tarif_set_card_cook,
            R.id.tarif_set_card_shopping,
            R.id.tarif_set_card_language,
            R.id.tarif_set_card_data,
            R.id.tarif_set_card_about,
        ).forEach { id ->
            findViewById<View>(id).apply {
                background = TarifGlass.card(this@SettingsActivity, CARD_RADIUS)
                clipToOutline = true
            }
        }
        findViewById<View>(R.id.tarif_set_appearance_divider).setBackgroundColor(hairlineColor())
        storageLine = findViewById(R.id.tarif_set_storage)

        buildThemeTiles()
        buildSwatches()
        buildCookRows()
        buildShoppingRows()
        buildLanguage()
        buildDataRows()
        buildAboutRows()

        TarifStore.addListener(storeListener)
    }

    override fun onResume() {
        super.onResume()
        refreshStorage()
    }

    override fun onDestroy() {
        TarifStore.removeListener(storeListener)
        resetDialog?.setOnDismissListener(null)
        resetDialog?.dismiss()
        resetDialog = null
        storageLine = null
        super.onDestroy()
    }

    private fun alive(): Boolean = !isFinishing && !isDestroyed

    private fun toast(message: String) {
        if (alive()) TarifDialogs.toast(this, message)
    }

    private fun toast(@StringRes message: Int) {
        toast(getString(message))
    }

    /** Remembers that a recreate is on its way (AppCompat may start one for a light/dark switch). */
    override fun recreate() {
        recreatePending = true
        super.recreate()
    }

    /* ---------------- Appearance: theme mode ---------------- */

    private fun themeLabel(mode: String): Int = when (mode) {
        TarifPrefs.MODE_LIGHT -> R.string.tarif_set_theme_light
        TarifPrefs.MODE_DARK -> R.string.tarif_set_theme_dark
        TarifPrefs.MODE_BLACK -> R.string.tarif_set_theme_black
        TarifPrefs.MODE_WHITE -> R.string.tarif_set_theme_white
        else -> R.string.tarif_set_theme_system
    }

    private fun buildThemeTiles() {
        val row = findViewById<LinearLayout>(R.id.tarif_set_theme_tiles)
        row.removeAllViews()
        val current = TarifPrefs.themeMode(this)
        val accent = tarifColor(R.attr.tarif_accent, Color.BLUE)
        val accent2 = tarifColor(R.attr.tarif_accent2, accent)
        val muted = tarifColor(R.attr.tarif_textMuted, Color.GRAY)
        TarifPrefs.modes.forEach { mode ->
            val selected = mode == current
            val tile = layoutInflater.inflate(R.layout.tarif_item_theme_tile, row, false)
            tile.findViewById<View>(R.id.tarif_set_tile_ring).background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = tarifDpf(17f)
                setColor(Color.TRANSPARENT)
                setStroke(tarifDp(2), if (selected) accent else Color.TRANSPARENT)
            }
            tile.findViewById<View>(R.id.tarif_set_tile_preview).background =
                ThemePreviewDrawable(mode, accent, accent2, tarifDpf(14f), tarifDpf(1f))
            val name = getString(themeLabel(mode))
            tile.findViewById<TextView>(R.id.tarif_set_tile_label).apply {
                text = name
                setTextColor(if (selected) accent else muted)
                typeface = tarifFont(if (selected) R.font.inter_semibold else R.font.inter_medium)
            }
            tile.contentDescription = if (selected) getString(R.string.tarif_selected, name) else name
            tile.isSelected = selected
            tile.isClickable = true
            tile.isFocusable = true
            announceAsButton(tile)
            tile.tarifPressSpring(0.93f)
            tile.setOnClickListener { pickTheme(mode) }
            row.addView(tile)
        }
    }

    private fun pickTheme(mode: String) {
        if (mode == TarifPrefs.themeMode(this) || recreatePending) return
        val nightBefore = tarifIsNight()
        val nightAfter = when (mode) {
            TarifPrefs.MODE_LIGHT, TarifPrefs.MODE_WHITE -> false
            TarifPrefs.MODE_DARK, TarifPrefs.MODE_BLACK -> true
            else -> systemIsNight()
        }
        // Also switches AppCompat's light/dark mode. When that flips, AppCompat recreates the
        // open screens by itself (on Android 9+ through our recreate(), which sets the flag).
        TarifPrefs.setThemeMode(this, mode)
        if (recreatePending) return
        if (nightBefore == nightAfter || Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) recreate()
    }

    private fun systemIsNight(): Boolean =
        (Resources.getSystem().configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    /* ---------------- Appearance: accent ---------------- */

    private class Swatch(val id: String, @StringRes val label: Int, @ColorInt val c1: Int, @ColorInt val c2: Int)

    private val swatches = listOf(
        Swatch(TarifPrefs.ACCENT_OCEAN, R.string.tarif_set_accent_ocean, 0xFF2563EB.toInt(), 0xFF06B6D4.toInt()),
        Swatch(TarifPrefs.ACCENT_TEAL, R.string.tarif_set_accent_teal, 0xFF0D9488.toInt(), 0xFF34D399.toInt()),
        Swatch(TarifPrefs.ACCENT_LAVENDER, R.string.tarif_set_accent_lavender, 0xFF7C3AED.toInt(), 0xFFEC4899.toInt()),
        Swatch(TarifPrefs.ACCENT_ROSE, R.string.tarif_set_accent_rose, 0xFFE11D48.toInt(), 0xFFF472B6.toInt()),
        Swatch(TarifPrefs.ACCENT_SUNSET, R.string.tarif_set_accent_sunset, 0xFFEA580C.toInt(), 0xFFF59E0B.toInt()),
    )

    private fun buildSwatches() {
        val row = findViewById<LinearLayout>(R.id.tarif_set_swatches)
        row.removeAllViews()
        val current = TarifPrefs.accent(this)
        swatches.firstOrNull { it.id == current }?.let {
            findViewById<TextView>(R.id.tarif_set_accent_name).setText(it.label)
        }
        val size = tarifDp(44)
        swatches.forEach { s ->
            val selected = s.id == current
            val cell = FrameLayout(this)
            cell.layoutParams = LinearLayout.LayoutParams(0, tarifDp(52), 1f)

            val dot = FrameLayout(this)
            dot.layoutParams = FrameLayout.LayoutParams(size, size, Gravity.CENTER)
            val fill = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(s.c1, s.c2)).apply {
                shape = GradientDrawable.OVAL
                setStroke(tarifDp(1), 0x33FFFFFF)
            }
            dot.background = if (selected) {
                val ring = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.TRANSPARENT)
                    setStroke(tarifDp(2), s.c1)
                }
                LayerDrawable(arrayOf<Drawable>(ring, fill)).apply {
                    val i = tarifDp(5)
                    setLayerInset(1, i, i, i, i)
                }
            } else {
                LayerDrawable(arrayOf<Drawable>(fill)).apply {
                    val i = tarifDp(3)
                    setLayerInset(0, i, i, i, i)
                }
            }
            if (selected) {
                val tick = ImageView(this)
                tick.layoutParams = FrameLayout.LayoutParams(tarifDp(18), tarifDp(18), Gravity.CENTER)
                tick.setImageResource(R.drawable.tarif_ic_tick)
                tick.imageTintList = ColorStateList.valueOf(Color.WHITE)
                tick.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                dot.addView(tick)
            }
            val name = getString(s.label)
            dot.contentDescription = if (selected) getString(R.string.tarif_selected, name) else name
            dot.isSelected = selected
            dot.isClickable = true
            dot.isFocusable = true
            announceAsButton(dot)
            dot.tarifPressSpring(0.86f)
            dot.setOnClickListener {
                if (s.id == TarifPrefs.accent(this) || recreatePending) return@setOnClickListener
                TarifPrefs.setAccent(this, s.id)
                recreate()
            }
            cell.addView(dot)
            row.addView(cell)
        }
    }

    /* ---------------- Cook mode ---------------- */

    private fun buildCookRows() {
        val card = findViewById<LinearLayout>(R.id.tarif_set_card_cook)
        val keepOn = addSwitchRow(
            card, R.drawable.tarif_ic_screen, R.string.tarif_set_keep_screen, R.string.tarif_set_keep_screen_sub,
            TarifPrefs.keepScreenOn(this),
        ) { on -> TarifPrefs.setKeepScreenOn(this, on) }
        keepOn.id = R.id.tarif_set_keep_screen

        val bigText = addSwitchRow(
            card, R.drawable.tarif_ic_text_size, R.string.tarif_set_big_text, R.string.tarif_set_big_text_sub,
            TarifPrefs.cookBigText(this),
        ) { on -> TarifPrefs.setCookBigText(this, on) }
        bigText.id = R.id.tarif_set_big_text
    }

    /* ---------------- Shopping list ---------------- */

    private fun buildShoppingRows() {
        val card = findViewById<LinearLayout>(R.id.tarif_set_card_shopping)
        val pantry = addSwitchRow(
            card, R.drawable.tarif_ic_cart, R.string.tarif_set_skip_pantry, R.string.tarif_set_skip_pantry_sub,
            TarifPrefs.skipPantry(this),
        ) { on -> TarifPrefs.setSkipPantry(this, on) }
        pantry.id = R.id.tarif_set_skip_pantry

        // Plain information, not tappable: how the transfer reaches the Shopping List app.
        val info = addRow(
            card, R.drawable.tarif_ic_info, R.string.tarif_set_shop_info, R.string.tarif_set_shop_info_sub, GRAY,
        )
        info.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        info.isFocusable = true
        info.contentDescription =
            getString(R.string.tarif_set_shop_info) + ". " + getString(R.string.tarif_set_shop_info_sub)
    }

    /* ---------------- Language ---------------- */

    private fun buildLanguage() {
        val seg = findViewById<TarifSegmentedControl>(R.id.tarif_set_language)
        val langs = TarifPrefs.languages
        seg.setSegments(
            listOf(
                getString(R.string.tarif_set_lang_system),
                getString(R.string.tarif_set_lang_tr),
                getString(R.string.tarif_set_lang_en),
            )
        )
        seg.setSelectedIndex(langs.indexOf(TarifPrefs.language(this)).coerceAtLeast(0))
        seg.setOnSegmentSelectedListener { i ->
            val lang = langs.getOrElse(i) { "" }
            if (lang == TarifPrefs.language(this)) return@setOnSegmentSelectedListener
            // Let the thumb finish its slide before the screens are recreated.
            seg.postDelayed({
                if (alive()) TarifPrefs.setLanguage(this, lang)
            }, 260L)
        }
    }

    /* ---------------- Data ---------------- */

    private fun buildDataRows() {
        val card = findViewById<LinearLayout>(R.id.tarif_set_card_data)

        val backup = addRow(card, R.drawable.tarif_ic_upload, R.string.tarif_set_backup, R.string.tarif_set_backup_sub)
        backup.id = R.id.tarif_set_backup
        showChevron(backup)
        makeTappable(backup) {
            if (busy) return@makeTappable
            try {
                backupLauncher.launch(BACKUP_FILE_NAME)
            } catch (e: ActivityNotFoundException) {
                toast(R.string.tarif_set_open_failed)
            }
        }

        val restore = addRow(card, R.drawable.tarif_ic_download, R.string.tarif_set_restore, R.string.tarif_set_restore_sub)
        restore.id = R.id.tarif_set_restore
        showChevron(restore)
        makeTappable(restore) {
            if (busy) return@makeTappable
            try {
                restoreLauncher.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
            } catch (e: ActivityNotFoundException) {
                toast(R.string.tarif_set_open_failed)
            }
        }

        val samples = addRow(
            card, R.drawable.tarif_ic_restore, R.string.tarif_set_samples, R.string.tarif_set_samples_sub,
        )
        samples.id = R.id.tarif_set_restore_samples
        makeTappable(samples) { restoreSamples() }

        val row = addRow(card, R.drawable.tarif_ic_trash, R.string.tarif_set_reset, 0, RED)
        row.id = R.id.tarif_set_reset
        row.findViewById<TextView>(R.id.tarif_set_row_title).setTextColor(RED)
        makeTappable(row) { confirmReset() }
    }

    /** "12 tarif · 3 fotoğraf · 2,4 MB" under the data card, counted off the main thread. */
    private fun refreshStorage() {
        val line = storageLine ?: return
        val app = applicationContext
        Thread {
            val recipes = try {
                TarifStore.all(app).size
            } catch (e: Exception) {
                0
            }
            val photos = TarifPhotos.dir(app).listFiles()?.filter { it.isFile } ?: emptyList()
            val recipesFile = File(app.filesDir, RECIPES_FILE)
            var bytes = 0L
            photos.forEach { bytes += it.length() }
            if (recipesFile.isFile) bytes += recipesFile.length()
            runOnUiThread {
                if (!alive()) return@runOnUiThread
                line.text = listOf(
                    resources.getQuantityString(R.plurals.tarif_set_storage_recipes, recipes, recipes),
                    resources.getQuantityString(R.plurals.tarif_set_storage_photos, photos.size, photos.size),
                    Formatter.formatShortFileSize(this, bytes),
                ).joinToString(" · ")
            }
        }.start()
    }

    /** Builds the backup (photos included, so it can take a moment) on a thread, then writes it. */
    private fun writeBackup(uri: Uri) {
        if (busy) return
        busy = true
        val app = applicationContext
        Thread {
            val ok = try {
                val bytes = TarifStore.exportJson(app).toByteArray(Charsets.UTF_8)
                val out = app.contentResolver.openOutputStream(uri)
                if (out == null) {
                    false
                } else {
                    out.use { it.write(bytes) }
                    true
                }
            } catch (e: Exception) {
                false
            } catch (e: OutOfMemoryError) {
                false
            }
            runOnUiThread {
                busy = false
                toast(if (ok) R.string.tarif_set_backup_done else R.string.tarif_set_backup_failed)
            }
        }.start()
    }

    private fun readBackup(uri: Uri) {
        if (busy) return
        busy = true
        val app = applicationContext
        Thread {
            val text = try {
                app.contentResolver.openInputStream(uri)?.use { it.bufferedReader(Charsets.UTF_8).readText() }
            } catch (e: Exception) {
                null
            } catch (e: OutOfMemoryError) {
                null
            }
            val n = if (text == null) {
                READ_FAILED
            } else {
                try {
                    TarifStore.importJson(app, text)
                } catch (e: Exception) {
                    -1
                } catch (e: OutOfMemoryError) {
                    -1
                }
            }
            runOnUiThread {
                busy = false
                when {
                    n == READ_FAILED -> toast(R.string.tarif_set_restore_failed)
                    n < 0 -> toast(R.string.tarif_set_restore_invalid)
                    else -> toast(resources.getQuantityString(R.plurals.tarif_set_restore_done, n, n))
                }
                refreshStorage()
            }
        }.start()
    }

    private fun restoreSamples() {
        val n = TarifStore.restoreSamples(this)
        if (n > 0) {
            toast(resources.getQuantityString(R.plurals.tarif_set_samples_done, n, n))
        } else {
            toast(R.string.tarif_set_samples_none)
        }
        refreshStorage()
    }

    private fun confirmReset() {
        if (resetDialog?.isShowing == true) return
        val root = layoutInflater.inflate(R.layout.tarif_dialog_confirm, FrameLayout(this), false)
        val card = root.findViewById<View>(R.id.tarif_set_dialog_card)
        val radius = 28f
        val solid = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = tarifDpf(radius)
            setColor(tarifColor(android.R.attr.colorBackground, Color.WHITE))
        }
        card.background = LayerDrawable(arrayOf(solid, TarifGlass.card(this, radius)))
        root.findViewById<View>(R.id.tarif_set_dialog_icon).background = TarifGlass.iconTile(this, RED, 26f)
        root.findViewById<TextView>(R.id.tarif_set_dialog_title).setText(R.string.tarif_set_reset_title)
        root.findViewById<TextView>(R.id.tarif_set_dialog_message).setText(R.string.tarif_set_reset_message)

        val cancel = root.findViewById<TextView>(R.id.tarif_set_dialog_cancel)
        cancel.background = TarifGlass.pill(this)
        val delete = root.findViewById<TextView>(R.id.tarif_set_dialog_delete)
        delete.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = tarifDpf(999f)
            setColor(RED)
        }
        listOf(cancel, delete).forEach {
            announceAsButton(it)
            it.tarifPressSpring(0.95f)
        }

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        cancel.setOnClickListener { dialog.dismiss() }
        delete.setOnClickListener {
            TarifStore.clearAll(this)
            dialog.dismiss()
            toast(R.string.tarif_set_reset_done)
            refreshStorage()
        }
        dialog.setOnDismissListener { resetDialog = null }
        resetDialog = dialog
        dialog.show()
        dialog.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setGravity(Gravity.CENTER)
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setDimAmount(if (tarifIsNight()) 0.55f else 0.32f)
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
        val card = findViewById<LinearLayout>(R.id.tarif_set_card_about)
        val version = addRow(card, R.drawable.tarif_ic_info, R.string.tarif_set_version)
        version.findViewById<TextView>(R.id.tarif_set_row_value).apply {
            text = appVersion()
            visibility = View.VISIBLE
        }
        val source = addRow(card, R.drawable.tarif_ic_code, R.string.tarif_set_source, R.string.tarif_set_source_sub)
        source.id = R.id.tarif_set_source_row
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

    private fun hairlineColor(): Int = tarifAlpha(tarifColor(R.attr.tarif_textPrimary, Color.BLACK), 0.10f)

    /** Adds a row (with a hairline above it when it isn't the first) and returns it. */
    private fun addRow(
        card: LinearLayout,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes subtitle: Int = 0,
        @ColorInt tint: Int = tarifColor(R.attr.tarif_accent, Color.BLUE),
    ): View {
        if (card.childCount > 0) {
            val line = View(this)
            val h = (resources.displayMetrics.density * 0.6f).roundToInt().coerceAtLeast(1)
            line.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h).apply {
                marginStart = tarifDp(58)
            }
            line.setBackgroundColor(hairlineColor())
            line.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            card.addView(line)
        }
        val row = layoutInflater.inflate(R.layout.tarif_item_setting_row, card, false)
        // iOS Settings look: a solid colored tile with a white glyph, readable in every theme
        row.findViewById<View>(R.id.tarif_set_row_tile).background =
            android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = tarifDpf(9f)
                setColor(tint)
            }
        row.findViewById<ImageView>(R.id.tarif_set_row_icon).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(Color.WHITE)
        }
        row.findViewById<TextView>(R.id.tarif_set_row_title).setText(title)
        if (subtitle != 0) {
            row.findViewById<TextView>(R.id.tarif_set_row_subtitle).apply {
                setText(subtitle)
                visibility = View.VISIBLE
            }
        }
        card.addView(row)
        return row
    }

    private fun showChevron(row: View) {
        row.findViewById<View>(R.id.tarif_set_row_chevron).visibility = View.VISIBLE
    }

    private fun pressedBackground(): Drawable = StateListDrawable().apply {
        setEnterFadeDuration(60)
        setExitFadeDuration(240)
        addState(
            intArrayOf(android.R.attr.state_pressed),
            ColorDrawable(tarifColor(R.attr.tarif_glassPressed, 0x14000000)),
        )
        addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
    }

    /** Whole-row action: pressed highlight, a soft spring and TalkBack reads it as a button. */
    private fun makeTappable(row: View, onTap: () -> Unit) {
        row.background = pressedBackground()
        row.isClickable = true
        row.isFocusable = true
        announceAsButton(row)
        row.tarifPressSpring(0.98f)
        row.setOnClickListener { onTap() }
    }

    /** A row with a trailing [TarifSwitch]; tapping anywhere on the row flips it. */
    private fun addSwitchRow(
        card: LinearLayout,
        @DrawableRes icon: Int,
        @StringRes title: Int,
        @StringRes subtitle: Int,
        checked: Boolean,
        onChange: (Boolean) -> Unit,
    ): View {
        val row = addRow(card, icon, title, subtitle)
        val sw = row.findViewById<TarifSwitch>(R.id.tarif_set_row_switch)
        sw.visibility = View.VISIBLE
        sw.setChecked(checked, false)
        sw.contentDescription = getString(title)
        sw.onCheckedChange = onChange
        row.background = pressedBackground()
        row.tarifPressSpring(0.98f)
        row.setOnClickListener { sw.performClick() }
        // TalkBack goes to the texts and the switch itself, not the row.
        row.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        return row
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
        toast(R.string.tarif_set_open_failed)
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
            TarifPrefs.MODE_LIGHT -> light
            TarifPrefs.MODE_DARK -> dark
            TarifPrefs.MODE_BLACK -> Look(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF1C1C1E.toInt(), 0x59FFFFFF, 0x38FFFFFF)
            TarifPrefs.MODE_WHITE -> Look(0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFF2F2F7.toInt(), 0x26000000, 0x24000000)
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
            if (mode == TarifPrefs.MODE_SYSTEM) {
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
        const val GRAY = 0xFF8E8E93.toInt()
        const val READ_FAILED = -2
        /** TarifStore's recipe file in filesDir, only measured for the storage line. */
        const val RECIPES_FILE = "tarif_recipes.json"
        const val SOURCE_URL = "https://github.com/dragony1905/tarif-defteri"
        const val BACKUP_FILE_NAME = "tarif-defteri-yedek.json"
    }
}
