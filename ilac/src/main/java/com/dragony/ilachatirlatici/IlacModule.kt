package com.dragony.ilachatirlatici

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.ilachatirlatici.alarm.Notifier
import com.dragony.ilachatirlatici.alarm.Scheduler
import com.dragony.ilachatirlatici.data.Settings

/** Lumio uygulaması açılırken bir kez çağrılır (eski App.onCreate). */
object IlacModule {
    fun init(app: Application) {
        val ctx: Context = app
        // Lumio: tema ve dil LumioApp'te ana iş parçacığında ayarlanır; bu kısım arka planda çalışır
        Notifier.createChannels(LocaleHelper.wrap(ctx))
        Scheduler.rescheduleAll(ctx)
    }
}
