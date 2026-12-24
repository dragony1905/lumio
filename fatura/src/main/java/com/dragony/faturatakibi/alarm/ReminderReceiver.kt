package com.dragony.faturatakibi.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.check(context)
        Scheduler.schedule(context)
    }

    companion object {
        const val ACTION_DAILY = "com.dragony.faturatakibi.DAILY_CHECK"
    }
}
