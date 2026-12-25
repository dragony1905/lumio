package com.dragony.onemligunler.data

import java.time.DayOfWeek

/** What kind of day it is: decides the emoji, the tint and how the yearly count is worded. */
enum class GunKind(val id: String, val emoji: String, val color: Int) {
    BIRTHDAY("birthday", "🎂", 0xFFEC4899.toInt()),
    ANNIVERSARY("anniversary", "💞", 0xFFE11D48.toInt()),
    MEMORIAL("memorial", "🕊️", 0xFF64748B.toInt()),
    HOLIDAY("holiday", "⭐", 0xFFF59E0B.toInt()),
    OTHER("other", "📌", 0xFF3B82F6.toInt());

    companion object {
        fun of(id: String?): GunKind = values().firstOrNull { it.id == id } ?: OTHER
    }
}

/**
 * A floating yearly date such as "the 2nd Sunday of May" (Mother's Day in Turkey).
 * Stored as "nth:dayOfWeek:month", e.g. "2:7:5". nth = -1 means the last one in the month.
 */
data class GunRule(val nth: Int, val dayOfWeek: DayOfWeek, val month: Int) {
    fun encode(): String = "$nth:${dayOfWeek.value}:$month"

    companion object {
        fun decode(s: String?): GunRule? {
            if (s.isNullOrBlank()) return null
            val p = s.split(":")
            if (p.size != 3) return null
            val n = p[0].toIntOrNull() ?: return null
            val d = p[1].toIntOrNull()?.takeIf { it in 1..7 } ?: return null
            val m = p[2].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
            if (n == 0 || n !in -1..5) return null
            return GunRule(n, DayOfWeek.of(d), m)
        }
    }
}

/**
 * One important day.
 * [year] is optional for yearly days (0 = unknown): when set, the age or the number of years is
 * shown. One-time days ([yearly] false) always have a year.
 * [reminders] are "days before" offsets: 0 = on the day, 1 = the day before, 7 = a week before.
 */
data class GunEvent(
    val id: Long,
    val title: String,
    val kind: GunKind,
    val day: Int,
    val month: Int,
    val year: Int = 0,
    val yearly: Boolean = true,
    val rule: GunRule? = null,
    val reminders: List<Int> = DEFAULT_REMINDERS,
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        val DEFAULT_REMINDERS = listOf(0, 1, 7)
        /** Offsets the edit screen offers, in days. */
        val REMINDER_CHOICES = listOf(0, 1, 2, 3, 7, 14, 30)
    }
}
