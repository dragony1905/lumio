package com.dragony.aracbakim

import android.app.Application
import com.dragony.aracbakim.remind.AracNotifier
import com.dragony.aracbakim.remind.AracReminders

/** Lumio açılırken bir kez çağrılır: hatırlatma kanalı, sonra kaçan hatırlatmalar ve sıradaki alarm. */
object AracModule {
    fun init(app: Application) {
        AracNotifier.createChannels(app)
        Thread {
            try {
                AracReminders.sync(app)
            } catch (e: Exception) {
                // sıradaki alarmda ya da açılışta yeniden denenir
            }
        }.start()
    }
}
