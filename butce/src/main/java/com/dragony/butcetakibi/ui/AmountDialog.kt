package com.dragony.butcetakibi.ui

import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.data.Category
import com.dragony.butcetakibi.R
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton

/**
 * Glass bottom sheet with one big amount field. Used for the total budget, category limits and
 * monthly items (then [day] shows a day-of-month stepper).
 */
object AmountDialog {

    /**
     * [onSave] gets the amount (> 0) and the chosen day (or null when [day] was null).
     * [removeLabel] shows a red text button that calls [onRemove].
     */
    fun show(
        activity: AppCompatActivity,
        title: String,
        subtitle: String? = null,
        category: Category? = null,
        initial: Double = 0.0,
        day: Int? = null,
        removeLabel: String? = null,
        onRemove: (() -> Unit)? = null,
        onSave: (Double, Int?) -> Unit,
    ) {
        val dialog = BottomSheetDialog(activity)
        val v = LayoutInflater.from(dialog.context).inflate(R.layout.butce_dialog_amount, null, false)
        dialog.setContentView(v)

        v.findViewById<TextView>(R.id.am_title).text = title
        v.findViewById<TextView>(R.id.am_subtitle).apply {
            text = subtitle
            isVisible = !subtitle.isNullOrBlank()
        }
        val badge = v.findViewById<TextView>(R.id.am_badge)
        if (category != null) {
            badge.isVisible = true
            categoryBadge(badge, category)
        }
        v.findViewById<TextView>(R.id.am_currency).text = Money.symbol(activity)
        val et = v.findViewById<EditText>(R.id.am_amount)
        val err = v.findViewById<View>(R.id.am_error)
        if (initial > 0) et.setText(Money.plain(activity, initial))
        et.setSelection(et.text.length)
        et.doAfterTextChanged { err.isVisible = false }

        var chosenDay = day
        val dayRow = v.findViewById<View>(R.id.am_day_row)
        val dayText = v.findViewById<TextView>(R.id.am_day)
        if (day != null) {
            dayRow.isVisible = true
            fun showDay() { dayText.text = chosenDay.toString() }
            showDay()
            v.findViewById<MaterialButton>(R.id.am_day_minus).apply {
                setOnClickListener { chosenDay = if ((chosenDay ?: 1) <= 1) 31 else (chosenDay ?: 1) - 1; showDay() }
                pressable(0.9f)
            }
            v.findViewById<MaterialButton>(R.id.am_day_plus).apply {
                setOnClickListener { chosenDay = if ((chosenDay ?: 1) >= 31) 1 else (chosenDay ?: 1) + 1; showDay() }
                pressable(0.9f)
            }
        }

        val save = v.findViewById<MaterialButton>(R.id.am_save)
        fun trySave() {
            val amount = Money.parse(et.text?.toString().orEmpty())
            if (amount == null || amount <= 0.0) {
                err.isVisible = true
                return
            }
            dialog.dismiss()
            onSave(amount, chosenDay)
        }
        save.setOnClickListener { trySave() }
        save.pressable()
        et.setOnEditorActionListener { _, _, _ -> trySave(); true }

        v.findViewById<MaterialButton>(R.id.am_remove).apply {
            if (removeLabel != null && onRemove != null) {
                isVisible = true
                text = removeLabel
                setOnClickListener {
                    dialog.dismiss()
                    onRemove()
                }
                pressable()
            }
        }
        v.findViewById<MaterialButton>(R.id.am_cancel).apply {
            setOnClickListener { dialog.dismiss() }
            pressable()
        }

        dialog.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        )
        dialog.behavior.skipCollapsed = true
        dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
        dialog.setOnShowListener { et.requestFocus() }
        dialog.show()
    }
}
