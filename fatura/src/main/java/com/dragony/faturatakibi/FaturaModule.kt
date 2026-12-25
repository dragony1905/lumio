package com.dragony.faturatakibi

import android.app.Application
import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.faturatakibi.alarm.Notifier
import com.dragony.faturatakibi.alarm.Scheduler
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.ui.ThemeManager

/** Lumio uygulaması açılırken bir kez çağrılır (eski App.onCreate). */
object FaturaModule {
    fun init(app: Application) {
        val ctx: Context = app
        // Lumio: tema ve dil LumioApp'te ana iş parçacığında ayarlanır; bu kısım arka planda çalışır
        Notifier.ensureChannels(ctx)
        Scheduler.schedule(ctx)
    }
}
