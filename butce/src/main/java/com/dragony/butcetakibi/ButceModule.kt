package com.dragony.butcetakibi

import android.app.Application
import com.dragony.butcetakibi.notify.Notifier

/** Lumio uygulaması açılırken bir kez çağrılır (ayrı Bütçe Takibi'ndeki App.onCreate). */
object ButceModule {
    fun init(app: Application) {
        Notifier.ensureChannels(app)
    }
}
