package com.dragony.gunluk

import android.app.Application
import com.dragony.gunluk.remind.GnlNotifier
import com.dragony.gunluk.remind.GnlReminders

/** Lumio açılırken bir kez çağrılır: Günlük kilidi (yalnızca Günlük ekranları), hatırlatma kanalı ve akşam alarmı. */
object GnlModule {
    fun init(app: Application) {
        GnlNotifier.createChannels(app)
        GnlReminders.schedule(app)
    }
}
