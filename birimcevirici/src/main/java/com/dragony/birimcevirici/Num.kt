package com.dragony.birimcevirici

import android.content.Context
import com.dragony.birimcevirici.data.Settings
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

/**
 * Sayı okuma ve yazma. Kullanıcı hem "," hem "." ile ondalık yazabilir; gösterimde uygulama dilinin
 * ayırıcıları kullanılır (Türkçe: 1.234,56 · English: 1,234.56).
 */
object Num {

    /** Uygulamanın o anki dili (ayar ya da telefonun dili). */
    fun locale(ctx: Context): Locale {
        val l = ctx.resources.configuration.locales
        return if (l.isEmpty) Locale.getDefault() else l[0]
    }

    fun symbols(ctx: Context): DecimalFormatSymbols = DecimalFormatSymbols.getInstance(locale(ctx))

    /** Gösterimde kullanılan ondalık ayırıcı ("," ya da "."). */
    fun decimalSeparator(ctx: Context): Char = symbols(ctx).decimalSeparator

    /**
     * Yazılan metni sayıya çevirir. Boş ya da geçersizse null.
     * "1.234,5" → 1234.5 · "1,234.5" → 1234.5 · "12,5" → 12.5 · "12.5" → 12.5 · "1.000.000" → 1000000
     * "-3", "+3", "1e6", "2,5E-3" de olur.
     */
    fun parse(text: String?): Double? {
        if (text == null) return null
        var s = text.trim().replace(" ", "").replace("\u00A0", "").replace("\u202F", "")
            .replace("−", "-").replace("'", "")
        if (s.isEmpty() || s == "-" || s == "+" || s == "," || s == ".") return null
        // Bilimsel gösterim
        var exp = 0
        val eIdx = s.indexOfFirst { it == 'e' || it == 'E' }
        if (eIdx > 0) {
            exp = s.substring(eIdx + 1).toIntOrNull() ?: return null
            s = s.substring(0, eIdx)
        }
        val lastComma = s.lastIndexOf(',')
        val lastDot = s.lastIndexOf('.')
        s = when {
            lastComma >= 0 && lastDot >= 0 -> {
                if (lastComma > lastDot) s.replace(".", "").replace(',', '.') else s.replace(",", "")
            }
            lastComma >= 0 -> {
                if (s.count { it == ',' } > 1) s.replace(",", "") else s.replace(',', '.')
            }
            lastDot >= 0 -> {
                if (s.count { it == '.' } > 1) s.replace(".", "") else s
            }
            else -> s
        }
        val v = s.toDoubleOrNull() ?: return null
        val r = if (exp != 0) v * Math.pow(10.0, exp.toDouble()) else v
        return if (r.isNaN() || r.isInfinite()) null else r
    }

    /** Ayarlardaki ondalık ve binlik ayırıcı tercihine göre yazar. */
    fun format(ctx: Context, v: Double): String =
        format(v, locale(ctx), Settings.decimals(ctx), Settings.grouping(ctx))

    /** Düzenlenebilir metin için: binlik ayırıcısız, dilin ondalık işaretiyle, gereksiz sıfırsız. */
    fun plain(ctx: Context, v: Double): String = format(v, locale(ctx), -1, false)

    /**
     * [decimals] -1: otomatik (en çok 10 anlamlı basamak, sondaki sıfırlar atılır).
     * Çok büyük (>= 1e15) ya da çok küçük (< 1e-6) sayılar bilimsel gösterimle yazılır: 1,5 × 10⁻⁹
     */
    fun format(v: Double, locale: Locale, decimals: Int, grouping: Boolean): String {
        if (v.isNaN()) return "—"
        if (v.isInfinite()) return if (v > 0) "∞" else "−∞"
        val sym = DecimalFormatSymbols.getInstance(locale)
        val a = abs(v)
        if (a != 0.0 && (a >= 1e15 || a < 1e-6 && (decimals < 0 || decimals > 6))) {
            return scientific(v, sym)
        }
        val bd: BigDecimal = if (decimals >= 0) {
            BigDecimal(v).setScale(decimals, RoundingMode.HALF_UP)
        } else {
            // 10 anlamlı basamağa yuvarla, sondaki sıfırları at
            BigDecimal(v).round(java.math.MathContext(10, RoundingMode.HALF_UP)).stripTrailingZeros()
                .let { if (it.scale() < 0) it.setScale(0) else it }
        }
        val df = DecimalFormat("#,##0", sym)
        df.isGroupingUsed = grouping
        df.roundingMode = RoundingMode.HALF_UP
        val scale = maxOf(0, bd.scale())
        df.minimumFractionDigits = if (decimals >= 0) decimals else 0
        df.maximumFractionDigits = scale
        var out = df.format(bd)
        if (out == "-0" || out.startsWith("-0") && bd.signum() == 0) out = out.removePrefix("-")
        return out.replace("-", "−")
    }

    private val SUPERS = mapOf(
        '0' to '⁰', '1' to '¹', '2' to '²', '3' to '³', '4' to '⁴', '5' to '⁵',
        '6' to '⁶', '7' to '⁷', '8' to '⁸', '9' to '⁹', '-' to '⁻',
    )

    private fun scientific(v: Double, sym: DecimalFormatSymbols): String {
        val s = String.format(Locale.US, "%.6E", v) // 1.234560E+15
        val mant = s.substringBefore('E').trimEnd('0').trimEnd('.')
        val exp = s.substringAfter('E').toInt()
        val m = mant.replace('.', sym.decimalSeparator).replace("-", "−")
        val e = exp.toString().map { SUPERS[it] ?: it }.joinToString("")
        return "$m × 10$e"
    }
}
