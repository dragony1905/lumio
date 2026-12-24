package com.dragony.sutakibi.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dragony.sutakibi.data.SuSettings
import com.dragony.sutakibi.data.SuStore

/** Handles the notification's "+250 ml" button. */
class SuActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_ADD) return
        val ml = intent.getIntExtra(EXTRA_ML, SuNotifier.QUICK_ML).coerceIn(SuSettings.GLASS_MIN, SuSettings.GLASS_MAX)
        SuStore.add(context, ml)
        SuNotifier.showAdded(context, ml)
    }

    companion object {
        const val ACTION_ADD = "com.dragony.sutakibi.ADD"
        const val EXTRA_ML = "ml"
    }
}
