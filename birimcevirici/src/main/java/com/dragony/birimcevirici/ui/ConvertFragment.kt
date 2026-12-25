package com.dragony.birimcevirici.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.dragony.birimcevirici.Num
import com.dragony.birimcevirici.R
import com.dragony.birimcevirici.data.Saved
import com.dragony.birimcevirici.data.UnitCategory
import com.dragony.birimcevirici.data.UnitDef
import com.dragony.birimcevirici.data.Units
import com.google.android.material.card.MaterialCardView

/** Birim çevirme: kategori, kaynak birim + yazılan değer, hedef birim + sonuç, tüm birimler listesi. */
class ConvertFragment : Fragment(R.layout.birim_fragment_convert), Refreshable {

    private lateinit var cat: UnitCategory
    private lateinit var from: UnitDef
    private lateinit var to: UnitDef

    private lateinit var input: EditText
    private lateinit var result: TextView
    private lateinit var fromUnit: TextView
    private lateinit var toUnit: TextView
    private lateinit var fromName: TextView
    private lateinit var toName: TextView
    private lateinit var formula: TextView
    private lateinit var star: ImageView
    private lateinit var all: LinearLayout
    private lateinit var quick: LinearLayout
    private lateinit var cats: LinearLayout
    private val chips = HashMap<String, TextView>()

    private val handler = Handler(Looper.getMainLooper())
    private val saveHistory = Runnable { recordHistory() }
    private var suppressWatcher = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        input = view.findViewById(R.id.cv_input)
        result = view.findViewById(R.id.cv_result)
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            result, 18, 38, 1, android.util.TypedValue.COMPLEX_UNIT_SP,
        )
        fromUnit = view.findViewById(R.id.cv_from_unit)
        toUnit = view.findViewById(R.id.cv_to_unit)
        fromName = view.findViewById(R.id.cv_from_name)
        toName = view.findViewById(R.id.cv_to_name)
        formula = view.findViewById(R.id.cv_formula)
        star = view.findViewById(R.id.cv_star)
        all = view.findViewById(R.id.cv_all)
        quick = view.findViewById(R.id.cv_quick)
        cats = view.findViewById(R.id.cv_cats)
        padForBottomNav(view.findViewById<NestedScrollView>(R.id.cv_scroll))

        cat = Units.category(Saved.lastUnitCategory(ctx)) ?: Units.LENGTH
        loadUnits()

        Units.ALL.forEach { c ->
            val chip = ViewKit.chip(ctx, c.icon, c.name.get(ctx))
            chip.setOnClickListener {
                ViewKit.tick(it)
                selectCategory(c)
            }
            chips[c.id] = chip
            cats.addView(chip)
        }

        input.setText(Saved.lastInput(ctx, cat.id) ?: "1")
        input.setSelection(input.text.length)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (suppressWatcher) return
                Saved.setLastInput(ctx, cat.id, s?.toString() ?: "")
                compute()
                handler.removeCallbacks(saveHistory)
                handler.postDelayed(saveHistory, 1800L)
            }
        })
        input.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(v)
                recordHistory()
                true
            } else false
        }

        fromUnit.setOnClickListener { pickUnit(true) }
        toUnit.setOnClickListener { pickUnit(false) }
        fromUnit.pressable(0.95f)
        toUnit.pressable(0.95f)

        val swap = view.findViewById<ImageView>(R.id.cv_swap)
        swap.setOnClickListener {
            ViewKit.tick(it)
            it.animate().rotationBy(180f).setDuration(320L).start()
            val f = from; from = to; to = f
            saveUnits()
            render()
        }
        swap.pressable(0.88f)
        // Takas düğmesi iki kartın birleştiği yerde dursun
        val fromCard = view.findViewById<MaterialCardView>(R.id.cv_from_card)
        fromCard.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            swap.translationY = v.height + ctx.dpf(5f) - ctx.dpf(24f)
        }

        star.setOnClickListener {
            ViewKit.tick(it)
            val on = Saved.toggleFavorite(ctx, pair())
            updateStar()
            if (on) it.animate().scaleX(1.25f).scaleY(1.25f).setDuration(120L).withEndAction {
                it.animate().scaleX(1f).scaleY(1f).setDuration(220L).start()
            }.start()
        }
        star.pressable(0.88f)

        view.findViewById<ImageView>(R.id.cv_copy).apply {
            setOnClickListener { copyResult() }
            pressable(0.88f)
        }
        result.setOnClickListener { copyResult() }

        render()
        consumeNav()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(saveHistory)
    }

    override fun refresh() {
        if (!isAdded || view == null) return
        consumeNav()
        render()
    }

    /** Sık kullanılandan ya da hesap makinesinden gelen istek. */
    private fun consumeNav() {
        val ctx = context ?: return
        val p = Nav.unitPair
        val v = Nav.unitValue
        if (p == null && v == null) return
        Nav.unitPair = null
        Nav.unitValue = null
        if (p != null) {
            val c = Units.category(p.cat)
            if (c != null) {
                cat = c
                Saved.setLastUnitCategory(ctx, c.id)
                from = c.unit(p.from) ?: c.unit(c.defaultFrom)!!
                to = c.unit(p.to) ?: c.unit(c.defaultTo)!!
                saveUnits()
                if (v == null) setInput(Saved.lastInput(ctx, c.id) ?: "1")
            }
        }
        if (v != null) setInput(Num.plain(ctx, v))
        render()
    }

    private fun setInput(text: String) {
        suppressWatcher = true
        input.setText(text)
        input.setSelection(input.text.length)
        suppressWatcher = false
        context?.let { Saved.setLastInput(it, cat.id, text) }
    }

    private fun selectCategory(c: UnitCategory) {
        if (c.id == cat.id) return
        val ctx = requireContext()
        recordHistory()
        cat = c
        Saved.setLastUnitCategory(ctx, c.id)
        loadUnits()
        setInput(Saved.lastInput(ctx, c.id) ?: "1")
        render()
    }

    private fun loadUnits() {
        val (f, t) = Saved.lastUnits(requireContext(), cat)
        from = cat.unit(f) ?: cat.units.first()
        to = cat.unit(t) ?: cat.units.getOrElse(1) { cat.units.first() }
    }

    private fun saveUnits() = Saved.setLastUnits(requireContext(), cat, from.id, to.id)

    private fun pair() = Saved.Pair(Saved.KIND_UNIT, cat.id, from.id, to.id)

    private fun pickUnit(isFrom: Boolean) {
        val ctx = requireContext()
        ViewKit.tick(if (isFrom) fromUnit else toUnit)
        val items = cat.units.map { u ->
            PickItem(u.id, u.name.get(ctx), u.symbol, u.symbol, u.name.tr + " " + u.name.en + " " + u.keywords)
        }
        PickerSheet.show(
            ctx,
            getString(if (isFrom) R.string.birim_cv_pick_from else R.string.birim_cv_pick_to),
            items,
            if (isFrom) from.id else to.id,
        ) { picked ->
            val u = cat.unit(picked.id) ?: return@show
            if (isFrom) {
                if (u.id == to.id) to = from
                from = u
            } else {
                if (u.id == from.id) from = to
                to = u
            }
            saveUnits()
            render()
        }
    }

    // ---------------- Çizim ----------------

    private fun render() {
        val ctx = context ?: return
        chips.forEach { (id, chip) -> ViewKit.styleChip(chip, id == cat.id) }
        chips[cat.id]?.let { chip ->
            chip.post { (cats.parent as? android.widget.HorizontalScrollView)?.smoothScrollTo((chip.left - ctx.dp(40)).coerceAtLeast(0), 0) }
        }
        fromUnit.text = "${from.symbol}  ·  ${from.name.get(ctx)}"
        toUnit.text = "${to.symbol}  ·  ${to.name.get(ctx)}"
        fromUnit.contentDescription = getString(R.string.birim_cv_pick_from) + ": " + from.name.get(ctx)
        toUnit.contentDescription = getString(R.string.birim_cv_pick_to) + ": " + to.name.get(ctx)
        renderQuick()
        updateStar()
        compute()
    }

    private fun compute() {
        val ctx = context ?: return
        val v = Num.parse(input.text?.toString())
        if (v == null) {
            result.text = "—"
            fromName.text = from.name.get(ctx)
            toName.text = to.name.get(ctx)
        } else {
            val r = Units.convert(cat, from, to, v)
            result.text = Num.format(ctx, r)
            fromName.text = from.name.get(ctx)
            toName.text = to.name.get(ctx)
            result.contentDescription = Num.format(ctx, r) + " " + to.name.get(ctx)
        }
        val one = if (cat.id == Units.FUEL.id) 10.0 else 1.0
        formula.text = getString(
            R.string.birim_cv_formula,
            Num.format(ctx, one) + " " + from.symbol,
            Num.format(ctx, Units.convert(cat, from, to, one)) + " " + to.symbol,
        )
        renderAll(v)
    }

    private fun renderAll(v: Double?) {
        val ctx = context ?: return
        all.removeAllViews()
        cat.units.forEachIndexed { i, u ->
            if (u.id == from.id) return@forEachIndexed
            val value = if (v == null) "—" else Num.format(ctx, Units.convert(cat, from, u, v))
            val badge = TextView(ctx).apply {
                text = u.symbol
                gravity = android.view.Gravity.CENTER
                maxLines = 1
                textSize = if (u.symbol.length > 4) 10.5f else 13f
                typeface = ctx.inter(InterWeight.SEMIBOLD)
                val selected = u.id == to.id
                setTextColor(if (selected) ctx.attrColor(R.attr.birim_onBrand) else ctx.attrColor(R.attr.birim_brandColor))
                background = Glass.shape(
                    ctx,
                    fill = if (selected) ctx.attrColor(R.attr.birim_brandColor) else ctx.attrColor(R.attr.birim_glassTint),
                    stroke = android.graphics.Color.TRANSPARENT,
                    radiusPx = ctx.dpf(12f),
                )
                layoutParams = LinearLayout.LayoutParams(ctx.dp(46), ctx.dp(38))
            }
            val row = ViewKit.row(ctx, badge, u.name.get(ctx), null, value)
            if (u.id == to.id) row.value.setTextColor(ctx.attrColor(R.attr.birim_brandColor))
            row.root.setOnClickListener {
                ViewKit.tick(it)
                to = u
                saveUnits()
                render()
                view?.findViewById<NestedScrollView>(R.id.cv_scroll)?.smoothScrollTo(0, 0)
            }
            row.root.setOnLongClickListener {
                if (v != null) ViewKit.copy(ctx, value + " " + u.symbol)
                true
            }
            if (all.childCount > 0) all.addView(ViewKit.divider(ctx, 76))
            all.addView(row.root)
        }
    }

    private fun renderQuick() {
        val ctx = context ?: return
        quick.removeAllViews()
        val values = when (cat.id) {
            Units.TEMPERATURE.id -> listOf(-40.0, 0.0, 20.0, 37.0, 100.0)
            Units.FUEL.id -> listOf(5.0, 6.5, 8.0, 10.0, 15.0)
            else -> listOf(1.0, 5.0, 10.0, 100.0, 1000.0)
        }
        values.forEachIndexed { i, q ->
            val t = TextView(ctx, null, 0, R.style.birim_cv_SmallPill).apply {
                text = Num.format(q, Num.locale(ctx), -1, true)
                setPadding(ctx.dp(4), 0, ctx.dp(4), 0)
                androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
                    this, 10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP,
                )
                setOnClickListener {
                    ViewKit.tick(it)
                    setInput(Num.plain(ctx, q))
                    compute()
                    recordHistory()
                }
                pressable(0.92f)
            }
            quick.addView(t, LinearLayout.LayoutParams(0, ctx.dp(38), 1f).apply {
                if (i > 0) marginStart = ctx.dp(8)
            })
        }
    }

    private fun updateStar() {
        val ctx = context ?: return
        val on = Saved.isFavorite(ctx, pair())
        star.setImageResource(if (on) R.drawable.birim_ic_star_filled else R.drawable.birim_ic_star)
        star.imageTintList = ColorStateList.valueOf(
            if (on) 0xFFFFB800.toInt() else ctx.attrColor(R.attr.birim_brandColor)
        )
        star.contentDescription = getString(if (on) R.string.birim_app_favorite_remove else R.string.birim_app_favorite_add)
    }

    private fun copyResult() {
        val ctx = context ?: return
        val v = Num.parse(input.text?.toString()) ?: return
        ViewKit.copy(ctx, Num.format(ctx, Units.convert(cat, from, to, v)))
    }

    private fun recordHistory() {
        val ctx = context ?: return
        val v = Num.parse(input.text?.toString()) ?: return
        Saved.addHistory(ctx, pair(), v, Units.convert(cat, from, to, v))
    }

    private fun hideKeyboard(v: View) {
        val imm = v.context.getSystemService(InputMethodManager::class.java)
        imm?.hideSoftInputFromWindow(v.windowToken, 0)
        v.clearFocus()
    }
}
