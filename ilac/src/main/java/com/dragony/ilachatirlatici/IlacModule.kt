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
        val lang = Settings.language(ctx)
        if (lang.isNotBlank() && AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
        }
        ThemeHelper.applyNightMode(ctx)
        Notifier.createChannels(LocaleHelper.wrap(ctx))
        Scheduler.rescheduleAll(ctx)
    }
}
