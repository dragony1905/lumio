package com.dragony.sutakibi.data

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.lumio.core.LumioPrefs

/**
 * Lumio içinde tema, renk ve dil Lumio'nun ortak ayarlarından (LumioPrefs) gelir;
 * Su Takibi'nin kendi ayar ekranında yapılan seçim de tüm Lumio'ya uygulanır.
 */
object AppPrefs {
    /** system, light, dark, black (AMOLED) and white. */
    val modes = LumioPrefs.modes

    /** "" follows the phone. */
    val languages = listOf("", "tr", "en")

    fun themeMode(ctx: Context): String = LumioPrefs.themeMode(ctx).let { if (it in modes) it else "system" }
    fun setThemeMode(ctx: Context, mode: String) = LumioPrefs.setThemeMode(ctx, if (mode in modes) mode else "system")

    fun accent(ctx: Context): String = LumioPrefs.accent(ctx)
    fun setAccent(ctx: Context, id: String) = LumioPrefs.setAccent(ctx, id)

    fun language(ctx: Context): String = LumioPrefs.language(ctx).let { if (it in languages) it else "" }
    fun setLanguage(ctx: Context, tag: String) {
        val t = if (tag in languages) tag else ""
        LumioPrefs.setLanguage(ctx, t)
        AppCompatDelegate.setApplicationLocales(
            if (t.isBlank()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(t),
        )
    }

    /** Changes whenever anything that affects how screens look changes. */
    fun stamp(ctx: Context): String = LumioPrefs.stamp(ctx) + "|" + language(ctx)

    fun applyNightMode(ctx: Context) = LumioPrefs.applyNightMode(ctx)

    fun applyLanguage(ctx: Context) {
        val t = language(ctx)
        if (t.isNotBlank() && AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(t))
        }
    }
}
