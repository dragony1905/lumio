package com.dragony.onemligunler.ui

import android.content.Context
import com.dragony.onemligunler.R
import com.dragony.onemligunler.data.GunDates
import com.dragony.onemligunler.data.GunEvent
import com.dragony.onemligunler.data.GunKind
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Words for days: "Tomorrow", "in 12 days", "turns 30", "Fri, 28 March" in the app's language. */
object GunText {

    fun locale(ctx: Context): Locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()

    fun kindLabel(ctx: Context, k: GunKind): String = ctx.getString(
        when (k) {
            GunKind.BIRTHDAY -> R.string.gun_kind_birthday
            GunKind.ANNIVERSARY -> R.string.gun_kind_anniversary
            GunKind.MEMORIAL -> R.string.gun_kind_memorial
            GunKind.HOLIDAY -> R.string.gun_kind_holiday
            GunKind.OTHER -> R.string.gun_kind_other
        }
    )

    /** "Today", "Tomorrow", "In 3 days", "3 days ago". */
    fun relative(ctx: Context, days: Long): String = when {
        days == 0L -> ctx.getString(R.string.gun_today)
        days == 1L -> ctx.getString(R.string.gun_tomorrow)
        days > 1 -> ctx.resources.getQuantityString(R.plurals.gun_in_days, days.toInt(), days.toInt())
        days == -1L -> ctx.getString(R.string.gun_yesterday)
        else -> ctx.resources.getQuantityString(R.plurals.gun_days_ago, (-days).toInt(), (-days).toInt())
    }

    /** "turns 30" for birthdays, "30th year" / "30 years" for the rest. */
    fun countPhrase(ctx: Context, k: GunKind, n: Int): String = when (k) {
        GunKind.BIRTHDAY -> ctx.getString(R.string.gun_turns, n)
        else -> ctx.resources.getQuantityString(R.plurals.gun_years, n, n)
    }

    /** "28 March, Friday" (tr: "28 Mart Cuma"). */
    fun longDate(ctx: Context, d: LocalDate): String {
        val loc = locale(ctx)
        val pattern = if (loc.language == "tr") "d MMMM EEEE" else "EEEE, d MMMM"
        return d.format(DateTimeFormatter.ofPattern(pattern, loc))
    }

    /** "28 March 1994" or "28 March" when the year is unknown. */
    fun dayMonthYear(ctx: Context, day: Int, month: Int, year: Int): String {
        val loc = locale(ctx)
        val m = java.time.Month.of(month).getDisplayName(TextStyle.FULL, loc)
        return if (year > 0) "$day $m $year" else "$day $m"
    }

    fun monthName(ctx: Context, month: Int, short: Boolean = false): String =
        java.time.Month.of(month).getDisplayName(
            if (short) TextStyle.SHORT_STANDALONE else TextStyle.FULL_STANDALONE, locale(ctx)
        ).replaceFirstChar { it.titlecase(locale(ctx)) }

    fun weekdayName(ctx: Context, d: DayOfWeek): String =
        d.getDisplayName(TextStyle.FULL, locale(ctx))

    /** "2nd Sunday of May" / "Mayıs'ın 2. pazarı" for a floating day. */
    fun ruleText(ctx: Context, e: GunEvent): String {
        val r = e.rule ?: return dayMonthYear(ctx, e.day, e.month, 0)
        val month = monthName(ctx, r.month)
        val wd = weekdayName(ctx, r.dayOfWeek)
        return if (r.nth == -1) ctx.getString(R.string.gun_rule_last, wd, month)
        else ctx.getString(R.string.gun_rule_nth, r.nth, wd, month)
    }

    /** The line under a day's title on the list: date, then age/years. */
    fun subtitle(ctx: Context, e: GunEvent, today: LocalDate = LocalDate.now()): String {
        val next = GunDates.next(e, today)
        val parts = mutableListOf(longDate(ctx, next))
        if (!e.yearly) parts[0] = longDate(ctx, next) + " " + next.year
        GunDates.countAtNext(e, today)?.let { parts += countPhrase(ctx, e.kind, it) }
        return parts.joinToString(" · ")
    }

    /** Big number + unit for a countdown chip: ("12", "days"), ("🎉", "Today"). */
    fun countdown(ctx: Context, days: Long): Pair<String, String> = when {
        days == 0L -> "🎉" to ctx.getString(R.string.gun_today)
        days > 0 -> days.toString() to ctx.resources.getQuantityString(R.plurals.gun_days_unit, days.toInt())
        else -> "✓" to ctx.getString(R.string.gun_past)
    }
}
