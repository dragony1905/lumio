package com.dragony.alisverislistesi.ui

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.dragony.alisverislistesi.Categories
import com.dragony.alisverislistesi.R
import com.dragony.alisverislistesi.ui.widget.haptic
import com.dragony.alisverislistesi.ui.widget.pressable
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors

/** Cam görünümlü alt paneller (iOS "sheet" benzeri). */
object Sheets {

    class Option(
        val icon: Int,
        val label: String,
        val tileColor: Int,
        val destructive: Boolean = false,
        val action: () -> Unit,
    )

    fun dp(a: Activity, v: Int): Int = (v * a.resources.displayMetrics.density + 0.5f).toInt()

    /** Boş bir panel açar; içeriği [body] içine eklenir. */
    fun open(activity: Activity, title: String?, build: (dialog: BottomSheetDialog, body: LinearLayout) -> Unit): BottomSheetDialog {
        val dialog = BottomSheetDialog(activity)
        val root = LayoutInflater.from(dialog.context).inflate(R.layout.alis_sheet_container, null, false)
        val titleView = root.findViewById<TextView>(R.id.sheet_title)
        if (title.isNullOrBlank()) titleView.visibility = View.GONE else titleView.text = title
        build(dialog, root.findViewById(R.id.sheet_body))
        dialog.setContentView(root)
        dialog.setOnShowListener {
            val sheet = dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
            sheet?.setBackgroundColor(Color.TRANSPARENT)
            dialog.behavior.state = BottomSheetBehavior.STATE_EXPANDED
            dialog.behavior.skipCollapsed = true
        }
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.show()
        return dialog
    }

    /** iOS ayarları gibi gruplu satırlardan oluşan seçenek paneli. */
    fun options(activity: Activity, title: String?, options: List<Option>) {
        open(activity, title) { dialog, body ->
            val card = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.alis_bg_group_single)
                clipToOutline = true
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(activity, 14)
            body.addView(card, lp)
            options.forEachIndexed { i, o ->
                if (i > 0) card.addView(divider(activity, card))
                val row = LayoutInflater.from(activity).inflate(R.layout.alis_item_setting_row, card, false)
                row.findViewById<View>(R.id.tile).backgroundTintList = ColorStateList.valueOf(o.tileColor)
                row.findViewById<ImageView>(R.id.icon).setImageResource(o.icon)
                val t = row.findViewById<TextView>(R.id.title)
                t.text = o.label
                if (o.destructive) t.setTextColor(0xFFFF3B30.toInt())
                row.findViewById<View>(R.id.chevron).visibility = View.GONE
                row.setOnClickListener {
                    row.haptic()
                    dialog.dismiss()
                    o.action()
                }
                card.addView(row)
            }
        }
    }

    fun divider(activity: Activity, parent: View): View = View(activity).apply {
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1)).apply {
            marginStart = dp(activity, 60)
        }
        setBackgroundColor(MaterialColors.getColor(parent, R.attr.alis_glassStrokeColor))
    }

    /** Tek alanlı yazı paneli (liste adı, yeniden adlandırma, içe aktarma). */
    fun textInput(
        activity: Activity,
        title: String,
        hint: String,
        initial: String,
        button: String,
        multiLine: Boolean = false,
        extra: ((LinearLayout) -> Unit)? = null,
        onDone: (String) -> Boolean,
    ) {
        open(activity, title) { dialog, body ->
            val field = EditText(activity, null, 0, R.style.Alis_Field).apply {
                this.hint = hint
                setText(initial)
                setSelection(text.length)
                importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                if (multiLine) {
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                    minLines = 5
                    maxLines = 10
                    gravity = android.view.Gravity.TOP or android.view.Gravity.START
                } else {
                    inputType = android.text.InputType.TYPE_CLASS_TEXT or
                        android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                    maxLines = 1
                    filters = arrayOf<android.text.InputFilter>(android.text.InputFilter.LengthFilter(40))
                }
            }
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.topMargin = dp(activity, 16)
            body.addView(field, lp)
            extra?.invoke(body)
            val btn = MaterialButton(activity, null, com.google.android.material.R.attr.materialButtonStyle).apply {
                text = button
            }
            primaryPill(activity, btn)
            val blp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 52))
            blp.topMargin = dp(activity, 20)
            body.addView(btn, blp)
            btn.setOnClickListener {
                if (onDone(field.text.toString())) dialog.dismiss()
            }
            if (!multiLine) {
                field.setOnEditorActionListener { _, _, _ -> btn.performClick(); true }
            }
            field.requestFocus()
            field.postDelayed({
                (activity.getSystemService(Activity.INPUT_METHOD_SERVICE) as InputMethodManager)
                    .showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
            }, 250)
        }
    }

    /** Kod ile oluşturulan butonları hap şekline getirir. */
    fun primaryPill(activity: Activity, btn: MaterialButton) {
        btn.cornerRadius = dp(activity, 26)
        btn.insetTop = 0
        btn.insetBottom = 0
        btn.elevation = 0f
        btn.stateListAnimator = null
        btn.pressable(0.96f)
    }

    /** Reyon seçme şeritleri (kategori çipleri). */
    fun categoryChips(activity: Activity, row: LinearLayout, selected: String, onPick: (String) -> Unit) {
        row.removeAllViews()
        val onSurface = MaterialColors.getColor(row, com.google.android.material.R.attr.colorOnSurface)
        Categories.order.forEach { key ->
            val chip = LayoutInflater.from(activity).inflate(R.layout.alis_chip_category, row, false)
            val color = Categories.color(key)
            val isSel = key == selected
            chip.backgroundTintList = ColorStateList.valueOf(
                if (isSel) color else MaterialColors.getColor(row, R.attr.alis_glassFillStrongColor)
            )
            chip.findViewById<FrameLayout>(R.id.tile).backgroundTintList =
                ColorStateList.valueOf(if (isSel) 0x33FFFFFF else color)
            chip.findViewById<ImageView>(R.id.icon).setImageResource(Categories.icon(key))
            val label = chip.findViewById<TextView>(R.id.label)
            label.setText(Categories.label(key))
            label.setTextColor(if (isSel) Color.WHITE else onSurface)
            chip.contentDescription = activity.getString(Categories.label(key))
            chip.isSelected = isSel
            chip.pressable()
            chip.setOnClickListener {
                onPick(key)
                categoryChips(activity, row, key, onPick)
            }
            row.addView(chip)
        }
    }
}
