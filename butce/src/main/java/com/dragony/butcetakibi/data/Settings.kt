package com.dragony.butcetakibi.data

import android.content.Context
import com.dragony.lumio.core.LumioPrefs

object Settings {
    private const val PREFS = "butce_settings"
    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** "" = telefonun dili, "tr", "en" */
    fun language(ctx: Context): String = LumioPrefs.language(ctx)
    fun setLanguage(ctx: Context, v: String) = LumioPrefs.setLanguage(ctx, v)

    /** TRY, USD, EUR, GBP */
    fun currency(ctx: Context): String = p(ctx).getString("currency", "TRY") ?: "TRY"
    fun setCurrency(ctx: Context, v: String) = p(ctx).edit().putString("currency", v).apply()

    /** Bütçe uyarı bildirimleri. */
    fun notificationsOn(ctx: Context): Boolean = p(ctx).getBoolean("notifications", true)
    fun setNotificationsOn(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("notifications", v).apply()

    /** Bütçenin yüzde kaçında "yaklaşıyorsun" uyarısı verilsin (50..95). */
    fun warnPercent(ctx: Context): Int = p(ctx).getInt("warn_percent", 80)
    fun setWarnPercent(ctx: Context, v: Int) = p(ctx).edit().putInt("warn_percent", v.coerceIn(50, 95)).apply()

    /**
     * Bütçe döneminin başladığı gün (1..28). 1 = takvim ayı.
     * Örn. maaş ayın 15'inde yatıyorsa 15 seçilir: dönem 15 Ara – 14 Oca olur.
     */
    fun periodStartDay(ctx: Context): Int = p(ctx).getInt("period_start", 1).coerceIn(1, 28)
    fun setPeriodStartDay(ctx: Context, v: Int) = p(ctx).edit().putInt("period_start", v.coerceIn(1, 28)).apply()

    /** Aynı uyarıyı aynı dönemde bir kez göstermek için anahtarlar. */
    fun warnedKeys(ctx: Context): Set<String> = p(ctx).getStringSet("warned", emptySet()) ?: emptySet()
    fun addWarnedKey(ctx: Context, key: String) {
        val now = warnedKeys(ctx).toMutableSet()
        now.add(key)
        // Eski dönemlerin anahtarları birikmesin
        val trimmed = if (now.size > 200) now.toList().takeLast(120).toSet() else now
        p(ctx).edit().putStringSet("warned", trimmed).apply()
    }
    fun clearWarnedKeys(ctx: Context) = p(ctx).edit().remove("warned").apply()

    val CURRENCIES = listOf("TRY", "USD", "EUR", "GBP")
    val WARN_STEPS = listOf(50, 60, 70, 75, 80, 85, 90, 95)
}
