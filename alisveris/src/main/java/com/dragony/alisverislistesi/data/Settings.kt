package com.dragony.alisverislistesi.data

import android.content.Context
import com.dragony.lumio.core.LumioPrefs

object Settings {
    private const val PREFS = "alis_settings"

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** "" = sistem dili, "tr" ya da "en" */
    fun language(ctx: Context): String = LumioPrefs.language(ctx)
    fun setLanguage(ctx: Context, v: String) = LumioPrefs.setLanguage(ctx, v)

    /** "system", "light", "dark", "black" ya da "white" */
    fun themeMode(ctx: Context): String = LumioPrefs.themeMode(ctx)
    fun setThemeMode(ctx: Context, v: String) = LumioPrefs.setThemeMode(ctx, v)

    fun colorTheme(ctx: Context): String = LumioPrefs.accent(ctx)
    fun setColorTheme(ctx: Context, v: String) = LumioPrefs.setAccent(ctx, v)

    /** Ürünleri reyonlara (kategorilere) göre grupla */
    fun groupByCategory(ctx: Context): Boolean = p(ctx).getBoolean("group", true)
    fun setGroupByCategory(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("group", v).apply()

    /** Alınanları listenin altında ayrı bölümde göster */
    fun boughtToBottom(ctx: Context): Boolean = p(ctx).getBoolean("bought_bottom", true)
    fun setBoughtToBottom(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("bought_bottom", v).apply()

    /** Eklenen ürünün kategorisini adından tahmin et */
    fun autoCategory(ctx: Context): Boolean = p(ctx).getBoolean("auto_cat", true)
    fun setAutoCategory(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("auto_cat", v).apply()

    /** Liste açıkken ekran kapanmasın */
    fun keepScreenOn(ctx: Context): Boolean = p(ctx).getBoolean("screen_on", false)
    fun setKeepScreenOn(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("screen_on", v).apply()

    /** Sık alınanlar önerilerini göster */
    fun showSuggestions(ctx: Context): Boolean = p(ctx).getBoolean("suggest", true)
    fun setShowSuggestions(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("suggest", v).apply()

    fun seeded(ctx: Context): Boolean = p(ctx).getBoolean("seeded", false)
    fun setSeeded(ctx: Context) = p(ctx).edit().putBoolean("seeded", true).apply()
}
