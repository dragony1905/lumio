package com.dragony.onemligunler.ui

import android.app.Dialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.dragony.onemligunler.R
import com.dragony.onemligunler.data.GunDates
import com.dragony.onemligunler.data.GunEvent
import com.dragony.onemligunler.data.GunKind
import com.dragony.onemligunler.data.GunPrefs
import com.dragony.onemligunler.data.GunPresets
import com.dragony.onemligunler.data.GunRule
import com.dragony.onemligunler.data.GunStore
import com.dragony.onemligunler.remind.GunReminders
import java.time.LocalDate

/** Add or edit one day: name, type, date (or a ready-made day), yearly, reminders, note. */
class EditActivity : GunBaseActivity() {

    companion object {
        const val EXTRA_ID = "gun_event_id"
        private const val S_KIND = "kind"
        private const val S_MONTH = "month"
        private const val S_RULE = "rule"
        private const val S_REM = "reminders"
        private const val S_YEARLY = "yearly"
        private const val RED = 0xFFFF3B30.toInt()
    }

    private var editing: GunEvent? = null
    private var kind = GunKind.BIRTHDAY
    private var month = 0
    private var rule: GunRule? = null
    private var yearly = true
    private val reminders = sortedSetOf<Int>()

    private lateinit var name: EditText
    private lateinit var nameError: TextView
    private lateinit var dayBox: EditText
    private lateinit var yearBox: EditText
    private lateinit var yearlySwitch: GunSwitch
    private lateinit var preview: TextView
    private lateinit var kinds: GunFlowLayout
    private lateinit var months: LinearLayout
    private lateinit var presetsBox: View
    private lateinit var presets: LinearLayout
    private lateinit var ruleBox: View
    private lateinit var ruleText: TextView
    private lateinit var fixedBox: View
    private lateinit var reminderFlow: GunFlowLayout
    private lateinit var note: EditText

    private val kindChips = mutableMapOf<GunKind, TextView>()
    private val monthChips = mutableMapOf<Int, TextView>()
    private val reminderChips = mutableMapOf<Int, TextView>()
    private var deleteDialog: Dialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.gun_activity_edit)

        val id = intent.getLongExtra(EXTRA_ID, -1L)
        editing = if (id > 0) GunStore.get(this, id) else null
        val e = editing

        name = findViewById(R.id.gun_edit_name)
        nameError = findViewById(R.id.gun_edit_name_error)
        dayBox = findViewById(R.id.gun_edit_day)
        yearBox = findViewById(R.id.gun_edit_year)
        yearlySwitch = findViewById(R.id.gun_edit_yearly)
        preview = findViewById(R.id.gun_edit_preview)
        kinds = findViewById(R.id.gun_edit_kinds)
        months = findViewById(R.id.gun_edit_months)
        presetsBox = findViewById(R.id.gun_edit_presets_box)
        presets = findViewById(R.id.gun_edit_presets)
        ruleBox = findViewById(R.id.gun_edit_rule_box)
        ruleText = findViewById(R.id.gun_edit_rule_text)
        fixedBox = findViewById(R.id.gun_edit_fixed_box)
        reminderFlow = findViewById(R.id.gun_edit_reminders)
        note = findViewById(R.id.gun_edit_note)

        val content = findViewById<LinearLayout>(R.id.gun_edit_content)
        val side = gunDp(20)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.gun_edit_root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            content.setPadding(bars.left + side, bars.top, bars.right + side, maxOf(bars.bottom, ime.bottom) + gunDp(40))
            insets
        }

        // Starting values: the saved day, or what was on screen before a rotation.
        if (e != null) {
            kind = e.kind
            month = e.month
            rule = e.rule
            yearly = e.yearly
            reminders.addAll(e.reminders)
            if (savedInstanceState == null) {
                name.setText(e.title)
                if (e.rule == null) dayBox.setText(e.day.toString())
                if (e.year > 0) yearBox.setText(e.year.toString())
                note.setText(e.note)
            }
        } else {
            reminders.addAll(GunEvent.DEFAULT_REMINDERS)
        }
        savedInstanceState?.let { s ->
            kind = GunKind.of(s.getString(S_KIND))
            month = s.getInt(S_MONTH, month)
            rule = GunRule.decode(s.getString(S_RULE))
            yearly = s.getBoolean(S_YEARLY, yearly)
            reminders.clear()
            s.getIntArray(S_REM)?.let { arr -> reminders.addAll(arr.toList()) }
        }

        findViewById<TextView>(R.id.gun_edit_heading).setText(if (e == null) R.string.gun_new_day else R.string.gun_edit_day)
        findViewById<ImageView>(R.id.gun_edit_back).apply {
            background = GunGlass.circle(this@EditActivity)
            gunPressSpring(0.9f)
            setOnClickListener { finish() }
        }
        findViewById<TextView>(R.id.gun_edit_save).apply {
            background = GunGlass.accentPill(this@EditActivity)
            gunPressSpring()
            setOnClickListener { save() }
        }
        listOf(R.id.gun_edit_name_card, R.id.gun_edit_date_card, R.id.gun_edit_note_card).forEach {
            findViewById<View>(it).background = GunGlass.card(this, 22f)
        }
        dayBox.background = GunGlass.pill(this)
        yearBox.background = GunGlass.pill(this)
        findViewById<View>(R.id.gun_edit_date_divider)
            .setBackgroundColor(gunAlpha(gunColor(R.attr.gun_textPrimary, Color.BLACK), 0.10f))
        findViewById<TextView>(R.id.gun_edit_rule_clear).apply {
            background = GunGlass.pill(this@EditActivity)
            gunPressSpring()
            setOnClickListener {
                val r = rule ?: return@setOnClickListener
                // Keep this year's date as the fixed date.
                val d = GunDates.inYear(GunEvent(0, "", kind, 1, r.month, rule = r), LocalDate.now().year)
                rule = null
                month = d.monthValue
                dayBox.setText(d.dayOfMonth.toString())
                refreshDateMode()
                refreshMonths()
                updatePreview()
            }
        }

        yearlySwitch.setChecked(yearly, false)
        yearlySwitch.contentDescription = getString(R.string.gun_repeat_yearly)
        yearlySwitch.onCheckedChange = {
            yearly = it
            updateYearHint()
            updatePreview()
        }
        findViewById<View>(R.id.gun_edit_yearly_row).setOnClickListener { yearlySwitch.performClick() }

        findViewById<TextView>(R.id.gun_edit_remind_time).text =
            getString(R.string.gun_reminder_time, GunPrefs.formatMinute(GunPrefs.remindMinute(this)))

        buildKinds()
        buildMonths()
        buildPresets()
        buildReminders()
        refreshDateMode()
        updateYearHint()

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                nameError.visibility = View.GONE
                updatePreview()
            }
        }
        name.addTextChangedListener(watcher)
        dayBox.addTextChangedListener(watcher)
        yearBox.addTextChangedListener(watcher)
        name.setOnEditorActionListener { v, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(v)
                true
            } else false
        }
        yearBox.setOnEditorActionListener { v, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(v)
                true
            } else false
        }

        if (e != null) {
            findViewById<View>(R.id.gun_edit_share).apply {
                visibility = View.VISIBLE
                background = GunGlass.pill(this@EditActivity)
                findViewById<ImageView>(R.id.gun_edit_share_icon).imageTintList =
                    ColorStateList.valueOf(gunColor(R.attr.gun_accent, Color.BLUE))
                gunPressSpring()
                setOnClickListener { shareGreeting() }
            }
            findViewById<TextView>(R.id.gun_edit_delete).apply {
                visibility = View.VISIBLE
                background = GunGlass.pill(this@EditActivity)
                gunPressSpring()
                setOnClickListener { confirmDelete() }
            }
        }
        updatePreview()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finish()
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(S_KIND, kind.id)
        outState.putInt(S_MONTH, month)
        outState.putString(S_RULE, rule?.encode())
        outState.putBoolean(S_YEARLY, yearly)
        outState.putIntArray(S_REM, reminders.toIntArray())
    }

    override fun onDestroy() {
        deleteDialog?.setOnDismissListener(null)
        deleteDialog?.dismiss()
        deleteDialog = null
        super.onDestroy()
    }

    private fun hideKeyboard(v: View) {
        v.clearFocus()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
    }

    /* ---------------- Kind ---------------- */

    private fun buildKinds() {
        kinds.removeAllViews()
        kindChips.clear()
        for (k in GunKind.values()) {
            val chip = GunChips.make(this, "${k.emoji}  ${GunText.kindLabel(this, k)}", 40)
            chip.setOnClickListener {
                kind = k
                refreshKinds()
                refreshPresetsVisibility()
                updatePreview()
            }
            kindChips[k] = chip
            kinds.addView(chip)
        }
        refreshKinds()
        refreshPresetsVisibility()
    }

    private fun refreshKinds() = kindChips.forEach { (k, v) -> GunChips.style(v, k == kind) }

    /* ---------------- Presets ---------------- */

    private fun buildPresets() {
        presets.removeAllViews()
        for (p in GunPresets.all) {
            val chip = GunChips.make(this, getString(p.title), 38)
            (chip.layoutParams as? ViewGroup.LayoutParams)?.let {
                chip.layoutParams = LinearLayout.LayoutParams(it.width, it.height).apply { marginEnd = gunDp(8) }
            }
            chip.setOnClickListener {
                name.setText(getString(p.title))
                name.setSelection(name.text.length)
                kind = p.kind
                rule = p.rule
                month = p.month
                yearly = true
                yearlySwitch.setChecked(true, true)
                yearBox.setText("")
                if (p.rule == null) dayBox.setText(p.day.toString())
                refreshKinds()
                refreshMonths()
                refreshDateMode()
                updateYearHint()
                updatePreview()
            }
            presets.addView(chip)
        }
    }

    private fun refreshPresetsVisibility() {
        presetsBox.visibility =
            if (editing == null && (kind == GunKind.HOLIDAY || kind == GunKind.MEMORIAL)) View.VISIBLE else View.GONE
    }

    /* ---------------- Date ---------------- */

    private fun buildMonths() {
        months.removeAllViews()
        monthChips.clear()
        for (row in 0 until 3) {
            val line = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (row > 0) topMargin = gunDp(8)
                }
            }
            for (col in 0 until 4) {
                val m = row * 4 + col + 1
                val chip = GunChips.make(this, GunText.monthName(this, m, short = true), 40)
                chip.minWidth = 0
                chip.setPadding(gunDp(4), 0, gunDp(4), 0)
                chip.contentDescription = GunText.monthName(this, m)
                chip.layoutParams = LinearLayout.LayoutParams(0, gunDp(40), 1f).apply {
                    if (col > 0) marginStart = gunDp(8)
                }
                chip.setOnClickListener {
                    month = m
                    refreshMonths()
                    updatePreview()
                }
                monthChips[m] = chip
                line.addView(chip)
            }
            months.addView(line)
        }
        refreshMonths()
    }

    private fun refreshMonths() = monthChips.forEach { (m, v) -> GunChips.style(v, m == month) }

    private fun refreshDateMode() {
        val r = rule
        if (r != null) {
            ruleBox.visibility = View.VISIBLE
            fixedBox.visibility = View.GONE
            ruleText.text = getString(R.string.gun_fixed_rule, GunText.ruleText(this, GunEvent(0, "", kind, 1, r.month, rule = r)))
        } else {
            ruleBox.visibility = View.GONE
            fixedBox.visibility = View.VISIBLE
        }
    }

    private fun updateYearHint() {
        yearBox.setHint(if (yearly) R.string.gun_year_hint else R.string.gun_year_hint_required)
    }

    /* ---------------- Reminders ---------------- */

    private fun reminderLabel(off: Int): Int = when (off) {
        0 -> R.string.gun_reminder_0
        1 -> R.string.gun_reminder_1
        2 -> R.string.gun_reminder_2
        3 -> R.string.gun_reminder_3
        7 -> R.string.gun_reminder_7
        14 -> R.string.gun_reminder_14
        else -> R.string.gun_reminder_30
    }

    private fun buildReminders() {
        reminderFlow.removeAllViews()
        reminderChips.clear()
        for (off in GunEvent.REMINDER_CHOICES) {
            val chip = GunChips.make(this, getString(reminderLabel(off)), 38)
            chip.setOnClickListener {
                if (!reminders.remove(off)) reminders.add(off)
                refreshReminders()
            }
            reminderChips[off] = chip
            reminderFlow.addView(chip)
        }
        refreshReminders()
    }

    private fun refreshReminders() = reminderChips.forEach { (off, v) -> GunChips.style(v, off in reminders) }

    /* ---------------- Validation / preview ---------------- */

    private sealed class Check {
        data class Ok(val event: GunEvent) : Check()
        data class Bad(val message: Int, val field: View?) : Check()
    }

    private fun build(requireName: Boolean): Check {
        val title = name.text.toString().trim()
        if (requireName && title.isEmpty()) return Check.Bad(R.string.gun_err_name, name)
        val r = rule
        val year = yearBox.text.toString().trim().toIntOrNull() ?: 0
        val day: Int
        if (r == null) {
            day = dayBox.text.toString().trim().toIntOrNull() ?: 0
            if (month == 0 || !GunDates.isValid(day, month, year)) return Check.Bad(R.string.gun_err_date, dayBox)
        } else {
            day = 1
        }
        if (year != 0 && year !in 1900..2200) return Check.Bad(R.string.gun_err_date, yearBox)
        if (!yearly && year == 0) return Check.Bad(R.string.gun_err_year, yearBox)
        if (kind == GunKind.BIRTHDAY && year > 0 && r == null &&
            GunDates.safeDate(year, month, day).isAfter(LocalDate.now())
        ) return Check.Bad(R.string.gun_err_future_birth, yearBox)
        val base = editing
        return Check.Ok(
            GunEvent(
                id = base?.id ?: 0L,
                title = title,
                kind = kind,
                day = day,
                month = r?.month ?: month,
                year = if (r != null) 0 else year,
                yearly = yearly || r != null,
                rule = r,
                reminders = reminders.toList(),
                note = note.text.toString().trim(),
                createdAt = base?.createdAt ?: System.currentTimeMillis(),
            )
        )
    }

    private fun updatePreview() {
        val accent = gunColor(R.attr.gun_accent, Color.BLUE)
        val dayTyped = dayBox.text.isNotBlank()
        when (val c = build(requireName = false)) {
            is Check.Ok -> {
                val e = c.event
                val today = LocalDate.now()
                val days = GunDates.daysUntil(e, today)
                val parts = mutableListOf(GunText.relative(this, days), GunText.longDate(this, GunDates.next(e, today)))
                GunDates.countAtNext(e, today)?.let { parts += GunText.countPhrase(this, e.kind, it) }
                GunDates.currentAge(e, today)?.let { if (days != 0L) parts += getString(R.string.gun_age_now, it) }
                preview.text = parts.joinToString(" · ")
                preview.setTextColor(accent)
            }
            is Check.Bad -> {
                // Only complain once the user has started on the date.
                preview.text = if (dayTyped || month != 0) getString(c.message) else ""
                preview.setTextColor(RED)
            }
        }
    }

    private fun save() {
        when (val c = build(requireName = true)) {
            is Check.Bad -> {
                if (c.message == R.string.gun_err_name) {
                    nameError.setText(c.message)
                    nameError.visibility = View.VISIBLE
                } else {
                    preview.setText(c.message)
                    preview.setTextColor(RED)
                }
                c.field?.let { f ->
                    f.requestFocus()
                    f.animate().translationX(gunDpf(8f)).setDuration(60).withEndAction {
                        f.animate().translationX(0f).setDuration(220).setInterpolator(OvershootInterpolator(4f)).start()
                    }.start()
                }
            }
            is Check.Ok -> {
                val e = if (c.event.id == 0L) c.event.copy(id = GunStore.newId(this)) else c.event
                GunStore.save(this, e)
                GunReminders.schedule(this)
                hideKeyboard(name)
                finish()
            }
        }
    }

    /* ---------------- Share / delete ---------------- */

    private fun shareGreeting() {
        val e = (build(requireName = true) as? Check.Ok)?.event ?: editing ?: return
        val age = GunDates.countAtNext(e)
        val text = when (e.kind) {
            GunKind.BIRTHDAY -> if (age != null) getString(R.string.gun_greet_birthday_age, e.title, age)
            else getString(R.string.gun_greet_birthday, e.title)
            GunKind.ANNIVERSARY -> getString(R.string.gun_greet_anniversary, e.title)
            else -> getString(R.string.gun_greet_other, e.title)
        }
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        try {
            startActivity(Intent.createChooser(send, getString(R.string.gun_greet_share_title)))
        } catch (ex: Exception) {
            Toast.makeText(this, R.string.gun_set_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmDelete() {
        val e = editing ?: return
        if (deleteDialog?.isShowing == true) return
        val root = layoutInflater.inflate(R.layout.gun_dialog_confirm, FrameLayout(this), false)
        val card = root.findViewById<View>(R.id.gun_set_dialog_card)
        val solid = GradientDrawable().apply {
            cornerRadius = gunDpf(28f)
            setColor(gunColor(android.R.attr.colorBackground, Color.WHITE))
        }
        card.background = LayerDrawable(arrayOf(solid, GunGlass.card(this, 28f)))
        root.findViewById<View>(R.id.gun_set_dialog_icon).background = GunGlass.iconTile(this, RED, 26f)
        root.findViewById<TextView>(R.id.gun_set_dialog_title).setText(R.string.gun_delete_title)
        root.findViewById<TextView>(R.id.gun_set_dialog_message).text = getString(R.string.gun_delete_message, e.title)
        val cancel = root.findViewById<TextView>(R.id.gun_set_dialog_cancel)
        cancel.setText(R.string.gun_cancel)
        cancel.background = GunGlass.pill(this)
        val del = root.findViewById<TextView>(R.id.gun_set_dialog_delete)
        del.setText(R.string.gun_delete)
        del.background = GradientDrawable().apply {
            cornerRadius = gunDpf(999f)
            setColor(RED)
        }
        cancel.gunPressSpring()
        del.gunPressSpring()

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(true)
        cancel.setOnClickListener { dialog.dismiss() }
        del.setOnClickListener {
            GunStore.delete(this, e.id)
            GunReminders.schedule(this)
            dialog.dismiss()
            Toast.makeText(this, R.string.gun_deleted, Toast.LENGTH_SHORT).show()
            finish()
        }
        dialog.setOnDismissListener { deleteDialog = null }
        deleteDialog = dialog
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
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(320L)
            .setInterpolator(OvershootInterpolator(1.3f)).start()
    }
}
