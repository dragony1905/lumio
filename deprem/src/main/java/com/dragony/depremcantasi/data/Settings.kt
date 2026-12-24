package com.dragony.depremcantasi.data

import android.content.Context
import com.dragony.lumio.core.LumioPrefs

object Settings {
    private const val PREFS = "deprem_settings"

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** "" = sistem dili, "tr" ya da "en" */
    fun language(ctx: Context): String = LumioPrefs.language(ctx)
    fun setLanguage(ctx: Context, v: String) = LumioPrefs.setLanguage(ctx, v)

    /** "system", "light" ya da "dark" */
    fun themeMode(ctx: Context): String = LumioPrefs.themeMode(ctx)
    fun setThemeMode(ctx: Context, v: String) = LumioPrefs.setThemeMode(ctx, v)

    /** Renk teması anahtarı, bkz. ThemeHelper.colorThemes */
    fun colorTheme(ctx: Context): String = LumioPrefs.accent(ctx)
    fun setColorTheme(ctx: Context, v: String) = LumioPrefs.setAccent(ctx, v)

    /** Son kullanma tarihine kaç gün kala uyarılsın */
    fun remindDays(ctx: Context): Int = p(ctx).getInt("remind_days", 30)
    fun setRemindDays(ctx: Context, v: Int) = p(ctx).edit().putInt("remind_days", v).apply()

    fun dailyCheck(ctx: Context): Boolean = p(ctx).getBoolean("daily_check", true)
    fun setDailyCheck(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("daily_check", v).apply()

    /** Mesajın sonuna eklenen isim, ör. "Ayşe" */
    fun myName(ctx: Context): String = p(ctx).getString("my_name", "") ?: ""
    fun setMyName(ctx: Context, v: String) = p(ctx).edit().putString("my_name", v.trim()).apply()

    /** Mesaja eklenen kişisel not, ör. kan grubu */
    fun note(ctx: Context): String = p(ctx).getString("note", "") ?: ""
    fun setNote(ctx: Context, v: String) = p(ctx).edit().putString("note", v.trim()).apply()
}
