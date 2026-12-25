package com.dragony.depremcantasi

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.depremcantasi.alarm.Notifier
import com.dragony.depremcantasi.alarm.Scheduler
import com.dragony.depremcantasi.data.Settings

/** Lumio uygulaması açılırken bir kez çağrılır (eski App.onCreate). */
object DepremModule {
    fun init(app: Application) {
        val ctx: Context = app
        // Lumio: tema ve dil LumioApp'te ana iş parçacığında ayarlanır; bu kısım arka planda çalışır
        Notifier.createChannels(LocaleHelper.wrap(ctx))
        Scheduler.schedule(ctx)
    }
}
