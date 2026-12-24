package com.dragony.faturatakibi.alarm

import android.content.Context
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.data.Bill
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.data.Store
import java.time.LocalDate

/** Günlük kontrol: hangi faturalar için bildirim gösterileceğine karar verir. */
object Reminders {

    fun check(ctx: Context, force: Boolean = false) {
        val today = LocalDate.now()
        if (!force && Settings.lastCheckDay(ctx) == today.toEpochDay()) return
        Settings.setLastCheckDay(ctx, today.toEpochDay())

        val autoPaid = applyAutopay(ctx, today)
        if (!Settings.notificationsOn(ctx)) return
        if (autoPaid.isNotEmpty()) Notifier.autopaid(ctx, autoPaid)

        val overdueDaily = Settings.overdueDaily(ctx)
        for (b in Store.activeBills(ctx)) {
            if (b.autopay) continue
            val d = Dates.daysUntil(b.nextDue)
            val show = when {
                d == 0L -> true
                d > 0 -> d == b.remindDays.toLong() || d == 1L && b.remindDays > 1
                else -> overdueDaily || d == -1L
            }
            if (show) Notifier.due(ctx, b, d)
        }
    }

    /** Otomatik ödemeli ve günü gelmiş faturaları ödendi olarak işaretler. */
    private fun applyAutopay(ctx: Context, today: LocalDate): List<Bill> {
        val done = ArrayList<Bill>()
        for (b in Store.activeBills(ctx).filter { it.autopay }) {
            var current: Bill? = b
            var guard = 0
            while (current != null && current.active && !current.nextDue.isAfter(today) && guard < 24) {
                Store.markPaid(ctx, current.id, paidOn = current.nextDue, auto = true)
                current = Store.bill(ctx, b.id)
                guard++
            }
            if (guard > 0) done.add(b)
        }
        return done
    }
}
