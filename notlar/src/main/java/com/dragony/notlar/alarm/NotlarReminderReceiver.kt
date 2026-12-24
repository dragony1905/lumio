package com.dragony.notlar.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.dragony.notlar.data.NotlarStore

/** The reminder alarm and the notification's "Done" and "Snooze" buttons. */
class NotlarReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val ctx = context.applicationContext
        val id = intent?.getStringExtra(EXTRA_ID) ?: return
        when (intent.action) {
            ACTION_FIRE -> {
                val e = NotlarStore.get(ctx, id) ?: return
                if (e.isTask && e.remind && !e.done) NotlarNotifier.showReminder(ctx, e)
            }
            ACTION_DONE -> {
                NotlarNotifier.cancel(ctx, id)
                val e = NotlarStore.get(ctx, id) ?: return
                e.done = true
                e.updated = System.currentTimeMillis()
                NotlarStore.save(ctx, e)
                NotlarReminders.cancel(ctx, id)
                NotlarNotifier.notifyChanged(ctx)
            }
            ACTION_SNOOZE -> {
                NotlarNotifier.cancel(ctx, id)
                if (NotlarStore.get(ctx, id) != null) NotlarReminders.snooze(ctx, id)
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.dragony.notlar.REMINDER"
        const val ACTION_DONE = "com.dragony.notlar.DONE"
        const val ACTION_SNOOZE = "com.dragony.notlar.SNOOZE"
        const val EXTRA_ID = "id"
    }
}
