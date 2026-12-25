package com.dragony.uykualarm

import android.app.Application
import com.dragony.uykualarm.alarm.UykuNotifier
import com.dragony.uykualarm.alarm.UykuScheduler

/** Lumio uygulaması açılırken bir kez çağrılır: bildirim kanalları ve kurulu alarmları sisteme geri ver. */
object UykuModule {
    fun init(app: Application) {
        UykuNotifier.createChannels(app)
        try {
            UykuScheduler.rescheduleAll(app)
        } catch (_: Exception) {
        }
    }
}
