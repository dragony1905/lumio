package com.dragony.faturatakibi.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Telefon açılınca, saat ya da saat dilimi değişince günlük kontrolü yeniden kurar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Scheduler.missedToday(context)) Reminders.check(context)
        Scheduler.schedule(context)
    }
}
