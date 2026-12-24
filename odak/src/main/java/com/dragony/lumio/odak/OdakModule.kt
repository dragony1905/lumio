package com.dragony.lumio.odak

import android.app.Application
import com.dragony.lumio.odak.timer.OdakNotifier
import com.dragony.lumio.odak.timer.OdakTimer

/** Odak (Focus) startup: notification channels, then catch the timer up and put its alarm back. */
object OdakModule {
    fun init(app: Application) {
        OdakNotifier.createChannels(app)
        OdakTimer.restore(app)
    }
}
