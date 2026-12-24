package com.dragony.butcetakibi.ui

import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.dragony.butcetakibi.Dates
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.Category
import com.dragony.butcetakibi.data.Recurring
import com.dragony.butcetakibi.data.Store
import com.dragony.butcetakibi.data.Transaction
import com.dragony.butcetakibi.data.TxType
import com.dragony.butcetakibi.notify.BudgetAlerts
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Add or edit one income / expense. No "tx_id" extra (or 0) = new. */
class EditTransactionActivity : ThemedActivity() {

    companion object {
        const val EXTRA_TX = "tx_id"
        const val EXTRA_TYPE = "tx_type"
        const val EXTRA_DATE = "tx_date"
        private const val KEY_TYPE = "type"
        private const val KEY_CATEGORY = "category"
        private const val KEY_DATE = "date"
        private const val KEY_REPEAT = "repeat"
    }

    private var existing: Transaction? = null
    private var existingRec: Recurring? = null
    private var type = TxType.EXPENSE
    private var category = Category.defaultFor(TxType.EXPENSE)
    private var date: LocalDate = Dates.today()

    private lateinit var toolbar: MaterialToolbar
    private lateinit var etAmount: EditText
    private lateinit var amountError: TextView
    private lateinit var etNote: TextInputEditText
    private lateinit var swRepeat: GlassSwitch
    private lateinit var grid: GridLayout
    private lateinit var segment: GlassSegmentedControl
    private val tiles = LinkedHashMap<Category, View>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.butce_activity_edit_transaction)

        val id = intent.getLongExtra(EXTRA_TX, 0L)
        existing = if (id > 0) Store.transaction(this, id) else null
        val ex = existing
        existingRec = ex?.takeIf { it.recurringId > 0 }?.let { Store.recurringItem(this, it.recurringId) }

        toolbar = findViewById(R.id.toolbar)
        etAmount = findViewById(R.id.ed_amount)
        amountError = findViewById(R.id.ed_amount_error)
        etNote = findViewById(R.id.ed_note)
        swRepeat = findViewById(R.id.ed_repeat)
        grid = findViewById(R.id.ed_categories)
        segment = findViewById(R.id.ed_type)

        applyEdgeToEdge(this, findViewById(R.id.app_bar), null)
        val bottomBar = findViewById<View>(R.id.bottom_bar)
        val barPad = bottomBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(bottomBar) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()).bottom
            v.updatePadding(bottom = barPad + b)
            insets
        }

        // Starting values
        if (ex != null) {
            type = ex.type
            category = ex.category
            date = ex.date
        } else {
            type = TxType.of(intent.getStringExtra(EXTRA_TYPE))
            category = Category.defaultFor(type)
            val d = intent.getLongExtra(EXTRA_DATE, Long.MIN_VALUE)
            if (d != Long.MIN_VALUE) date = LocalDate.ofEpochDay(d)
        }
        if (savedInstanceState != null) {
            type = TxType.of(savedInstanceState.getString(KEY_TYPE))
            category = Category.of(savedInstanceState.getString(KEY_CATEGORY)).let {
                if (it.type == type) it else Category.defaultFor(type)
            }
            date = LocalDate.ofEpochDay(savedInstanceState.getLong(KEY_DATE, date.toEpochDay()))
            swRepeat.isChecked = savedInstanceState.getBoolean(KEY_REPEAT, existingRec != null)
        } else {
            swRepeat.isChecked = existingRec != null
            if (ex != null) {
                etAmount.setText(Money.plain(this, ex.amount))
                etNote.setText(ex.note)
            }
        }

        // Toolbar
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.inflateMenu(R.menu.butce_edit_tx)
        toolbar.menu.findItem(R.id.action_delete)?.isVisible = ex != null
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_delete) {
                confirmDelete(); true
            } else false
        }

        findViewById<TextView>(R.id.ed_currency).text = Money.symbol(this)
        etAmount.doAfterTextChanged { amountError.isVisible = false }
        etAmount.setOnEditorActionListener { _, _, _ -> save(); true }

        segment.setSegments(listOf(getString(R.string.butce_type_expense), getString(R.string.butce_type_income)))
        segment.setSelectedIndex(if (type == TxType.INCOME) 1 else 0, false)
        segment.setOnSegmentSelectedListener { i ->
            val t = if (i == 1) TxType.INCOME else TxType.EXPENSE
            if (t != type) {
                type = t
                category = Category.defaultFor(t)
                buildGrid()
                updateTexts()
            }
        }

        buildGrid()
        showDate()
        updateTexts()

        findViewById<View>(R.id.ed_date_row).apply {
            setOnClickListener { pickDate() }
            pressable(0.98f)
        }
        findViewById<View>(R.id.ed_today).apply {
            setOnClickListener { date = Dates.today(); showDate() }
            pressable(0.94f)
        }
        findViewById<View>(R.id.ed_yesterday).apply {
            setOnClickListener { date = Dates.today().minusDays(1); showDate() }
            pressable(0.94f)
        }
        findViewById<View>(R.id.ed_repeat_row).apply {
            setOnClickListener { swRepeat.toggle() }
            pressable(0.98f)
        }
        findViewById<View>(R.id.ed_save).apply {
            setOnClickListener { save() }
            pressable()
        }

        // New entry: jump straight into the amount with the keyboard open
        if (ex == null && savedInstanceState == null) {
            etAmount.requestFocus()
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TYPE, type.name)
        outState.putString(KEY_CATEGORY, category.name)
        outState.putLong(KEY_DATE, date.toEpochDay())
        outState.putBoolean(KEY_REPEAT, swRepeat.isChecked)
    }

    // ---------- Texts ----------

    private fun updateTexts() {
        toolbar.title = getString(
            when {
                existing != null -> R.string.butce_ed_title_edit
                type == TxType.INCOME -> R.string.butce_ed_title_new_income
                else -> R.string.butce_ed_title_new_expense
            }
        )
        findViewById<TextView>(R.id.ed_amount_label).setText(
            if (type == TxType.INCOME) R.string.butce_ed_amount_income else R.string.butce_ed_amount
        )
        val day = (existingRec?.dayOfMonth ?: date.dayOfMonth)
        findViewById<TextView>(R.id.ed_repeat_sub).text = getString(R.string.butce_ed_repeat_sub, day)
    }

    // ---------- Category grid ----------

    private fun buildGrid() {
        grid.removeAllViews()
        tiles.clear()
        val cats = Category.of(type)
        for (c in cats) {
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(2), dp(8), dp(2), dp(8))
                isClickable = true
                isFocusable = true
                contentDescription = getString(c.labelRes)
            }
            val emoji = TextView(this).apply {
                gravity = Gravity.CENTER
                text = c.emoji
                textSize = 22f
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                background = ContextCompat.getDrawable(context, R.drawable.butce_bg_circle)?.mutate()?.also {
                    it.setTint(ColorUtils.setAlphaComponent(c.color, 56))
                }
            }
            tile.addView(emoji, LinearLayout.LayoutParams(dp(48), dp(48)))
            val label = TextView(this).apply {
                gravity = Gravity.CENTER
                text = getString(c.labelRes)
                textSize = 11.5f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                typeface = inter(InterWeight.MEDIUM)
                setTextColor(attrColor(com.google.android.material.R.attr.colorOnSurface))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            tile.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(6)
            })
            tile.setOnClickListener { selectCategory(c) }
            tile.pressable(0.92f)
            val lp = GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED),
                GridLayout.spec(GridLayout.UNDEFINED, 1f),
            ).apply {
                width = 0
                setMargins(dp(2), dp(2), dp(2), dp(2))
            }
            grid.addView(tile, lp)
            tiles[c] = tile
        }
        selectCategory(category)
    }

    private fun selectCategory(c: Category) {
        category = c
        val brand = attrColor(R.attr.butce_brandColor)
        tiles.forEach { (k, v) ->
            val sel = k == c
            v.background = if (sel) Glass.shape(
                this,
                fill = ColorUtils.setAlphaComponent(brand, 36),
                stroke = ColorUtils.setAlphaComponent(brand, 140),
                radiusPx = dp(18).toFloat(),
            ) else null
            v.isSelected = sel
        }
    }

    // ---------- Date ----------

    private fun showDate() {
        val rel = when (Dates.daysUntil(date)) {
            0L -> getString(R.string.butce_rel_today) + " · "
            -1L -> getString(R.string.butce_rel_yesterday) + " · "
            else -> ""
        }
        findViewById<TextView>(R.id.ed_date_text).text = rel + Dates.long(this, date)
        updateTexts()
    }

    private fun pickDate() {
        if (supportFragmentManager.isStateSaved) return
        if (supportFragmentManager.findFragmentByTag("date") != null) return
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.butce_ed_date)
            .setSelection(date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .build()
        picker.addOnPositiveButtonClickListener { ms ->
            date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
            showDate()
        }
        picker.show(supportFragmentManager, "date")
    }

    // ---------- Save / delete ----------

    private fun save() {
        val amount = Money.parse(etAmount.text?.toString().orEmpty())
        if (amount == null || amount <= 0.0) {
            amountError.isVisible = true
            etAmount.requestFocus()
            return
        }
        val note = etNote.text?.toString()?.trim().orEmpty()
        val ex = existing
        val oldRec = existingRec
        var recId = ex?.recurringId ?: 0L

        if (swRepeat.isChecked) {
            recId = if (oldRec != null) {
                // Keep its schedule, update what it adds from now on
                Store.upsertRecurring(this, oldRec.copy(type = type, amount = amount, category = category, note = note)).id
            } else {
                Store.upsertRecurring(
                    this,
                    Recurring(
                        type = type,
                        amount = amount,
                        category = category,
                        dayOfMonth = date.dayOfMonth,
                        note = note,
                        nextDate = Recurring.advance(date, date.dayOfMonth),
                    ),
                ).id
            }
        } else if (oldRec != null) {
            // Stop repeating; past entries stay
            Store.deleteRecurring(this, oldRec.id)
            recId = 0L
        }

        val tx = ex?.copy(type = type, amount = amount, category = category, date = date, note = note, recurringId = recId)
            ?: Transaction(type = type, amount = amount, category = category, date = date, note = note, recurringId = recId)
        Store.upsert(this, tx)

        val alert = if (type == TxType.EXPENSE) BudgetAlerts.check(this).firstOrNull() else null
        if (alert != null) {
            Toast.makeText(this, "${alert.title}\n${alert.text}", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, R.string.butce_b_saved, Toast.LENGTH_SHORT).show()
        }
        // Show the period of the saved entry when coming back
        PeriodState.set(com.dragony.butcetakibi.Calc.offsetOf(this, date))
        finish()
    }

    private fun confirmDelete() {
        val tx = existing ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.butce_tx_delete_title)
            .setMessage(getString(R.string.butce_tx_delete_message, tx.note.ifBlank { getString(tx.category.labelRes) }, Money.format(this, tx.amount)))
            .setPositiveButton(R.string.butce_b_delete) { _, _ ->
                Store.delete(this, tx.id)
                Toast.makeText(this, R.string.butce_tx_deleted, Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton(R.string.butce_b_cancel, null)
            .show()
    }
}
