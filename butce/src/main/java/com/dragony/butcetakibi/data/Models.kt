package com.dragony.butcetakibi.data

import com.dragony.butcetakibi.R
import java.time.LocalDate

/** Gider mi gelir mi. */
enum class TxType {
    EXPENSE, INCOME;

    companion object {
        fun of(name: String?): TxType = values().firstOrNull { it.name == name } ?: EXPENSE
    }
}

/**
 * Kategoriler. [type] hangi listede gösterileceğini belirler.
 * [color] grafiklerde ve rozetlerde kullanılan sabit renk.
 */
enum class Category(val type: TxType, val emoji: String, val color: Int, val labelRes: Int) {
    // Giderler
    GROCERY(TxType.EXPENSE, "🛒", 0xFF22C55E.toInt(), R.string.butce_cat_grocery),
    FOOD(TxType.EXPENSE, "🍽️", 0xFFF97316.toInt(), R.string.butce_cat_food),
    TRANSPORT(TxType.EXPENSE, "🚌", 0xFF0EA5E9.toInt(), R.string.butce_cat_transport),
    HOME(TxType.EXPENSE, "🏠", 0xFF8B5CF6.toInt(), R.string.butce_cat_home),
    BILLS(TxType.EXPENSE, "🧾", 0xFFF59E0B.toInt(), R.string.butce_cat_bills),
    HEALTH(TxType.EXPENSE, "💊", 0xFFEF4444.toInt(), R.string.butce_cat_health),
    SHOPPING(TxType.EXPENSE, "🛍️", 0xFFEC4899.toInt(), R.string.butce_cat_shopping),
    CLOTHING(TxType.EXPENSE, "👕", 0xFF6366F1.toInt(), R.string.butce_cat_clothing),
    FUN(TxType.EXPENSE, "🎬", 0xFFA855F7.toInt(), R.string.butce_cat_fun),
    EDUCATION(TxType.EXPENSE, "🎓", 0xFF2563EB.toInt(), R.string.butce_cat_education),
    TRAVEL(TxType.EXPENSE, "✈️", 0xFF14B8A6.toInt(), R.string.butce_cat_travel),
    SPORT(TxType.EXPENSE, "🏋️", 0xFF84CC16.toInt(), R.string.butce_cat_sport),
    GIFT(TxType.EXPENSE, "🎁", 0xFFE11D48.toInt(), R.string.butce_cat_gift),
    PETS(TxType.EXPENSE, "🐾", 0xFFB45309.toInt(), R.string.butce_cat_pets),
    KIDS(TxType.EXPENSE, "🧸", 0xFFF472B6.toInt(), R.string.butce_cat_kids),
    DEBT(TxType.EXPENSE, "💳", 0xFFDC2626.toInt(), R.string.butce_cat_debt),
    OTHER_EXPENSE(TxType.EXPENSE, "📦", 0xFF94A3B8.toInt(), R.string.butce_cat_other),

    // Gelirler
    SALARY(TxType.INCOME, "💼", 0xFF10B981.toInt(), R.string.butce_cat_salary),
    SIDE_INCOME(TxType.INCOME, "💡", 0xFF06B6D4.toInt(), R.string.butce_cat_side_income),
    BONUS(TxType.INCOME, "🎉", 0xFFF59E0B.toInt(), R.string.butce_cat_bonus),
    INVESTMENT(TxType.INCOME, "📈", 0xFF3B82F6.toInt(), R.string.butce_cat_investment),
    GIFT_IN(TxType.INCOME, "🎁", 0xFFEC4899.toInt(), R.string.butce_cat_gift_in),
    REFUND(TxType.INCOME, "↩️", 0xFF8B5CF6.toInt(), R.string.butce_cat_refund),
    OTHER_INCOME(TxType.INCOME, "💰", 0xFF64748B.toInt(), R.string.butce_cat_other);

    companion object {
        fun of(name: String?): Category = values().firstOrNull { it.name == name } ?: OTHER_EXPENSE
        fun of(type: TxType): List<Category> = values().filter { it.type == type }
        fun defaultFor(type: TxType): Category = if (type == TxType.INCOME) SALARY else GROCERY
    }
}

/** Tek bir gelir ya da gider kaydı. [amount] her zaman pozitif. */
data class Transaction(
    val id: Long = 0,
    val type: TxType,
    val amount: Double,
    val category: Category,
    val date: LocalDate,
    val note: String = "",
    /** Bir düzenli kayıttan otomatik oluştuysa onun kimliği, yoksa 0. */
    val recurringId: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
) {
    /** Gelir +, gider - */
    val signed: Double get() = if (type == TxType.INCOME) amount else -amount
}

/**
 * Her ay tekrar eden kayıt (maaş, kira, abonelik...). Günü gelince [Store.processRecurring]
 * otomatik olarak bir [Transaction] oluşturur ve [nextDate]'i bir ay ileri alır.
 */
data class Recurring(
    val id: Long = 0,
    val type: TxType,
    val amount: Double,
    val category: Category,
    /** Ayın hangi günü (ay sonu taşmalarında korunur, 31 → 30/28). */
    val dayOfMonth: Int,
    val note: String = "",
    /** Sıradaki otomatik ekleme günü. */
    val nextDate: LocalDate,
    val active: Boolean = true,
) {
    companion object {
        fun advance(date: LocalDate, day: Int): LocalDate {
            val n = date.plusMonths(1)
            return n.withDayOfMonth(minOf(day, n.lengthOfMonth()))
        }
    }
}
