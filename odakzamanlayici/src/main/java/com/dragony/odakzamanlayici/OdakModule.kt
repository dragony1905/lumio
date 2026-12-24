package com.dragony.odakzamanlayici

import android.app.Application

/** Lumio uygulaması açılırken bir kez çağrılır (ayrı uygulamadaki App.onCreate). */
object OdakModule {
    fun init(app: Application) {
        com.dragony.odakzamanlayici.timer.OdakNotifier.createChannels(app)
        com.dragony.odakzamanlayici.timer.OdakTimer.restore(app)
    }
}
