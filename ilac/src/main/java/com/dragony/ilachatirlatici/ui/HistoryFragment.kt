package com.dragony.ilachatirlatici.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.ilachatirlatici.R
import com.dragony.ilachatirlatici.TimeUtil
import com.dragony.ilachatirlatici.data.DoseRecord
import com.dragony.ilachatirlatici.data.DoseStatus
import com.dragony.ilachatirlatici.data.Store
import java.time.LocalDate

class HistoryFragment : Fragment(), Refreshable {

    private sealed class Row {
        data class Header(val date: LocalDate, val taken: Int, val total: Int) : Row()
        data class Item(val record: DoseRecord) : Row()
    }

    private var rows: List<Row> = emptyList()
    private val adapter = Adapter()
    private var empty: View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View =
        inflater.inflate(R.layout.ilac_fragment_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        empty = view.findViewById(R.id.empty)
        view.findViewById<ImageView>(R.id.empty_icon).setImageResource(R.drawable.ilac_ic_history)
        view.findViewById<TextView>(R.id.empty_text).setText(R.string.ilac_empty_history)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun refresh() {
        val ctx = context ?: return
        val out = mutableListOf<Row>()
        Store.records(ctx)
            .sortedByDescending { it.scheduledAt }
            .groupBy { TimeUtil.dateOf(it.scheduledAt) }
            .forEach { (date, recs) ->
                out += Row.Header(date, recs.count { it.status == DoseStatus.TAKEN }, recs.size)
                recs.forEach { out += Row.Item(it) }
            }
        rows = out
        adapter.notifyDataSetChanged()
        empty?.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun dateLabel(date: LocalDate): String {
        val today = TimeUtil.today()
        return when (date) {
            today -> getString(R.string.ilac_today)
            today.minusDays(1) -> getString(R.string.ilac_yesterday)
            else -> TimeUtil.fmtDate(requireContext(), date)
        }
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = rows.size
        override fun getItemViewType(position: Int) = if (rows[position] is Row.Header) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val layout = if (viewType == 0) R.layout.ilac_item_header else R.layout.ilac_item_history
            return object : RecyclerView.ViewHolder(
                LayoutInflater.from(parent.context).inflate(layout, parent, false)
            ) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView
            val ctx = v.context
            when (val row = rows[position]) {
                is Row.Header -> {
                    v.findViewById<TextView>(R.id.title).text =
                        "${dateLabel(row.date)}  ·  ${row.taken}/${row.total}"
                }
                is Row.Item -> {
                    val r = row.record
                    val (icon, colorRes, label) = when (r.status) {
                        DoseStatus.TAKEN -> Triple(
                            R.drawable.ilac_ic_check, R.color.ilac_status_taken,
                            getString(R.string.ilac_status_taken_at, TimeUtil.fmtTime(r.actedAt))
                        )
                        DoseStatus.SKIPPED -> Triple(R.drawable.ilac_ic_skip, R.color.ilac_status_skipped, getString(R.string.ilac_status_skipped))
                        DoseStatus.MISSED -> Triple(R.drawable.ilac_ic_bell, R.color.ilac_status_missed, getString(R.string.ilac_status_missed))
                    }
                    val iv = v.findViewById<ImageView>(R.id.icon)
                    iv.setImageResource(icon)
                    iv.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, colorRes))
                    v.findViewById<TextView>(R.id.name).text =
                        if (r.dose.isNotBlank()) "${r.medName} · ${r.dose}" else r.medName
                    val detail = v.findViewById<TextView>(R.id.detail)
                    detail.text = label
                    detail.setTextColor(ContextCompat.getColor(ctx, colorRes))
                    v.findViewById<TextView>(R.id.time).text = TimeUtil.fmtTime(r.scheduledAt)
                }
            }
        }
    }
}
