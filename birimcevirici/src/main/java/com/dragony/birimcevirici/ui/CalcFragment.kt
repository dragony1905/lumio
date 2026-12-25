package com.dragony.birimcevirici.ui

import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.Fragment
import com.dragony.birimcevirici.Num
import com.dragony.birimcevirici.R
import com.dragony.birimcevirici.data.Expr
import com.google.android.material.bottomsheet.BottomSheetDialog
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** iOS tarzı hesap makinesi: %, parantez, √, üs, geçmiş; sonucu çeviriciye ya da dövize gönderir. */
class CalcFragment : Fragment(R.layout.birim_fragment_calc), Refreshable {

    private lateinit var exprView: TextView
    private lateinit var resultView: TextView
    private lateinit var exprScroll: HorizontalScrollView

    /** İfade: ondalık işaret '.', işleçler + − × ÷ ^ % √ ( ) */
    private var expr = ""
    /** '=' sonrası mı (yeni rakam yeni hesap başlatır). */
    private var done = false
    private var lastValue: Double? = null
    private var error = false

    private companion object {
        const val PREFS = "birim_calc"
        const val OPS = "+−×÷^"
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        exprView = view.findViewById(R.id.calc_expr)
        resultView = view.findViewById(R.id.calc_result)
        exprScroll = view.findViewById(R.id.calc_expr_scroll)
        padForBottomNav(view.findViewById(R.id.calc_root))
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(resultView, 24, 52, 2, TypedValue.COMPLEX_UNIT_SP)

        val prefs = requireContext().getSharedPreferences(PREFS, 0)
        expr = prefs.getString("expr", "") ?: ""
        done = prefs.getBoolean("done", false)

        buildKeys(view.findViewById(R.id.calc_keys))

        view.findViewById<ImageView>(R.id.calc_history).apply {
            setOnClickListener { showHistory() }
            pressable(0.88f)
        }
        view.findViewById<TextView>(R.id.calc_to_converter).apply {
            setOnClickListener { current()?.let { v -> (activity as? MainActivity)?.sendToConverter(v) } }
            pressable(0.94f)
        }
        view.findViewById<TextView>(R.id.calc_to_currency).apply {
            setOnClickListener { current()?.let { v -> (activity as? MainActivity)?.sendToCurrency(v) } }
            pressable(0.94f)
        }
        resultView.setOnClickListener {
            current()?.let { v -> ViewKit.copy(requireContext(), Num.format(requireContext(), v)) }
        }
        render()
    }

    override fun onPause() {
        super.onPause()
        requireContext().getSharedPreferences(PREFS, 0).edit()
            .putString("expr", expr).putBoolean("done", done).apply()
    }

    override fun refresh() {
        if (isAdded && view != null) render()
    }

    private fun current(): Double? = if (error) null else (lastValue ?: Expr.tryEval(expr))

    // ---------------- Tuşlar ----------------

    private enum class Kind { DIGIT, OP, FUNC, EQUALS }

    private class Key(val label: String, val kind: Kind, val code: String, val span: Float = 1f, val icon: Int = 0)

    private fun buildKeys(container: LinearLayout) {
        val ctx = requireContext()
        val dec = Num.decimalSeparator(ctx).toString()
        val rows = listOf(
            listOf(Key("√", Kind.FUNC, "√"), Key("xʸ", Kind.FUNC, "^"), Key("(", Kind.FUNC, "("), Key(")", Kind.FUNC, ")"),
                Key("⌫", Kind.FUNC, "back", icon = R.drawable.birim_calc_ic_backspace)),
            listOf(Key("AC", Kind.FUNC, "ac"), Key("±", Kind.FUNC, "neg"), Key("%", Kind.FUNC, "%"), Key("÷", Kind.OP, "÷")),
            listOf(Key("7", Kind.DIGIT, "7"), Key("8", Kind.DIGIT, "8"), Key("9", Kind.DIGIT, "9"), Key("×", Kind.OP, "×")),
            listOf(Key("4", Kind.DIGIT, "4"), Key("5", Kind.DIGIT, "5"), Key("6", Kind.DIGIT, "6"), Key("−", Kind.OP, "−")),
            listOf(Key("1", Kind.DIGIT, "1"), Key("2", Kind.DIGIT, "2"), Key("3", Kind.DIGIT, "3"), Key("+", Kind.OP, "+")),
            listOf(Key("0", Kind.DIGIT, "0", span = 2f), Key(dec, Kind.DIGIT, "."), Key("=", Kind.EQUALS, "=")),
        )
        val gap = ctx.dp(10)
        rows.forEachIndexed { ri, keys ->
            val row = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
            container.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, if (ri == 0) 0.72f else 1f).apply {
                if (ri > 0) topMargin = gap
            })
            keys.forEachIndexed { ki, k ->
                val v = keyView(k, small = ri == 0)
                row.addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, k.span).apply {
                    if (ki > 0) marginStart = gap
                })
            }
        }
    }

    private fun keyView(k: Key, small: Boolean): View {
        val ctx = requireContext()
        val brand = ctx.attrColor(R.attr.birim_brandColor)
        val onBrand = ctx.attrColor(R.attr.birim_onBrand)
        val on = ctx.attrColor(com.google.android.material.R.attr.colorOnSurface)
        val radius = ctx.dpf(if (small) 18f else 24f)
        val bg = when (k.kind) {
            Kind.OP -> Glass.shape(ctx, fill = ctx.attrColor(R.attr.birim_glassTint), radiusPx = radius)
            Kind.EQUALS -> android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(brand, ctx.attrColor(R.attr.birim_brandColor2)),
            ).apply { cornerRadius = radius }
            Kind.FUNC -> Glass.shape(ctx, fill = ctx.attrColor(R.attr.birim_glassFill), radiusPx = radius)
            Kind.DIGIT -> Glass.shape(ctx, fill = ctx.attrColor(R.attr.birim_glassFillStrong), radiusPx = radius)
        }
        val fg = when (k.kind) {
            Kind.OP -> brand
            Kind.EQUALS -> onBrand
            Kind.FUNC -> if (k.code == "ac") brand else on
            Kind.DIGIT -> on
        }
        val view: View = if (k.icon != 0) {
            ImageView(ctx).apply {
                setImageResource(k.icon)
                imageTintList = android.content.res.ColorStateList.valueOf(fg)
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = getString(R.string.birim_calc_backspace)
            }
        } else {
            TextView(ctx).apply {
                text = k.label
                gravity = Gravity.CENTER
                setTextColor(fg)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, if (small) 19f else if (k.kind == Kind.DIGIT) 27f else 26f)
                typeface = ctx.inter(if (k.kind == Kind.DIGIT) InterWeight.MEDIUM else InterWeight.SEMIBOLD)
                includeFontPadding = false
                if (k.code == "ac") tag = "ac"
            }
        }
        view.background = bg
        view.isClickable = true
        view.isFocusable = true
        view.setOnClickListener {
            ViewKit.tick(it)
            press(k.code)
        }
        if (k.code == "back") view.setOnLongClickListener { press("ac"); true }
        view.pressable(0.92f)
        return view
    }

    // ---------------- Mantık ----------------

    private fun lastChar(): Char? = expr.lastOrNull()

    private fun endsWithNumber() = lastChar()?.let { it.isDigit() || it == '.' } == true

    /** Sondaki sayının başlangıç indeksi (sayı yoksa expr.length). */
    private fun numberStart(): Int {
        var i = expr.length
        while (i > 0 && (expr[i - 1].isDigit() || expr[i - 1] == '.')) i--
        return i
    }

    private fun press(code: String) {
        error = false
        when (code) {
            "ac" -> { expr = ""; done = false; lastValue = null }
            "back" -> {
                if (done) { done = false }
                expr = expr.dropLast(1)
                lastValue = null
            }
            "=" -> { evaluate(); return }
            "neg" -> toggleSign()
            "." -> {
                if (done) { expr = ""; done = false }
                val start = numberStart()
                if (!expr.substring(start).contains('.')) {
                    expr += if (endsWithNumber()) "." else if (lastChar() == ')' || lastChar() == '%') "×0." else "0."
                }
                lastValue = null
            }
            "(" -> {
                if (done) { done = false }
                expr += if (endsWithNumber() || lastChar() == ')' || lastChar() == '%') "×(" else "("
                lastValue = null
            }
            ")" -> {
                val open = expr.count { it == '(' } - expr.count { it == ')' }
                val c = lastChar()
                if (open > 0 && c != null && (c.isDigit() || c == ')' || c == '%' || c == '.')) expr += ")"
                lastValue = null
            }
            "%" -> {
                val c = lastChar()
                if (c != null && (c.isDigit() || c == ')' || c == '.')) expr += "%"
                done = false
                lastValue = null
            }
            "√" -> {
                if (done) { expr = ""; done = false }
                expr += if (endsWithNumber() || lastChar() == ')' || lastChar() == '%') "×√" else "√"
                lastValue = null
            }
            "+", "−", "×", "÷", "^" -> {
                done = false
                lastValue = null
                val c = lastChar()
                when {
                    c == null -> if (code == "−") expr = "−" else expr = "0$code"
                    c in OPS -> {
                        // "5×−" (eksi sayı) izinli; diğer işleçler öncekinin yerine geçer
                        if (code == "−" && c != '−' && c != '+') expr += "−"
                        else {
                            expr = expr.dropLast(1)
                            while (expr.isNotEmpty() && expr.last() in OPS) expr = expr.dropLast(1)
                            expr += if (expr.isEmpty()) (if (code == "−") "−" else "0$code") else code
                        }
                    }
                    c == '(' || c == '√' -> if (code == "−") expr += "−"
                    c == '.' -> expr += "0$code"
                    else -> expr += code
                }
            }
            else -> { // rakam
                if (done) { expr = ""; done = false }
                if (lastChar() == ')' || lastChar() == '%') expr += "×"
                // baştaki gereksiz sıfır: "0" + "5" → "5"
                val start = numberStart()
                if (expr.substring(start) == "0") expr = expr.dropLast(1)
                if (expr.length < 120) expr += code
                lastValue = null
            }
        }
        render()
    }

    private fun toggleSign() {
        if (expr.isEmpty()) { expr = "−"; return }
        var start = numberStart()
        if (start == expr.length) {
            // Sayı değil (ör. ")" ile bitiyor): tümünü parantez içine al
            if (lastChar() == ')' || lastChar() == '%') expr = "−($expr)"
            return
        }
        if (start > 0 && expr[start - 1] == '−' && (start == 1 || expr[start - 2] in OPS || expr[start - 2] == '(')) {
            expr = expr.removeRange(start - 1, start)
        } else {
            expr = expr.substring(0, start) + "−" + expr.substring(start)
        }
        done = false
        lastValue = null
    }

    private fun evaluate() {
        if (expr.isBlank()) return
        val ctx = requireContext()
        val full = Expr.complete(expr)
        try {
            val v = Expr.eval(full)
            addHistory(full, v)
            expr = plain(v)
            lastValue = v
            done = true
            error = false
            render()
            resultView.animate().scaleX(1.04f).scaleY(1.04f).setDuration(90L).withEndAction {
                resultView.animate().scaleX(1f).scaleY(1f).setDuration(180L).start()
            }.start()
        } catch (e: ArithmeticException) {
            showError(if (e.message == Expr.ERR_DIV_ZERO) R.string.birim_calc_err_div0 else R.string.birim_calc_err_math)
        } catch (e: Exception) {
            showError(R.string.birim_calc_err_syntax)
        }
        ctx.hashCode()
    }

    private fun showError(res: Int) {
        error = true
        resultView.text = getString(res)
        resultView.setTextColor(requireContext().attrColor(R.attr.birim_statusOverdue, 0xFFDC2626.toInt()))
    }

    /** Sonucu ifade olarak yazılabilir hâle getirir: 12 anlamlı basamak, '.' ondalık, bilimsel yok. */
    private fun plain(v: Double): String {
        val bd = BigDecimal(v).round(MathContext(12, RoundingMode.HALF_UP)).stripTrailingZeros()
        val s = bd.toPlainString()
        return if (s.startsWith("-")) "−" + s.substring(1) else s
    }

    private fun render() {
        val ctx = context ?: return
        val sep = Num.decimalSeparator(ctx)
        exprView.text = if (expr.isEmpty()) "" else expr.replace('.', sep)
        exprScroll.post { exprScroll.fullScroll(View.FOCUS_RIGHT) }
        (view?.findViewWithTag<TextView>("ac"))?.text = if (expr.isEmpty()) "AC" else "C"
        if (error) return
        val on = ctx.attrColor(com.google.android.material.R.attr.colorOnSurface)
        val v = lastValue ?: Expr.tryEval(expr)
        resultView.setTextColor(if (done) ctx.attrColor(R.attr.birim_brandColor) else on)
        resultView.text = when {
            v != null -> Num.format(ctx, v)
            expr.isEmpty() -> "0"
            else -> resultView.text
        }
        resultView.alpha = if (done || expr.isEmpty()) 1f else 0.72f
    }

    // ---------------- Geçmiş ----------------

    private fun history(): List<Pair<String, Double>> {
        val raw = requireContext().getSharedPreferences(PREFS, 0).getString("history", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("e") to o.getDouble("v") } }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun addHistory(e: String, v: Double) {
        val list = (listOf(e to v) + history().filterNot { it.first == e }).take(30)
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("e", it.first).put("v", it.second)) }
        requireContext().getSharedPreferences(PREFS, 0).edit().putString("history", a.toString()).apply()
    }

    private fun showHistory() {
        val ctx = requireContext()
        val dialog = BottomSheetDialog(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.birim_sheet_picker, null, false)
        dialog.setContentView(root)
        root.findViewById<TextView>(R.id.pk_title).setText(R.string.birim_calc_history)
        (root.findViewById<View>(R.id.pk_search).parent as View).visibility = View.GONE
        val list = root.findViewById<LinearLayout>(R.id.pk_list)
        val empty = root.findViewById<TextView>(R.id.pk_empty)
        val items = history()
        empty.setText(R.string.birim_calc_history_empty)
        empty.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        val sep = Num.decimalSeparator(ctx)
        items.forEach { (e, v) ->
            val row = ViewKit.row(ctx, null, Num.format(ctx, v), e.replace('.', sep) + " =", null)
            row.title.textSize = 20f
            row.title.typeface = ctx.inter(InterWeight.SEMIBOLD)
            row.root.setOnClickListener {
                dialog.dismiss()
                expr = plain(v)
                lastValue = v
                done = true
                error = false
                render()
            }
            if (list.childCount > 0) list.addView(ViewKit.divider(ctx))
            list.addView(row.root)
        }
        if (items.isNotEmpty()) {
            val clear = TextView(ctx, null, 0, R.style.birim_cv_SmallPill).apply {
                setText(R.string.birim_calc_history_clear)
                setTextColor(ctx.attrColor(R.attr.birim_brandColor))
                setOnClickListener {
                    ctx.getSharedPreferences(PREFS, 0).edit().remove("history").apply()
                    dialog.dismiss()
                }
            }
            list.addView(clear, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ctx.dp(38)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                topMargin = ctx.dp(12)
                bottomMargin = ctx.dp(8)
            })
        }
        dialog.setOnShowListener {
            dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)
                ?.setBackgroundResource(android.R.color.transparent)
        }
        dialog.show()
        root.findViewById<NestedScrollView>(R.id.pk_scroll)
    }
}
