package com.dragony.depremcantasi.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.core.widget.doAfterTextChanged
import com.dragony.depremcantasi.LocaleHelper
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.ThemeHelper
import com.dragony.depremcantasi.alarm.Notifier
import com.dragony.depremcantasi.alarm.Scheduler
import com.dragony.depremcantasi.data.Settings
import com.dragony.depremcantasi.data.Store
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/** iOS Ayarlar gibi gruplu cam kartlar. */
class SettingsActivity : BaseActivity() {

    private lateinit var box: LinearLayout
    private var notifRow: View? = null
    private val density by lazy { resources.displayMetrics.density }

    private fun px(dp: Int) = (dp * density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.deprem_activity_settings)
        findViewById<MaterialToolbar>(R.id.toolbar).setNavigationOnClickListener { finish() }
        box = findViewById(R.id.settings_container)
        build()
    }

    override fun onResume() {
        super.onResume()
        notifRow?.let { updateNotifRow(it) }
    }

    private fun build() {
        // ---- Görünüm ----
        section(R.string.deprem_set_appearance)
        group {
            add(themeTiles())
            divider()
            add(swatches())
        }
        hint(R.string.deprem_set_appearance_hint)

        // ---- Dil ----
        section(R.string.deprem_set_language)
        group {
            val langs = listOf("", "tr", "en")
            add(segmentedRow(
                R.drawable.deprem_ic_book, 0xFF2563EB.toInt(), R.string.deprem_set_language,
                listOf(getString(R.string.deprem_lang_system), "Türkçe", "English"),
                langs.indexOf(Settings.language(this@SettingsActivity)).coerceAtLeast(0)
            ) { i ->
                val lang = langs[i]
                Settings.setLanguage(this@SettingsActivity, lang)
                Notifier.createChannels(LocaleHelper.wrap(this@SettingsActivity))
                AppCompatDelegate.setApplicationLocales(
                    if (lang.isBlank()) LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(lang)
                )
            })
        }

        // ---- Son kullanma hatırlatması ----
        section(R.string.deprem_set_reminders)
        group {
            add(switchRow(R.drawable.deprem_ic_bell, 0xFFEA580C.toInt(), R.string.deprem_set_daily_check, R.string.deprem_set_daily_check_sub,
                Settings.dailyCheck(this@SettingsActivity)) { on ->
                Settings.setDailyCheck(this@SettingsActivity, on)
                Scheduler.schedule(this@SettingsActivity)
            })
            divider()
            val days = listOf(7, 14, 30, 60)
            add(segmentedRow(
                R.drawable.deprem_ic_calendar, 0xFFD97706.toInt(), R.string.deprem_set_remind_days,
                days.map { getString(R.string.deprem_days_n, it) },
                days.indexOf(Settings.remindDays(this@SettingsActivity)).let { if (it < 0) 2 else it }
            ) { i -> Settings.setRemindDays(this@SettingsActivity, days[i]) })
            divider()
            val n = row(R.drawable.deprem_ic_bell, 0xFF16A34A.toInt(), R.string.deprem_set_notif, chevron = true) {
                startActivity(
                    Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, packageName)
                )
            }
            notifRow = n
            updateNotifRow(n)
            add(n)
            divider()
            add(row(R.drawable.deprem_ic_check, 0xFF7C3AED.toInt(), R.string.deprem_set_test, chevron = true) {
                if (!Notifier.canNotify(this@SettingsActivity)) {
                    Toast.makeText(this@SettingsActivity, R.string.deprem_notif_off, Toast.LENGTH_LONG).show()
                } else {
                    Notifier.checkExpiry(this@SettingsActivity, force = true)
                }
            })
        }

        // ---- Acil mesaj ----
        section(R.string.deprem_set_message)
        group {
            add(textField(R.string.deprem_set_my_name, Settings.myName(this@SettingsActivity)) {
                Settings.setMyName(this@SettingsActivity, it)
            })
            add(textField(R.string.deprem_set_note, Settings.note(this@SettingsActivity), helper = R.string.deprem_set_note_helper) {
                Settings.setNote(this@SettingsActivity, it)
            })
        }

        // ---- Çanta ----
        section(R.string.deprem_set_kit)
        group {
            add(row(R.drawable.deprem_ic_restore, 0xFF0D9488.toInt(), R.string.deprem_set_restore, R.string.deprem_set_restore_sub, chevron = true) {
                val n = Store.restoreDefaults(this@SettingsActivity)
                Toast.makeText(
                    this@SettingsActivity,
                    if (n == 0) getString(R.string.deprem_restore_none) else getString(R.string.deprem_restore_done, n),
                    Toast.LENGTH_SHORT
                ).show()
            })
        }

        // ---- Hakkında ----
        section(R.string.deprem_set_about)
        group {
            add(row(R.drawable.deprem_ic_settings, 0xFF64748B.toInt(), R.string.deprem_set_app_permissions, chevron = true) {
                startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            })
            divider()
            val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (e: Exception) { "" }
            add(TextView(this@SettingsActivity).apply {
                text = getString(R.string.deprem_about_text, version)
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                setTextColor(Colors.onSurfaceVariant(box))
                setPadding(px(16), px(14), px(16), px(16))
            })
        }
    }

    // ---------- Yapı taşları ----------

    private inner class Group(val inner: LinearLayout) {
        fun add(v: View) = inner.addView(v)
        fun divider() {
            val d = View(this@SettingsActivity)
            d.setBackgroundColor(Colors.glassStroke(box))
            inner.addView(d, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1)).apply {
                marginStart = px(60)
            })
        }
    }

    private fun group(block: Group.() -> Unit) {
        val card = MaterialCardView(this)
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        card.addView(inner)
        box.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        Group(inner).block()
    }

    private fun section(title: Int) {
        val tv = LayoutInflater.from(this).inflate(R.layout.deprem_item_category, box, false) as TextView
        tv.setText(title)
        box.addView(tv)
    }

    private fun hint(text: Int) {
        box.addView(TextView(this).apply {
            setText(text)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
            setTextColor(Colors.onSurfaceVariant(box))
            setPadding(px(8), px(8), px(8), 0)
        })
    }

    private fun row(
        icon: Int, iconColor: Int, title: Int, subtitle: Int? = null,
        chevron: Boolean = false, onClick: (() -> Unit)? = null
    ): View {
        val v = LayoutInflater.from(this).inflate(R.layout.deprem_row_setting, box, false)
        v.findViewById<ImageView>(R.id.icon).setImageResource(icon)
        v.findViewById<View>(R.id.icon_bg).backgroundTintList = ColorStateList.valueOf(iconColor)
        v.findViewById<TextView>(R.id.title).setText(title)
        if (subtitle != null) {
            v.findViewById<TextView>(R.id.subtitle).apply { setText(subtitle); visibility = View.VISIBLE }
        }
        v.findViewById<View>(R.id.chevron).visibility = if (chevron) View.VISIBLE else View.GONE
        if (onClick != null) v.setOnClickListener { onClick() } else v.background = null
        return v
    }

    private fun switchRow(icon: Int, color: Int, title: Int, subtitle: Int, checked: Boolean, onChange: (Boolean) -> Unit): View {
        val v = row(icon, color, title, subtitle)
        val sw = GlassSwitch(this)
        sw.setChecked(checked)
        sw.onChange = onChange
        v.findViewById<FrameLayout>(R.id.trailing).addView(sw)
        v.setOnClickListener { sw.performClick() }
        v.background = null
        return v
    }

    private fun segmentedRow(
        icon: Int, color: Int, title: Int, options: List<String>, selected: Int, onPick: (Int) -> Unit
    ): View {
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(row(icon, color, title))
        val seg = SegmentedControl(this)
        seg.items = options
        seg.select(selected, false)
        seg.onSelect = onPick
        wrap.addView(seg, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = px(14); marginEnd = px(14); bottomMargin = px(14)
        })
        return wrap
    }

    private fun textField(hint: Int, value: String, helper: Int? = null, onChange: (String) -> Unit): View {
        val layout = TextInputLayout(this, null, com.google.android.material.R.attr.textInputStyle)
        layout.hint = getString(hint)
        layout.boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        layout.boxBackgroundColor = Colors.glassFill(box)
        val r = px(16).toFloat()
        layout.setBoxCornerRadii(r, r, r, r)
        if (helper != null) layout.helperText = getString(helper)
        val edit = TextInputEditText(layout.context)
        edit.setText(value)
        edit.maxLines = 2
        edit.doAfterTextChanged { onChange(it?.toString().orEmpty()) }
        layout.addView(edit)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        lp.setMargins(px(14), px(12), px(14), px(4))
        layout.layoutParams = lp
        return layout
    }

    private fun updateNotifRow(v: View) {
        val on = Notifier.canNotify(this)
        v.findViewById<TextView>(R.id.subtitle).apply {
            visibility = View.VISIBLE
            setText(if (on) R.string.deprem_status_on else R.string.deprem_status_off)
            setTextColor(ContextCompat.getColor(this@SettingsActivity, if (on) R.color.deprem_ok_green else R.color.deprem_sos_red))
        }
    }

    /** Renk önizlemeli görünüm seçici: sistem, açık, koyu, düz beyaz, düz siyah. */
    private fun themeTiles(): View {
        val scroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
            setPadding(px(10), px(14), px(10), px(10))
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        scroll.addView(row)
        val current = Settings.themeMode(this)
        val accent = ThemeHelper.swatch(Settings.colorTheme(this))
        ThemeHelper.modes.forEach { mode ->
            val tile = LayoutInflater.from(this).inflate(R.layout.deprem_tile_theme, row, false)
            tile.findViewById<View>(R.id.preview).setBackgroundResource(
                when (mode) {
                    "light" -> R.drawable.deprem_bg_preview_light
                    "dark" -> R.drawable.deprem_bg_preview_dark
                    "white" -> R.drawable.deprem_bg_preview_white
                    "black" -> R.drawable.deprem_bg_preview_black
                    else -> R.drawable.deprem_bg_preview_system
                }
            )
            tile.findViewById<View>(R.id.accent).backgroundTintList = ColorStateList.valueOf(accent)
            tile.findViewById<TextView>(R.id.label).setText(ThemeHelper.modeLabel(mode))
            if (mode == current) {
                tile.findViewById<View>(R.id.ring).setBackgroundResource(R.drawable.deprem_bg_select_ring)
                tile.findViewById<TextView>(R.id.label).setTextColor(Colors.primary(box))
            }
            tile.contentDescription = getString(ThemeHelper.modeLabel(mode))
            Press.attach(tile)
            tile.setOnClickListener {
                if (mode == Settings.themeMode(this)) return@setOnClickListener
                Settings.setThemeMode(this, mode)
                ThemeHelper.applyNightMode(this)
                recreate()
            }
            row.addView(tile)
        }
        return scroll
    }

    /** Renk teması: yuvarlak renk örnekleri, seçili olanda halka. */
    private fun swatches(): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(14), px(14), px(14), px(14))
        }
        val current = Settings.colorTheme(this)
        ThemeHelper.colorThemes.forEach { key ->
            val cell = FrameLayout(this)
            val ring = FrameLayout(this).apply {
                isClickable = true
                isFocusable = true
                contentDescription = getString(ThemeHelper.label(key))
                if (key == current) setBackgroundResource(R.drawable.deprem_bg_swatch_ring)
            }
            val dot = View(this).apply {
                setBackgroundResource(R.drawable.deprem_bg_circle)
                backgroundTintList = ColorStateList.valueOf(ThemeHelper.swatch(key))
            }
            ring.addView(dot, FrameLayout.LayoutParams(px(34), px(34), Gravity.CENTER))
            if (key == current) {
                val check = ImageView(this).apply {
                    setImageResource(R.drawable.deprem_ic_check)
                    imageTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
                }
                ring.addView(check, FrameLayout.LayoutParams(px(18), px(18), Gravity.CENTER))
            }
            Press.attach(ring)
            ring.setOnClickListener {
                if (key == Settings.colorTheme(this)) return@setOnClickListener
                Settings.setColorTheme(this, key)
                recreate()
            }
            cell.addView(ring, FrameLayout.LayoutParams(px(46), px(46), Gravity.CENTER))
            row.addView(cell, LinearLayout.LayoutParams(0, px(50), 1f))
        }
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        wrap.addView(TextView(this).apply {
            setText(R.string.deprem_set_color_theme)
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_LabelLarge)
            setTextColor(Colors.onSurfaceVariant(box))
            setPadding(px(16), px(12), px(16), 0)
        })
        wrap.addView(row)
        return wrap
    }
}
