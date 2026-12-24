package com.dragony.sutakibi.ui

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import com.dragony.sutakibi.R
import com.dragony.sutakibi.data.SuSettings
import com.dragony.sutakibi.data.SuUnits
import com.google.android.material.color.MaterialColors

/**
 * A floating glass card that asks for an amount in the current unit. Used for a custom drink
 * and for changing a glass size. The views use the activity's theme, so they get the app's colors.
 */
object AmountDialog {

    fun show(
        activity: Activity,
        title: String,
        initialMl: Int?,
        confirmLabel: String,
        onDone: (Int) -> Unit,
    ) {
        val ctx = activity
        val unit = SuSettings.unit(ctx)
        val dialog = Dialog(activity, R.style.Su_Dialog)

        val card = ctx.vertical {
            background = solidCard(activity)
            setPadding(ctx.dp(22), ctx.dp(22), ctx.dp(22), ctx.dp(18))
        }
        card.addView(ctx.label(R.style.Su_Text_Title, title), lp(MATCH, WRAP))

        val field = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            imeOptions = EditorInfo.IME_ACTION_DONE
            typeface = ctx.interFont(R.font.inter_bold)
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(ctx.attrColor(R.attr.su_textPrimary, Color.BLACK))
            setHintTextColor(ctx.attrColor(R.attr.su_textMuted, Color.GRAY))
            hint = ctx.getString(R.string.su_amount_hint)
            background = SuGlass.trackPill(ctx, 20f)
            setPadding(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14))
            isSingleLine = true
            if (initialMl != null) {
                setText(SuUnits.plain(initialMl, unit))
                setSelection(text.length)
            }
        }
        val fieldRow = ctx.horizontal {
            addView(field, lp(0, WRAP) { weight = 1f })
            addView(ctx.label(R.style.Su_Text_Title, SuUnits.label(unit)).apply {
                setTextColor(ctx.attrColor(R.attr.su_textMuted, Color.GRAY))
            }, lp(WRAP, WRAP) { marginStart = ctx.dp(12) })
        }
        card.addView(fieldRow, lp(MATCH, WRAP) { topMargin = ctx.dp(16) })

        // Quick fills with the saved glass sizes
        val chips = ctx.horizontal { gravity = Gravity.CENTER }
        SuSettings.glasses(ctx).forEachIndexed { i, ml ->
            chips.addView(
                ctx.pill(SuUnits.format(ml, unit), primary = false) {
                    field.setText(SuUnits.plain(ml, unit))
                    field.setSelection(field.text.length)
                }.apply { setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(6)) },
                lp(0, WRAP) {
                    weight = 1f
                    if (i > 0) marginStart = ctx.dp(6)
                },
            )
        }
        card.addView(chips, lp(MATCH, WRAP) { topMargin = ctx.dp(12) })

        val error = ctx.label(R.style.Su_Text_Caption).apply {
            setTextColor(0xFFE11D48.toInt())
            visibility = android.view.View.GONE
        }
        card.addView(error, lp(MATCH, WRAP) { topMargin = ctx.dp(8) })

        fun submit() {
            val ml = SuUnits.parse(field.text.toString(), unit)
            if (ml == null || ml < SuSettings.GLASS_MIN || ml > SuSettings.GLASS_MAX) {
                error.text = ctx.getString(
                    R.string.su_invalid_amount,
                    SuUnits.format(SuSettings.GLASS_MIN, unit),
                    SuUnits.format(SuSettings.GLASS_MAX, unit),
                )
                error.visibility = android.view.View.VISIBLE
                field.performHapticFeedback(android.view.HapticFeedbackConstants.REJECT)
                return
            }
            dialog.dismiss()
            onDone(ml)
        }

        field.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                submit()
                true
            } else {
                false
            }
        }

        val buttons = ctx.horizontal {
            addView(ctx.pill(ctx.getString(R.string.su_cancel), primary = false) { dialog.dismiss() },
                lp(0, ctx.dp(46)) { weight = 1f })
            addView(ctx.pill(confirmLabel, primary = true) { submit() },
                lp(0, ctx.dp(46)) {
                    weight = 1f
                    marginStart = ctx.dp(10)
                })
        }
        card.addView(buttons, lp(MATCH, WRAP) { topMargin = ctx.dp(14) })

        dialog.setContentView(card)
        dialog.window?.let { w ->
            val screen = ctx.resources.displayMetrics.widthPixels
            w.setLayout(minOf(screen - ctx.dp(40), ctx.dp(380)), ViewGroup.LayoutParams.WRAP_CONTENT)
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        dialog.setCanceledOnTouchOutside(true)
        dialog.show()
        field.requestFocus()
    }

    /** An opaque glass card: the dimmed screen behind a dialog would make a see-through one hard to read. */
    private fun solidCard(activity: Activity): Drawable {
        val ctx = activity
        val r = ctx.dpf(28f)
        val surface = MaterialColors.getColor(ctx, com.google.android.material.R.attr.colorSurface, Color.WHITE)
        val base = GradientDrawable().apply {
            cornerRadius = r
            setColor(surface)
            setStroke(ctx.dp(1), ctx.attrColor(R.attr.su_glassStroke, Color.TRANSPARENT))
        }
        val accent = ctx.attrColor(R.attr.su_accent, 0xFF2563EB.toInt())
        val tint = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(withAlpha(accent, 0.10f), withAlpha(accent, 0.0f)),
        ).apply { cornerRadius = r }
        return LayerDrawable(arrayOf<Drawable>(base, tint))
    }
}
