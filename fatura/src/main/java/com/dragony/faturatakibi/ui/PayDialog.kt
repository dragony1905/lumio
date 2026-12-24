package com.dragony.faturatakibi.ui

import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.NotificationManagerCompat
import androidx.core.widget.doAfterTextChanged
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.alarm.Notifier
import com.dragony.faturatakibi.data.Store
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.MaterialDatePicker
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** "Öde" alt penceresi: tutar ve ödeme tarihi seçilip fatura ödendi olarak işaretlenir. */
object PayDialog {

    fun show(activity: AppCompatActivity, billId: Long, onDone: () -> Unit) {
        val bill = Store.bill(activity, billId)
        if (bill == null || !bill.active) {
            Toast.makeText(activity, R.string.fatura_b_bill_missing, Toast.LENGTH_SHORT).show()
            onDone()
            return
        }

        val dialog = BottomSheetDialog(activity)
        val v = LayoutInflater.from(dialog.context).inflate(R.layout.fatura_dialog_pay, null, false)
        dialog.setContentView(v)

        val badge = v.findViewById<TextView>(R.id.pay_badge)
        val title = v.findViewById<TextView>(R.id.pay_title)
        val due = v.findViewById<TextView>(R.id.pay_due)
        val tilAmount = v.findViewById<TextInputLayout>(R.id.til_pay_amount)
        val etAmount = v.findViewById<TextInputEditText>(R.id.et_pay_amount)
        val tilDate = v.findViewById<TextInputLayout>(R.id.til_pay_date)
        val etDate = v.findViewById<TextInputEditText>(R.id.et_pay_date)
        val autoNote = v.findViewById<View>(R.id.pay_autopay_note)
        val btnConfirm = v.findViewById<MaterialButton>(R.id.btn_pay_confirm)
        val btnCancel = v.findViewById<MaterialButton>(R.id.btn_pay_cancel)

        categoryBadge(badge, bill.category)
        title.text = bill.name
        due.text = activity.getString(
            R.string.fatura_b_pay_due, Dates.short(activity, bill.nextDue), Dates.relative(activity, bill.nextDue)
        )
        due.setTextColor(dueColor(activity, Dates.daysUntil(bill.nextDue)))
        autoNote.visibility = if (bill.autopay) View.VISIBLE else View.GONE

        tilAmount.prefixText = Money.symbol(activity)
        etAmount.setText(Money.plain(activity, bill.amount))
        etAmount.doAfterTextChanged { tilAmount.error = null }

        var paidOn: LocalDate = Dates.today()
        fun showDate() {
            etDate.setText(Dates.long(activity, paidOn))
        }
        showDate()

        val openPicker = View.OnClickListener {
            if (activity.supportFragmentManager.isStateSaved) return@OnClickListener
            val picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.fatura_b_pay_date)
                .setSelection(paidOn.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
                .setCalendarConstraints(
                    CalendarConstraints.Builder()
                        .setValidator(DateValidatorPointBackward.now())
                        .build()
                )
                .build()
            picker.addOnPositiveButtonClickListener { ms ->
                paidOn = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                showDate()
            }
            picker.show(activity.supportFragmentManager, "pay_date")
        }
        etDate.setOnClickListener(openPicker)
        tilDate.setStartIconOnClickListener(openPicker)

        btnCancel.setOnClickListener { dialog.dismiss() }
        btnCancel.pressable()
        btnConfirm.pressable()
        btnConfirm.setOnClickListener {
            val amount = Money.parse(etAmount.text?.toString().orEmpty())
            if (amount == null || amount <= 0.0) {
                tilAmount.error = activity.getString(R.string.fatura_b_err_amount)
                return@setOnClickListener
            }
            val payment = Store.markPaid(activity, bill.id, amount, paidOn)
            if (payment == null) {
                Toast.makeText(activity, R.string.fatura_b_pay_failed, Toast.LENGTH_SHORT).show()
            } else {
                NotificationManagerCompat.from(activity).cancel(Notifier.idFor(bill.id))
                val updated = Store.bill(activity, bill.id)
                val msg = if (updated == null || !updated.active) {
                    activity.getString(R.string.fatura_b_pay_saved_archived)
                } else {
                    activity.getString(R.string.fatura_b_pay_saved_next, Dates.short(activity, updated.nextDue))
                }
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            }
            dialog.dismiss()
            onDone()
        }

        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.show()
    }
}
