package com.dragony.depremcantasi

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.dragony.depremcantasi.data.Settings

object ThemeHelper {
    /** Görünüm: sistem, açık cam, koyu cam, düz beyaz, düz siyah (AMOLED) */
    val modes = listOf("system", "light", "dark", "white", "black")

    /** Renk temaları */
    val colorThemes = listOf("sunset", "rose", "ocean", "teal", "lavender")

    fun modeLabel(key: String): Int = when (key) {
        "light" -> R.string.deprem_theme_light
        "dark" -> R.string.deprem_theme_dark
        "white" -> R.string.deprem_theme_white
        "black" -> R.string.deprem_theme_black
        else -> R.string.deprem_theme_system
    }

    fun overlay(key: String): Int = when (key) {
        "ocean" -> R.style.ThemeOverlay_Deprem_Ocean
        "lavender" -> R.style.ThemeOverlay_Deprem_Lavender
        "rose" -> R.style.ThemeOverlay_Deprem_Rose
        "teal" -> R.style.ThemeOverlay_Deprem_Teal
        else -> R.style.ThemeOverlay_Deprem_Sunset
    }

    /** Düz beyaz ya da düz siyahta hareketli renkli arka plan gösterilmez. */
    fun pureOverlay(ctx: Context): Int? = when (Settings.themeMode(ctx)) {
        "white" -> R.style.ThemeOverlay_Deprem_PureWhite
        "black" -> R.style.ThemeOverlay_Deprem_PureBlack
        else -> null
    }

    fun isPure(ctx: Context): Boolean = pureOverlay(ctx) != null

    fun label(key: String): Int = when (key) {
        "ocean" -> R.string.deprem_color_ocean
        "lavender" -> R.string.deprem_color_lavender
        "rose" -> R.string.deprem_color_rose
        "teal" -> R.string.deprem_color_teal
        else -> R.string.deprem_color_sunset
    }

    fun swatch(key: String): Int = when (key) {
        "ocean" -> 0xFF2563EB.toInt()
        "lavender" -> 0xFF7C3AED.toInt()
        "rose" -> 0xFFE11D48.toInt()
        "teal" -> 0xFF0D9488.toInt()
        else -> 0xFFEA580C.toInt()
    }

    fun applyNightMode(ctx: Context) {
        AppCompatDelegate.setDefaultNightMode(
            when (Settings.themeMode(ctx)) {
                "light", "white" -> AppCompatDelegate.MODE_NIGHT_NO
                "dark", "black" -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }
}
