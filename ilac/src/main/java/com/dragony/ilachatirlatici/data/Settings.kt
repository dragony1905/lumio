package com.dragony.ilachatirlatici.data

import android.content.Context
import com.dragony.lumio.core.LumioPrefs

object Settings {
    private const val PREFS = "ilac_settings"

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** "" = sistem dili, "tr" ya da "en" */
    fun language(ctx: Context): String = LumioPrefs.language(ctx)
    fun setLanguage(ctx: Context, v: String) = LumioPrefs.setLanguage(ctx, v)

    fun snoozeMinutes(ctx: Context): Int = p(ctx).getInt("snooze", 10)
    fun setSnoozeMinutes(ctx: Context, v: Int) = p(ctx).edit().putInt("snooze", v).apply()

    /** Doz saati geçtikten kaç dakika sonra "kaçırıldı" sayılsın */
    fun missedAfterMinutes(ctx: Context): Int = p(ctx).getInt("missed", 60)
    fun setMissedAfterMinutes(ctx: Context, v: Int) = p(ctx).edit().putInt("missed", v).apply()

    fun lowStock(ctx: Context): Int = p(ctx).getInt("low_stock", 5)
    fun setLowStock(ctx: Context, v: Int) = p(ctx).edit().putInt("low_stock", v).apply()

    /** "system", "light" ya da "dark" */
    fun themeMode(ctx: Context): String = LumioPrefs.themeMode(ctx)
    fun setThemeMode(ctx: Context, v: String) = LumioPrefs.setThemeMode(ctx, v)

    /** "teal", "ocean", "lavender", "rose" ya da "sunset" */
    fun colorTheme(ctx: Context): String = LumioPrefs.accent(ctx)
    fun setColorTheme(ctx: Context, v: String) = LumioPrefs.setAccent(ctx, v)

    /** Kaçırılan dozda haber verilecek kişinin adı (ör. "Annem"). Boşsa özellik kapalı. */
    fun familyName(ctx: Context): String = p(ctx).getString("family", "") ?: ""
    fun setFamilyName(ctx: Context, v: String) = p(ctx).edit().putString("family", v.trim()).apply()
}
