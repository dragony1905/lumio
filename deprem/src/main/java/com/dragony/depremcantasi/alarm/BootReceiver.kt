package com.dragony.depremcantasi.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Telefon yeniden açılınca ya da uygulama güncellenince günlük kontrolü yeniden kurar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        Scheduler.schedule(context)
    }
}
