package com.dragony.ilachatirlatici

import android.content.Context
import android.content.res.Configuration
import com.dragony.ilachatirlatici.data.Medication
import com.dragony.ilachatirlatici.data.Settings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

object Palette {
    val colors = intArrayOf(
        0xFF14B8A6.toInt(), // turkuaz
        0xFF6366F1.toInt(), // çivit
        0xFFF43F5E.toInt(), // gül
        0xFFF59E0B.toInt(), // kehribar
        0xFF22C55E.toInt(), // yeşil
        0xFFA855F7.toInt(), // mor
        0xFF0EA5E9.toInt(), // gök
        0xFFEC4899.toInt(), // pembe
    )

    fun of(index: Int): Int = colors[((index % colors.size) + colors.size) % colors.size]
}

object TimeUtil {
    fun zone(): ZoneId = ZoneId.systemDefault()

    fun fmt(minuteOfDay: Int): String =
        String.format(Locale.ROOT, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

    fun fmtTime(epochMs: Long): String =
        Instant.ofEpochMilli(epochMs).atZone(zone()).format(DateTimeFormatter.ofPattern("HH:mm"))

    fun fmtDate(ctx: Context, date: LocalDate): String =
        date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(LocaleHelper.locale(ctx)))

    fun dateOf(epochMs: Long): LocalDate = Instant.ofEpochMilli(epochMs).atZone(zone()).toLocalDate()

    fun at(date: LocalDate, minuteOfDay: Int): Long =
        date.atStartOfDay(zone()).plusMinutes(minuteOfDay.toLong()).toInstant().toEpochMilli()

    /** [after] anından sonraki ilk doz zamanı (en çok 8 gün ileriye bakar). */
    fun next(med: Medication, minuteOfDay: Int, after: Long): Long? {
        if (med.days == 0) return null
        val start = Instant.ofEpochMilli(after).atZone(zone()).toLocalDate()
        for (d in 0..8) {
            val date = start.plusDays(d.toLong())
            if (!med.takesOn(date.dayOfWeek)) continue
            val t = at(date, minuteOfDay)
            if (t > after) return t
        }
        return null
    }

    fun today(): LocalDate = ZonedDateTime.now(zone()).toLocalDate()
}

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
