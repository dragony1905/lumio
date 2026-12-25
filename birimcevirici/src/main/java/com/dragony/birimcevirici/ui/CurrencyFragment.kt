package com.dragony.birimcevirici.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.text.format.DateUtils
import android.view.Gravity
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
import com.dragony.birimcevirici.data.Currencies
import com.dragony.birimcevirici.data.CurrencyInfo
import com.dragony.birimcevirici.data.Rates
import com.dragony.birimcevirici.data.Saved
import com.dragony.birimcevirici.data.Settings
import com.google.android.material.card.MaterialCardView
import java.text.DateFormat
import java.util.Date

/** Döviz çevirme. Kurlar telefonda saklanır; internet yoksa son kurlarla çalışır. */
class CurrencyFragment : Fragment(R.layout.birim_fragment_currency), Refreshable {

    private var from = "USD"
    private var to = "TRY"

    private lateinit var input: EditText
    private lateinit var result: TextView
    private lateinit var fromUnit: TextView
    private lateinit var toUnit: TextView
    private lateinit var fromName: TextView
    private lateinit var toName: TextView
    private lateinit var formula: TextView
    private lateinit var star: ImageView
    private lateinit var others: LinearLayout
    private lateinit var quick: LinearLayout
    private lateinit var statusText: TextView
    private lateinit var statusIcon: ImageView
    private lateinit var refreshBtn: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val saveHistory = Runnable { recordHistory() }
    private var suppressWatcher = false
    /** Son yenileme denemesi başarısız mı (internet yok gibi). */
    private var lastFailed = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ctx = requireContext()
        input = view.findViewById(R.id.cu_input)
        result = view.findViewById(R.id.cu_result)
        androidx.core.widget.TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(
            result, 18, 38, 1, android.util.TypedValue.COMPLEX_UNIT_SP,
        )
        fromUnit = view.findViewById(R.id.cu_from_unit)
        toUnit = view.findViewById(R.id.cu_to_unit)
        fromName = view.findViewById(R.id.cu_from_name)
        toName = view.findViewById(R.id.cu_to_name)
        formula = view.findViewById(R.id.cu_formula)
        star = view.findViewById(R.id.cu_star)
        others = view.findViewById(R.id.cu_all)
        quick = view.findViewById(R.id.cu_quick)
        statusText = view.findViewById(R.id.cu_status_text)
        statusIcon = view.findViewById(R.id.cu_status_icon)
        refreshBtn = view.findViewById(R.id.cu_refresh)
        padForBottomNav(view.findViewById<NestedScrollView>(R.id.cu_scroll))

        val (f, t) = Saved.lastCurrencies(ctx)
        from = f; to = t

        input.setText(Saved.lastInput(ctx, "currency") ?: "100")
        input.setSelection(input.text.length)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                if (suppressWatcher) return
                Saved.setLastInput(ctx, "currency", s?.toString() ?: "")
                compute()
                handler.removeCallbacks(saveHistory)
                handler.postDelayed(saveHistory, 1800L)
            }
        })
        input.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                v.context.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
                v.clearFocus()
                recordHistory()
                true
            } else false
        }

        fromUnit.setOnClickListener { pick(true) }
        toUnit.setOnClickListener { pick(false) }
        fromUnit.pressable(0.95f)
        toUnit.pressable(0.95f)

        val swap = view.findViewById<ImageView>(R.id.cu_swap)
        swap.setOnClickListener {
            ViewKit.tick(it)
            it.animate().rotationBy(180f).setDuration(320L).start()
            val x = from; from = to; to = x
            Saved.setLastCurrencies(ctx, from, to)
            render()
        }
        swap.pressable(0.88f)
        view.findViewById<MaterialCardView>(R.id.cu_from_card).addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            swap.translationY = v.height + ctx.dpf(5f) - ctx.dpf(24f)
        }

        star.setOnClickListener {
            ViewKit.tick(it)
            Saved.toggleFavorite(ctx, pair())
            updateStar()
        }
        star.pressable(0.88f)
        view.findViewById<ImageView>(R.id.cu_copy).apply {
            setOnClickListener { copyResult() }
            pressable(0.88f)
        }
        result.setOnClickListener { copyResult() }

        refreshBtn.setOnClickListener {
            ViewKit.tick(it)
            refreshRates(manual = true)
        }
        refreshBtn.pressable(0.94f)

        render()
        if (Settings.autoRates(ctx) && Rates.isStale(ctx)) refreshRates(manual = false)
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

    private fun consumeNav() {
        val ctx = context ?: return
        val p = Nav.currencyPair
        val v = Nav.currencyValue
        if (p == null && v == null) return
        Nav.currencyPair = null
        Nav.currencyValue = null
        if (p != null) {
            from = p.from; to = p.to
            Saved.setLastCurrencies(ctx, from, to)
        }
        if (v != null) setInput(Num.plain(ctx, v))
        render()
    }

    private fun setInput(text: String) {
        suppressWatcher = true
        input.setText(text)
        input.setSelection(input.text.length)
        suppressWatcher = false
        context?.let { Saved.setLastInput(it, "currency", text) }
    }

    private fun pair() = Saved.Pair(Saved.KIND_CURRENCY, "", from, to)

    private fun refreshRates(manual: Boolean) {
        val ctx = context ?: return
        if (Rates.loading) return
        refreshBtn.isEnabled = false
        refreshBtn.alpha = 0.55f
        statusText.text = getString(R.string.birim_cu_loading)
        Rates.refresh(ctx) { r ->
            if (!isAdded || view == null) return@refresh
            refreshBtn.isEnabled = true
            refreshBtn.alpha = 1f
            lastFailed = r is Rates.Result.Failed
            if (manual) {
                android.widget.Toast.makeText(
                    requireContext(),
                    if (lastFailed) R.string.birim_cu_refresh_failed else R.string.birim_cu_refresh_done,
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
            }
            render()
        }
    }

    private fun pick(isFrom: Boolean) {
        val ctx = requireContext()
        ViewKit.tick(if (isFrom) fromUnit else toUnit)
        val snap = Rates.current(ctx)
        val items = Currencies.available(snap.perUsd).map { c ->
            PickItem(c.code, c.label(ctx), c.code, c.flag, c.name.tr + " " + c.name.en + " " + c.symbol)
        }
        PickerSheet.show(
            ctx,
            getString(if (isFrom) R.string.birim_cu_pick_from else R.string.birim_cu_pick_to),
            items,
            if (isFrom) from else to,
        ) { item ->
            if (isFrom) {
                if (item.id == to) to = from
                from = item.id
            } else {
                if (item.id == from) from = to
                to = item.id
            }
            Saved.setLastCurrencies(ctx, from, to)
            render()
        }
    }

    private fun label(code: String): String {
        val ctx = requireContext()
        val info = Currencies.info(code)
        return if (info == null) code else "${info.flag}  $code"
    }

    private fun render() {
        val ctx = context ?: return
        fromUnit.text = label(from)
        toUnit.text = label(to)
        fromName.text = Currencies.info(from)?.label(ctx) ?: from
        toName.text = Currencies.info(to)?.label(ctx) ?: to
        renderStatus()
        renderQuick()
        updateStar()
        compute()
    }

    private fun renderStatus() {
        val ctx = context ?: return
        val snap = Rates.current(ctx)
        val muted = ctx.attrColor(R.attr.birim_textMuted)
        val warn = ctx.attrColor(R.attr.birim_statusDue, 0xFFD97706.toInt())
        when {
            Rates.loading -> {
                statusText.text = getString(R.string.birim_cu_loading)
                statusIcon.setImageResource(R.drawable.birim_ic_globe)
                statusIcon.imageTintList = ColorStateList.valueOf(muted)
            }
            snap.isEmpty -> {
                statusText.text = getString(if (lastFailed) R.string.birim_cu_no_rates_offline else R.string.birim_cu_no_rates)
                statusIcon.setImageResource(R.drawable.birim_ic_wifi_off)
                statusIcon.imageTintList = ColorStateList.valueOf(warn)
            }
            else -> {
                val time = if (snap.sourceTime > 0) snap.sourceTime else snap.fetchedAt
                val date = DateUtils.formatDateTime(
                    ctx, time,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH or DateUtils.FORMAT_NO_YEAR,
                )
                statusText.text = if (lastFailed) getString(R.string.birim_cu_offline_using, date)
                else getString(R.string.birim_cu_updated, date, snap.source)
                statusIcon.setImageResource(if (lastFailed) R.drawable.birim_ic_wifi_off else R.drawable.birim_ic_globe)
                statusIcon.imageTintList = ColorStateList.valueOf(if (lastFailed) warn else muted)
            }
        }
    }

    private fun compute() {
        val ctx = context ?: return
        val snap = Rates.current(ctx)
        val v = Num.parse(input.text?.toString())
        val r = if (v == null) null else snap.convert(v, from, to)
        result.text = if (r == null) "—" else money(r, to)
        val one = snap.convert(1.0, from, to)
        formula.text = if (one == null) getString(R.string.birim_cu_need_rates)
        else getString(R.string.birim_cv_formula, "1 $from", Num.format(one, Num.locale(ctx), if (one < 0.01) 6 else 4, Settings.grouping(ctx)) + " " + to)
        renderOthers(v, snap)
    }

    /** Para birimi için: otomatik basamakta 2 ondalık (çok küçükse daha fazla). */
    private fun money(v: Double, code: String): String {
        val ctx = requireContext()
        val dec = Settings.decimals(ctx)
        val d = if (dec >= 0) dec else if (kotlin.math.abs(v) in 0.0..0.01 && v != 0.0) 6 else 2
        val sym = Currencies.info(code)?.symbol.orEmpty()
        val n = Num.format(v, Num.locale(ctx), d, Settings.grouping(ctx))
        return if (sym.isNotEmpty() && sym.length == 1) "$sym$n" else n
    }

    private fun renderOthers(v: Double?, snap: Rates.Snapshot) {
        val ctx = context ?: return
        others.removeAllViews()
        if (snap.isEmpty) {
            others.addView(TextView(ctx).apply {
                text = getString(R.string.birim_cu_no_rates_long)
                setPadding(ctx.dp(18), ctx.dp(18), ctx.dp(18), ctx.dp(18))
                setTextColor(ctx.attrColor(R.attr.birim_textMuted))
                textSize = 14f
                gravity = Gravity.CENTER
            })
            return
        }
        val home = Settings.homeCurrency(ctx)
        val order = (listOf(home, "TRY", "USD", "EUR", "GBP", "CHF", "SAR", "AED", "RUB", "JPY", "CNY", "AZN") +
            Saved.favorites(ctx).filter { it.kind == Saved.KIND_CURRENCY }.flatMap { listOf(it.from, it.to) })
            .distinct().filter { it != from && snap.perUsd.containsKey(it) }.take(12)
        order.forEach { code ->
            val info: CurrencyInfo? = Currencies.info(code)
            val value = v?.let { snap.convert(it, from, code) }
            val flag = TextView(ctx).apply {
                text = info?.flag ?: "💱"
                textSize = 24f
                gravity = Gravity.CENTER
                background = Glass.shape(ctx, fill = ctx.attrColor(R.attr.birim_glassTint), stroke = android.graphics.Color.TRANSPARENT, radiusPx = ctx.dpf(12f))
                layoutParams = LinearLayout.LayoutParams(ctx.dp(46), ctx.dp(40))
            }
            val row = ViewKit.row(ctx, flag, code, info?.label(ctx), if (value == null) "—" else money(value, code))
            if (code == to) row.value.setTextColor(ctx.attrColor(R.attr.birim_brandColor))
            row.root.setOnClickListener {
                ViewKit.tick(it)
                to = code
                Saved.setLastCurrencies(ctx, from, to)
                render()
                view?.findViewById<NestedScrollView>(R.id.cu_scroll)?.smoothScrollTo(0, 0)
            }
            row.root.setOnLongClickListener {
                if (value != null) ViewKit.copy(ctx, money(value, code) + " " + code)
                true
            }
            if (others.childCount > 0) others.addView(ViewKit.divider(ctx, 76))
            others.addView(row.root)
        }
    }

    private fun renderQuick() {
        val ctx = context ?: return
        quick.removeAllViews()
        listOf(1.0, 10.0, 100.0, 500.0, 1000.0).forEachIndexed { i, q ->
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
            quick.addView(t, LinearLayout.LayoutParams(0, ctx.dp(38), 1f).apply { if (i > 0) marginStart = ctx.dp(8) })
        }
    }

    private fun updateStar() {
        val ctx = context ?: return
        val on = Saved.isFavorite(ctx, pair())
        star.setImageResource(if (on) R.drawable.birim_ic_star_filled else R.drawable.birim_ic_star)
        star.imageTintList = ColorStateList.valueOf(if (on) 0xFFFFB800.toInt() else ctx.attrColor(R.attr.birim_brandColor))
        star.contentDescription = getString(if (on) R.string.birim_app_favorite_remove else R.string.birim_app_favorite_add)
    }

    private fun copyResult() {
        val ctx = context ?: return
        val v = Num.parse(input.text?.toString()) ?: return
        val r = Rates.current(ctx).convert(v, from, to) ?: return
        ViewKit.copy(ctx, Num.format(r, Num.locale(ctx), 2, Settings.grouping(ctx)))
    }

    private fun recordHistory() {
        val ctx = context ?: return
        val v = Num.parse(input.text?.toString()) ?: return
        val r = Rates.current(ctx).convert(v, from, to) ?: return
        Saved.addHistory(ctx, pair(), v, r)
    }
}
