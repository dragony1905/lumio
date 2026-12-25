package com.dragony.tarifdefteri.ui

import android.app.Activity
import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.widget.NestedScrollView
import com.dragony.tarifdefteri.R
import com.dragony.tarifdefteri.data.TarifIngredient
import com.dragony.tarifdefteri.data.TarifIngredients
import com.dragony.tarifdefteri.data.TarifPrefs
import com.dragony.tarifdefteri.data.TarifRecipe

/**
 * Bottom glass sheet "Add to shopping list": every ingredient (scaled for [servings]) with a
 * check circle; share, copy, or copy + open the sibling Shopping List app.
 */
internal object TarifShoppingSheet {

    const val SHOPPING_PACKAGE = "com.dragony.alisverislistesi"

    private class Item(val ing: TarifIngredient, val line: String, var on: Boolean)

    fun show(activity: Activity, recipe: TarifRecipe, servings: Int): Dialog {
        val locale = TarifText.locale(activity)
        val factor = TarifIngredients.factor(recipe.servings, servings)
        val skipPantry = TarifPrefs.skipPantry(activity)
        val items = TarifIngredients.parseAll(recipe.ingredients)
            .filter { !it.isHeading }
            .mapNotNull { ing ->
                val line = TarifIngredients.shoppingLine(ing, factor, locale) ?: return@mapNotNull null
                Item(ing, line, !(skipPantry && TarifIngredients.isPantryBasic(ing)))
            }
        val header = recipe.title + " (" + TarifText.servings(activity, servings) + ")"

        val root = activity.layoutInflater.inflate(R.layout.tarif_shop_sheet, FrameLayout(activity), false)
        val card = root.findViewById<LinearLayout>(R.id.tarif_shop_card)
        card.background = TarifDialogs.sheetBackground(activity, 30f)

        val muted = activity.tarifColor(R.attr.tarif_textMuted, Color.GRAY)
        val primary = activity.tarifColor(R.attr.tarif_textPrimary, Color.BLACK)
        root.findViewById<View>(R.id.tarif_shop_grabber).background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = activity.tarifDpf(3f)
            setColor(tarifAlpha(muted, 0.4f))
        }
        root.findViewById<TextView>(R.id.tarif_shop_subtitle).text =
            activity.getString(R.string.tarif_shop_subtitle, TarifText.servings(activity, servings))

        val countView = root.findViewById<TextView>(R.id.tarif_shop_count)
        val toggle = root.findViewById<TextView>(R.id.tarif_shop_toggle)
        val list = root.findViewById<LinearLayout>(R.id.tarif_shop_list)
        val scroll = root.findViewById<NestedScrollView>(R.id.tarif_shop_scroll)
        val pantryNote = root.findViewById<TextView>(R.id.tarif_shop_pantry_note)

        val share = root.findViewById<View>(R.id.tarif_shop_share)
        val copy = root.findViewById<View>(R.id.tarif_shop_copy)
        val open = root.findViewById<View>(R.id.tarif_shop_open)
        share.background = TarifGlass.pill(activity)
        copy.background = TarifGlass.pill(activity)
        open.background = TarifGlass.accentPill(activity)
        root.findViewById<ImageView>(R.id.tarif_shop_share_icon).imageTintList = ColorStateList.valueOf(primary)
        root.findViewById<ImageView>(R.id.tarif_shop_copy_icon).imageTintList = ColorStateList.valueOf(primary)
        // Lumio: Alışveriş Listesi aynı uygulamanın içinde, düğme hep görünür
        open.visibility = View.VISIBLE
        listOf(share, copy, open, toggle).forEach {
            TarifDialogs.asButton(it)
            it.tarifPressSpring(0.96f)
        }

        val pantrySkipped = skipPantry && items.any { !it.on && TarifIngredients.isPantryBasic(it.ing) }
        pantryNote.visibility = if (pantrySkipped) View.VISIBLE else View.GONE

        val checks = ArrayList<ImageView>()
        val texts = ArrayList<TextView>()

        fun refresh() {
            val n = items.count { it.on }
            countView.text = activity.getString(R.string.tarif_shop_count, n, items.size)
            toggle.setText(if (n == items.size) R.string.tarif_shop_select_none else R.string.tarif_shop_select_all)
            toggle.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
            val enabled = n > 0
            listOf(share, copy, open).forEach {
                it.isEnabled = enabled
                it.alpha = if (enabled) 1f else 0.42f
            }
        }

        fun styleRow(i: Int, animate: Boolean) {
            val item = items[i]
            TarifRecipeRows.setChecked(checks[i], item.on, animate)
            texts[i].setTextColor(if (item.on) primary else muted)
        }

        items.forEachIndexed { i, item ->
            if (i > 0) list.addView(TarifRecipeRows.hairline(activity, 38))
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = activity.tarifDp(48)
                setPadding(0, activity.tarifDp(8), 0, activity.tarifDp(8))
                isClickable = true
                isFocusable = true
            }
            val check = TarifRecipeRows.checkCircle(activity)
            val text = TextView(activity).apply {
                this.text = item.line
                textSize = 15f
                typeface = activity.tarifFont(R.font.inter_medium)
                includeFontPadding = false
                setLineSpacing(activity.tarifDpf(2f), 1f)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = activity.tarifDp(14)
                }
            }
            row.addView(check)
            row.addView(text)
            row.contentDescription = item.line
            ViewCompat.setAccessibilityDelegate(row, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = android.widget.CheckBox::class.java.name
                    info.isCheckable = true
                    info.isChecked = items[i].on
                }
            })
            checks += check
            texts += text
            row.setOnClickListener {
                item.on = !item.on
                styleRow(i, true)
                refresh()
            }
            list.addView(row)
            styleRow(i, false)
        }
        if (items.size > 7) {
            scroll.layoutParams = scroll.layoutParams.apply {
                height = (activity.resources.displayMetrics.heightPixels * 0.42f).toInt()
            }
        }

        toggle.setOnClickListener {
            val all = items.all { it.on }
            items.forEach { it.on = !all }
            items.indices.forEach { styleRow(it, true) }
            refresh()
        }
        refresh()

        fun body(): String = TarifIngredients.shoppingText(header, items.filter { it.on }.map { it.line })

        val dialog = TarifDialogs.newDialog(activity, root)
        root.setOnClickListener { dialog.dismiss() }

        share.setOnClickListener {
            if (items.none { it.on }) return@setOnClickListener
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, header)
                putExtra(Intent.EXTRA_TEXT, body())
            }
            dialog.dismiss()
            try {
                activity.startActivity(Intent.createChooser(send, activity.getString(R.string.tarif_shop_share_title)))
            } catch (e: ActivityNotFoundException) {
                TarifDialogs.toast(activity, activity.getString(R.string.tarif_detail_no_app))
            }
        }
        copy.setOnClickListener {
            if (items.none { it.on }) return@setOnClickListener
            copyToClipboard(activity, body())
            dialog.dismiss()
            TarifDialogs.toast(activity, activity.getString(R.string.tarif_shop_copied))
        }
        open.setOnClickListener {
            if (items.none { it.on }) return@setOnClickListener
            dialog.dismiss()
            // Lumio: malzemeler doğrudan Alışveriş Listesi modülüne eklenir (tarif adıyla bir liste)
            try {
                val r = com.dragony.alisverislistesi.AlisverisBridge.addLines(
                    activity, recipe.title, items.filter { it.on }.map { it.line },
                )
                TarifDialogs.toast(activity, activity.getString(R.string.tarif_shop_added_lumio, r.added))
                activity.startActivity(com.dragony.alisverislistesi.AlisverisBridge.listIntent(activity, r.listId))
            } catch (e: Exception) {
                copyToClipboard(activity, body())
                TarifDialogs.toast(activity, activity.getString(R.string.tarif_shop_copied))
            }
        }

        // Keep the sheet above the navigation bar (when the dialog window reaches under it).
        val basePad = root.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, basePad + bars.bottom)
            insets
        }

        dialog.show()
        TarifDialogs.styleWindow(activity, dialog, Gravity.BOTTOM)
        card.translationY = activity.resources.displayMetrics.heightPixels / 2f
        card.animate()
            .translationY(0f)
            .setDuration(340L)
            .setInterpolator(DecelerateInterpolator(2.2f))
            .start()
        return dialog
    }

    fun copyToClipboard(ctx: Context, text: String) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(ctx.getString(R.string.tarif_shop_clip_label), text))
    }
}
