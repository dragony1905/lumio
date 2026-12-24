package com.dragony.butcetakibi.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.dragony.butcetakibi.Dates
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.Transaction
import com.google.android.material.card.MaterialCardView
import com.google.android.material.shape.ShapeAppearanceModel
import java.time.LocalDate

/** Rows of the Activity list: a day header, then that day's transactions in one rounded group. */
sealed class TxRow {
    data class Day(val date: LocalDate, val net: Double) : TxRow()
    data class Item(val tx: Transaction, val first: Boolean, val last: Boolean) : TxRow()
}

class TransactionAdapter(
    private val onClick: (Transaction) -> Unit,
    private val onLongClick: (Transaction) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var rows: List<TxRow> = emptyList()

    fun submit(list: List<TxRow>) {
        rows = list
        notifyDataSetChanged()
    }

    fun rowAt(position: Int): TxRow? = rows.getOrNull(position)

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = if (rows[position] is TxRow.Day) 0 else 1

    override fun getItemId(position: Int): Long = when (val r = rows[position]) {
        is TxRow.Day -> -r.date.toEpochDay() - 1
        is TxRow.Item -> r.tx.id
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inf = LayoutInflater.from(parent.context)
        return if (viewType == 0) DayVH(inf.inflate(R.layout.butce_item_tx_day, parent, false))
        else ItemVH(inf.inflate(R.layout.butce_item_tx, parent, false))
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val r = rows[position]) {
            is TxRow.Day -> (holder as DayVH).bind(r)
            is TxRow.Item -> (holder as ItemVH).bind(r)
        }
    }

    class DayVH(v: View) : RecyclerView.ViewHolder(v) {
        private val title = v.findViewById<TextView>(R.id.tx_day_title)
        private val total = v.findViewById<TextView>(R.id.tx_day_total)
        fun bind(r: TxRow.Day) {
            val ctx = itemView.context
            title.text = Dates.dayHeader(ctx, r.date)
            total.text = when {
                r.net > 0 -> "+" + Money.format(ctx, r.net)
                r.net < 0 -> "−" + Money.format(ctx, -r.net)
                else -> Money.format(ctx, 0.0)
            }
        }
    }

    inner class ItemVH(v: View) : RecyclerView.ViewHolder(v) {
        val card: MaterialCardView = v.findViewById(R.id.tx_card)
        val swipeBg: View = v.findViewById(R.id.tx_swipe_bg)
        private val badge = v.findViewById<TextView>(R.id.tx_badge)
        private val title = v.findViewById<TextView>(R.id.tx_title)
        private val meta = v.findViewById<TextView>(R.id.tx_meta)
        private val tag = v.findViewById<TextView>(R.id.tx_tag)
        private val amount = v.findViewById<TextView>(R.id.tx_amount)

        init {
            card.pressable(0.98f)
        }

        fun bind(r: TxRow.Item) {
            val ctx = itemView.context
            val tx = r.tx
            val catName = ctx.getString(tx.category.labelRes)
            categoryBadge(badge, tx.category)
            title.text = tx.note.ifBlank { catName }
            meta.text = if (tx.note.isBlank()) ctx.getString(if (tx.type == com.dragony.butcetakibi.data.TxType.INCOME) R.string.butce_type_income else R.string.butce_type_expense) else catName
            tag.isVisible = tx.recurringId > 0
            amount.text = signedMoney(ctx, tx)
            amount.setTextColor(amountColor(ctx, tx.type))

            // One rounded group per day: round only the outer corners
            val radius = ctx.resources.getDimension(R.dimen.butce_card_radius) * 0.8f
            card.shapeAppearanceModel = ShapeAppearanceModel.builder()
                .setTopLeftCornerSize(if (r.first) radius else 0f)
                .setTopRightCornerSize(if (r.first) radius else 0f)
                .setBottomLeftCornerSize(if (r.last) radius else 0f)
                .setBottomRightCornerSize(if (r.last) radius else 0f)
                .build()
            (itemView.layoutParams as? RecyclerView.LayoutParams)?.let {
                it.bottomMargin = if (r.last) 0 else -ctx.dp(1) // stack the strokes into one hairline
                itemView.layoutParams = it
            }
            swipeBg.background = Glass.shape(
                ctx,
                fill = ctx.attrColor(R.attr.butce_statusOverdue, 0xFFDC2626.toInt()),
                stroke = android.graphics.Color.TRANSPARENT,
                radiusPx = radius,
            )
            swipeBg.alpha = 0f
            card.translationX = 0f

            itemView.contentDescription = "${title.text}, $catName, ${amount.text}"
            card.setOnClickListener { onClick(tx) }
            card.setOnLongClickListener { onLongClick(tx); true }
        }
    }
}
