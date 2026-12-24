package com.dragony.faturatakibi

import android.content.Context
import android.content.res.Configuration
import com.dragony.faturatakibi.data.Bill
import com.dragony.faturatakibi.data.Category
import com.dragony.faturatakibi.data.Kind
import com.dragony.faturatakibi.data.Payment
import com.dragony.faturatakibi.data.Period
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.data.Store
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

    /** "Bugün", "Yarın", "3 gün kaldı", "2 gün gecikti" */
    fun relative(ctx: Context, date: LocalDate): String {
        val d = daysUntil(date)
        val r = ctx.resources
        return when {
            d == 0L -> r.getString(R.string.fatura_rel_today)
            d == 1L -> r.getString(R.string.fatura_rel_tomorrow)
            d == -1L -> r.getString(R.string.fatura_rel_yesterday)
            d > 1 -> r.getQuantityString(R.plurals.fatura_rel_days_left, d.toInt(), d.toInt())
            else -> r.getQuantityString(R.plurals.fatura_rel_days_overdue, (-d).toInt(), (-d).toInt())
        }
    }
}

data class MonthSummary(
    val month: YearMonth,
    val paid: Double,
    val remaining: Double,
    val overdue: Double,
    val paidCount: Int,
    val remainingCount: Int,
    val overdueCount: Int,
) {
    val total: Double get() = paid + remaining
    /** 0..1 arası ödenen oranı */
    val progress: Float get() = if (total <= 0.0) 0f else (paid / total).toFloat().coerceIn(0f, 1f)
}

data class Due(val bill: Bill, val date: LocalDate) {
    val daysLeft: Long get() = Dates.daysUntil(date)
    val overdue: Boolean get() = daysLeft < 0
}

/** Ekranlar için hesaplar. */
object Calc {

    /** Faturanın [until] gününe kadar (dahil) olan ödeme günleri. */
    fun occurrences(bill: Bill, until: LocalDate, max: Int = 60): List<LocalDate> {
        if (!bill.active) return emptyList()
        val out = ArrayList<LocalDate>()
        var d = bill.nextDue
        while (!d.isAfter(until) && out.size < max) {
            out.add(d)
            if (bill.period == Period.ONCE) break
            d = bill.period.advance(d, bill.dayOfMonth)
        }
        return out
    }

    fun monthSummary(ctx: Context, month: YearMonth = YearMonth.now()): MonthSummary {
        val start = month.atDay(1)
        val end = month.atEndOfMonth()
        val today = Dates.today()
        val pays = Store.payments(ctx).filter { !it.paidOn.isBefore(start) && !it.paidOn.isAfter(end) }
        var remaining = 0.0
        var remainingCount = 0
        var overdue = 0.0
        var overdueCount = 0
        // Bu ay içindeki ve bu aydan önce kalmış (gecikmiş) bütün ödenmemiş günler
        for (b in Store.activeBills(ctx)) {
            for (d in occurrences(b, end)) {
                remaining += b.amount
                remainingCount++
                if (d.isBefore(today)) {
                    overdue += b.amount
                    overdueCount++
                }
            }
        }
        return MonthSummary(
            month = month,
            paid = pays.sumOf { it.amount },
            remaining = remaining,
            overdue = overdue,
            paidCount = pays.size,
            remainingCount = remainingCount,
            overdueCount = overdueCount,
        )
    }

    /** Önümüzdeki [days] gün içindeki ve gecikmiş ödemeler, tarihe göre sıralı. */
    fun upcoming(ctx: Context, days: Int = 30): List<Due> {
        val until = Dates.today().plusDays(days.toLong())
        return Store.activeBills(ctx)
            .flatMap { b -> occurrences(b, until, 8).map { Due(b, it) } }
            .sortedWith(compareBy({ it.date }, { it.bill.name.lowercase() }))
    }

    fun overdue(ctx: Context): List<Due> =
        Store.activeBills(ctx).filter { it.nextDue.isBefore(Dates.today()) }.map { Due(it, it.nextDue) }

    /** Son [count] ayın ödenen toplamı, eskiden yeniye. */
    fun spendByMonth(ctx: Context, count: Int = 6): List<Pair<YearMonth, Double>> {
        val now = YearMonth.now()
        val pays = Store.payments(ctx)
        return (count - 1 downTo 0).map { back ->
            val ym = now.minusMonths(back.toLong())
            ym to pays.filter { YearMonth.from(it.paidOn) == ym }.sumOf { it.amount }
        }
    }

    /** Düzenli ödemelerin kategoriye göre aylık ortalama maliyeti, büyükten küçüğe. */
    fun monthlyByCategory(ctx: Context, kind: Kind? = null): List<Pair<Category, Double>> =
        Store.activeBills(ctx)
            .filter { it.period != Period.ONCE && (kind == null || it.kind == kind) }
            .groupBy { it.category }
            .map { (c, list) -> c to list.sumOf { it.monthlyCost } }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }

    /** Düzenli ödemelerin aylık ortalaması. */
    fun monthlyRecurring(ctx: Context, kind: Kind? = null): Double =
        Store.activeBills(ctx)
            .filter { kind == null || it.kind == kind }
            .sumOf { it.monthlyCost }

    /** Bu ay ödenenlerin kategoriye göre dağılımı. */
    fun paidByCategory(ctx: Context, month: YearMonth = YearMonth.now()): List<Pair<Category, Double>> =
        Store.payments(ctx)
            .filter { YearMonth.from(it.paidOn) == month }
            .groupBy { it.category }
            .map { (c, list) -> c to list.sumOf(Payment::amount) }
            .sortedByDescending { it.second }
}
