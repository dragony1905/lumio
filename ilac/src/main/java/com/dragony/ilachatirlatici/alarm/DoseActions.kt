package com.dragony.ilachatirlatici.alarm

import android.content.Context
import com.dragony.ilachatirlatici.data.DoseRecord
import com.dragony.ilachatirlatici.data.DoseStatus
import com.dragony.ilachatirlatici.data.Medication
import com.dragony.ilachatirlatici.data.Settings
import com.dragony.ilachatirlatici.data.Store

/** Uygulama ekranı ve bildirim butonları aynı yolu kullanır. */
object DoseActions {

    fun mark(ctx: Context, med: Medication, at: Long, status: DoseStatus) {
        val previous = Store.setRecord(
            ctx, DoseRecord(med.id, med.name, med.dose, at, status, System.currentTimeMillis())
        )
        adjustStock(ctx, med, previous, status)
        cleanup(ctx, med.id, at)
    }

    fun mark(ctx: Context, medId: Int, at: Long, status: DoseStatus) {
        val med = Store.med(ctx, medId) ?: return
        mark(ctx, med, at, status)
    }

    fun clear(ctx: Context, med: Medication, at: Long) {
        val previous = Store.clearRecord(ctx, med.id, at)
        adjustStock(ctx, med, previous, null)
        Notifier.cancelMissed(ctx, med.id, at)
    }

    private fun cleanup(ctx: Context, medId: Int, at: Long) {
        Notifier.cancelDose(ctx, medId, at)
        Notifier.cancelMissed(ctx, medId, at)
        Scheduler.cancelMissedCheck(ctx, medId, at)
        Scheduler.cancelSnooze(ctx, medId, at)
    }

    private fun adjustStock(ctx: Context, med: Medication, before: DoseStatus?, after: DoseStatus?) {
        if (med.stock < 0) return
        val wasTaken = before == DoseStatus.TAKEN
        val isTaken = after == DoseStatus.TAKEN
        if (wasTaken == isTaken) return
        val fresh = Store.med(ctx, med.id) ?: return
        if (fresh.stock < 0) return
        fresh.stock = if (isTaken) maxOf(0, fresh.stock - 1) else fresh.stock + 1
        med.stock = fresh.stock
        Store.upsertMed(ctx, fresh)
        if (isTaken && fresh.stock <= Settings.lowStock(ctx)) {
            Notifier.showLowStock(ctx, fresh)
        }
    }
}
