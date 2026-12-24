package com.dragony.lumio.core

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

/**
 * Lumio'nun tüm modüllerde ortak ayarları: görünüm modu, renk teması ve dil.
 * Her modülün kendi tema seçicisi de buraya yazar, böylece seçim her yerde aynı olur.
 */
object LumioPrefs {
    private const val PREFS = "lumio_core"

    /** system, light, dark, black (düz siyah), white (düz beyaz) */
    val modes = listOf("system", "light", "dark", "black", "white")

    /** Ortak renk temaları */
    val accents = listOf("ocean", "teal", "lavender", "rose", "sunset")

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun themeMode(ctx: Context): String = p(ctx).getString("theme_mode", "system") ?: "system"
    fun setThemeMode(ctx: Context, v: String) {
        p(ctx).edit().putString("theme_mode", v).apply()
        applyNightMode(ctx)
    }

    fun accent(ctx: Context): String = p(ctx).getString("accent", "ocean") ?: "ocean"
    fun setAccent(ctx: Context, v: String) = p(ctx).edit().putString("accent", v).apply()

    /** "" = sistem dili, "tr" ya da "en" */
    fun language(ctx: Context): String = p(ctx).getString("lang", "") ?: ""
    fun setLanguage(ctx: Context, v: String) = p(ctx).edit().putString("lang", v).apply()

    /** Değişince açık ekranlar kendini yeniden çizer */
    fun stamp(ctx: Context): String = themeMode(ctx) + "/" + accent(ctx)

    fun isPlain(ctx: Context): Boolean = themeMode(ctx).let { it == "black" || it == "white" }

    fun applyNightMode(ctx: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (themeMode(ctx)) {
                "light", "white" -> AppCompatDelegate.MODE_NIGHT_NO
                "dark", "black" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }
}
