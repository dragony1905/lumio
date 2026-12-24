package com.dragony.faturatakibi.ui

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.alarm.Notifier
import com.dragony.faturatakibi.data.Bill
import com.dragony.faturatakibi.data.Category
import com.dragony.faturatakibi.data.Kind
import com.dragony.faturatakibi.data.Period
import com.dragony.faturatakibi.data.Store
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** Fatura / abonelik ekleme ve düzenleme. "bill_id" yoksa ya da 0 ise yeni kayıt. */
class EditBillActivity : ThemedActivity() {

    companion object {
        const val EXTRA_BILL_ID = "bill_id"
        private const val KEY_CATEGORY = "category"
        private const val KEY_PERIOD = "period"
        private const val KEY_DUE = "due"
        private const val KEY_REMIND = "remind"
        private const val KEY_AUTOPAY = "autopay"
        private val REMIND_OPTIONS = listOf(0, 1, 2, 3, 5, 7)
    }

    private var existing: Bill? = null
    private var category: Category = Category.ELECTRICITY
    private var period: Period = Period.MONTHLY
    private var due: LocalDate = Dates.today().plusDays(7)
    private var remind: Int = 2

    private lateinit var toolbar: MaterialToolbar
    private lateinit var tilName: TextInputLayout
    private lateinit var etName: TextInputEditText
    private lateinit var tilAmount: TextInputLayout
    private lateinit var etAmount: TextInputEditText
    private lateinit var etDue: TextInputEditText
    private lateinit var tilDue: TextInputLayout
    private lateinit var swAutopay: GlassSwitch
    private lateinit var etNote: TextInputEditText
    private lateinit var heroBadge: TextView
    private lateinit var heroName: TextView
    private lateinit var heroMeta: TextView

    private val categoryChips = LinkedHashMap<Category, Chip>()
    private val periodChips = LinkedHashMap<Period, Chip>()
    private val remindChips = LinkedHashMap<Int, Chip>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.fatura_activity_edit_bill)

        val id = intent.getLongExtra(EXTRA_BILL_ID, 0L)
        existing = if (id > 0) Store.bill(this, id) else null
        val ex = existing

        toolbar = findViewById(R.id.toolbar)
        tilName = findViewById(R.id.til_name)
        etName = findViewById(R.id.et_name)
        tilAmount = findViewById(R.id.til_amount)
        etAmount = findViewById(R.id.et_amount)
        tilDue = findViewById(R.id.til_due)
        etDue = findViewById(R.id.et_due)
        swAutopay = findViewById(R.id.sw_autopay)
        etNote = findViewById(R.id.et_note)
        heroBadge = findViewById(R.id.edit_badge)
        heroName = findViewById(R.id.edit_hero_name)
        heroMeta = findViewById(R.id.edit_hero_meta)

        // Kenardan kenara: üst çubuk durum çubuğunun altına, kaydet butonu klavyenin / gezinme çubuğunun üstüne
        applyEdgeToEdge(this, findViewById(R.id.app_bar), null)
        val bottomBar = findViewById<View>(R.id.bottom_bar)
        val barPad = bottomBar.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(bottomBar) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.ime()).bottom
            v.updatePadding(bottom = barPad + b)
            insets
        }

        // Toolbar
        toolbar.title = getString(if (ex == null) R.string.fatura_b_edit_new_title else R.string.fatura_b_edit_title)
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.inflateMenu(R.menu.fatura_edit)
        toolbar.menu.findItem(R.id.action_delete)?.isVisible = ex != null
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_delete) {
                confirmDelete()
                true
            } else {
                false
            }
        }

        // Başlangıç değerleri
        if (ex != null) {
            category = ex.category
            period = ex.period
            due = ex.nextDue
            remind = ex.remindDays
        }
        if (savedInstanceState != null) {
            category = Category.of(savedInstanceState.getString(KEY_CATEGORY))
            period = Period.of(savedInstanceState.getString(KEY_PERIOD))
            due = LocalDate.ofEpochDay(savedInstanceState.getLong(KEY_DUE, due.toEpochDay()))
            remind = savedInstanceState.getInt(KEY_REMIND, remind)
            // GlassSwitch is a plain View: keep its state here instead of relying on view state
            swAutopay.isChecked = savedInstanceState.getBoolean(KEY_AUTOPAY, ex?.autopay ?: false)
        } else if (ex != null) {
            etName.setText(ex.name)
            etAmount.setText(Money.plain(this, ex.amount))
            swAutopay.isChecked = ex.autopay
            etNote.setText(ex.note)
        }

        tilAmount.prefixText = Money.symbol(this)

        buildChips()
        selectCategory(category, autofill = false)
        selectPeriod(period)
        selectRemind(remind)
        showDue()
        updateHero()

        etName.doAfterTextChanged {
            tilName.error = null
            updateHero()
        }
        etAmount.doAfterTextChanged { tilAmount.error = null }

        val openPicker = View.OnClickListener { pickDue() }
        etDue.setOnClickListener(openPicker)
        tilDue.setStartIconOnClickListener(openPicker)

        findViewById<View>(R.id.card_autopay).apply {
            setOnClickListener { swAutopay.isChecked = !swAutopay.isChecked }
            pressable(0.98f)
        }
        findViewById<View>(R.id.btn_save).apply {
            setOnClickListener { save() }
            pressable()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_CATEGORY, category.name)
        outState.putString(KEY_PERIOD, period.name)
        outState.putLong(KEY_DUE, due.toEpochDay())
        outState.putInt(KEY_REMIND, remind)
        outState.putBoolean(KEY_AUTOPAY, swAutopay.isChecked)
    }

    // ---------- Seçim çipleri ----------

    private fun newChip(group: ChipGroup, label: String, onClick: () -> Unit): Chip {
        val chip = layoutInflater.inflate(R.layout.fatura_chip_choice, group, false) as Chip
        chip.id = View.generateViewId()
        chip.text = label
        chip.isCheckable = true
        chip.setOnClickListener { onClick() }
        chip.pressable(0.94f)
        group.addView(chip)
        return chip
    }

    private fun buildChips() {
        val billGroup = findViewById<ChipGroup>(R.id.cg_bill_cats)
        val subGroup = findViewById<ChipGroup>(R.id.cg_sub_cats)
        for (c in Category.values()) {
            val group = if (c.kind == Kind.SUBSCRIPTION) subGroup else billGroup
            categoryChips[c] = newChip(group, "${c.emoji}  ${getString(c.labelRes)}") {
                selectCategory(c, autofill = true)
            }
        }

        val periodGroup = findViewById<ChipGroup>(R.id.cg_period)
        for (p in Period.values()) {
            periodChips[p] = newChip(periodGroup, getString(p.labelRes)) { selectPeriod(p) }
        }

        val remindGroup = findViewById<ChipGroup>(R.id.cg_remind)
        for (d in REMIND_OPTIONS) {
            val label = if (d == 0) getString(R.string.fatura_b_remind_same_day)
            else resources.getQuantityString(R.plurals.fatura_b_remind_days, d, d)
            remindChips[d] = newChip(remindGroup, label) { selectRemind(d) }
        }
        // Eski bir kayıtta listede olmayan bir gün sayısı varsa onu da göster
        if (remind !in REMIND_OPTIONS) {
            val d = remind
            remindChips[d] = newChip(remindGroup, resources.getQuantityString(R.plurals.fatura_b_remind_days, d, d)) {
                selectRemind(d)
            }
        }
    }

    private fun selectCategory(c: Category, autofill: Boolean) {
        val previous = category
        category = c
        categoryChips.forEach { (k, chip) -> chip.isChecked = k == c }
        if (autofill) {
            val current = etName.text?.toString()?.trim().orEmpty()
            // Ad boşsa ya da önceki kategorinin adıysa, yeni kategorinin adını yaz
            if (current.isEmpty() || current == getString(previous.labelRes)) {
                val label = getString(c.labelRes)
                etName.setText(label)
                etName.setSelection(label.length)
            }
        }
        updateHero()
    }

    private fun selectPeriod(p: Period) {
        period = p
        periodChips.forEach { (k, chip) -> chip.isChecked = k == p }
        updateHero()
    }

    private fun selectRemind(d: Int) {
        remind = d
        remindChips.forEach { (k, chip) -> chip.isChecked = k == d }
    }

    // ---------- Tarih ----------

    private fun showDue() {
        etDue.setText(Dates.long(this, due))
        tilDue.helperText = Dates.relative(this, due)
    }

    private fun pickDue() {
        if (supportFragmentManager.isStateSaved) return
        if (supportFragmentManager.findFragmentByTag("due") != null) return
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.fatura_b_field_due)
            .setSelection(due.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            .build()
        picker.addOnPositiveButtonClickListener { ms ->
            due = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
            showDue()
        }
        picker.show(supportFragmentManager, "due")
    }

    // ---------- Önizleme ----------

    private fun updateHero() {
        if (!::heroBadge.isInitialized) return
        categoryBadge(heroBadge, category)
        val name = etName.text?.toString()?.trim().orEmpty()
        heroName.text = name.ifEmpty { getString(category.labelRes) }
        heroMeta.text = getString(category.labelRes) + " · " + getString(period.labelRes)
    }

    // ---------- Kaydet / sil ----------

    private fun save() {
        val name = etName.text?.toString()?.trim().orEmpty()
        val amount = Money.parse(etAmount.text?.toString().orEmpty())
        var ok = true
        if (name.isEmpty()) {
            tilName.error = getString(R.string.fatura_b_err_name)
            ok = false
        }
        if (amount == null || amount <= 0.0) {
            tilAmount.error = getString(R.string.fatura_b_err_amount)
            ok = false
        }
        if (!ok || amount == null) return

        val note = etNote.text?.toString()?.trim().orEmpty()
        val autopay = swAutopay.isChecked
        val base = existing
        val bill = if (base != null) {
            base.copy(
                name = name,
                amount = amount,
                category = category,
                period = period,
                nextDue = due,
                dayOfMonth = due.dayOfMonth,
                remindDays = remind,
                autopay = autopay,
                note = note,
            )
        } else {
            Bill(
                name = name,
                amount = amount,
                category = category,
                period = period,
                nextDue = due,
                dayOfMonth = due.dayOfMonth,
                remindDays = remind,
                autopay = autopay,
                note = note,
            )
        }
        Store.upsert(this, bill)
        Toast.makeText(this, R.string.fatura_b_saved, Toast.LENGTH_SHORT).show()
        finish()
    }

    private fun confirmDelete() {
        val bill = existing ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.fatura_b_delete_title, bill.name))
            .setMessage(R.string.fatura_b_delete_message)
            .setPositiveButton(R.string.fatura_b_delete) { _, _ ->
                Store.delete(this, bill.id)
                NotificationManagerCompat.from(this).cancel(Notifier.idFor(bill.id))
                Toast.makeText(this, R.string.fatura_b_deleted, Toast.LENGTH_SHORT).show()
                finish()
            }
            .setNegativeButton(R.string.fatura_b_cancel, null)
            .show()
    }
}
