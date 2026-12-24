package com.dragony.depremcantasi

import android.content.Context
import android.content.res.Configuration
import com.dragony.depremcantasi.data.Settings
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object LocaleHelper {
    fun locale(ctx: Context): Locale {
        val lang = Settings.language(ctx)
        return if (lang.isBlank()) Locale.getDefault() else Locale.forLanguageTag(lang)
    }

    /** Bildirimlerde de uygulama içinde seçilen dili kullanmak için. */
    fun wrap(ctx: Context): Context {
        val lang = Settings.language(ctx)
        if (lang.isBlank()) return ctx
        val config = Configuration(ctx.resources.configuration)
        config.setLocale(Locale.forLanguageTag(lang))
        return ctx.createConfigurationContext(config)
    }
}

object Dates {
    fun today(): LocalDate = LocalDate.now(ZoneId.systemDefault())

    fun fmt(ctx: Context, date: LocalDate): String =
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocaleHelper.locale(ctx)))
}
