package com.dragony.onemligunler.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** The reminder alarm, plus restart / app update / clock changes: show what is due, set the next alarm. */
class GunAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread {
            try {
                GunNotifier.createChannels(context)
                GunReminders.sync(context)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
