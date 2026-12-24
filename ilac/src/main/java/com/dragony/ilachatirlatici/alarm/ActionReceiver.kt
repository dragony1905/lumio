package com.dragony.ilachatirlatici.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dragony.ilachatirlatici.data.DoseStatus

/** Bildirimdeki "Aldım / Ertele / Atla" butonları. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val TAKEN = "com.dragony.ilachatirlatici.TAKEN"
        const val SKIP = "com.dragony.ilachatirlatici.SKIP"
        const val SNOOZE = "com.dragony.ilachatirlatici.SNOOZE"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val medId = intent.getIntExtra(Scheduler.EXTRA_MED, -1)
        val at = intent.getLongExtra(Scheduler.EXTRA_AT, 0L)
        if (medId < 0 || at <= 0L) return
        when (intent.action) {
            TAKEN -> DoseActions.mark(ctx, medId, at, DoseStatus.TAKEN)
            SKIP -> DoseActions.mark(ctx, medId, at, DoseStatus.SKIPPED)
            SNOOZE -> {
                Notifier.cancelDose(ctx, medId, at)
                Scheduler.snooze(ctx, medId, at)
            }
        }
    }
}
