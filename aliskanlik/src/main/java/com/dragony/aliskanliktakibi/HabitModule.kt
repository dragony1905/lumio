package com.dragony.aliskanliktakibi

import android.app.Application
import com.dragony.aliskanliktakibi.notify.HabitNotifier
import com.dragony.aliskanliktakibi.notify.HabitReminders

/** Lumio açılırken bir kez çağrılır: hatırlatma kanalı ve hatırlatma alarmları. */
object HabitModule {
    fun init(app: Application) {
        HabitNotifier.createChannels(app)
        HabitReminders.rescheduleAll(app)
    }
}
