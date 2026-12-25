package com.dragony.tarifdefteri.data

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import java.util.Locale
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/**
 * Look, language and cook mode settings. Stored in "tarif_prefs" (on the phone only).
 */
object TarifPrefs {

    const val MODE_SYSTEM = "system"
    const val MODE_LIGHT = "light"
    const val MODE_DARK = "dark"
    const val MODE_BLACK = "black"
    const val MODE_WHITE = "white"
    val modes = listOf(MODE_SYSTEM, MODE_LIGHT, MODE_DARK, MODE_BLACK, MODE_WHITE)

    const val ACCENT_OCEAN = "ocean"
    const val ACCENT_TEAL = "teal"
    const val ACCENT_LAVENDER = "lavender"
    const val ACCENT_ROSE = "rose"
    const val ACCENT_SUNSET = "sunset"
    val accents = listOf(ACCENT_OCEAN, ACCENT_TEAL, ACCENT_LAVENDER, ACCENT_ROSE, ACCENT_SUNSET)
    const val DEFAULT_ACCENT = ACCENT_SUNSET

    /** "" = follow the phone, "tr", "en" */
    val languages = listOf("", "tr", "en")

    private const val PREFS = "tarif_prefs"
    private const val K_MODE = "theme_mode"
    private const val K_ACCENT = "accent"
    private const val K_LANG = "language"
    private const val K_SEEDED = "seeded"
    private const val K_KEEP_ON = "cook_keep_screen_on"
    private const val K_COOK_BIG = "cook_big_text"
    private const val K_SKIP_PANTRY = "shop_skip_pantry"
    private const val K_SORT = "sort"

    const val SORT_RECENT = "recent"
    const val SORT_NAME = "name"
    const val SORT_TIME = "time"
    val sorts = listOf(SORT_RECENT, SORT_NAME, SORT_TIME)

    fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun p(ctx: Context) = prefs(ctx)

    fun themeMode(ctx: Context): String =
        com.dragony.lumio.core.LumioPrefs.themeMode(ctx).takeIf { it in modes } ?: MODE_SYSTEM

    fun setThemeMode(ctx: Context, v: String) {
        com.dragony.lumio.core.LumioPrefs.setThemeMode(ctx, v)
        applyNightMode(ctx)
    }

    fun accent(ctx: Context): String =
        com.dragony.lumio.core.LumioPrefs.accent(ctx).takeIf { it in accents } ?: DEFAULT_ACCENT

    fun setAccent(ctx: Context, v: String) = com.dragony.lumio.core.LumioPrefs.setAccent(ctx, v)

    fun language(ctx: Context): String =
        com.dragony.lumio.core.LumioPrefs.language(ctx).takeIf { it in languages } ?: ""

    /** Saves and switches the app's language (the open screens are recreated by AppCompat). */
    fun setLanguage(ctx: Context, v: String) {
        com.dragony.lumio.core.LumioPrefs.setLanguage(ctx, v)
        AppCompatDelegate.setApplicationLocales(
            if (v.isBlank()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(v)
        )
    }

    /** True once the ready-made recipes were added (first start), so deleting them all sticks. */
    fun seeded(ctx: Context): Boolean = p(ctx).getBoolean(K_SEEDED, false)
    fun setSeeded(ctx: Context) { if (!seeded(ctx)) p(ctx).edit().putBoolean(K_SEEDED, true).apply() }

    /** Cook mode keeps the screen on (default on). */
    fun keepScreenOn(ctx: Context): Boolean = p(ctx).getBoolean(K_KEEP_ON, true)
    fun setKeepScreenOn(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean(K_KEEP_ON, v).apply()

    /** Cook mode uses extra large step text (default on). */
    fun cookBigText(ctx: Context): Boolean = p(ctx).getBoolean(K_COOK_BIG, true)
    fun setCookBigText(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean(K_COOK_BIG, v).apply()

    /** Water, salt and the like start unticked when sending to the shopping list (default on). */
    fun skipPantry(ctx: Context): Boolean = p(ctx).getBoolean(K_SKIP_PANTRY, true)
    fun setSkipPantry(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean(K_SKIP_PANTRY, v).apply()

    /** List order on the main screen. */
    fun sort(ctx: Context): String = p(ctx).getString(K_SORT, SORT_RECENT)?.takeIf { it in sorts } ?: SORT_RECENT
    fun setSort(ctx: Context, v: String) = p(ctx).edit().putString(K_SORT, v).apply()

    /** Changes whenever the look changes, so open screens know to recreate themselves. */
    fun stamp(ctx: Context): String = themeMode(ctx) + "/" + accent(ctx)

    /** Light / dark follows the mode: black counts as dark, white as light. */
    fun applyNightMode(ctx: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (themeMode(ctx)) {
                MODE_LIGHT, MODE_WHITE -> AppCompatDelegate.MODE_NIGHT_NO
                MODE_DARK, MODE_BLACK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }

    /** Accent color as a plain int, for places without a theme (notifications). */
    fun accentColor(ctx: Context): Int = when (accent(ctx)) {
        ACCENT_TEAL -> 0xFF0D9488.toInt()
        ACCENT_OCEAN -> 0xFF2563EB.toInt()
        ACCENT_ROSE -> 0xFFE11D48.toInt()
        ACCENT_SUNSET -> 0xFFEA580C.toInt()
        else -> 0xFF7C3AED.toInt()
    }

    /** [ctx] with the app's chosen language, for text built outside a screen (notifications). */
    fun localized(ctx: Context): Context {
        val lang = language(ctx)
        if (lang.isBlank()) return ctx
        val config = Configuration(ctx.resources.configuration)
        config.setLocale(Locale.forLanguageTag(lang))
        return ctx.createConfigurationContext(config)
    }
}
