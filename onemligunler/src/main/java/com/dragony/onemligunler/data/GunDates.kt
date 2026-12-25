package com.dragony.onemligunler.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Date maths for important days: next occurrence, days left, age / years, cycle progress. */
object GunDates {

    /** month/day in [year]; 29 February becomes 28 February in non-leap years. */
    fun safeDate(year: Int, month: Int, day: Int): LocalDate {
        val first = LocalDate.of(year, month, 1)
        return first.withDayOfMonth(day.coerceIn(1, first.lengthOfMonth()))
    }

    /** True when day/month(/year) make a real date. year 0 = any year (29 Feb allowed). */
    fun isValid(day: Int, month: Int, year: Int = 0): Boolean {
        if (month !in 1..12 || day < 1) return false
        val y = if (year > 0) year else 2024
        return day <= LocalDate.of(y, month, 1).lengthOfMonth()
    }

    private fun ruleDate(rule: GunRule, year: Int): LocalDate {
        val first = LocalDate.of(year, rule.month, 1)
        return if (rule.nth == -1) {
            first.with(TemporalAdjusters.lastInMonth(rule.dayOfWeek))
        } else {
            first.with(TemporalAdjusters.dayOfWeekInMonth(rule.nth, rule.dayOfWeek))
        }
    }

    /** The day's date in [year] (yearly days only). */
    fun inYear(e: GunEvent, year: Int): LocalDate =
        e.rule?.let { ruleDate(it, year) } ?: safeDate(year, e.month, e.day)

    /**
     * The next date on or after [today]. For a one-time day this is just its date, which can be
     * in the past (then [daysUntil] is negative).
     */
    fun next(e: GunEvent, today: LocalDate = LocalDate.now()): LocalDate {
        if (!e.yearly) return safeDate(e.year.coerceAtLeast(1), e.month, e.day)
        val thisYear = inYear(e, today.year)
        return if (thisYear.isBefore(today)) inYear(e, today.year + 1) else thisYear
    }

    /** The occurrence before [next] (for yearly days); used for the progress ring. */
    fun previous(e: GunEvent, today: LocalDate = LocalDate.now()): LocalDate? {
        if (!e.yearly) return null
        return inYear(e, next(e, today).year - 1)
    }

    fun daysUntil(e: GunEvent, today: LocalDate = LocalDate.now()): Long =
        ChronoUnit.DAYS.between(today, next(e, today))

    /**
     * Age (birthdays) or number of years (anniversaries, memorials) on the next occurrence,
     * or null when the year is unknown or the count would be below 1.
     */
    fun countAtNext(e: GunEvent, today: LocalDate = LocalDate.now()): Int? {
        if (!e.yearly || e.year <= 0 || e.rule != null) return null
        val n = next(e, today).year - e.year
        return n.takeIf { it >= 1 }
    }

    /** Current age for a birthday with a known year (years completed so far). */
    fun currentAge(e: GunEvent, today: LocalDate = LocalDate.now()): Int? {
        if (e.kind != GunKind.BIRTHDAY || e.year <= 0 || e.rule != null) return null
        val born = safeDate(e.year, e.month, e.day)
        if (born.isAfter(today)) return null
        return ChronoUnit.YEARS.between(born, today).toInt()
    }

    /** 0..1: how much of the wait since the last occurrence has passed (1 = today). */
    fun progress(e: GunEvent, today: LocalDate = LocalDate.now()): Float {
        val nxt = next(e, today)
        val prev = previous(e, today) ?: return if (nxt.isAfter(today)) 0f else 1f
        val total = ChronoUnit.DAYS.between(prev, nxt).toFloat().coerceAtLeast(1f)
        val left = ChronoUnit.DAYS.between(today, nxt).toFloat()
        return (1f - left / total).coerceIn(0f, 1f)
    }

    /** Days sorted soonest first; past one-time days go last, most recent first. */
    fun sorted(list: List<GunEvent>, today: LocalDate = LocalDate.now()): List<GunEvent> {
        val (past, coming) = list.partition { daysUntil(it, today) < 0 }
        return coming.sortedWith(compareBy({ daysUntil(it, today) }, { it.title.lowercase() })) +
            past.sortedByDescending { daysUntil(it, today) }
    }
}
