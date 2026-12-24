package com.dragony.sutakibi.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Restores the reminder alarm after a restart, an app update or a clock / time zone change. */
class SuBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            -> SuReminders.schedule(context)
        }
    }
}
