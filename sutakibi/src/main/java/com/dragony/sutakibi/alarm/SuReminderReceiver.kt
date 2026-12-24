package com.dragony.sutakibi.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at each reminder slot: shows the reminder when it makes sense, then sets the next one. */
class SuReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (SuReminders.shouldNotify(context)) SuNotifier.showReminder(context)
        SuReminders.schedule(context)
    }

    companion object {
        const val ACTION = "com.dragony.sutakibi.REMIND"
    }
}
