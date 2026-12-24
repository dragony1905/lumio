package com.dragony.butcetakibi.ui

import android.animation.ValueAnimator
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorInt
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.dragony.butcetakibi.Calc
import com.dragony.butcetakibi.CategoryTotal
import com.dragony.butcetakibi.LocaleHelper
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.Category
import com.dragony.butcetakibi.data.Recurring
import com.dragony.butcetakibi.data.Settings
import com.dragony.butcetakibi.data.Store
import com.dragony.butcetakibi.data.TxType
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.NumberFormat
import java.time.LocalDate

/** "Budget" tab: total limit, category limits and monthly (recurring) items, for the current period. */
class BudgetFragment : Fragment(), Refreshable {

    private var firstBind = true
    private var totalAnim: ValueAnimator? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.butce_fragment_budget, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        padForBottomNav(view.findViewById(R.id.bu_scroll))
        view.findViewById<MaterialButton>(R.id.bu_total_edit).apply {
            setOnClickListener { editTotal() }
            pressable()
        }
        view.findViewById<View>(R.id.bu_period_note).setOnClickListener {
            startActivity(Intent(requireContext(), SettingsActivity::class.java))
        }
        firstBind = true
        refresh()
    }

    override fun onDestroyView() {
        totalAnim?.cancel()
        totalAnim = null
        super.onDestroyView()
    }

    override fun refresh() {
        val root = view ?: return
        bindTotal(root)
        bindLimits(root)
        bindRecurring(root)
        if (firstBind) {
            root.findViewById<View>(R.id.bu_card_total).revealUp(0)
            root.findViewById<View>(R.id.bu_card_limits).revealUp(80)
        }
        firstBind = false
    }

    private fun changed() {
        (activity as? MainActivity)?.refreshAll() ?: refresh()
    }

    /* ---------------- Total ---------------- */

    private fun bindTotal(root: View) {
        val ctx = requireContext()
        val p = Calc.period(ctx, 0)
        val s = Calc.summary(ctx, p)
        root.findViewById<TextView>(R.id.bu_period).text = p.label(ctx)

        val total = root.findViewById<TextView>(R.id.bu_total)
        val sub = root.findViewById<TextView>(R.id.bu_total_sub)
        val ring = root.findViewById<RingView>(R.id.bu_ring)
        val edit = root.findViewById<MaterialButton>(R.id.bu_total_edit)
        totalAnim?.cancel()
        if (s.hasLimit) {
            totalAnim = animateMoney(total, s.limit, animate = firstBind)
            sub.text = if (s.over) {
                getString(R.string.butce_bu_total_over, Money.format(ctx, s.expense), Money.format(ctx, -s.remaining))
            } else {
                getString(R.string.butce_bu_total_left, Money.format(ctx, s.expense), Money.format(ctx, s.remaining)) +
                    "\n" + getString(R.string.butce_bu_total_daily, Money.format(ctx, s.dailyAllowance), p.daysLeft)
            }
            sub.setTextColor(if (s.over) ctx.attrColor(R.attr.butce_statusOverdue) else ctx.attrColor(R.attr.butce_textMuted))
            val pct = NumberFormat.getPercentInstance(LocaleHelper.locale(ctx)).apply { maximumFractionDigits = 0 }
                .format(s.used.toDouble())
            ring.isVisible = true
            ring.centerText = pct
            ring.label = getString(R.string.butce_bu_ring_used)
            ring.contentDescription = getString(R.string.butce_bu_ring_cd, pct)
            ring.setProgress(s.used.coerceIn(0f, 1f), animate = true)
            edit.setText(R.string.butce_bu_edit)
        } else {
            total.text = getString(R.string.butce_bu_total_none)
            sub.text = getString(R.string.butce_bu_total_none_text)
            sub.setTextColor(ctx.attrColor(R.attr.butce_textMuted))
            ring.isVisible = false
            edit.setText(R.string.butce_bu_set)
        }

        val sd = Settings.periodStartDay(ctx)
        root.findViewById<TextView>(R.id.bu_period_note).text =
            if (sd == 1) getString(R.string.butce_bu_period_calendar) else getString(R.string.butce_bu_period_day, sd)
    }

    private fun editTotal() {
        val act = activity as? AppCompatActivity ?: return
        val ctx = requireContext()
        val current = Store.totalLimit(ctx)
        AmountDialog.show(
            act,
            title = getString(R.string.butce_bu_total_dialog_title),
            subtitle = getString(R.string.butce_bu_total_dialog_sub),
            initial = current,
            removeLabel = if (current > 0) getString(R.string.butce_bu_remove_budget) else null,
            onRemove = {
                Store.setTotalLimit(ctx, 0.0)
                changed()
            },
        ) { amount, _ ->
            Store.setTotalLimit(ctx, amount)
            changed()
        }
    }

    /* ---------------- Category limits ---------------- */

    private fun bindLimits(root: View) {
        val ctx = requireContext()
        val p = Calc.period(ctx, 0)
        val budgets = Calc.categoryBudgets(ctx, p)
        val spentBy = Calc.byCategory(ctx, p, TxType.EXPENSE).associate { it.category to it.amount }
        val inflater = LayoutInflater.from(ctx)

        val limits = root.findViewById<LinearLayout>(R.id.bu_limits)
        limits.removeAllViews()
        root.findViewById<View>(R.id.bu_title_limits).isVisible = budgets.isNotEmpty()
        root.findViewById<View>(R.id.bu_card_limits).isVisible = budgets.isNotEmpty()
        budgets.forEach { ct -> limits.addView(limitRow(inflater, limits, ct)) }

        val withLimit = budgets.map { it.category }.toSet()
        val others = Category.of(TxType.EXPENSE).filter { it !in withLimit }
        val box = root.findViewById<LinearLayout>(R.id.bu_others)
        box.removeAllViews()
        root.findViewById<TextView>(R.id.bu_title_others).setText(
            if (budgets.isEmpty()) R.string.butce_bu_section_limits else R.string.butce_bu_section_others
        )
        others.forEach { c ->
            val row = inflater.inflate(R.layout.butce_item_bu_row, box, false)
            categoryBadge(row.findViewById(R.id.bu_row_badge), c)
            row.findViewById<TextView>(R.id.bu_row_title).text = getString(c.labelRes)
            val spent = spentBy[c] ?: 0.0
            row.findViewById<TextView>(R.id.bu_row_sub).apply {
                isVisible = spent > 0
                text = getString(R.string.butce_bu_spent_this_period, Money.format(ctx, spent))
            }
            row.findViewById<TextView>(R.id.bu_row_trailing).apply {
                setText(R.string.butce_bu_add_limit)
                setTextColor(ctx.attrColor(R.attr.butce_brandColor))
                textSize = 14f
            }
            row.setOnClickListener { editLimit(c) }
            row.pressable(0.98f)
            box.addView(row)
        }
    }

    private fun limitRow(inflater: LayoutInflater, parent: ViewGroup, ct: CategoryTotal): View {
        val ctx = requireContext()
        val row = inflater.inflate(R.layout.butce_item_ov_limit, parent, false)
        val name = getString(ct.category.labelRes)
        categoryBadge(row.findViewById(R.id.ov_lim_badge), ct.category)
        row.findViewById<TextView>(R.id.ov_lim_name).text = name
        val spentText = Money.format(ctx, ct.amount)
        val limitText = Money.format(ctx, ct.limit)
        row.findViewById<TextView>(R.id.ov_lim_amount).apply {
            text = getString(R.string.butce_ov_limit_amount, spentText, limitText)
            setTextColor(if (ct.over) ctx.attrColor(R.attr.butce_statusOverdue) else ctx.attrColor(R.attr.butce_textMuted))
        }
        setBar(row.findViewById(R.id.ov_lim_bar), row.findViewById(R.id.ov_lim_fill), ct.used, usageColor(ctx, ct.used))
        row.contentDescription = getString(R.string.butce_ov_limit_cd, name, spentText, limitText)
        row.isClickable = true
        row.isFocusable = true
        row.setOnClickListener { editLimit(ct.category) }
        row.pressable(0.98f)
        return row
    }

    private fun setBar(track: LinearLayout, fill: View, fraction: Float, @ColorInt color: Int) {
        val ctx = track.context
        val r = ctx.dpf(6f)
        track.background = Glass.shape(ctx, fill = ctx.attrColor(R.attr.butce_chartTrack), stroke = Color.TRANSPARENT, radiusPx = r)
        fill.background = Glass.shape(ctx, fill = color, stroke = Color.TRANSPARENT, radiusPx = r)
        track.weightSum = 1f
        val lp = fill.layoutParams as LinearLayout.LayoutParams
        lp.weight = fraction.coerceIn(0f, 1f)
        fill.layoutParams = lp
    }

    private fun editLimit(c: Category) {
        val act = activity as? AppCompatActivity ?: return
        val ctx = requireContext()
        val current = Store.categoryLimits(ctx)[c] ?: 0.0
        AmountDialog.show(
            act,
            title = getString(c.labelRes),
            subtitle = getString(R.string.butce_bu_limit_dialog_sub),
            category = c,
            initial = current,
            removeLabel = if (current > 0) getString(R.string.butce_bu_remove_limit) else null,
            onRemove = {
                Store.setCategoryLimit(ctx, c, 0.0)
                changed()
            },
        ) { amount, _ ->
            Store.setCategoryLimit(ctx, c, amount)
            changed()
        }
    }

    /* ---------------- Monthly items ---------------- */

    private fun bindRecurring(root: View) {
        val ctx = requireContext()
        val items = Store.recurring(ctx)
        val box = root.findViewById<LinearLayout>(R.id.bu_recurring)
        box.removeAllViews()
        box.isVisible = items.isNotEmpty()
        root.findViewById<View>(R.id.bu_recurring_empty).isVisible = items.isEmpty()
        val inflater = LayoutInflater.from(ctx)
        items.forEach { r ->
            val row = inflater.inflate(R.layout.butce_item_bu_row, box, false)
            categoryBadge(row.findViewById(R.id.bu_row_badge), r.category)
            row.findViewById<TextView>(R.id.bu_row_title).text = r.note.ifBlank { getString(r.category.labelRes) }
            row.findViewById<TextView>(R.id.bu_row_sub).apply {
                isVisible = true
                text = getString(R.string.butce_bu_recurring_day, r.dayOfMonth)
            }
            row.findViewById<TextView>(R.id.bu_row_trailing).apply {
                text = (if (r.type == TxType.INCOME) "+" else "−") + Money.format(ctx, r.amount)
                setTextColor(amountColor(ctx, r.type))
            }
            row.setOnClickListener { editRecurring(r) }
            row.pressable(0.98f)
            box.addView(row)
        }
    }

    private fun editRecurring(r: Recurring) {
        val act = activity as? AppCompatActivity ?: return
        val ctx = requireContext()
        AmountDialog.show(
            act,
            title = r.note.ifBlank { getString(r.category.labelRes) },
            subtitle = getString(R.string.butce_bu_recurring_dialog_sub),
            category = r.category,
            initial = r.amount,
            day = r.dayOfMonth,
            removeLabel = getString(R.string.butce_bu_recurring_stop),
            onRemove = {
                MaterialAlertDialogBuilder(ctx)
                    .setTitle(R.string.butce_bu_recurring_stop_title)
                    .setMessage(R.string.butce_bu_recurring_stop_text)
                    .setNegativeButton(R.string.butce_b_cancel, null)
                    .setPositiveButton(R.string.butce_bu_recurring_stop) { _, _ ->
                        Store.deleteRecurring(ctx, r.id)
                        changed()
                    }
                    .show()
            },
        ) { amount, day ->
            val d = day ?: r.dayOfMonth
            var next = r.nextDate
            if (d != r.dayOfMonth) {
                // Move the next date to the new day, in the same month as before, but not into the past
                next = next.withDayOfMonth(minOf(d, next.lengthOfMonth()))
                val today = LocalDate.now()
                if (!next.isAfter(today)) next = Recurring.advance(next, d)
            }
            Store.upsertRecurring(ctx, r.copy(amount = amount, dayOfMonth = d, nextDate = next))
            changed()
        }
    }
}
