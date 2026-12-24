package com.dragony.ilachatirlatici.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.ilachatirlatici.MedType
import com.dragony.ilachatirlatici.Palette
import com.dragony.ilachatirlatici.ui.widget.haptic
import com.dragony.ilachatirlatici.ui.widget.pressable
import com.dragony.ilachatirlatici.R
import com.dragony.ilachatirlatici.TimeUtil
import com.dragony.ilachatirlatici.alarm.DoseActions
import com.dragony.ilachatirlatici.alarm.Notifier
import com.dragony.ilachatirlatici.data.DoseStatus
import com.dragony.ilachatirlatici.data.Occurrence
import com.dragony.ilachatirlatici.data.Settings
import com.dragony.ilachatirlatici.data.Store
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.CircularProgressIndicator
import java.time.LocalTime

class TodayFragment : Fragment(), Refreshable {

    private val adapter = Adapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View =
        inflater.inflate(R.layout.ilac_fragment_today, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val list = view.findViewById<RecyclerView>(R.id.list)
        list.layoutManager = LinearLayoutManager(requireContext())
        list.adapter = adapter
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun refresh() {
        val ctx = context ?: return
        val today = TimeUtil.today()
        val records = Store.records(ctx)
        val items = Store.meds(ctx)
            .filter { it.active && it.takesOn(today.dayOfWeek) }
            .flatMap { med ->
                med.times.map { minute ->
                    val at = TimeUtil.at(today, minute)
                    Occurrence(med, minute, at, records.firstOrNull { it.medId == med.id && it.scheduledAt == at })
                }
            }
            .sortedWith(compareBy({ it.minuteOfDay }, { it.med.name }))
        adapter.items = items
        adapter.notifyDataSetChanged()
    }

    private fun onDoseClick(o: Occurrence) {
        val ctx = requireContext()
        val options = mutableListOf<Pair<String, () -> Unit>>()
        options += getString(R.string.ilac_action_taken) to { DoseActions.mark(ctx, o.med, o.at, DoseStatus.TAKEN) }
        options += getString(R.string.ilac_action_skip) to { DoseActions.mark(ctx, o.med, o.at, DoseStatus.SKIPPED) }
        if (o.record != null) {
            options += getString(R.string.ilac_action_undo) to { DoseActions.clear(ctx, o.med, o.at) }
        }
        if (Settings.familyName(ctx).isNotBlank() && o.record?.status == DoseStatus.MISSED) {
            options += getString(R.string.ilac_action_tell_family, Settings.familyName(ctx)) to {
                startActivity(Notifier.familyShareIntent(ctx, o.med.name, o.at))
            }
        }
        MaterialAlertDialogBuilder(ctx)
            .setTitle("${TimeUtil.fmt(o.minuteOfDay)} · ${o.med.name}")
            .setItems(options.map { it.first }.toTypedArray()) { _, which ->
                options[which].second()
                refresh()
            }
            .setNegativeButton(R.string.ilac_cancel, null)
            .show()
    }

    private fun bindHeader(v: View) {
        val ctx = v.context
        val items = adapter.items
        val now = System.currentTimeMillis()
        val hour = LocalTime.now().hour
        v.findViewById<TextView>(R.id.greeting).setText(
            when (hour) {
                in 5..11 -> R.string.ilac_greeting_morning
                in 12..17 -> R.string.ilac_greeting_day
                in 18..22 -> R.string.ilac_greeting_evening
                else -> R.string.ilac_greeting_night
            }
        )
        v.findViewById<TextView>(R.id.date).text = TimeUtil.fmtDate(ctx, TimeUtil.today())

        val taken = items.count { it.record?.status == DoseStatus.TAKEN }
        val total = items.size
        v.findViewById<CircularProgressIndicator>(R.id.progress)
            .setProgressCompat(if (total == 0) 0 else taken * 100 / total, true)
        v.findViewById<TextView>(R.id.progress_text).text = "$taken/$total"
        v.findViewById<TextView>(R.id.summary).text = when {
            total == 0 -> getString(R.string.ilac_summary_none)
            taken == total -> getString(R.string.ilac_summary_all_done)
            else -> getString(R.string.ilac_summary_left, total - taken)
        }
        val next = items.firstOrNull { it.record == null && it.at > now }
        v.findViewById<TextView>(R.id.next).text = if (next != null)
            getString(R.string.ilac_next_dose, TimeUtil.fmt(next.minuteOfDay), next.med.name)
        else getString(R.string.ilac_next_none)

        // Son 7 günün uyumu
        val weekAgo = now - 7L * 24 * 60 * 60 * 1000
        val recent = Store.records(ctx).filter { it.scheduledAt in weekAgo..now }
        v.findViewById<TextView>(R.id.week).text = if (recent.isEmpty()) getString(R.string.ilac_week_none)
        else getString(R.string.ilac_week_rate, recent.count { it.status == DoseStatus.TAKEN } * 100 / recent.size)

        // Bildirim kapalıysa uyar
        val banner = v.findViewById<MaterialCardView>(R.id.banner)
        if (!Notifier.canNotify(ctx)) {
            banner.visibility = View.VISIBLE
            v.findViewById<TextView>(R.id.banner_text).setText(R.string.ilac_banner_notif_off)
            v.findViewById<MaterialButton>(R.id.banner_button).setOnClickListener {
                (activity as? MainActivity)?.askNotificationPermission()
                startActivity(
                    Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName)
                )
            }
        } else banner.visibility = View.GONE

        val empty = v.findViewById<View>(R.id.empty)
        empty.visibility = if (total == 0) View.VISIBLE else View.GONE
        v.findViewById<TextView>(R.id.list_title).visibility = if (total == 0) View.GONE else View.VISIBLE
        v.findViewById<TextView>(R.id.empty_text).setText(
            if (Store.meds(ctx).isEmpty()) R.string.ilac_empty_today_no_meds else R.string.ilac_empty_today
        )
    }

    private inner class Adapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        var items: List<Occurrence> = emptyList()

        override fun getItemCount() = items.size + 1
        override fun getItemViewType(position: Int) = if (position == 0) 0 else 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            val layout = if (viewType == 0) R.layout.ilac_header_today else R.layout.ilac_item_dose
            return object : RecyclerView.ViewHolder(inf.inflate(layout, parent, false)) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val v = holder.itemView
            if (position == 0) { bindHeader(v); return }
            val o = items[position - 1]
            val ctx = v.context
            val color = Palette.of(o.med.color)
            v.findViewById<View>(R.id.color_bar).backgroundTintList = ColorStateList.valueOf(color)
            v.findViewById<android.widget.ImageView>(R.id.type_icon).setImageResource(MedType.icon(o.med.type))
            v.findViewById<TextView>(R.id.time).text = TimeUtil.fmt(o.minuteOfDay)
            v.findViewById<TextView>(R.id.name).text = o.med.name
            val detail = v.findViewById<TextView>(R.id.detail)
            val detailText = listOf(o.med.dose, o.med.note).filter { it.isNotBlank() }.joinToString(" · ")
            detail.text = detailText
            detail.visibility = if (detailText.isEmpty()) View.GONE else View.VISIBLE

            val status = v.findViewById<TextView>(R.id.status)
            val now = System.currentTimeMillis()
            val rec = o.record
            val (text, colorRes) = when (rec?.status) {
                DoseStatus.TAKEN -> getString(R.string.ilac_status_taken_at, TimeUtil.fmtTime(rec.actedAt)) to R.color.ilac_status_taken
                DoseStatus.SKIPPED -> getString(R.string.ilac_status_skipped) to R.color.ilac_status_skipped
                DoseStatus.MISSED -> getString(R.string.ilac_status_missed) to R.color.ilac_status_missed
                null -> if (o.at <= now) getString(R.string.ilac_status_due) to R.color.ilac_status_due
                else getString(R.string.ilac_status_planned) to R.color.ilac_status_skipped
            }
            status.text = text
            status.setTextColor(ContextCompat.getColor(ctx, colorRes))

            val pending = rec == null || rec.status == DoseStatus.MISSED
            val take = v.findViewById<MaterialButton>(R.id.btn_take)
            val skip = v.findViewById<MaterialButton>(R.id.btn_skip)
            take.visibility = if (pending) View.VISIBLE else View.GONE
            skip.visibility = if (rec == null) View.VISIBLE else View.GONE
            take.pressable(0.92f)
            skip.pressable(0.9f)
            take.setOnClickListener {
                it.haptic()
                DoseActions.mark(ctx, o.med, o.at, DoseStatus.TAKEN)
                refresh()
            }
            skip.setOnClickListener {
                DoseActions.mark(ctx, o.med, o.at, DoseStatus.SKIPPED)
                refresh()
            }
            v.alpha = if (rec?.status == DoseStatus.TAKEN || rec?.status == DoseStatus.SKIPPED) 0.7f else 1f
            v.setOnClickListener { onDoseClick(o) }
        }
    }
}
