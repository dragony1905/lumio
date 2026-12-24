package com.dragony.faturatakibi.data

import android.content.Context
import com.dragony.lumio.core.LumioPrefs

object Settings {
    private const val PREFS = "fatura_settings"
    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** "" = telefonun dili, "tr", "en" */
    fun language(ctx: Context): String = LumioPrefs.language(ctx)
    fun setLanguage(ctx: Context, v: String) = LumioPrefs.setLanguage(ctx, v)

    /** Günlük hatırlatma saati, gece yarısından itibaren dakika. */
    fun reminderMinute(ctx: Context): Int = p(ctx).getInt("reminder_minute", 10 * 60)
    fun setReminderMinute(ctx: Context, v: Int) = p(ctx).edit().putInt("reminder_minute", v).apply()

    /** TRY, USD, EUR, GBP */
    fun currency(ctx: Context): String = p(ctx).getString("currency", "TRY") ?: "TRY"
    fun setCurrency(ctx: Context, v: String) = p(ctx).edit().putString("currency", v).apply()

    fun notificationsOn(ctx: Context): Boolean = p(ctx).getBoolean("notifications", true)
    fun setNotificationsOn(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("notifications", v).apply()

    /** Gecikmiş ödemeler için her gün hatırlat. */
    fun overdueDaily(ctx: Context): Boolean = p(ctx).getBoolean("overdue_daily", true)
    fun setOverdueDaily(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("overdue_daily", v).apply()

    /** Aynı gün iki kez bildirim göstermemek için son kontrol günü (epochDay). */
    fun lastCheckDay(ctx: Context): Long = p(ctx).getLong("last_check_day", -1)
    fun setLastCheckDay(ctx: Context, v: Long) = p(ctx).edit().putLong("last_check_day", v).apply()

    val CURRENCIES = listOf("TRY", "USD", "EUR", "GBP")
}
