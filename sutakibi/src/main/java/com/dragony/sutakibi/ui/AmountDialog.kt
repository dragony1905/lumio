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

    /** An amount of water in the current unit, between one sip and the largest glass (or the goal range). */
    fun show(
        activity: Activity,
        title: String,
        initialMl: Int?,
        confirmLabel: String,
        minMl: Int = SuSettings.GLASS_MIN,
        maxMl: Int = SuSettings.GLASS_MAX,
        quickMl: List<Int> = SuSettings.glasses(activity),
        onDone: (Int) -> Unit,
    ) {
        val unit = SuSettings.unit(activity)
        showNumber(
            activity = activity,
            title = title,
            initialText = initialMl?.let { SuUnits.plain(it, unit) },
            suffix = SuUnits.label(unit),
            quick = quickMl.map { SuUnits.format(it, unit) to SuUnits.plain(it, unit) },
            decimal = unit == "oz",
            parse = { text -> SuUnits.parse(text, unit)?.takeIf { it in minMl..maxMl } },
            errorText = activity.getString(R.string.su_invalid_amount, SuUnits.format(minMl, unit), SuUnits.format(maxMl, unit)),
            confirmLabel = confirmLabel,
            onDone = onDone,
        )
    }

    /** A typed whole number such as body weight. */
    fun showWhole(
        activity: Activity,
        title: String,
        initial: Int?,
        suffix: String,
        min: Int,
        max: Int,
        quick: List<Int>,
        confirmLabel: String,
        onDone: (Int) -> Unit,
    ) = showNumber(
        activity = activity,
        title = title,
        initialText = initial?.toString(),
        suffix = suffix,
        quick = quick.map { "$it $suffix" to it.toString() },
        decimal = false,
        parse = { text -> text.trim().toIntOrNull()?.takeIf { it in min..max } },
        errorText = activity.getString(R.string.su_invalid_amount, "$min $suffix", "$max $suffix"),
        confirmLabel = confirmLabel,
        onDone = onDone,
    )

    private fun showNumber(
        activity: Activity,
        title: String,
        initialText: String?,
        suffix: String,
        quick: List<Pair<String, String>>,
        decimal: Boolean,
        parse: (String) -> Int?,
        errorText: String,
        confirmLabel: String,
        onDone: (Int) -> Unit,
    ) {
        val ctx = activity
        val dialog = Dialog(activity, R.style.Su_Dialog)

        val card = ctx.vertical {
            background = solidCard(activity)
            setPadding(ctx.dp(22), ctx.dp(22), ctx.dp(22), ctx.dp(18))
        }
        card.addView(ctx.label(R.style.Su_Text_Title, title), lp(MATCH, WRAP))

        val field = EditText(ctx).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or (if (decimal) InputType.TYPE_NUMBER_FLAG_DECIMAL else 0)
            imeOptions = EditorInfo.IME_ACTION_DONE
            typeface = ctx.interFont(R.font.inter_bold)
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(ctx.attrColor(R.attr.su_textPrimary, Color.BLACK))
            setHintTextColor(ctx.attrColor(R.attr.su_textMuted, Color.GRAY))
            hint = "0"
            background = SuGlass.trackPill(ctx, 20f)
            setPadding(ctx.dp(16), ctx.dp(14), ctx.dp(16), ctx.dp(14))
            isSingleLine = true
            if (initialText != null) {
                setText(initialText)
                selectAll()
            }
        }
        val fieldRow = ctx.horizontal {
            addView(field, lp(0, WRAP) { weight = 1f })
            addView(ctx.label(R.style.Su_Text_Title, suffix).apply {
                setTextColor(ctx.attrColor(R.attr.su_textMuted, Color.GRAY))
            }, lp(WRAP, WRAP) { marginStart = ctx.dp(12) })
        }
        card.addView(fieldRow, lp(MATCH, WRAP) { topMargin = ctx.dp(16) })

        // Quick fills
        val chips = ctx.horizontal { gravity = Gravity.CENTER }
        quick.forEachIndexed { i, (labelText, fill) ->
            chips.addView(
                ctx.pill(labelText, primary = false) {
                    field.setText(fill)
                    field.setSelection(field.text.length)
                }.apply { setPadding(ctx.dp(8), ctx.dp(6), ctx.dp(8), ctx.dp(6)) },
                lp(0, WRAP) {
                    weight = 1f
                    if (i > 0) marginStart = ctx.dp(6)
                },
            )
        }
        if (quick.isNotEmpty()) card.addView(chips, lp(MATCH, WRAP) { topMargin = ctx.dp(12) })

        val error = ctx.label(R.style.Su_Text_Caption).apply {
            setTextColor(0xFFE11D48.toInt())
            visibility = android.view.View.GONE
        }
        card.addView(error, lp(MATCH, WRAP) { topMargin = ctx.dp(8) })

        fun submit() {
            val value = parse(field.text.toString())
            if (value == null) {
                error.text = errorText
                error.visibility = android.view.View.VISIBLE
                field.performHapticFeedback(android.view.HapticFeedbackConstants.REJECT)
                return
            }
            dialog.dismiss()
            onDone(value)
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
