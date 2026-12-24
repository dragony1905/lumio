package com.dragony.faturatakibi.data

import com.dragony.faturatakibi.R
import java.time.LocalDate

enum class Kind { BILL, SUBSCRIPTION }

/** Tekrarlama sıklığı. */
enum class Period(val labelRes: Int) {
    WEEKLY(R.string.fatura_period_weekly),
    MONTHLY(R.string.fatura_period_monthly),
    QUARTERLY(R.string.fatura_period_quarterly),
    YEARLY(R.string.fatura_period_yearly),
    ONCE(R.string.fatura_period_once);

    /** Bir sonraki ödeme günü. Ay sonu taşmalarında [dayOfMonth] korunur (31 → 28/29/30/31). */
    fun advance(date: LocalDate, dayOfMonth: Int): LocalDate = when (this) {
        WEEKLY -> date.plusWeeks(1)
        MONTHLY -> withDay(date.plusMonths(1), dayOfMonth)
        QUARTERLY -> withDay(date.plusMonths(3), dayOfMonth)
        YEARLY -> withDay(date.plusYears(1), dayOfMonth)
        ONCE -> date
    }

    fun back(date: LocalDate, dayOfMonth: Int): LocalDate = when (this) {
        WEEKLY -> date.minusWeeks(1)
        MONTHLY -> withDay(date.minusMonths(1), dayOfMonth)
        QUARTERLY -> withDay(date.minusMonths(3), dayOfMonth)
        YEARLY -> withDay(date.minusYears(1), dayOfMonth)
        ONCE -> date
    }

    /** Aylık ortalama maliyete çevirme çarpanı. */
    val perMonth: Double
        get() = when (this) {
            WEEKLY -> 52.0 / 12.0
            MONTHLY -> 1.0
            QUARTERLY -> 1.0 / 3.0
            YEARLY -> 1.0 / 12.0
            ONCE -> 0.0
        }

    companion object {
        private fun withDay(d: LocalDate, day: Int): LocalDate =
            d.withDayOfMonth(minOf(day, d.lengthOfMonth()))

        fun of(name: String?): Period = values().firstOrNull { it.name == name } ?: MONTHLY
    }
}

enum class Category(val kind: Kind, val emoji: String, val color: Int, val labelRes: Int) {
    ELECTRICITY(Kind.BILL, "⚡", 0xFFF59E0B.toInt(), R.string.fatura_cat_electricity),
    WATER(Kind.BILL, "💧", 0xFF0EA5E9.toInt(), R.string.fatura_cat_water),
    GAS(Kind.BILL, "🔥", 0xFFF97316.toInt(), R.string.fatura_cat_gas),
    INTERNET(Kind.BILL, "🌐", 0xFF6366F1.toInt(), R.string.fatura_cat_internet),
    PHONE(Kind.BILL, "📱", 0xFF14B8A6.toInt(), R.string.fatura_cat_phone),
    RENT(Kind.BILL, "🏠", 0xFF8B5CF6.toInt(), R.string.fatura_cat_rent),
    DUES(Kind.BILL, "🏢", 0xFF64748B.toInt(), R.string.fatura_cat_dues),
    CREDIT_CARD(Kind.BILL, "💳", 0xFFE11D48.toInt(), R.string.fatura_cat_credit_card),
    LOAN(Kind.BILL, "🏦", 0xFFDC2626.toInt(), R.string.fatura_cat_loan),
    INSURANCE(Kind.BILL, "🛡️", 0xFF0891B2.toInt(), R.string.fatura_cat_insurance),
    EDUCATION(Kind.BILL, "🎓", 0xFF2563EB.toInt(), R.string.fatura_cat_education),
    STREAMING(Kind.SUBSCRIPTION, "🎬", 0xFFEF4444.toInt(), R.string.fatura_cat_streaming),
    MUSIC(Kind.SUBSCRIPTION, "🎵", 0xFF22C55E.toInt(), R.string.fatura_cat_music),
    GAMING(Kind.SUBSCRIPTION, "🎮", 0xFFA855F7.toInt(), R.string.fatura_cat_gaming),
    CLOUD(Kind.SUBSCRIPTION, "☁️", 0xFF3B82F6.toInt(), R.string.fatura_cat_cloud),
    SOFTWARE(Kind.SUBSCRIPTION, "💻", 0xFF0D9488.toInt(), R.string.fatura_cat_software),
    GYM(Kind.SUBSCRIPTION, "🏋️", 0xFFEC4899.toInt(), R.string.fatura_cat_gym),
    NEWS(Kind.SUBSCRIPTION, "📰", 0xFF78716C.toInt(), R.string.fatura_cat_news),
    OTHER(Kind.BILL, "🧾", 0xFF94A3B8.toInt(), R.string.fatura_cat_other);

    companion object {
        fun of(name: String?): Category = values().firstOrNull { it.name == name } ?: OTHER
    }
}

data class Bill(
    val id: Long = 0,
    val name: String,
    val amount: Double,
    val category: Category,
    val period: Period,
    /** Sıradaki ödeme günü. */
    val nextDue: LocalDate,
    /** Ayın hangi günü (ay sonu taşmalarında korunur). */
    val dayOfMonth: Int = nextDue.dayOfMonth,
    /** Kaç gün önce hatırlatılsın (0 = sadece ödeme günü). */
    val remindDays: Int = 2,
    /** Otomatik ödeme: günü gelince kendiliğinden ödendi sayılır. */
    val autopay: Boolean = false,
    val note: String = "",
    /** false = tek seferlik ödeme yapıldı, arşivde. */
    val active: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val kind: Kind get() = category.kind
    val monthlyCost: Double get() = amount * period.perMonth
}

data class Payment(
    val id: Long,
    val billId: Long,
    val billName: String,
    val category: Category,
    val amount: Double,
    val paidOn: LocalDate,
    /** Hangi ödeme gününe ait. Geri almak için de kullanılır. */
    val dueDate: LocalDate,
    val auto: Boolean = false,
)
