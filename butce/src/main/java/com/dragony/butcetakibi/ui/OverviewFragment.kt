package com.dragony.butcetakibi.ui

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.core.view.isVisible
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.dragony.butcetakibi.BudgetPeriod
import com.dragony.butcetakibi.Calc
import com.dragony.butcetakibi.Dates
import com.dragony.butcetakibi.LocaleHelper
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.PeriodSummary
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.Settings
import com.dragony.butcetakibi.data.Store
import com.dragony.butcetakibi.data.Transaction
import com.dragony.butcetakibi.data.TxType
import com.google.android.material.button.MaterialButton
import java.text.NumberFormat

/**
 * "Overview" tab: the chosen period at a glance — spent vs budget, income / expense / balance,
 * a warning when close to or over the budget, category limits, top spending and recent activity.
 */
class OverviewFragment : Fragment(), Refreshable {

    private var scroll: NestedScrollView? = null
    private var emptyState: View? = null
    private val animators = ArrayList<ValueAnimator>()
    private var lastSignature: Int? = null
    private var lastOffset: Int? = null
    private var firstBind = true
    private val periodListener: () -> Unit = { refresh() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.butce_fragment_overview, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        scroll = view.findViewById(R.id.ov_scroll)
        emptyState = view.findViewById(R.id.ov_empty_state)
        scroll?.let { padForBottomNav(it) }
        emptyState?.let { padForBottomNav(it) }

        view.findViewById<PeriodSwitcherView>(R.id.ov_period).bind()

        view.findViewById<MaterialButton>(R.id.ov_empty_add).apply {
            setOnClickListener { openEditTx(ctx, type = TxType.EXPENSE) }
            pressable()
        }
        view.findViewById<MaterialButton>(R.id.ov_set_budget).apply {
            setOnClickListener { goToTab(R.id.nav_budget) }
            pressable(0.92f)
        }
        view.findViewById<MaterialButton>(R.id.ov_limits_all).apply {
            setOnClickListener { goToTab(R.id.nav_budget) }
            pressable(0.92f)
        }
        view.findViewById<MaterialButton>(R.id.ov_recent_all).apply {
            setOnClickListener { goToTab(R.id.nav_transactions) }
            pressable()
        }
        // Press feedback only; these cards don't open anything
        view.findViewById<View>(R.id.ov_card_income).pressable(0.97f)
        view.findViewById<View>(R.id.ov_card_expense).pressable(0.97f)
        view.findViewById<View>(R.id.ov_card_header).pressable(0.985f)

        PeriodState.addListener(periodListener)
        lastSignature = null
        lastOffset = null
        firstBind = true
        refresh()
    }

    override fun onDestroyView() {
        PeriodState.removeListener(periodListener)
        cancelAnimators()
        scroll = null
        emptyState = null
        super.onDestroyView()
    }

    private fun goToTab(itemId: Int) {
        (activity as? MainActivity)?.selectTab(itemId)
    }

    private fun cancelAnimators() {
        animators.forEach { it.cancel() }
        animators.clear()
    }

    override fun refresh() {
        val root = view ?: return
        val ctx = context ?: return

        val all = Store.transactions(ctx)
        // Skip work (and keep entry animations) when nothing changed
        val signature = listOf(
            all, Store.totalLimit(ctx), Store.categoryLimits(ctx), Dates.today(),
            Settings.currency(ctx), Settings.warnPercent(ctx), Settings.periodStartDay(ctx),
            PeriodState.offset, LocaleHelper.locale(ctx),
        ).hashCode()
        if (signature == lastSignature) return
        lastSignature = signature

        val periodChanged = lastOffset != null && lastOffset != PeriodState.offset
        lastOffset = PeriodState.offset
        cancelAnimators()

        val hasAny = all.isNotEmpty()
        scroll?.isVisible = hasAny
        emptyState?.isVisible = !hasAny
        if (!hasAny) {
            if (firstBind) emptyState?.revealUp()
            firstBind = false
            return
        }

        val animate = firstBind || periodChanged
        val period = PeriodState.period(ctx)
        val summary = Calc.summary(ctx, period)
        val periodTxs = Calc.transactions(ctx, period)

        bindHeader(root, period, summary, animate)
        bindFlow(root, summary)
        bindWarning(root, summary)
        bindLimits(root, period, animate)
        bindTop(root, period, summary, animate)
        bindRecent(root, periodTxs)

        if (firstBind) {
            root.findViewById<View>(R.id.ov_period).revealUp(0)
            root.findViewById<View>(R.id.ov_card_header).revealUp(40)
            root.findViewById<View>(R.id.ov_flow_row).revealUp(90)
            root.findViewById<View>(R.id.ov_balance_row).revealUp(110)
            root.findViewById<View>(R.id.ov_warn).revealUp(130)
            root.findViewById<View>(R.id.ov_limits_section).revealUp(160)
            root.findViewById<View>(R.id.ov_top_section).revealUp(190)
            root.findViewById<View>(R.id.ov_recent_section).revealUp(220)
        }
        firstBind = false
    }

    /* ---------------- Spent vs budget ---------------- */

    private fun bindHeader(root: View, period: BudgetPeriod, s: PeriodSummary, animate: Boolean) {
        val ctx = requireContext()

        val spent = root.findViewById<TextView>(R.id.ov_spent)
        animateMoney(spent, s.expense, animate)?.let { animators.add(it) }

        val budgetLine = root.findViewById<TextView>(R.id.ov_budget_line)
        budgetLine.isVisible = s.hasLimit
        if (s.hasLimit) {
            if (s.over) {
                val red = ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt())
                val sb = SpannableStringBuilder(getString(R.string.butce_ov_budget_of, Money.format(ctx, s.limit)))
                sb.append(" · ")
                val start = sb.length
                sb.append(getString(R.string.butce_ov_over_by, Money.format(ctx, -s.remaining)))
                sb.setSpan(ForegroundColorSpan(red), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                budgetLine.text = sb
            } else {
                budgetLine.text = getString(
                    R.string.butce_ov_budget_left,
                    Money.format(ctx, s.limit),
                    Money.format(ctx, s.remaining),
                )
            }
        }

        // Daily line: only for the period that contains today (never for a future one)
        val daily = root.findViewById<TextView>(R.id.ov_daily_line)
        val showDaily = period.isCurrent && !period.isFuture && period.daysLeft > 0
        daily.isVisible = showDaily
        if (showDaily) {
            val days = resources.getQuantityString(R.plurals.butce_ov_days_left, period.daysLeft, period.daysLeft)
            val first = when {
                s.hasLimit && s.over -> getString(R.string.butce_ov_daily_none)
                s.hasLimit -> getString(R.string.butce_ov_daily_allowance, Money.format(ctx, s.dailyAllowance))
                else -> getString(R.string.butce_ov_daily_avg, Money.format(ctx, s.dailyAverage))
            }
            daily.text = "$first · $days"
            daily.setTextColor(
                if (s.hasLimit && s.over) ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt())
                else ctx.attrColor(androidx.appcompat.R.attr.colorPrimary)
            )
        }

        val ring = root.findViewById<RingView>(R.id.ov_ring)
        val setBudget = root.findViewById<MaterialButton>(R.id.ov_set_budget)
        ring.isVisible = s.hasLimit
        setBudget.isVisible = !s.hasLimit
        if (s.hasLimit) {
            val pct = percent(s.used.toDouble())
            ring.centerText = pct
            ring.label = getString(R.string.butce_ov_ring_used)
            ring.contentDescription = getString(R.string.butce_ov_ring_cd, pct)
            ring.setProgress(s.used.coerceIn(0f, 1f), animate = true)
        }
    }

    /* ---------------- Income / expense / balance ---------------- */

    private fun bindFlow(root: View, s: PeriodSummary) {
        val ctx = requireContext()
        val green = ctx.attrColor(R.attr.butce_statusPaid, 0xFF16A34A.toInt())
        val red = ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt())
        val onSurface = ctx.attrColor(com.google.android.material.R.attr.colorOnSurface)

        root.findViewById<TextView>(R.id.ov_income).text = "+" + Money.format(ctx, s.income)
        root.findViewById<TextView>(R.id.ov_expense).text = "−" + Money.format(ctx, s.expense)
        root.findViewById<View>(R.id.ov_card_income).contentDescription =
            "${getString(R.string.butce_type_income)}, ${Money.format(ctx, s.income)}"
        root.findViewById<View>(R.id.ov_card_expense).contentDescription =
            "${getString(R.string.butce_type_expense)}, ${Money.format(ctx, s.expense)}"

        val balance = root.findViewById<TextView>(R.id.ov_balance)
        val b = s.balance
        balance.text = when {
            b > 0.0 -> "+" + Money.format(ctx, b)
            b < 0.0 -> "−" + Money.format(ctx, -b)
            else -> Money.format(ctx, 0.0)
        }
        balance.setTextColor(
            when {
                b > 0.0 -> green
                b < 0.0 -> red
                else -> onSurface
            }
        )
    }

    /* ---------------- Warning band ---------------- */

    private fun bindWarning(root: View, s: PeriodSummary) {
        val ctx = requireContext()
        val warnAt = Settings.warnPercent(ctx) / 100f
        val band = root.findViewById<View>(R.id.ov_warn)
        val show = s.over || (s.hasLimit && s.used >= warnAt)
        band.isVisible = show
        if (!show) return
        val color = if (s.over) ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt())
        else ctx.attrColor(R.attr.butce_statusDue, 0xFFD97706.toInt())
        root.findViewById<ImageView>(R.id.ov_warn_icon).imageTintList = ColorStateList.valueOf(color)
        root.findViewById<TextView>(R.id.ov_warn_text).text =
            if (s.over) getString(R.string.butce_ov_warn_over, Money.format(ctx, -s.remaining))
            else getString(R.string.butce_ov_warn_near, Math.round(s.used * 100f))
    }

    /* ---------------- Category limits ---------------- */

    private fun bindLimits(root: View, period: BudgetPeriod, animate: Boolean) {
        val ctx = requireContext()
        val budgets = Calc.categoryBudgets(ctx, period)
        val section = root.findViewById<View>(R.id.ov_limits_section)
        val list = root.findViewById<LinearLayout>(R.id.ov_limits_list)
        list.removeAllViews()
        section.isVisible = budgets.isNotEmpty()
        if (budgets.isEmpty()) return

        val inflater = LayoutInflater.from(ctx)
        budgets.take(4).forEach { ct ->
            val row = inflater.inflate(R.layout.butce_item_ov_limit, list, false)
            val name = getString(ct.category.labelRes)
            categoryBadge(row.findViewById(R.id.ov_lim_badge), ct.category)
            row.findViewById<TextView>(R.id.ov_lim_name).text = name
            val spentText = Money.format(ctx, ct.amount)
            val limitText = Money.format(ctx, ct.limit)
            row.findViewById<TextView>(R.id.ov_lim_amount).apply {
                text = getString(R.string.butce_ov_limit_amount, spentText, limitText)
                setTextColor(
                    if (ct.over) ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt())
                    else ctx.attrColor(R.attr.butce_textMuted)
                )
            }
            setBar(
                row.findViewById(R.id.ov_lim_bar), row.findViewById(R.id.ov_lim_fill),
                ct.used, usageColor(ctx, ct.used), animate,
            )
            row.contentDescription = getString(R.string.butce_ov_limit_cd, name, spentText, limitText)
            list.addView(row)
        }
    }

    /* ---------------- Top spending ---------------- */

    private fun bindTop(root: View, period: BudgetPeriod, s: PeriodSummary, animate: Boolean) {
        val ctx = requireContext()
        val top = Calc.byCategory(ctx, period, TxType.EXPENSE).filter { it.amount > 0.0 }.take(3)
        val section = root.findViewById<View>(R.id.ov_top_section)
        val list = root.findViewById<LinearLayout>(R.id.ov_top_list)
        list.removeAllViews()
        section.isVisible = top.isNotEmpty() && s.expense > 0.0
        if (!section.isVisible) return

        val inflater = LayoutInflater.from(ctx)
        top.forEach { ct ->
            val row = inflater.inflate(R.layout.butce_item_ov_top, list, false)
            val share = (ct.amount / s.expense).toFloat()
            val name = getString(ct.category.labelRes)
            val amount = Money.format(ctx, ct.amount)
            val pct = percent(share.toDouble())
            categoryBadge(row.findViewById(R.id.ov_top_badge), ct.category)
            row.findViewById<TextView>(R.id.ov_top_name).text = name
            row.findViewById<TextView>(R.id.ov_top_amount).text = amount
            row.findViewById<TextView>(R.id.ov_top_pct).text = pct
            setBar(
                row.findViewById(R.id.ov_top_bar), row.findViewById(R.id.ov_top_fill),
                share, ct.category.color, animate,
            )
            row.contentDescription = getString(R.string.butce_ov_row_cd, name, amount, pct)
            list.addView(row)
        }
    }

    /* ---------------- Recent activity ---------------- */

    private fun bindRecent(root: View, periodTxs: List<Transaction>) {
        val ctx = requireContext()
        val list = root.findViewById<LinearLayout>(R.id.ov_recent_list)
        list.removeAllViews()
        val empty = periodTxs.isEmpty()
        root.findViewById<View>(R.id.ov_recent_empty).isVisible = empty
        root.findViewById<View>(R.id.ov_recent_all).isVisible = !empty

        // Store already returns newest first (date, then creation time)
        periodTxs.take(5).forEach { tx -> addTxRow(list, tx) }
    }

    private fun addTxRow(parent: LinearLayout, tx: Transaction) {
        val ctx = requireContext()
        val row = LayoutInflater.from(ctx).inflate(R.layout.butce_item_ov_tx, parent, false)
        val catName = getString(tx.category.labelRes)
        val note = tx.note.trim()
        val date = Dates.short(ctx, tx.date)
        val title = if (note.isEmpty()) catName else note
        categoryBadge(row.findViewById(R.id.ov_tx_badge), tx.category)
        row.findViewById<TextView>(R.id.ov_tx_title).text = title
        row.findViewById<TextView>(R.id.ov_tx_sub).text =
            if (note.isEmpty()) date else "$catName · $date"
        val amount = signedMoney(ctx, tx)
        row.findViewById<TextView>(R.id.ov_tx_amount).apply {
            text = amount
            setTextColor(amountColor(ctx, tx.type))
        }
        row.findViewById<View>(R.id.ov_tx_recurring).isVisible = tx.recurringId > 0

        row.contentDescription = getString(R.string.butce_ov_row_cd, title, amount, date)
        row.setOnClickListener { openEditTx(ctx, tx.id) }
        row.pressable(0.97f)
        parent.addView(row)
    }

    /* ---------------- Helpers ---------------- */

    private fun percent(fraction: Double): String =
        NumberFormat.getPercentInstance(LocaleHelper.locale(requireContext())).apply {
            maximumFractionDigits = 0
        }.format(fraction)

    /**
     * Thin rounded bar: [track] is a horizontal LinearLayout whose only child [fill] gets
     * [fraction] (0..1) of the width through its weight.
     */
    private fun setBar(track: LinearLayout, fill: View, fraction: Float, @ColorInt color: Int, animate: Boolean) {
        val ctx = track.context
        val radius = ctx.dpf(6f)
        track.background = Glass.shape(ctx, fill = ctx.attrColor(R.attr.butce_chartTrack), stroke = Color.TRANSPARENT, radiusPx = radius)
        fill.background = Glass.shape(ctx, fill = color, stroke = Color.TRANSPARENT, radiusPx = radius)
        track.weightSum = 1f
        val target = fraction.coerceIn(0f, 1f)
        val lp = fill.layoutParams as LinearLayout.LayoutParams
        if (!animate || !animationsEnabled() || target <= 0f) {
            lp.weight = target
            fill.layoutParams = lp
            return
        }
        lp.weight = 0f
        fill.layoutParams = lp
        val anim = ValueAnimator.ofFloat(0f, target).apply {
            duration = 800L
            startDelay = 150L
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener {
                val p = fill.layoutParams as LinearLayout.LayoutParams
                p.weight = it.animatedValue as Float
                fill.layoutParams = p
            }
        }
        animators.add(anim)
        anim.start()
    }
}
