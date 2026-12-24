package com.dragony.sutakibi

import android.app.Application
import com.dragony.sutakibi.alarm.SuNotifier
import com.dragony.sutakibi.alarm.SuReminders

/** Lumio uygulaması açılırken bir kez çağrılır (ayrı Su Takibi'ndeki App.onCreate). */
object SuModule {
    fun init(app: Application) {
        SuNotifier.createChannel(app)
        SuReminders.schedule(app)
    }
}
