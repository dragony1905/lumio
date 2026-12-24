package com.dragony.lumio.su

import android.app.Application
import com.dragony.lumio.su.alarm.SuNotifier
import com.dragony.lumio.su.alarm.SuReminders

/** Called once when Lumio starts: creates the reminder channel and restores the reminder alarm. */
object SuModule {
    fun init(app: Application) {
        SuNotifier.createChannel(app)
        SuReminders.schedule(app)
    }
}
