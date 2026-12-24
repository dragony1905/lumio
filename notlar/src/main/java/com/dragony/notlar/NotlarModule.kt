package com.dragony.notlar

import android.app.Application

/** Lumio uygulaması açılırken bir kez çağrılır (ayrı uygulamadaki App.onCreate). */
object NotlarModule {
    fun init(app: Application) {
        com.dragony.notlar.alarm.NotlarNotifier.createChannels(app)
    }
}
