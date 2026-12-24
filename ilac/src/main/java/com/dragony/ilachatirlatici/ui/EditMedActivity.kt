package com.dragony.ilachatirlatici.ui

import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import com.dragony.ilachatirlatici.LocaleHelper
import com.dragony.ilachatirlatici.MedType
import com.dragony.ilachatirlatici.ui.widget.IosSwitch
import com.dragony.ilachatirlatici.ui.widget.pressable
import android.content.res.ColorStateList
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import com.dragony.ilachatirlatici.Palette
import com.dragony.ilachatirlatici.R
import com.dragony.ilachatirlatici.TimeUtil
import com.dragony.ilachatirlatici.alarm.Scheduler
import com.dragony.ilachatirlatici.data.Medication
import com.dragony.ilachatirlatici.data.Store
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.google.android.material.timepicker.MaterialTimePicker
import com.google.android.material.timepicker.TimeFormat
import java.time.DayOfWeek
import java.time.format.TextStyle

class EditMedActivity : BaseActivity() {

    companion object {
        const val EXTRA_ID = "id"
    }

    private var existing: Medication? = null
    private val times = mutableListOf<Int>()
    private var days = Medication.ALL_DAYS
    private var color = 0
    private var medType = "pill"

    private lateinit var timesGroup: ChipGroup
    private lateinit var daysGroup: ChipGroup
    private lateinit var colorsRow: LinearLayout
    private lateinit var typesRow: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.ilac_activity_edit_med)

        val id = intent.getIntExtra(EXTRA_ID, -1)
        existing = if (id >= 0) Store.med(this, id) else null

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.title = getString(if (existing == null) R.string.ilac_title_new_med else R.string.ilac_title_edit_med)
        if (existing != null) {
            toolbar.inflateMenu(R.menu.ilac_edit)
            toolbar.setOnMenuItemClickListener {
                if (it.itemId == R.id.action_delete) { confirmDelete(); true } else false
            }
        }

        val nameLayout = findViewById<TextInputLayout>(R.id.name_layout)
        val name = findViewById<TextInputEditText>(R.id.name)
        val dose = findViewById<TextInputEditText>(R.id.dose)
        val note = findViewById<TextInputEditText>(R.id.note)
        val stock = findViewById<TextInputEditText>(R.id.stock)
        val active = findViewById<IosSwitch>(R.id.active)
        timesGroup = findViewById(R.id.times)
        daysGroup = findViewById(R.id.days)
        colorsRow = findViewById(R.id.colors)
        typesRow = findViewById(R.id.types)

        val med = existing
        if (savedInstanceState != null) {
            active.setChecked(true, false)
            savedInstanceState.getIntArray("times")?.let { times.addAll(it.toList()) }
            days = savedInstanceState.getInt("days", Medication.ALL_DAYS)
            color = savedInstanceState.getInt("color", 0)
            medType = savedInstanceState.getString("type") ?: "pill"
        } else if (med != null) {
            name.setText(med.name)
            dose.setText(med.dose)
            note.setText(med.note)
            if (med.stock >= 0) stock.setText(med.stock.toString())
            active.setChecked(med.active, false)
            medType = med.type
            times.addAll(med.times)
            days = med.days
            color = med.color
        } else {
            active.setChecked(true, false)
            times.add(9 * 60)
            color = Store.meds(this).size % Palette.colors.size
        }

        name.doAfterTextChanged { nameLayout.error = null }
        findViewById<MaterialButton>(R.id.add_time).setOnClickListener { pickTime(null) }
        findViewById<MaterialButton>(R.id.every_day).setOnClickListener { days = Medication.ALL_DAYS; renderDays() }
        findViewById<MaterialButton>(R.id.weekdays).setOnClickListener { days = 0b0011111; renderDays() }

        findViewById<MaterialButton>(R.id.save).setOnClickListener {
            val n = name.text?.toString()?.trim().orEmpty()
            if (n.isEmpty()) {
                nameLayout.error = getString(R.string.ilac_error_name)
                name.requestFocus()
                return@setOnClickListener
            }
            if (times.isEmpty()) {
                snack(R.string.ilac_error_times); return@setOnClickListener
            }
            if (days == 0) {
                snack(R.string.ilac_error_days); return@setOnClickListener
            }
            val saved = Medication(
                id = existing?.id ?: Store.newId(this),
                name = n,
                dose = dose.text?.toString()?.trim().orEmpty(),
                note = note.text?.toString()?.trim().orEmpty(),
                times = times.distinct().sorted().toMutableList(),
                days = days,
                color = color,
                active = active.isChecked,
                stock = stock.text?.toString()?.trim()?.toIntOrNull() ?: -1,
                type = medType,
            )
            Store.upsertMed(this, saved)
            Scheduler.schedule(this, saved)
            if (!Scheduler.canExact(this)) {
                android.widget.Toast.makeText(this, R.string.ilac_warn_inexact, android.widget.Toast.LENGTH_LONG).show()
            }
            finish()
        }

        renderTimes()
        renderDays()
        renderColors()
        renderTypes()
        findViewById<MaterialButton>(R.id.save).pressable(0.97f)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putIntArray("times", times.toIntArray())
        outState.putInt("days", days)
        outState.putInt("color", color)
        outState.putString("type", medType)
    }

    private fun snack(res: Int) {
        Snackbar.make(findViewById(R.id.root), res, Snackbar.LENGTH_LONG).show()
    }

    private fun pickTime(editIndex: Int?) {
        val current = editIndex?.let { times[it] } ?: (times.maxOrNull()?.let { (it + 4 * 60) % (24 * 60) } ?: 9 * 60)
        val picker = MaterialTimePicker.Builder()
            .setTimeFormat(if (DateFormat.is24HourFormat(this)) TimeFormat.CLOCK_24H else TimeFormat.CLOCK_12H)
            .setHour(current / 60)
            .setMinute(current % 60)
            .setTitleText(R.string.ilac_pick_time)
            .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
            .build()
        picker.addOnPositiveButtonClickListener {
            val m = picker.hour * 60 + picker.minute
            if (editIndex != null) times[editIndex] = m else times.add(m)
            val unique = times.distinct().sorted()
            times.clear(); times.addAll(unique)
            renderTimes()
        }
        picker.show(supportFragmentManager, "time")
    }

    private fun renderTimes() {
        timesGroup.removeAllViews()
        times.sort()
        times.forEachIndexed { i, m ->
            val chip = LayoutInflater.from(this).inflate(R.layout.ilac_chip_input, timesGroup, false) as Chip
            chip.text = TimeUtil.fmt(m)
            chip.setOnClickListener { pickTime(i) }
            chip.setOnCloseIconClickListener {
                times.removeAt(i)
                renderTimes()
            }
            timesGroup.addView(chip)
        }
    }

    private fun renderDays() {
        daysGroup.removeAllViews()
        val locale = LocaleHelper.locale(this)
        DayOfWeek.values().forEach { d ->
            val chip = LayoutInflater.from(this).inflate(R.layout.ilac_chip_filter, daysGroup, false) as Chip
            chip.text = d.getDisplayName(TextStyle.SHORT, locale)
            chip.isChecked = days and (1 shl (d.value - 1)) != 0
            chip.setOnCheckedChangeListener { _, checked ->
                val bit = 1 shl (d.value - 1)
                days = if (checked) days or bit else days and bit.inv()
            }
            daysGroup.addView(chip)
        }
    }

    private fun renderColors() {
        colorsRow.removeAllViews()
        val size = (32 * resources.displayMetrics.density).toInt()
        val gap = (8 * resources.displayMetrics.density).toInt()
        val stroke = (3 * resources.displayMetrics.density).toInt()
        val outline = com.google.android.material.color.MaterialColors.getColor(
            colorsRow, com.google.android.material.R.attr.colorOnSurface
        )
        Palette.colors.forEachIndexed { i, c ->
            val v = View(this)
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(c)
                if (i == this@EditMedActivity.color) setStroke(stroke, outline)
            }
            v.contentDescription = getString(R.string.ilac_color_n, i + 1)
            v.layoutParams = LinearLayout.LayoutParams(size, size).apply { marginEnd = gap }
            v.setOnClickListener { color = i; renderColors(); renderTypes() }
            colorsRow.addView(v)
        }
    }

    private fun renderTypes() {
        typesRow.removeAllViews()
        val tint = Palette.of(color)
        val glass = com.google.android.material.color.MaterialColors.getColor(typesRow, R.attr.ilac_glassFillStrongColor)
        val stroke = com.google.android.material.color.MaterialColors.getColor(typesRow, R.attr.ilac_glassStrokeColor)
        val onSurface = com.google.android.material.color.MaterialColors.getColor(
            typesRow, com.google.android.material.R.attr.colorOnSurface
        )
        val d = resources.displayMetrics.density
        MedType.keys.forEach { key ->
            val item = LayoutInflater.from(this).inflate(R.layout.ilac_item_type, typesRow, false)
            val selected = key == medType
            item.findViewById<FrameLayout>(R.id.type_circle).background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (selected) tint else glass)
                setStroke((1 * d).toInt().coerceAtLeast(1), if (selected) tint else stroke)
            }
            val icon = item.findViewById<ImageView>(R.id.type_icon)
            icon.setImageResource(MedType.icon(key))
            icon.imageTintList = ColorStateList.valueOf(if (selected) 0xFFFFFFFF.toInt() else onSurface)
            val label = item.findViewById<TextView>(R.id.type_label)
            label.setText(MedType.label(key))
            label.setTextColor(if (selected) tint else onSurface)
            item.contentDescription = getString(MedType.label(key))
            item.pressable(0.9f)
            item.setOnClickListener { medType = key; renderTypes() }
            typesRow.addView(item)
        }
    }

    private fun confirmDelete() {
        val med = existing ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.ilac_delete_title, med.name))
            .setMessage(R.string.ilac_delete_message)
            .setNegativeButton(R.string.ilac_cancel, null)
            .setPositiveButton(R.string.ilac_delete) { _, _ ->
                Scheduler.cancel(this, med.id)
                Store.deleteMed(this, med.id)
                finish()
            }
            .show()
    }
}
