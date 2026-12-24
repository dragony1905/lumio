package com.dragony.ilachatirlatici.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dragony.ilachatirlatici.TimeUtil
import com.dragony.ilachatirlatici.data.DoseRecord
import com.dragony.ilachatirlatici.data.DoseStatus
import com.dragony.ilachatirlatici.data.Store

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val medId = intent.getIntExtra(Scheduler.EXTRA_MED, -1)
        val at = intent.getLongExtra(Scheduler.EXTRA_AT, 0L)
        if (medId < 0 || at <= 0L) return
        val med = Store.med(ctx, medId) ?: return

        when (intent.action) {
            Scheduler.ACTION_FIRE -> {
                // Bir sonraki günün alarmını hemen kur
                Scheduler.schedule(ctx, med, after = maxOf(at, System.currentTimeMillis()) + 30_000L)
                if (!med.active) return
                // İlaç düzenlendiyse eski saatteki alarmı yok say
                val minute = intent.getIntExtra(Scheduler.EXTRA_MINUTE, -1)
                if (minute >= 0 && minute !in med.times) return
                if (!med.takesOn(TimeUtil.dateOf(at).dayOfWeek)) return
                if (Store.record(ctx, medId, at) != null) return
                Notifier.showDose(ctx, med, at)
                Scheduler.scheduleMissedCheck(ctx, medId, at)
            }
            Scheduler.ACTION_SNOOZE_FIRE -> {
                if (Store.record(ctx, medId, at) == null) Notifier.showDose(ctx, med, at)
            }
            Scheduler.ACTION_MISSED -> {
                if (Store.record(ctx, medId, at) != null) return
                Store.setRecord(ctx, DoseRecord(med.id, med.name, med.dose, at, DoseStatus.MISSED, System.currentTimeMillis()))
                Notifier.cancelDose(ctx, medId, at)
                Notifier.showMissed(ctx, med, at)
            }
        }
    }
}
