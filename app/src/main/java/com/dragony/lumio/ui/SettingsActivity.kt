package com.dragony.lumio.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import com.dragony.lumio.backup.LumioBackup
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.dragony.lumio.R
import com.dragony.lumio.core.LumioPrefs
import com.dragony.lumio.core.account.LumioAccount

/**
 * Shared settings for every Lumio app: appearance, accent color and language, plus About.
 * Everything is stored in [LumioPrefs], so the modules pick it up too.
 */
class SettingsActivity : LumioActivity() {

    private val handler = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    /** Language tags in the order of the segmented control: system, Turkish, English. */
    private val languageTags = listOf("", "tr", "en")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.lumio_activity_settings)

        val textPrimary = attrColor(R.attr.lumio_textPrimary, Color.BLACK)

        // Back button
        val back = findViewById<View>(R.id.lumio_settings_back)
        back.background = LumioGlass.circle(this)
        back.pressSpring(0.88f)
        back.setOnClickListener { finish() }
        findViewById<ImageView>(R.id.lumio_settings_back_icon).imageTintList =
            ColorStateList.valueOf(textPrimary)

        // Glass section cards
        listOf(
            R.id.lumio_card_account,
            R.id.lumio_card_appearance,
            R.id.lumio_card_color,
            R.id.lumio_card_language,
            R.id.lumio_card_backup,
            R.id.lumio_card_about,
        ).forEach { findViewById<View>(it).background = LumioGlass.card(this, 24f) }
        findViewById<View>(R.id.lumio_about_divider)
            .setBackgroundColor((textPrimary and 0x00FFFFFF) or (0x1A shl 24))
        findViewById<View>(R.id.lumio_backup_divider)
            .setBackgroundColor((textPrimary and 0x00FFFFFF) or (0x1A shl 24))

        setupAccount()
        setupAppearance()
        setupAccent()
        setupLanguage()
        setupBackup()
        findViewById<TextView>(R.id.lumio_about_version_value).text = versionName()

        // Edge-to-edge
        val scroll = findViewById<View>(R.id.lumio_settings_scroll)
        val content = findViewById<View>(R.id.lumio_settings_content)
        val side = dp(16)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById<View>(R.id.lumio_settings_root)) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            scroll.updatePadding(top = bars.top, bottom = bars.bottom)
            content.updatePadding(left = bars.left + side, right = bars.right + side)
            insets
        }
    }

    override fun onResume() {
        super.onResume()
        updateAccount()
    }

    override fun onDestroy() {
        pending?.let { handler.removeCallbacks(it) }
        pending = null
        super.onDestroy()
    }

    private fun setupAccount() {
        val row = findViewById<View>(R.id.lumio_card_account)
        row.pressSpring(0.97f)
        row.setOnClickListener { startActivity(Intent(this, AccountActivity::class.java)) }
        findViewById<View>(R.id.lumio_settings_account_avatar).background = LumioGlass.circle(this)
    }

    /** Shows the signed-in username (with its initial) or "Not signed in". */
    private fun updateAccount() {
        val name = LumioAccount.username(this)
        val avatar = findViewById<View>(R.id.lumio_settings_account_avatar)
        val icon = findViewById<View>(R.id.lumio_settings_account_icon)
        val initial = findViewById<TextView>(R.id.lumio_settings_account_initial)
        val value = findViewById<TextView>(R.id.lumio_settings_account_value)
        if (name == null) {
            avatar.background = LumioGlass.circle(this)
            icon.isVisible = true
            initial.isVisible = false
            value.setText(R.string.lumio_account_not_signed_in)
        } else {
            avatar.background = LumioAccountUi.avatar(this)
            icon.isVisible = false
            initial.isVisible = true
            initial.text = LumioAccountUi.initial(this, name) ?: "O"
            value.text = name.ifBlank { getString(R.string.lumio_account_no_name) }
        }
    }

    /** Runs [block] after [delayMs] (lets the selection animation play), replacing an earlier one. */
    private fun later(delayMs: Long, block: () -> Unit) {
        pending?.let { handler.removeCallbacks(it) }
        val r = Runnable {
            pending = null
            if (!isFinishing && !isDestroyed) block()
        }
        pending = r
        handler.postDelayed(r, delayMs)
    }

    private fun setupAppearance() {
        val picker = findViewById<LumioThemeModePicker>(R.id.lumio_theme_picker)
        picker.accentColor = LumioTheme.accent(this).primary
        picker.setMode(LumioPrefs.themeMode(this))
        picker.setOnModePickedListener { mode ->
            later(200L) {
                // Saves the mode and updates AppCompat's night mode; the recreate below also
                // covers the pure black / white overlays, which night mode alone doesn't change.
                LumioPrefs.setThemeMode(this, mode)
                recreate()
            }
        }
    }

    private fun setupAccent() {
        val picker = findViewById<LumioAccentPicker>(R.id.lumio_accent_picker)
        picker.setAccent(LumioTheme.accent(this).id)
        picker.setOnAccentPickedListener { id ->
            later(200L) {
                LumioPrefs.setAccent(this, id)
                recreate()
            }
        }
    }

    private fun setupLanguage() {
        val control = findViewById<LumioSegmentedControl>(R.id.lumio_lang_control)
        control.setSegments(
            listOf(
                getString(R.string.lumio_lang_system),
                getString(R.string.lumio_lang_tr),
                getString(R.string.lumio_lang_en),
            ),
        )
        control.setSelectedIndex(languageTags.indexOf(LumioPrefs.language(this)).coerceAtLeast(0))
        control.setOnSegmentSelectedListener { i ->
            val tag = languageTags[i]
            later(260L) {
                LumioPrefs.setLanguage(this, tag)
                // AppCompat recreates the open screens in the new language by itself
                AppCompatDelegate.setApplicationLocales(
                    if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(tag),
                )
            }
        }
    }

    /* ---------------- Yedekleme ---------------- */

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        val app = applicationContext
        Thread {
            val msg = try {
                getString(R.string.lumio_backup_done, LumioBackup.export(app, uri).files)
            } catch (e: Exception) {
                getString(R.string.lumio_backup_failed)
            }
            runOnUiThread { Toast.makeText(app, msg, Toast.LENGTH_LONG).show() }
        }.start()
    }

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@registerForActivityResult
        LumioConfirmDialog.show(
            activity = this,
            title = R.string.lumio_backup_restore_title,
            message = R.string.lumio_backup_restore_message,
            confirm = R.string.lumio_backup_restore_confirm,
            cancel = R.string.lumio_backup_cancel,
            danger = true,
        ) { restoreFrom(uri) }
    }

    private fun setupBackup() {
        val export = findViewById<View>(R.id.lumio_backup_export)
        val restore = findViewById<View>(R.id.lumio_backup_import)
        export.pressSpring(0.97f)
        restore.pressSpring(0.97f)
        export.setOnClickListener {
            val day = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
            exportLauncher.launch("lumio-yedek-$day.zip")
        }
        restore.setOnClickListener {
            importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "application/x-zip-compressed"))
        }
    }

    private fun restoreFrom(uri: android.net.Uri) {
        val app = applicationContext
        Thread {
            val error: Int? = try {
                LumioBackup.restore(app, uri)
                null
            } catch (e: LumioBackup.NotABackup) {
                R.string.lumio_backup_not_backup
            } catch (e: Exception) {
                R.string.lumio_backup_restore_failed
            }
            runOnUiThread {
                if (error != null) {
                    Toast.makeText(app, error, Toast.LENGTH_LONG).show()
                } else {
                    // Bellekteki eski ayarlar yazılmasın diye süreci yeniden başlat
                    val restart = Intent(app, HomeActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                    startActivity(restart)
                    Runtime.getRuntime().exit(0)
                }
            }
        }.start()
    }

    private fun versionName(): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName ?: "1.0"
    } catch (e: PackageManager.NameNotFoundException) {
        "1.0"
    }
}
