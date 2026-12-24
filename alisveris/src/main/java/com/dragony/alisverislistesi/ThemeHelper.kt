package com.dragony.alisverislistesi

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import com.dragony.alisverislistesi.data.Settings

object ThemeHelper {
    /** Renk temaları: anahtar, ad, örnek renk */
    val colorThemes = listOf("fresh", "teal", "ocean", "lavender", "rose", "sunset")

    fun overlay(key: String): Int = when (key) {
        "ocean" -> R.style.ThemeOverlay_Alis_Ocean
        "lavender" -> R.style.ThemeOverlay_Alis_Lavender
        "rose" -> R.style.ThemeOverlay_Alis_Rose
        "sunset" -> R.style.ThemeOverlay_Alis_Sunset
        "teal" -> R.style.ThemeOverlay_Alis_Teal
        else -> R.style.ThemeOverlay_Alis_Fresh
    }

    fun label(key: String): Int = when (key) {
        "ocean" -> R.string.alis_color_ocean
        "lavender" -> R.string.alis_color_lavender
        "rose" -> R.string.alis_color_rose
        "sunset" -> R.string.alis_color_sunset
        "teal" -> R.string.alis_color_teal
        else -> R.string.alis_color_fresh
    }

    fun swatch(key: String): Int = when (key) {
        "ocean" -> 0xFF2563EB.toInt()
        "lavender" -> 0xFF7C3AED.toInt()
        "rose" -> 0xFFE11D48.toInt()
        "sunset" -> 0xFFEA580C.toInt()
        "teal" -> 0xFF0D9488.toInt()
        else -> 0xFF16A34A.toInt()
    }

    /** Mod anahtarları: sistem, açık, koyu, düz siyah, düz beyaz */
    val modes = listOf("system", "light", "dark", "black", "white")

    fun modeLabel(key: String): Int = when (key) {
        "light" -> R.string.alis_theme_light
        "dark" -> R.string.alis_theme_dark
        "black" -> R.string.alis_theme_black
        "white" -> R.string.alis_theme_white
        else -> R.string.alis_theme_system
    }

    /** Düz siyah ve düz beyaz için ek katman (yoksa 0) */
    fun modeOverlay(key: String): Int = when (key) {
        "black" -> R.style.ThemeOverlay_Alis_ModeBlack
        "white" -> R.style.ThemeOverlay_Alis_ModeWhite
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
