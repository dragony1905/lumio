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
        // Light / dark / pure black / pure white, before any activity is created
        ThemeManager.applyNightMode(ctx)
        val lang = Settings.language(ctx)
        if (lang.isNotBlank()) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
        }
        Notifier.ensureChannels(ctx)
        Scheduler.schedule(ctx)
    }
}
