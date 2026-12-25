package com.dragony.tarifdefteri.data

import androidx.annotation.StringRes
import com.dragony.tarifdefteri.R

/** Recipe categories. [key] is stored; [emoji] is the tile shown when a recipe has no photo. */
enum class TarifCategory(val key: String, val emoji: String, @StringRes val label: Int) {
    SOUP("soup", "🥣", R.string.tarif_cat_soup),
    MAIN("main", "🍲", R.string.tarif_cat_main),
    MEAT("meat", "🥩", R.string.tarif_cat_meat),
    CHICKEN("chicken", "🍗", R.string.tarif_cat_chicken),
    VEGGIE("veggie", "🫑", R.string.tarif_cat_veggie),
    RICE("rice", "🍚", R.string.tarif_cat_rice),
    PASTRY("pastry", "🥐", R.string.tarif_cat_pastry),
    SALAD("salad", "🥗", R.string.tarif_cat_salad),
    DESSERT("dessert", "🍮", R.string.tarif_cat_dessert),
    BREAKFAST("breakfast", "🍳", R.string.tarif_cat_breakfast),
    DRINK("drink", "🥤", R.string.tarif_cat_drink),
    OTHER("other", "🍽️", R.string.tarif_cat_other);

    companion object {
        fun of(key: String?): TarifCategory = values().firstOrNull { it.key == key } ?: OTHER
    }
}

/**
 * One recipe. Ingredients and steps are kept as the lines the user typed, so editing is plain
 * text; [TarifIngredients] parses an ingredient line into amount / unit / name for scaling.
 * An ingredient line that ends with ':' (e.g. "Sosu için:") is a group heading.
 */
data class TarifRecipe(
    val id: String,
    val title: String,
    val category: String = TarifCategory.OTHER.key,
    /** How many people the amounts are written for (1..99). */
    val servings: Int = 4,
    /** Minutes; 0 = not given. */
    val prepMinutes: Int = 0,
    val cookMinutes: Int = 0,
    val ingredients: List<String> = emptyList(),
    val steps: List<String> = emptyList(),
    val notes: String = "",
    /** File name inside filesDir/tarif_photos, or "" for no photo. */
    val photo: String = "",
    val favorite: Boolean = false,
    /** True for the ready-made recipes the app ships with. */
    val sample: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    /** Last time cook mode was opened (0 = never); used for "recently cooked". */
    val lastCookedAt: Long = 0L,
) {
    val categoryEnum: TarifCategory get() = TarifCategory.of(category)
    val totalMinutes: Int get() = prepMinutes + cookMinutes
}
