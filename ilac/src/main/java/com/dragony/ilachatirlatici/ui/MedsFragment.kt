package com.dragony.ilachatirlatici.ui

import android.content.Intent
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
import com.dragony.ilachatirlatici.LocaleHelper
import com.dragony.ilachatirlatici.MedType
import com.dragony.ilachatirlatici.ui.widget.pressable
import com.dragony.ilachatirlatici.Palette
import com.dragony.ilachatirlatici.R
import com.dragony.ilachatirlatici.TimeUtil
import com.dragony.ilachatirlatici.data.Medication
import com.dragony.ilachatirlatici.data.Settings
import com.dragony.ilachatirlatici.data.Store
import java.time.DayOfWeek
import java.time.format.TextStyle

class MedsFragment : Fragment(), Refreshable {

    private var meds: List<Medication> = emptyList()
    private val adapter = Adapter()
    private var empty: View? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View =
        inflater.inflate(R.layout.ilac_fragment_list, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        empty = view.findViewById(R.id.empty)
        view.findViewById<TextView>(R.id.empty_text).setText(R.string.ilac_empty_meds)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun refresh() {
        val ctx = context ?: return
        meds = Store.meds(ctx).sortedWith(compareBy({ !it.active }, { it.name.lowercase() }))
        adapter.notifyDataSetChanged()
        empty?.visibility = if (meds.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun daysText(med: Medication): String {
        if (med.days == Medication.ALL_DAYS) return getString(R.string.ilac_every_day)
        if (med.days == 0b0011111) return getString(R.string.ilac_weekdays)
        val locale = LocaleHelper.locale(requireContext())
        return DayOfWeek.values().filter { med.takesOn(it) }
            .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, locale) }
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount() = meds.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder =
            object : RecyclerView.ViewHolder(
                LayoutInflater.from(parent.context).inflate(R.layout.ilac_item_med, parent, false)
            ) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView
            val ctx = v.context
            val med = meds[position]
            val color = Palette.of(med.color)
            v.findViewById<View>(R.id.avatar).backgroundTintList = ColorStateList.valueOf(color)
            v.findViewById<ImageView>(R.id.avatar_icon).setImageResource(MedType.icon(med.type))
            v.findViewById<TextView>(R.id.name).text =
                if (med.dose.isNotBlank()) "${med.name} · ${med.dose}" else med.name
            v.findViewById<TextView>(R.id.times).text = med.times.sorted().joinToString("  ") { TimeUtil.fmt(it) }
            v.findViewById<TextView>(R.id.days).text = daysText(med)

            val badge = v.findViewById<TextView>(R.id.badge)
            when {
                !med.active -> {
                    badge.visibility = View.VISIBLE
                    badge.text = getString(R.string.ilac_paused)
                    badge.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ilac_status_skipped))
                }
                med.stock >= 0 -> {
                    badge.visibility = View.VISIBLE
                    badge.text = getString(R.string.ilac_stock_badge, med.stock)
                    val low = med.stock <= Settings.lowStock(ctx)
                    badge.backgroundTintList = ColorStateList.valueOf(
                        if (low) ContextCompat.getColor(ctx, R.color.ilac_status_missed) else color
                    )
                }
                else -> badge.visibility = View.GONE
            }
            v.alpha = if (med.active) 1f else 0.6f
            v.pressable(0.97f)
            v.setOnClickListener {
                startActivity(Intent(ctx, EditMedActivity::class.java).putExtra(EditMedActivity.EXTRA_ID, med.id))
            }
        }
    }
}
