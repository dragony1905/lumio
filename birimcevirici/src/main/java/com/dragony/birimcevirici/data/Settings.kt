package com.dragony.birimcevirici.data

import android.content.Context
import com.dragony.lumio.core.LumioPrefs

object Settings {
    private const val PREFS = "birim_settings"
    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** "" = telefonun dili, "tr", "en" */
    fun language(ctx: Context): String = LumioPrefs.language(ctx)
    fun setLanguage(ctx: Context, v: String) = LumioPrefs.setLanguage(ctx, v)

    /** Ondalık basamak: -1 = otomatik (gerektiği kadar, en çok 8), yoksa 0..8 sabit. */
    fun decimals(ctx: Context): Int = p(ctx).getInt("decimals", -1)
    fun setDecimals(ctx: Context, v: Int) = p(ctx).edit().putInt("decimals", v).apply()

    /** Binlik ayırıcı göster (1.234.567). */
    fun grouping(ctx: Context): Boolean = p(ctx).getBoolean("grouping", true)
    fun setGrouping(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("grouping", v).apply()

    /** Döviz kurlarını açılışta kendiliğinden yenile (12 saatten eskiyse). */
    fun autoRates(ctx: Context): Boolean = p(ctx).getBoolean("auto_rates", true)
    fun setAutoRates(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("auto_rates", v).apply()

    /** Hesap makinesi ve çeviride titreşimli dokunuş. */
    fun haptics(ctx: Context): Boolean = p(ctx).getBoolean("haptics", true)
    fun setHaptics(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("haptics", v).apply()

    /** Ana para birimi (döviz ekranında ilk hedef, liste başı). */
    fun homeCurrency(ctx: Context): String = p(ctx).getString("home_currency", "TRY") ?: "TRY"
    fun setHomeCurrency(ctx: Context, v: String) = p(ctx).edit().putString("home_currency", v).apply()

    /** Açılışta gösterilecek sekme: son kullanılan. */
    fun lastTab(ctx: Context): Int = p(ctx).getInt("last_tab", 0)
    fun setLastTab(ctx: Context, v: Int) = p(ctx).edit().putInt("last_tab", v).apply()

    /** Seçenekler: otomatik, 0, 2, 4, 6 */
    val DECIMAL_STEPS = listOf(-1, 0, 2, 4, 6)
}
