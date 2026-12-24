package com.dragony.alisverislistesi

import android.content.Context

/** Reyonlar: markette gezilen sıraya yakın bir düzen. */
object Categories {
    val order = listOf(
        "produce", "bakery", "dairy", "meat", "staples", "snacks",
        "drinks", "frozen", "cleaning", "care", "baby", "pet", "other",
    )

    fun label(key: String): Int = when (key) {
        "produce" -> R.string.alis_cat_produce
        "bakery" -> R.string.alis_cat_bakery
        "dairy" -> R.string.alis_cat_dairy
        "meat" -> R.string.alis_cat_meat
        "staples" -> R.string.alis_cat_staples
        "snacks" -> R.string.alis_cat_snacks
        "drinks" -> R.string.alis_cat_drinks
        "frozen" -> R.string.alis_cat_frozen
        "cleaning" -> R.string.alis_cat_cleaning
        "care" -> R.string.alis_cat_care
        "baby" -> R.string.alis_cat_baby
        "pet" -> R.string.alis_cat_pet
        else -> R.string.alis_cat_other
    }

    fun icon(key: String): Int = when (key) {
        "produce" -> R.drawable.alis_ic_cat_produce
        "bakery" -> R.drawable.alis_ic_cat_bakery
        "dairy" -> R.drawable.alis_ic_cat_dairy
        "meat" -> R.drawable.alis_ic_cat_meat
        "staples" -> R.drawable.alis_ic_cat_staples
        "snacks" -> R.drawable.alis_ic_cat_snacks
        "drinks" -> R.drawable.alis_ic_cat_drinks
        "frozen" -> R.drawable.alis_ic_cat_frozen
        "cleaning" -> R.drawable.alis_ic_cat_cleaning
        "care" -> R.drawable.alis_ic_cat_care
        "baby" -> R.drawable.alis_ic_cat_baby
        "pet" -> R.drawable.alis_ic_cat_pet
        else -> R.drawable.alis_ic_cat_other
    }

    /** iOS sistem renklerine yakın, her reyona bir renk */
    fun color(key: String): Int = when (key) {
        "produce" -> 0xFF34C759.toInt()
        "bakery" -> 0xFFD4A017.toInt()
        "dairy" -> 0xFF0A84FF.toInt()
        "meat" -> 0xFFFF3B30.toInt()
        "staples" -> 0xFFFF9500.toInt()
        "snacks" -> 0xFFAF52DE.toInt()
        "drinks" -> 0xFF32ADE6.toInt()
        "frozen" -> 0xFF5AC8FA.toInt()
        "cleaning" -> 0xFF30B0C7.toInt()
        "care" -> 0xFFFF2D55.toInt()
        "baby" -> 0xFFFFB340.toInt()
        "pet" -> 0xFFA2845E.toInt()
        else -> 0xFF8E8E93.toInt()
    }

    fun rank(key: String): Int = order.indexOf(key).let { if (it < 0) order.size else it }

    /** Bir metin herhangi bir dildeki reyon adına eşit mi? (içe aktarırken başlık satırları için) */
    fun fromLabel(ctx: Context, text: String): String? {
        val t = text.trim().trimEnd(':').trim().lowercase()
        if (t.isEmpty()) return null
        return order.firstOrNull { ctx.getString(label(it)).lowercase() == t }
            ?: EN_TR_LABELS.entries.firstOrNull { (_, names) -> names.any { it == t } }?.key
    }

    private val EN_TR_LABELS = mapOf(
        "produce" to listOf("meyve-sebze", "meyve sebze", "produce", "fruit & vegetables"),
        "bakery" to listOf("fırın", "bakery"),
        "dairy" to listOf("süt-kahvaltılık", "kahvaltılık", "dairy & breakfast", "dairy"),
        "meat" to listOf("et-tavuk-balık", "et", "meat & fish", "meat"),
        "staples" to listOf("temel gıda", "pantry", "staples"),
        "snacks" to listOf("atıştırmalık", "snacks"),
        "drinks" to listOf("içecek", "içecekler", "drinks"),
        "frozen" to listOf("dondurulmuş", "frozen"),
        "cleaning" to listOf("temizlik", "cleaning", "household"),
        "care" to listOf("kişisel bakım", "personal care"),
        "baby" to listOf("bebek", "baby"),
        "pet" to listOf("evcil hayvan", "pets", "pet"),
        "other" to listOf("diğer", "other"),
    )
}
