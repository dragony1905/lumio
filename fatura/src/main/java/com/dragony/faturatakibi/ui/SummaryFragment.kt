package com.dragony.faturatakibi.ui

import android.animation.ValueAnimator
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.dragony.faturatakibi.Calc
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.Due
import com.dragony.faturatakibi.LocaleHelper
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.data.Kind
import com.dragony.faturatakibi.data.Period
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.data.Store
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat
import java.time.YearMonth

/** "Summary" tab: this month at a glance, subscriptions, overdue and upcoming payments. */
class SummaryFragment : Fragment(), Refreshable {

    private var scroll: NestedScrollView? = null
    private var emptyState: View? = null
    private var totalAnim: ValueAnimator? = null
    private var lastSignature: Int? = null
    private var firstBind = true

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fatura_fragment_summary, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        scroll = view.findViewById(R.id.summary_scroll)
        emptyState = view.findViewById(R.id.empty_state)
        scroll?.let { padForBottomNav(it) }
        emptyState?.let { padForBottomNav(it) }
        view.findViewById<MaterialButton>(R.id.empty_add).apply {
            setOnClickListener { openEditBill(requireContext()) }
            pressable()
        }
        val subsBadge = view.findViewById<View>(R.id.subs_badge)
        tintBackground(subsBadge, ColorUtils.setAlphaComponent(requireContext().attrColor(R.attr.fatura_brandColor), 46))
        lastSignature = null
        firstBind = true
        refresh()
    }

    override fun onDestroyView() {
        totalAnim?.cancel()
        totalAnim = null
        scroll = null
        emptyState = null
        super.onDestroyView()
    }

    override fun refresh() {
        val root = view ?: return
        val ctx = context ?: return

        // Skip work (and keep entry animations) when nothing changed
        val signature = listOf(
            Store.bills(ctx), Store.payments(ctx), Dates.today(), Settings.currency(ctx),
        ).hashCode()
        if (signature == lastSignature) return
        lastSignature = signature

        val bills = Store.activeBills(ctx)
        val hasBills = bills.isNotEmpty()
        scroll?.isVisible = hasBills
        emptyState?.isVisible = !hasBills
        if (!hasBills) {
            if (firstBind) emptyState?.revealUp()
            firstBind = false
            return
        }

        bindHeader(root)
        bindSubscriptions(root)
        bindLists(root)
        if (firstBind) {
            root.findViewById<View>(R.id.card_header).revealUp(0)
            root.findViewById<View>(R.id.card_subs).revealUp(70)
            root.findViewById<View>(R.id.list_overdue).revealUp(130)
            root.findViewById<View>(R.id.list_upcoming).revealUp(170)
        }
        firstBind = false
    }

    private fun bindHeader(root: View) {
        val ctx = requireContext()
        val s = Calc.monthSummary(ctx, YearMonth.now())
        root.findViewById<TextView>(R.id.sum_month).text = Dates.month(ctx, s.month)

        val total = root.findViewById<TextView>(R.id.sum_total)
        totalAnim?.cancel()
        totalAnim = animateMoney(total, s.total, animate = firstBind)

        val paidLeft = root.findViewById<TextView>(R.id.sum_paid_left)
        paidLeft.text = when {
            s.total <= 0.0 -> getString(R.string.fatura_summary_nothing_due)
            s.remaining <= 0.0 -> getString(R.string.fatura_summary_all_paid)
            else -> getString(
                R.string.fatura_summary_paid_left,
                Money.format(ctx, s.paid),
                Money.format(ctx, s.remaining),
            )
        }

        val overdue = root.findViewById<TextView>(R.id.sum_overdue)
        overdue.isVisible = s.overdueCount > 0
        if (s.overdueCount > 0) {
            overdue.text = resources.getQuantityString(
                R.plurals.fatura_summary_overdue, s.overdueCount, s.overdueCount, Money.format(ctx, s.overdue),
            )
        }

        val pct = NumberFormat.getPercentInstance(LocaleHelper.locale(ctx)).apply {
            maximumFractionDigits = 0
        }.format(s.progress.toDouble())
        val ring = root.findViewById<RingView>(R.id.sum_ring)
        ring.centerText = pct
        ring.label = getString(R.string.fatura_ring_paid)
        ring.contentDescription = getString(R.string.fatura_ring_cd, pct)
        ring.setProgress(s.progress, animate = true)
    }

    private fun bindSubscriptions(root: View) {
        val ctx = requireContext()
        val subs = Store.activeBills(ctx).filter { it.kind == Kind.SUBSCRIPTION && it.period != Period.ONCE }
        val monthly = Calc.monthlyRecurring(ctx, Kind.SUBSCRIPTION)
        root.findViewById<TextView>(R.id.subs_count).text =
            if (subs.isEmpty()) getString(R.string.fatura_subs_none)
            else resources.getQuantityString(R.plurals.fatura_subs_count, subs.size, subs.size)
        root.findViewById<TextView>(R.id.subs_month).text = getString(R.string.fatura_stats_amount_month, Money.format(ctx, monthly))
        root.findViewById<TextView>(R.id.subs_year).text = getString(R.string.fatura_subs_yearly, Money.format(ctx, monthly * 12))
    }

    private fun bindLists(root: View) {
        val ctx = requireContext()
        val overdue = Calc.overdue(ctx).sortedBy { it.date }
        val upcoming = Calc.upcoming(ctx, 30).filter { !it.overdue }

        val overdueList = root.findViewById<LinearLayout>(R.id.list_overdue)
        val upcomingList = root.findViewById<LinearLayout>(R.id.list_upcoming)
        overdueList.removeAllViews()
        upcomingList.removeAllViews()

        root.findViewById<View>(R.id.title_overdue).isVisible = overdue.isNotEmpty()
        overdue.forEach { addRow(overdueList, it, showPay = true) }

        root.findViewById<View>(R.id.card_upcoming_empty).isVisible = upcoming.isEmpty()
        upcoming.forEach { due ->
            // Paying always settles the bill's next due date, so only offer it on that row
            addRow(upcomingList, due, showPay = due.date == due.bill.nextDue)
        }
    }

    private fun addRow(parent: LinearLayout, due: Due, showPay: Boolean) {
        val ctx = requireContext()
        val row = LayoutInflater.from(ctx).inflate(R.layout.fatura_item_due, parent, false)
        val bill = due.bill
        categoryBadge(row.findViewById(R.id.due_badge), bill.category)
        row.findViewById<TextView>(R.id.due_name).text = bill.name
        val date = Dates.short(ctx, due.date)
        val rel = Dates.relative(ctx, due.date)
        val amount = Money.format(ctx, bill.amount)
        row.findViewById<TextView>(R.id.due_date).text = date
        row.findViewById<TextView>(R.id.due_rel).apply {
            text = rel
            setTextColor(dueColor(ctx, due.daysLeft))
        }
        row.findViewById<TextView>(R.id.due_amount).text = amount

        val pay = row.findViewById<MaterialButton>(R.id.due_pay)
        pay.isVisible = showPay
        pay.contentDescription = "${getString(R.string.fatura_action_pay)} ${bill.name}"
        pay.setOnClickListener { (activity as? MainActivity)?.showPayDialog(bill.id) }
        pay.pressable(0.92f)
        row.findViewById<View>(R.id.due_auto).isVisible = bill.autopay && !showPay

        row.contentDescription = getString(R.string.fatura_due_row_cd, bill.name, amount, date, rel)
        row.setOnClickListener { openEditBill(ctx, bill.id) }
        row.pressable(0.97f)
        parent.addView(row)
    }
}
