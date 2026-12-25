package com.dragony.bitkibakimi

import android.app.Application
import com.dragony.bitkibakimi.data.BitkiStore
import com.dragony.bitkibakimi.remind.BitkiNotifier
import com.dragony.bitkibakimi.remind.BitkiReminders

/** Lumio açılırken bir kez çağrılır: hatırlatma kanalı, kaçan günlük hatırlatma ve sıradaki alarm. */
object BitkiModule {
    fun init(app: Application) {
        // Uygulamada bakım kaydedilince, yapılacak bir şey kalmadıysa bildirim kapanır
        BitkiStore.onChanged = { ctx -> BitkiNotifier.cancelIfNothingDue(ctx) }
        BitkiNotifier.createChannels(app)
        BitkiReminders.sync(app, notifyMissed = false)
    }
}
