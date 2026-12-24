package com.dragony.butcetakibi

import android.content.Context
import android.content.res.Configuration
import com.dragony.butcetakibi.data.Category
import com.dragony.butcetakibi.data.Settings
import com.dragony.butcetakibi.data.Store
import com.dragony.butcetakibi.data.Transaction
import com.dragony.butcetakibi.data.TxType
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Currency
import java.util.Locale

object LocaleHelper {
    fun locale(ctx: Context): Locale {
        val lang = Settings.language(ctx)
        if (lang.isNotBlank()) return Locale.forLanguageTag(lang)
        val conf = ctx.resources.configuration
        return if (conf.locales.isEmpty) Locale.getDefault() else conf.locales[0]
    }

    /** Bildirimlerde de uygulama içinde seçilen dili kullanmak için. */
    fun wrap(ctx: Context): Context {
        val lang = Settings.language(ctx)
        if (lang.isBlank()) return ctx
        val config = Configuration(ctx.resources.configuration)
        config.setLocale(Locale.forLanguageTag(lang))
        return ctx.createConfigurationContext(config)
    }
}

object Money {
    private val SYMBOLS = mapOf("TRY" to "₺", "USD" to "$", "EUR" to "€", "GBP" to "£")

    fun symbol(ctx: Context): String = SYMBOLS[Settings.currency(ctx)] ?: "₺"

    /** Tutarı seçili para birimi ve dile göre yazar: ₺1.250,50 / $1,250.50 */
    fun format(ctx: Context, amount: Double, alwaysDecimals: Boolean = false): String {
        val code = Settings.currency(ctx)
        val nf = NumberFormat.getCurrencyInstance(LocaleHelper.locale(ctx))
        runCatching { nf.currency = Currency.getInstance(code) }
        if (nf is DecimalFormat) {
            val sym = nf.decimalFormatSymbols
            sym.currencySymbol = SYMBOLS[code] ?: code
            nf.decimalFormatSymbols = sym
        }
        val whole = amount == Math.floor(amount)
        nf.minimumFractionDigits = if (whole && !alwaysDecimals) 0 else 2
        nf.maximumFractionDigits = 2
        return nf.format(amount).replace('\u00A0', ' ')
    }

    /** Kutudaki tutarı sayıya çevirir: "1.250,50", "1250.5", "1,250.50" hepsi olur. */
    fun parse(text: String): Double? {
        var s = text.trim().replace(" ", "").replace("\u00A0", "")
        SYMBOLS.values.forEach { s = s.replace(it, "") }
        if (s.isEmpty()) return null
        val lastDot = s.lastIndexOf('.')
        val lastComma = s.lastIndexOf(',')
        s = when {
            lastDot >= 0 && lastComma >= 0 -> if (lastComma > lastDot) {
                s.replace(".", "").replace(',', '.')
            } else {
                s.replace(",", "")
            }
            lastComma >= 0 -> if (Regex("^\\d{1,3}(,\\d{3})+$").matches(s)) s.replace(",", "") else s.replace(',', '.')
            lastDot >= 0 -> if (Regex("^\\d{1,3}(\\.\\d{3})+$").matches(s)) s.replace(".", "") else s
            else -> s
        }
        return s.toDoubleOrNull()?.takeIf { it >= 0 && !it.isNaN() && !it.isInfinite() }
    }

    /** Düzenleme kutusuna yazmak için sade biçim: 1250,5 (tr) / 1250.5 (en) */
    fun plain(ctx: Context, amount: Double): String {
        val s = BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString()
        val comma = LocaleHelper.locale(ctx).language == "tr"
        return if (comma) s.replace('.', ',') else s
    }
}

object Dates {
    fun today(): LocalDate = LocalDate.now()

    fun daysUntil(date: LocalDate): Long = ChronoUnit.DAYS.between(today(), date)

    /** "24 Ara, Per" */
    fun short(ctx: Context, date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("d MMM, EEE", LocaleHelper.locale(ctx)))

    /** "24 Aralık 2026" */
    fun long(ctx: Context, date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", LocaleHelper.locale(ctx)))

    /** "Aralık 2026" */
    fun month(ctx: Context, ym: YearMonth): String {
        val loc = LocaleHelper.locale(ctx)
        val name = ym.month.getDisplayName(TextStyle.FULL_STANDALONE, loc)
            .replaceFirstChar { it.titlecase(loc) }
        return "$name ${ym.year}"
    }

    /** "Ara" */
    fun monthShort(ctx: Context, ym: YearMonth): String {
        val loc = LocaleHelper.locale(ctx)
        return ym.month.getDisplayName(TextStyle.SHORT_STANDALONE, loc).replaceFirstChar { it.titlecase(loc) }
    }

    fun fmtMinute(minuteOfDay: Int): String =
        String.format(Locale.ROOT, "%02d:%02d", minuteOfDay / 60, minuteOfDay % 60)

    /** Gün başlığı: "Bugün", "Dün" ya da "24 Aralık, Perşembe" */
    fun dayHeader(ctx: Context, date: LocalDate): String {
        val d = daysUntil(date)
        return when (d) {
            0L -> ctx.getString(R.string.butce_rel_today)
            -1L -> ctx.getString(R.string.butce_rel_yesterday)
            1L -> ctx.getString(R.string.butce_rel_tomorrow)
            else -> {
                val pattern = if (date.year == today().year) "d MMMM, EEEE" else "d MMMM yyyy, EEEE"
                date.format(DateTimeFormatter.ofPattern(pattern, LocaleHelper.locale(ctx)))
            }
        }
    }
}


/**
 * Bir bütçe dönemi. Başlangıç günü 1 ise takvim ayıdır; değilse örn. 15 Ara – 14 Oca.
 * [start] ve [end] ikisi de dahil.
 */
data class BudgetPeriod(val start: LocalDate, val end: LocalDate) {
    val days: Int get() = (ChronoUnit.DAYS.between(start, end) + 1).toInt()
    fun contains(d: LocalDate): Boolean = !d.isBefore(start) && !d.isAfter(end)
    val isCurrent: Boolean get() = contains(Dates.today())
    val isFuture: Boolean get() = start.isAfter(Dates.today())
    /** Bugün dahil kalan gün (geçmiş dönem için 0, gelecek dönem için tamamı). */
    val daysLeft: Int
        get() = when {
            isFuture -> days
            isCurrent -> (ChronoUnit.DAYS.between(Dates.today(), end) + 1).toInt()
            else -> 0
        }
    /** Dönemin geçen gün sayısı (bugün dahil). */
    val daysPassed: Int get() = days - daysLeft

    /** "Aralık 2026" ya da "15 Ara – 14 Oca" */
    fun label(ctx: Context): String {
        val loc = LocaleHelper.locale(ctx)
        return if (start.dayOfMonth == 1 && end == YearMonth.from(start).atEndOfMonth()) {
            Dates.month(ctx, YearMonth.from(start))
        } else {
            val f = DateTimeFormatter.ofPattern("d MMM", loc)
            "${start.format(f)} – ${end.format(f)}"
        }
    }

    /** Grafik ekseni için kısa ad: "Ara" (dönemin çoğunun düştüğü ay). */
    fun shortLabel(ctx: Context): String = Dates.monthShort(ctx, YearMonth.from(start.plusDays(days / 2L)))
}

/** Bir dönemin özeti. */
data class PeriodSummary(
    val period: BudgetPeriod,
    val income: Double,
    val expense: Double,
    /** 0 = bütçe yok */
    val limit: Double,
    val txCount: Int,
) {
    val balance: Double get() = income - expense
    val hasLimit: Boolean get() = limit > 0
    val remaining: Double get() = limit - expense
    /** Harcanan / limit (1'i geçebilir). Limit yoksa 0. */
    val used: Float get() = if (limit <= 0) 0f else (expense / limit).toFloat()
    val over: Boolean get() = hasLimit && expense > limit
    /** Kalan günlere bölünmüş günlük harcama hakkı (sadece bugünü içeren dönemde anlamlı). */
    val dailyAllowance: Double
        get() = if (!hasLimit || period.daysLeft <= 0) 0.0 else maxOf(0.0, remaining) / period.daysLeft
    /** Şu ana kadarki günlük ortalama harcama. */
    val dailyAverage: Double
        get() {
            val d = if (period.isCurrent) period.daysPassed else period.days
            return if (d <= 0) 0.0 else expense / d
        }
}

/** Bir kategorinin dönemdeki toplamı ve (varsa) limiti. */
data class CategoryTotal(val category: Category, val amount: Double, val limit: Double = 0.0) {
    val used: Float get() = if (limit <= 0) 0f else (amount / limit).toFloat()
    val over: Boolean get() = limit > 0 && amount > limit
}

/** Ekranlar için hesaplar. */
object Calc {

    /**
     * [offset] 0 = içinde bulunulan dönem, -1 = önceki, +1 = sonraki.
     */
    fun period(ctx: Context, offset: Int = 0, today: LocalDate = Dates.today()): BudgetPeriod {
        val sd = Settings.periodStartDay(ctx)
        // Bugünü içeren dönemin başı
        var start = today.withDayOfMonth(minOf(sd, today.lengthOfMonth()))
        if (start.isAfter(today)) {
            val prev = today.minusMonths(1)
            start = prev.withDayOfMonth(minOf(sd, prev.lengthOfMonth()))
        }
        val s = start.plusMonths(offset.toLong()).let { it.withDayOfMonth(minOf(sd, it.lengthOfMonth())) }
        val nextStart = s.plusMonths(1).let { it.withDayOfMonth(minOf(sd, it.lengthOfMonth())) }
        return BudgetPeriod(s, nextStart.minusDays(1))
    }

    /** [date] gününü içeren dönemin, bugünkü döneme göre kaydırması. */
    fun offsetOf(ctx: Context, date: LocalDate): Int {
        var off = 0
        var p = period(ctx, 0)
        var guard = 0
        while (!p.contains(date) && guard < 600) {
            off += if (date.isBefore(p.start)) -1 else 1
            p = period(ctx, off)
            guard++
        }
        return off
    }

    fun transactions(ctx: Context, p: BudgetPeriod): List<Transaction> = Store.transactions(ctx, p.start, p.end)

    fun summary(ctx: Context, p: BudgetPeriod): PeriodSummary {
        val txs = transactions(ctx, p)
        return PeriodSummary(
            period = p,
            income = txs.filter { it.type == TxType.INCOME }.sumOf { it.amount },
            expense = txs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount },
            limit = Store.totalLimit(ctx),
            txCount = txs.size,
        )
    }

    /** Dönemin kategori toplamları, büyükten küçüğe. Gider için limitler de dolu. */
    fun byCategory(ctx: Context, p: BudgetPeriod, type: TxType = TxType.EXPENSE): List<CategoryTotal> {
        val limits = if (type == TxType.EXPENSE) Store.categoryLimits(ctx) else emptyMap()
        return transactions(ctx, p)
            .filter { it.type == type }
            .groupBy { it.category }
            .map { (c, list) -> CategoryTotal(c, list.sumOf { it.amount }, limits[c] ?: 0.0) }
            .sortedByDescending { it.amount }
    }

    /**
     * Limiti olan gider kategorileri (hiç harcama olmasa da), en çok kullanılandan aza.
     */
    fun categoryBudgets(ctx: Context, p: BudgetPeriod): List<CategoryTotal> {
        val limits = Store.categoryLimits(ctx)
        if (limits.isEmpty()) return emptyList()
        val spent = transactions(ctx, p).filter { it.type == TxType.EXPENSE }
            .groupBy { it.category }.mapValues { (_, l) -> l.sumOf { it.amount } }
        return limits.map { (c, lim) -> CategoryTotal(c, spent[c] ?: 0.0, lim) }
            .sortedByDescending { it.used }
    }

    /** Son [count] dönem (eskiden yeniye): dönem, gelir, gider. */
    fun history(ctx: Context, count: Int = 6, endOffset: Int = 0): List<Triple<BudgetPeriod, Double, Double>> {
        val all = Store.transactions(ctx)
        return (count - 1 downTo 0).map { back ->
            val p = period(ctx, endOffset - back)
            val inP = all.filter { p.contains(it.date) }
            Triple(
                p,
                inP.filter { it.type == TxType.INCOME }.sumOf { it.amount },
                inP.filter { it.type == TxType.EXPENSE }.sumOf { it.amount },
            )
        }
    }

    /** Hareketleri güne göre gruplar (en yeni gün üstte). */
    fun groupByDay(txs: List<Transaction>): List<Pair<LocalDate, List<Transaction>>> =
        txs.groupBy { it.date }.toSortedMap(compareByDescending { it }).map { it.key to it.value }
}
