package com.dragony.depremcantasi.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import android.widget.Toast
import com.dragony.depremcantasi.Dates
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.data.Catalog
import com.dragony.depremcantasi.data.Category
import com.dragony.depremcantasi.data.KitItem
import com.dragony.depremcantasi.data.Store
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class EditItemActivity : BaseActivity() {

    companion object {
        const val EXTRA_ID = "id"
    }

    private var existing: KitItem? = null
    private var category = Category.WATER
    private var qty = 1
    private var expiry: LocalDate? = null

    private lateinit var name: TextInputEditText
    private lateinit var qtyText: TextView
    private lateinit var swPacked: GlassSwitch
    private lateinit var swExpiry: GlassSwitch
    private lateinit var btnDate: MaterialButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.deprem_activity_edit_item)

        val id = intent.getLongExtra(EXTRA_ID, -1L)
        existing = if (id >= 0) Store.item(this, id) else null
        existing?.let {
            category = it.category
            qty = it.qty
            expiry = it.expiry
        }
        if (savedInstanceState != null) {
            category = Category.of(savedInstanceState.getString("cat"))
            qty = savedInstanceState.getInt("qty", qty)
            expiry = if (savedInstanceState.containsKey("exp")) LocalDate.ofEpochDay(savedInstanceState.getLong("exp")) else null
        }

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.setTitle(if (existing == null) R.string.deprem_add_item else R.string.deprem_edit_item)
        toolbar.setNavigationOnClickListener { finish() }
        if (existing != null) {
            toolbar.inflateMenu(R.menu.deprem_edit)
            toolbar.setOnMenuItemClickListener {
                if (it.itemId == R.id.action_delete) { confirmDelete(); true } else false
            }
        }

        name = findViewById(R.id.name)
        if (savedInstanceState == null) {
            existing?.let { name.setText(Catalog.displayName(this, it)) }
        }

        val group = findViewById<ChipGroup>(R.id.group_cat)
        Category.values().forEach { c ->
            val chip = LayoutInflater.from(this).inflate(R.layout.deprem_chip_filter, group, false) as Chip
            chip.id = View.generateViewId()
            chip.text = "${c.emoji}  ${Catalog.categoryName(this, c)}"
            chip.isChecked = c == category
            chip.setOnCheckedChangeListener { _, checked -> if (checked) category = c }
            group.addView(chip)
        }

        qtyText = findViewById(R.id.qty)
        val minus = findViewById<MaterialButton>(R.id.btn_minus)
        val plus = findViewById<MaterialButton>(R.id.btn_plus)
        Press.attach(minus, plus)
        minus.setOnClickListener { qty = (qty - 1).coerceAtLeast(1); renderQty() }
        plus.setOnClickListener { qty = (qty + 1).coerceAtMost(999); renderQty() }
        renderQty()

        swPacked = findViewById(R.id.sw_packed)
        swPacked.setChecked(savedInstanceState?.getBoolean("packed") ?: (existing?.packed ?: true))

        swExpiry = findViewById(R.id.sw_expiry)
        btnDate = findViewById(R.id.btn_date)
        Press.attach(btnDate)
        swExpiry.setChecked(expiry != null)
        swExpiry.onChange = { on ->
            if (on) pickDate() else expiry = null
            renderDate()
        }
        btnDate.setOnClickListener { pickDate() }
        renderDate()

        val save = findViewById<MaterialButton>(R.id.btn_save)
        Press.attach(save)
        save.setOnClickListener { save() }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("cat", category.name)
        outState.putInt("qty", qty)
        outState.putBoolean("packed", swPacked.isChecked)
        expiry?.let { outState.putLong("exp", it.toEpochDay()) }
    }

    private fun renderQty() {
        qtyText.text = qty.toString()
    }

    private fun renderDate() {
        val d = expiry
        btnDate.visibility = if (swExpiry.isChecked) View.VISIBLE else View.GONE
        btnDate.text = if (d == null) getString(R.string.deprem_pick_date) else getString(R.string.deprem_expiry_on, Dates.fmt(this, d))
    }

    private fun pickDate() {
        val start = expiry ?: Dates.today().plusMonths(6)
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.deprem_field_expiry)
            .setSelection(start.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
            .build()
        picker.addOnPositiveButtonClickListener { ms ->
            expiry = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
            swExpiry.setChecked(true, true)
            renderDate()
        }
        picker.addOnNegativeButtonClickListener {
            if (expiry == null) swExpiry.setChecked(false, true)
            renderDate()
        }
        picker.addOnCancelListener {
            if (expiry == null) swExpiry.setChecked(false, true)
            renderDate()
        }
        picker.show(supportFragmentManager, "date")
    }

    private fun save() {
        val typed = name.text?.toString()?.trim().orEmpty()
        val old = existing
        if (typed.isEmpty()) {
            Toast.makeText(this, R.string.deprem_name_required, Toast.LENGTH_SHORT).show()
            return
        }
        // Hazır listedeki eşyanın adı değişmediyse dil değişince çevrilebilsin diye boş bırak
        val defaultName = old?.key?.let { Catalog.find(it)?.let { d -> getString(d.nameRes) } }
        val storedName = if (defaultName != null && typed == defaultName) "" else typed
        val item = KitItem(
            id = old?.id ?: Store.newId(this),
            key = old?.key,
            name = storedName,
            category = category,
            qty = qty,
            packed = swPacked.isChecked,
            expiry = if (swExpiry.isChecked) expiry else null,
        )
        Store.upsert(this, item)
        finish()
    }

    private fun confirmDelete() {
        val item = existing ?: return
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.deprem_delete_item_q, Catalog.displayName(this, item)))
            .setNegativeButton(R.string.deprem_cancel, null)
            .setPositiveButton(R.string.deprem_delete) { _, _ ->
                Store.delete(this, item.id)
                finish()
            }
            .show()
    }
}
