package com.dragony.depremcantasi.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.depremcantasi.Dates
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.data.Catalog
import com.dragony.depremcantasi.data.Category
import com.dragony.depremcantasi.data.ExpiryState
import com.dragony.depremcantasi.data.KitItem
import com.dragony.depremcantasi.data.Settings
import com.dragony.depremcantasi.data.Store
import com.google.android.material.progressindicator.CircularProgressIndicator

class KitFragment : Fragment(), Refreshable {

    private sealed class Row {
        object Header : Row()
        data class Section(val category: Category) : Row()
        data class Item(val item: KitItem, val state: ExpiryState) : Row()
    }

    private var filter = 0 // 0 = tümü, 1 = eksik, 2 = tarihi yaklaşan/geçen
    private var all: List<KitItem> = emptyList()
    private val adapter = Adapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View =
        inflater.inflate(R.layout.deprem_fragment_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        filter = savedInstanceState?.getInt("filter") ?: 0
        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("filter", filter)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun refresh() {
        val ctx = context ?: return
        all = Store.items(ctx)
        val today = Dates.today()
        val days = Settings.remindDays(ctx)
        val rows = mutableListOf<Row>(Row.Header)
        val visible = all.map { it to it.expiryState(today, days) }.filter { (item, state) ->
            when (filter) {
                1 -> !item.packed
                2 -> state == ExpiryState.SOON || state == ExpiryState.EXPIRED
                else -> true
            }
        }
        Category.values().forEach { cat ->
            val inCat = visible.filter { it.first.category == cat }
                .sortedWith(compareBy({ it.first.packed }, { Catalog.displayName(ctx, it.first).lowercase() }))
            if (inCat.isNotEmpty()) {
                rows += Row.Section(cat)
                inCat.forEach { rows += Row.Item(it.first, it.second) }
            }
        }
        adapter.rows = rows
        adapter.notifyDataSetChanged()
    }

    private fun bindHeader(v: View) {
        val ctx = v.context
        val today = Dates.today()
        val days = Settings.remindDays(ctx)
        val total = all.size
        val packed = all.count { it.packed }
        val pct = if (total == 0) 0 else packed * 100 / total
        val expired = all.count { it.expiryState(today, days) == ExpiryState.EXPIRED }
        val soon = all.count { it.expiryState(today, days) == ExpiryState.SOON }

        v.findViewById<CircularProgressIndicator>(R.id.ring).apply {
            setProgressCompat(pct, true)
            trackColor = Colors.glassStroke(this)
        }
        v.findViewById<TextView>(R.id.percent).text = getString(R.string.deprem_percent_n, pct)
        v.findViewById<TextView>(R.id.ready_title).setText(
            when {
                pct >= 100 -> R.string.deprem_ready_full
                pct >= 60 -> R.string.deprem_ready_good
                pct > 0 -> R.string.deprem_ready_some
                else -> R.string.deprem_ready_none
            }
        )
        v.findViewById<TextView>(R.id.ready_count).text = getString(R.string.deprem_ready_count, packed, total)
        v.findViewById<TextView>(R.id.expired_line).apply {
            visibility = if (expired > 0) View.VISIBLE else View.GONE
            text = getString(R.string.deprem_expired_count, expired)
        }
        v.findViewById<TextView>(R.id.soon_line).apply {
            visibility = if (soon > 0) View.VISIBLE else View.GONE
            text = getString(R.string.deprem_soon_count, soon)
        }
        v.findViewById<SegmentedControl>(R.id.filter).apply {
            if (items.isEmpty()) {
                items = listOf(getString(R.string.deprem_filter_all), getString(R.string.deprem_filter_missing), getString(R.string.deprem_filter_expiry))
                select(filter, false)
                onSelect = { filter = it; refresh() }
            }
        }
    }

    private fun bindItem(v: View, row: Row.Item) {
        val ctx = v.context
        val item = row.item
        v.findViewById<TextView>(R.id.emoji).text = item.category.emoji
        v.findViewById<TextView>(R.id.name).apply {
            text = Catalog.displayName(ctx, item)
            alpha = if (item.packed) 0.65f else 1f
        }
        val parts = mutableListOf(getString(R.string.deprem_qty_n, item.qty))
        if (item.expiry != null) parts += getString(R.string.deprem_expiry_on, Dates.fmt(ctx, item.expiry))
        else if (Catalog.perishable(item)) parts += getString(R.string.deprem_expiry_add_hint)
        v.findViewById<TextView>(R.id.sub).text = parts.joinToString("  ·  ")

        val badge = v.findViewById<TextView>(R.id.badge)
        when (row.state) {
            ExpiryState.EXPIRED -> {
                badge.visibility = View.VISIBLE
                badge.setText(R.string.deprem_badge_expired)
                badge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.deprem_sos_red))
            }
            ExpiryState.SOON -> {
                badge.visibility = View.VISIBLE
                val left = java.time.temporal.ChronoUnit.DAYS.between(Dates.today(), item.expiry!!).toInt()
                badge.text = if (left == 0) getString(R.string.deprem_badge_today) else getString(R.string.deprem_badge_days, left)
                badge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.deprem_warn_amber))
            }
            else -> badge.visibility = View.GONE
        }

        val check = v.findViewById<FrameLayout>(R.id.check)
        val icon = v.findViewById<ImageView>(R.id.check_icon)
        check.setBackgroundResource(if (item.packed) R.drawable.deprem_bg_check_on else R.drawable.deprem_bg_check_off)
        icon.visibility = if (item.packed) View.VISIBLE else View.INVISIBLE
        check.contentDescription = getString(if (item.packed) R.string.deprem_cd_packed else R.string.deprem_cd_not_packed)
        check.setOnClickListener {
            check.animate().scaleX(0.8f).scaleY(0.8f).setDuration(80).withEndAction {
                check.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
            }.start()
            it.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            Store.setPacked(ctx, item.id, !item.packed)
            refresh()
        }
        val card = v.findViewById<View>(R.id.card)
        Press.attach(card)
        card.setOnClickListener {
            startActivity(Intent(ctx, EditItemActivity::class.java).putExtra(EditItemActivity.EXTRA_ID, item.id))
        }
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var rows: List<Row> = emptyList()

        override fun getItemCount() = rows.size

        override fun getItemViewType(position: Int) = when (rows[position]) {
            Row.Header -> 0
            is Row.Section -> 1
            is Row.Item -> 2
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            val layout = when (viewType) {
                0 -> R.layout.deprem_header_kit
                1 -> R.layout.deprem_item_category
                else -> R.layout.deprem_item_kit
            }
            return object : RecyclerView.ViewHolder(inf.inflate(layout, parent, false)) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            when (val row = rows[position]) {
                Row.Header -> bindHeader(holder.itemView)
                is Row.Section -> (holder.itemView as TextView).text =
                    "${row.category.emoji}  ${Catalog.categoryName(holder.itemView.context, row.category)}"
                is Row.Item -> bindItem(holder.itemView, row)
            }
        }
    }
}
