package com.dragony.ilachatirlatici

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.dragony.ilachatirlatici.data.Settings

object ThemeHelper {
    /** Renk temaları: anahtar, ad, örnek renk */
    val colorThemes = listOf("teal", "ocean", "lavender", "rose", "sunset")

    fun overlay(key: String): Int = when (key) {
        "ocean" -> R.style.ThemeOverlay_Ilac_Ocean
        "lavender" -> R.style.ThemeOverlay_Ilac_Lavender
        "rose" -> R.style.ThemeOverlay_Ilac_Rose
        "sunset" -> R.style.ThemeOverlay_Ilac_Sunset
        else -> R.style.ThemeOverlay_Ilac_Teal
    }

    fun label(key: String): Int = when (key) {
        "ocean" -> R.string.ilac_color_ocean
        "lavender" -> R.string.ilac_color_lavender
        "rose" -> R.string.ilac_color_rose
        "sunset" -> R.string.ilac_color_sunset
        else -> R.string.ilac_color_teal
    }

    fun swatch(key: String): Int = when (key) {
        "ocean" -> 0xFF2563EB.toInt()
        "lavender" -> 0xFF7C3AED.toInt()
        "rose" -> 0xFFE11D48.toInt()
        "sunset" -> 0xFFEA580C.toInt()
        else -> 0xFF0D9488.toInt()
    }

    /** Mod anahtarları: sistem, açık, koyu, düz siyah, düz beyaz */
    val modes = listOf("system", "light", "dark", "black", "white")

    fun modeLabel(key: String): Int = when (key) {
        "light" -> R.string.ilac_theme_light
        "dark" -> R.string.ilac_theme_dark
        "black" -> R.string.ilac_theme_black
        "white" -> R.string.ilac_theme_white
        else -> R.string.ilac_theme_system
    }

    /** Düz siyah ve düz beyaz için ek katman (yoksa 0) */
    fun modeOverlay(key: String): Int = when (key) {
        "black" -> R.style.ThemeOverlay_Ilac_ModeBlack
        "white" -> R.style.ThemeOverlay_Ilac_ModeWhite
        else -> 0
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
