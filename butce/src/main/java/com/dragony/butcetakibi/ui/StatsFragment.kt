package com.dragony.butcetakibi.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.dragony.butcetakibi.BudgetPeriod
import com.dragony.butcetakibi.Calc
import com.dragony.butcetakibi.CategoryTotal
import com.dragony.butcetakibi.Dates
import com.dragony.butcetakibi.LocaleHelper
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.TxType
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import kotlin.math.abs

/**
 * "Charts" tab: for the period picked in [PeriodState] and the chosen type (expense / income),
 * a donut by category with a legend, the last 6 periods as bars and four small insight tiles.
 */
class StatsFragment : Fragment(), Refreshable {

    companion object {
        private const val KEY_TYPE = "st_type"
        /** Legend rows at most; the rest are merged into "Others". */
        private const val MAX_ROWS = 8
    }

    private var type: TxType = TxType.EXPENSE
    private var firstBind = true
    private val periodListener: () -> Unit = { refresh() }

    /** A legend / donut entry: a category or the merged "Others" bucket. */
    private data class Entry(val emoji: String, val name: String, val amount: Double, val color: Int)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.butce_fragment_stats, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        savedInstanceState?.getString(KEY_TYPE)?.let { type = TxType.of(it) }

        padForBottomNav(view.findViewById<NestedScrollView>(R.id.st_scroll))

        val segment = view.findViewById<GlassSegmentedControl>(R.id.st_segment)
        segment.setSegments(listOf(getString(R.string.butce_type_expense), getString(R.string.butce_type_income)))
        segment.setSelectedIndex(if (type == TxType.INCOME) 1 else 0, animate = false)
        segment.setOnSegmentSelectedListener { i ->
            type = if (i == 1) TxType.INCOME else TxType.EXPENSE
            refresh()
        }

        view.findViewById<MaterialButton>(R.id.st_empty_add).apply {
            pressable()
            setOnClickListener { openEditTx(requireContext(), type = type) }
        }

        PeriodState.addListener(periodListener)
        firstBind = true
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TYPE, type.name)
    }

    override fun onDestroyView() {
        PeriodState.removeListener(periodListener)
        super.onDestroyView()
    }

    override fun refresh() {
        val root = view ?: return
        val ctx = context ?: return
        val period = PeriodState.period(ctx)
        val cats = Calc.byCategory(ctx, period, type)
        val total = cats.sumOf { it.amount }
        val hasData = cats.isNotEmpty() && total > 0.0

        val content = root.findViewById<View>(R.id.st_content)
        val empty = root.findViewById<View>(R.id.st_empty)
        content.isVisible = hasData
        empty.isVisible = !hasData

        if (!hasData) {
            root.findViewById<TextView>(R.id.st_empty_sub).text = getString(
                if (type == TxType.INCOME) R.string.butce_st_empty_sub_income else R.string.butce_st_empty_sub_expense,
                period.label(ctx),
            )
            if (firstBind) empty.revealUp()
            firstBind = false
            return
        }

        val pf = NumberFormat.getPercentInstance(LocaleHelper.locale(ctx)).apply { maximumFractionDigits = 0 }
        bindDonut(root, cats, total, pf)
        val history = Calc.history(ctx, 6, PeriodState.offset)
        bindBars(root, history)
        bindInsights(root, period, cats, total, history, pf)

        if (firstBind) content.revealUp()
        firstBind = false
    }

    /* ---------------- Donut + legend ---------------- */

    private fun bindDonut(root: View, cats: List<CategoryTotal>, total: Double, pf: NumberFormat) {
        val ctx = requireContext()
        val entries = ArrayList<Entry>()
        val shown = if (cats.size > MAX_ROWS) cats.take(MAX_ROWS - 1) else cats
        shown.forEach { entries.add(Entry(it.category.emoji, getString(it.category.labelRes), it.amount, it.category.color)) }
        if (cats.size > MAX_ROWS) {
            val rest = cats.drop(MAX_ROWS - 1).sumOf { it.amount }
            entries.add(Entry("🧩", getString(R.string.butce_st_others), rest, ctx.attrColor(R.attr.butce_textMuted)))
        }

        root.findViewById<TextView>(R.id.st_donut_title).text = getString(
            if (type == TxType.INCOME) R.string.butce_st_donut_title_income else R.string.butce_st_donut_title_expense
        )

        val donut = root.findViewById<DonutChartView>(R.id.st_donut)
        donut.setData(
            entries.map { DonutChartView.Slice(it.amount.toFloat(), it.color) },
            Money.format(ctx, total),
            getString(if (type == TxType.INCOME) R.string.butce_st_donut_sub_income else R.string.butce_st_donut_sub_expense),
        )

        val legend = root.findViewById<LinearLayout>(R.id.st_legend)
        legend.removeAllViews()
        val inflater = LayoutInflater.from(ctx)
        val described = ArrayList<String>()
        for (e in entries) {
            val row = inflater.inflate(R.layout.butce_item_st_legend, legend, false)
            val share = if (total > 0.0) e.amount / total else 0.0
            tintBackground(row.findViewById(R.id.st_lg_dot), e.color)
            row.findViewById<TextView>(R.id.st_lg_name).text = "${e.emoji}  ${e.name}"
            row.findViewById<TextView>(R.id.st_lg_amount).text = Money.format(ctx, e.amount)
            row.findViewById<TextView>(R.id.st_lg_percent).text = pf.format(share)
            legend.addView(row)
            described.add("${e.name} ${Money.format(ctx, e.amount)} (${pf.format(share)})")
        }
        donut.contentDescription = getString(R.string.butce_st_donut_cd, described.joinToString(", "))
    }

    /* ---------------- Bars: last 6 periods ---------------- */

    private fun bindBars(root: View, history: List<Triple<BudgetPeriod, Double, Double>>) {
        val ctx = requireContext()
        root.findViewById<TextView>(R.id.st_bar_tag).text =
            getString(if (type == TxType.INCOME) R.string.butce_type_income else R.string.butce_type_expense)

        val values = history.map { if (type == TxType.INCOME) it.second else it.third }
        val bars = history.mapIndexed { i, h ->
            val v = values[i]
            BarChartView.Bar(
                label = h.first.shortLabel(ctx),
                value = v.toFloat(),
                valueLabel = if (v > 0.0) Money.format(ctx, v) else "",
                highlight = i == history.lastIndex,
            )
        }
        val chart = root.findViewById<BarChartView>(R.id.st_bars)
        chart.setData(bars)
        chart.contentDescription = getString(
            R.string.butce_st_bar_cd,
            history.mapIndexed { i, h -> "${h.first.label(ctx)} ${Money.format(ctx, values[i])}" }.joinToString(", "),
        )

        val avg = if (values.isEmpty()) 0.0 else values.sum() / values.size
        root.findViewById<TextView>(R.id.st_bar_avg).text =
            getString(R.string.butce_st_bar_avg, values.size, Money.format(ctx, avg))
    }

    /* ---------------- Insight tiles ---------------- */

    private fun bindInsights(
        root: View,
        period: BudgetPeriod,
        cats: List<CategoryTotal>,
        total: Double,
        history: List<Triple<BudgetPeriod, Double, Double>>,
        pf: NumberFormat,
    ) {
        val ctx = requireContext()
        val onSurface = ctx.attrColor(com.google.android.material.R.attr.colorOnSurface)
        val income = type == TxType.INCOME

        // 1) Daily average
        val summary = Calc.summary(ctx, period)
        val days = if (period.isCurrent) period.daysPassed else period.days
        val daily = if (income) {
            if (days <= 0) 0.0 else summary.income / days
        } else {
            summary.dailyAverage
        }
        tile(
            root.findViewById(R.id.st_ins_daily),
            "📅  " + getString(R.string.butce_st_ins_daily),
            Money.format(ctx, daily),
            if (days > 0) resources.getQuantityString(R.plurals.butce_st_ins_days, days, days) else "",
            onSurface,
        )

        // 2) Top category
        val top = cats.first()
        val topShare = if (total > 0.0) top.amount / total else 0.0
        tile(
            root.findViewById(R.id.st_ins_top),
            "🏆  " + getString(R.string.butce_st_ins_top),
            "${top.category.emoji} ${getString(top.category.labelRes)}",
            getString(R.string.butce_st_pair, Money.format(ctx, top.amount), pf.format(topShare)),
            onSurface,
        )

        // 3) Change vs the previous period
        val prev = if (history.size >= 2) {
            val p = history[history.size - 2]
            if (income) p.second else p.third
        } else {
            0.0
        }
        val changeTile = root.findViewById<View>(R.id.st_ins_change)
        if (prev <= 0.0) {
            tile(
                changeTile,
                "⚖️  " + getString(R.string.butce_st_ins_change),
                getString(R.string.butce_st_ins_dash),
                getString(R.string.butce_st_ins_no_prev),
                onSurface,
            )
        } else {
            val pct = (total - prev) / prev
            val up = pct > 0.0005
            val down = pct < -0.0005
            val value = when {
                up -> "+" + pf.format(abs(pct))
                down -> "−" + pf.format(abs(pct))
                else -> pf.format(0)
            }
            val good = ctx.attrColor(R.attr.butce_statusPaid, 0xFF16A34A.toInt())
            val bad = ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt())
            val color = when {
                up -> if (income) good else bad
                down -> if (income) bad else good
                else -> onSurface
            }
            tile(
                changeTile,
                "⚖️  " + getString(R.string.butce_st_ins_change),
                value,
                getString(R.string.butce_st_ins_prev, Money.format(ctx, prev)),
                color,
            )
        }

        // 4) Largest single entry (tap to open it)
        val biggest = Calc.transactions(ctx, period).filter { it.type == type }.maxByOrNull { it.amount }
        val biggestTile = root.findViewById<View>(R.id.st_ins_biggest)
        if (biggest != null) {
            val what = biggest.note.trim().ifEmpty { getString(biggest.category.labelRes) }
            tile(
                biggestTile,
                (if (income) "💰  " else "💸  ") +
                    getString(if (income) R.string.butce_st_ins_biggest_income else R.string.butce_st_ins_biggest_expense),
                Money.format(ctx, biggest.amount),
                getString(R.string.butce_st_pair, "${biggest.category.emoji} $what", Dates.short(ctx, biggest.date)),
                onSurface,
            )
            biggestTile.isClickable = true
            biggestTile.setOnClickListener { openEditTx(ctx, txId = biggest.id) }
            biggestTile.pressable(0.97f)
        } else {
            tile(
                biggestTile,
                getString(if (income) R.string.butce_st_ins_biggest_income else R.string.butce_st_ins_biggest_expense),
                getString(R.string.butce_st_ins_dash),
                "",
                onSurface,
            )
            biggestTile.setOnClickListener(null)
            biggestTile.isClickable = false
        }
    }

    private fun tile(tile: View, label: String, value: String, sub: String, valueColor: Int) {
        tile.findViewById<TextView>(R.id.st_ins_label).text = label
        tile.findViewById<TextView>(R.id.st_ins_value).apply {
            text = value
            setTextColor(valueColor)
        }
        tile.findViewById<TextView>(R.id.st_ins_sub).apply {
            text = sub
            isVisible = sub.isNotEmpty()
        }
        tile.contentDescription = listOf(label.trim(), value, sub).filter { it.isNotBlank() }.joinToString(", ")
    }
}
