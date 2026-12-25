package com.dragony.onemligunler

import android.app.Application
import com.dragony.onemligunler.remind.GunNotifier
import com.dragony.onemligunler.remind.GunReminders

/** Lumio uygulaması açılırken bir kez çağrılır: hatırlatma kanalı, sonra kaçan hatırlatmalar ve sıradaki alarm. */
object GunModule {
    fun init(app: Application) {
        GunNotifier.createChannels(app)
        Thread { GunReminders.sync(app) }.start()
    }
}
