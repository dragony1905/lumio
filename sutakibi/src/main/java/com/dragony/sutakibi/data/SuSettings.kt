package com.dragony.sutakibi.data

import android.content.Context

/** The water tracker's own settings. Amounts are always stored in milliliters. */
object SuSettings {
    private const val PREFS = "su_settings"

    const val GOAL_MIN = 500
    const val GOAL_MAX = 6000
    const val GLASS_MIN = 10
    const val GLASS_MAX = 3000
    const val WEIGHT_MIN = 20
    const val WEIGHT_MAX = 250
    const val ML_PER_KG = 33

    val defaultGlasses = listOf(150, 250, 330, 500)

    /** Reminder intervals offered in settings, in minutes. */
    val intervals = listOf(60, 90, 120, 180)

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun goal(ctx: Context): Int = p(ctx).getInt("goal", 2000).coerceIn(GOAL_MIN, GOAL_MAX)
    fun setGoal(ctx: Context, ml: Int) = p(ctx).edit().putInt("goal", ml.coerceIn(GOAL_MIN, GOAL_MAX)).apply()

    /** 0 means "not set". */
    fun weight(ctx: Context): Int = p(ctx).getInt("weight", 0)
    fun setWeight(ctx: Context, kg: Int) = p(ctx).edit().putInt("weight", kg).apply()

    fun suggestedGoal(kg: Int): Int {
        val raw = kg * ML_PER_KG
        // Round to the nearest 50 ml so the number reads nicely
        return ((raw + 25) / 50 * 50).coerceIn(GOAL_MIN, GOAL_MAX)
    }

    fun glasses(ctx: Context): List<Int> {
        val raw = p(ctx).getString("glasses", null) ?: return defaultGlasses
        val list = raw.split(',').mapNotNull { it.trim().toIntOrNull() }
        return if (list.size == defaultGlasses.size) list.map { it.coerceIn(GLASS_MIN, GLASS_MAX) } else defaultGlasses
    }

    fun setGlass(ctx: Context, index: Int, ml: Int) {
        val list = glasses(ctx).toMutableList()
        if (index !in list.indices) return
        list[index] = ml.coerceIn(GLASS_MIN, GLASS_MAX)
        p(ctx).edit().putString("glasses", list.joinToString(",")).apply()
    }

    fun remindersOn(ctx: Context): Boolean = p(ctx).getBoolean("reminders", false)
    fun setRemindersOn(ctx: Context, on: Boolean) = p(ctx).edit().putBoolean("reminders", on).apply()

    fun interval(ctx: Context): Int = p(ctx).getInt("interval", 120).let { if (it in intervals) it else 120 }
    fun setInterval(ctx: Context, minutes: Int) = p(ctx).edit().putInt("interval", minutes).apply()

    /** Hours of the day (0..23). The end is always after the start. */
    fun startHour(ctx: Context): Int = p(ctx).getInt("start", 9).coerceIn(0, 22)
    fun endHour(ctx: Context): Int = p(ctx).getInt("end", 22).coerceIn(startHour(ctx) + 1, 23)
    fun setHours(ctx: Context, start: Int, end: Int) {
        val s = start.coerceIn(0, 22)
        val e = end.coerceIn(s + 1, 23)
        p(ctx).edit().putInt("start", s).putInt("end", e).apply()
    }

    /** "ml" or "oz" */
    fun unit(ctx: Context): String = p(ctx).getString("unit", "ml").let { if (it == "oz") "oz" else "ml" }
    fun setUnit(ctx: Context, unit: String) = p(ctx).edit().putString("unit", if (unit == "oz") "oz" else "ml").apply()
}
