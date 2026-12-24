package com.dragony.faturatakibi.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.dragony.faturatakibi.Calc
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.LocaleHelper
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.data.Kind
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.data.Store
import java.text.NumberFormat
import java.time.YearMonth

/** "Stats" tab: last 6 months of spending, monthly cost by category and fixed costs. */
class StatsFragment : Fragment(), Refreshable {

    private var scroll: NestedScrollView? = null
    private var emptyState: View? = null
    private var lastSignature: Int? = null
    private var firstBind = true

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fatura_fragment_stats, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        scroll = view.findViewById(R.id.stats_scroll)
        emptyState = view.findViewById(R.id.stats_empty)
        scroll?.let { padForBottomNav(it) }
        emptyState?.let { padForBottomNav(it) }
        view.findViewById<View>(R.id.stats_split).clipToOutline = true
        tintBackground(view.findViewById(R.id.stats_dot_bills), requireContext().attrColor(R.attr.fatura_brandColor))
        tintBackground(view.findViewById(R.id.stats_dot_subs), requireContext().attrColor(R.attr.fatura_chartAccent))
        lastSignature = null
        firstBind = true
        refresh()
    }

    override fun onDestroyView() {
        scroll = null
        emptyState = null
        super.onDestroyView()
    }

    override fun refresh() {
        val root = view ?: return
        val ctx = context ?: return
        val signature = listOf(
            Store.bills(ctx), Store.payments(ctx), YearMonth.now(), Settings.currency(ctx),
        ).hashCode()
        if (signature == lastSignature) return
        lastSignature = signature

        val hasData = Store.bills(ctx).isNotEmpty() || Store.payments(ctx).isNotEmpty()
        scroll?.isVisible = hasData
        emptyState?.isVisible = !hasData
        if (!hasData) {
            if (firstBind) emptyState?.revealUp()
            firstBind = false
            return
        }

        bindSpending(root)
        bindCategories(root)
        bindFixed(root)
        if (firstBind) scroll?.revealUp()
        firstBind = false
    }

    private fun bindSpending(root: View) {
        val ctx = requireContext()
        val months = Calc.spendByMonth(ctx, 6)
        val now = YearMonth.now()
        val sum = months.sumOf { it.second }
        root.findViewById<TextView>(R.id.stats_spend_total).text =
            getString(R.string.fatura_stats_spend_total, Money.format(ctx, sum))
        root.findViewById<View>(R.id.stats_spend_empty).isVisible = sum <= 0.0

        val bars = months.map { (ym, value) ->
            BarChartView.Bar(
                label = Dates.monthShort(ctx, ym),
                value = value.toFloat(),
                valueLabel = if (value > 0.0) Money.format(ctx, value) else "",
                highlight = ym == now,
            )
        }
        val chart = root.findViewById<BarChartView>(R.id.stats_bars)
        chart.setData(bars)
        chart.contentDescription = getString(
            R.string.fatura_chart_bar_cd,
            months.joinToString(", ") { (ym, v) -> "${Dates.month(ctx, ym)} ${Money.format(ctx, v)}" },
        )
    }

    private fun bindCategories(root: View) {
        val ctx = requireContext()
        val cats = Calc.monthlyByCategory(ctx)
        val total = cats.sumOf { it.second }
        val donut = root.findViewById<DonutChartView>(R.id.stats_donut)
        val legend = root.findViewById<LinearLayout>(R.id.stats_legend)
        val empty = root.findViewById<View>(R.id.stats_cat_empty)
        legend.removeAllViews()
        empty.isVisible = cats.isEmpty()

        donut.setData(
            cats.map { DonutChartView.Slice(it.second.toFloat(), it.first.color) },
            Money.format(ctx, total),
            getString(R.string.fatura_stats_per_month),
        )

        val pf = NumberFormat.getPercentInstance(LocaleHelper.locale(ctx)).apply { maximumFractionDigits = 0 }
        val inflater = LayoutInflater.from(ctx)
        val described = ArrayList<String>()
        for ((cat, amount) in cats) {
            val row = inflater.inflate(R.layout.fatura_item_legend, legend, false)
            val name = getString(cat.labelRes)
            val share = if (total > 0) amount / total else 0.0
            tintBackground(row.findViewById(R.id.legend_dot), cat.color)
            row.findViewById<TextView>(R.id.legend_name).text = "${cat.emoji}  $name"
            row.findViewById<TextView>(R.id.legend_amount).text =
                getString(R.string.fatura_stats_amount_month, Money.format(ctx, amount))
            row.findViewById<TextView>(R.id.legend_percent).text = pf.format(share)
            legend.addView(row)
            described.add("$name ${Money.format(ctx, amount)} (${pf.format(share)})")
        }
        donut.contentDescription = getString(R.string.fatura_chart_donut_cd, described.joinToString(", "))
    }

    private fun bindFixed(root: View) {
        val ctx = requireContext()
        val all = Calc.monthlyRecurring(ctx)
        val bills = Calc.monthlyRecurring(ctx, Kind.BILL)
        val subs = Calc.monthlyRecurring(ctx, Kind.SUBSCRIPTION)
        root.findViewById<TextView>(R.id.stats_avg).text = Money.format(ctx, all)
        root.findViewById<TextView>(R.id.stats_year).text = Money.format(ctx, all * 12)
        root.findViewById<TextView>(R.id.stats_bills_amount).text =
            getString(R.string.fatura_stats_amount_month, Money.format(ctx, bills))
        root.findViewById<TextView>(R.id.stats_subs_amount).text =
            getString(R.string.fatura_stats_amount_month, Money.format(ctx, subs))

        val split = root.findViewById<View>(R.id.stats_split)
        val billsSeg = root.findViewById<View>(R.id.stats_split_bills)
        val subsSeg = root.findViewById<View>(R.id.stats_split_subs)
        split.isVisible = bills + subs > 0.0
        (billsSeg.layoutParams as LinearLayout.LayoutParams).weight = bills.toFloat()
        (subsSeg.layoutParams as LinearLayout.LayoutParams).weight = subs.toFloat()
        billsSeg.isVisible = bills > 0.0
        subsSeg.isVisible = subs > 0.0
        billsSeg.requestLayout()
        subsSeg.requestLayout()
    }
}
