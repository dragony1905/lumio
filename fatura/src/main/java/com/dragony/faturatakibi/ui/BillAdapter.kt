package com.dragony.faturatakibi.ui

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.data.Bill
import com.dragony.faturatakibi.data.Payment
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.time.YearMonth

/** Aktif faturalar listesi (item_bill). */
class BillAdapter(
    private val onClick: (Bill) -> Unit,
    private val onPay: (Bill) -> Unit,
) : RecyclerView.Adapter<BillAdapter.VH>() {

    private var items: List<Bill> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Bill>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val card: MaterialCardView = v.findViewById(R.id.bill_card)
        val badge: TextView = v.findViewById(R.id.bill_badge)
        val name: TextView = v.findViewById(R.id.bill_name)
        val meta: TextView = v.findViewById(R.id.bill_meta)
        val autopay: ImageView = v.findViewById(R.id.bill_autopay)
        val due: TextView = v.findViewById(R.id.bill_due)
        val amount: TextView = v.findViewById(R.id.bill_amount)
        val pay: MaterialButton = v.findViewById(R.id.bill_pay)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.fatura_item_bill, parent, false)).also {
            it.card.pressable(0.97f)
            it.pay.pressable(0.92f)
        }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val bill = items[position]
        val ctx = h.itemView.context
        categoryBadge(h.badge, bill.category)
        h.name.text = bill.name
        h.meta.text = ctx.getString(bill.period.labelRes) + " · " + ctx.getString(bill.category.labelRes)
        h.due.text = Dates.short(ctx, bill.nextDue) + " · " + Dates.relative(ctx, bill.nextDue)
        h.due.setTextColor(dueColor(ctx, Dates.daysUntil(bill.nextDue)))
        h.autopay.visibility = if (bill.autopay) View.VISIBLE else View.GONE
        h.amount.text = Money.format(ctx, bill.amount)
        h.card.setOnClickListener { onClick(bill) }
        h.pay.setOnClickListener { onPay(bill) }
    }
}

/** Ödeme geçmişi (item_payment). Her ayın ilk satırında ay başlığı ve o ayın toplamı görünür. */
class PaymentAdapter(
    private val onUndo: (Payment, Int) -> Unit,
) : RecyclerView.Adapter<PaymentAdapter.VH>() {

    private var items: List<Payment> = emptyList()
    private var monthTotals: Map<YearMonth, Double> = emptyMap()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Payment>) {
        items = list
        monthTotals = list.groupBy { YearMonth.from(it.paidOn) }.mapValues { (_, l) -> l.sumOf { it.amount } }
        notifyDataSetChanged()
    }

    fun itemAt(position: Int): Payment? = items.getOrNull(position)

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val header: TextView = v.findViewById(R.id.payment_header)
        val card: MaterialCardView = v.findViewById(R.id.payment_card)
        val badge: TextView = v.findViewById(R.id.payment_badge)
        val name: TextView = v.findViewById(R.id.payment_name)
        val date: TextView = v.findViewById(R.id.payment_date)
        val auto: TextView = v.findViewById(R.id.payment_auto)
        val amount: TextView = v.findViewById(R.id.payment_amount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.fatura_item_payment, parent, false)).also {
            it.card.pressable(0.97f)
        }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val p = items[position]
        val ctx = h.itemView.context
        val ym = YearMonth.from(p.paidOn)
        val firstOfMonth = position == 0 || YearMonth.from(items[position - 1].paidOn) != ym
        if (firstOfMonth) {
            h.header.visibility = View.VISIBLE
            h.header.text = Dates.month(ctx, ym) + " · " + Money.format(ctx, monthTotals[ym] ?: 0.0)
        } else {
            h.header.visibility = View.GONE
        }
        // Kaydırma sonrası kalan kaymayı temizle
        h.card.translationX = 0f
        categoryBadge(h.badge, p.category)
        h.name.text = p.billName
        h.date.text = Dates.long(ctx, p.paidOn)
        h.auto.visibility = if (p.auto) View.VISIBLE else View.GONE
        h.amount.text = Money.format(ctx, p.amount)
        h.card.setOnLongClickListener {
            val pos = h.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onUndo(p, pos)
            true
        }
    }
}
