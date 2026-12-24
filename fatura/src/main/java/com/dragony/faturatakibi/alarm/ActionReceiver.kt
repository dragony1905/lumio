package com.dragony.faturatakibi.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.dragony.faturatakibi.data.Store

/** Bildirimdeki "Ödendi" butonu. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val billId = intent.getLongExtra(EXTRA_BILL, 0)
        if (intent.action == ACTION_PAID && billId != 0L) {
            Store.markPaid(context, billId)
        }
        NotificationManagerCompat.from(context).cancel(Notifier.idFor(billId))
    }

    companion object {
        const val ACTION_PAID = "com.dragony.faturatakibi.PAID"
        const val EXTRA_BILL = "bill_id"
    }
}
