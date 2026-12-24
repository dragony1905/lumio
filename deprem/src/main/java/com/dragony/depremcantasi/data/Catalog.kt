package com.dragony.depremcantasi.data

import android.content.Context
import com.dragony.depremcantasi.R

/** AFAD'ın önerdiği deprem çantası içeriğine dayanan hazır liste. */
object Catalog {
    data class Default(
        val key: String,
        val nameRes: Int,
        val category: Category,
        val qty: Int,
        /** Bu eşyanın genelde son kullanma tarihi olur */
        val perishable: Boolean,
    )

    val defaults = listOf(
        Default("water", R.string.deprem_item_water, Category.WATER, 6, true),
        Default("canned", R.string.deprem_item_canned, Category.WATER, 4, true),
        Default("bars", R.string.deprem_item_bars, Category.WATER, 6, true),
        Default("first_aid", R.string.deprem_item_first_aid, Category.FIRST_AID, 1, true),
        Default("meds", R.string.deprem_item_meds, Category.FIRST_AID, 1, true),
        Default("mask", R.string.deprem_item_mask, Category.FIRST_AID, 3, false),
        Default("torch", R.string.deprem_item_torch, Category.LIGHT, 1, false),
        Default("batteries", R.string.deprem_item_batteries, Category.LIGHT, 4, true),
        Default("powerbank", R.string.deprem_item_powerbank, Category.LIGHT, 1, false),
        Default("radio", R.string.deprem_item_radio, Category.LIGHT, 1, false),
        Default("whistle", R.string.deprem_item_whistle, Category.LIGHT, 1, false),
        Default("blanket", R.string.deprem_item_blanket, Category.CLOTHING, 1, false),
        Default("clothes", R.string.deprem_item_clothes, Category.CLOTHING, 1, false),
        Default("raincoat", R.string.deprem_item_raincoat, Category.CLOTHING, 1, false),
        Default("gloves", R.string.deprem_item_gloves, Category.CLOTHING, 1, false),
        Default("documents", R.string.deprem_item_documents, Category.DOCUMENTS, 1, false),
        Default("cash", R.string.deprem_item_cash, Category.DOCUMENTS, 1, false),
        Default("contact_list", R.string.deprem_item_contact_list, Category.DOCUMENTS, 1, false),
        Default("wipes", R.string.deprem_item_wipes, Category.HYGIENE, 2, true),
        Default("sanitizer", R.string.deprem_item_sanitizer, Category.HYGIENE, 1, true),
        Default("toilet_paper", R.string.deprem_item_toilet_paper, Category.HYGIENE, 2, false),
        Default("toothbrush", R.string.deprem_item_toothbrush, Category.HYGIENE, 1, false),
        Default("bags", R.string.deprem_item_bags, Category.HYGIENE, 5, false),
        Default("knife", R.string.deprem_item_knife, Category.TOOLS, 1, false),
        Default("lighter", R.string.deprem_item_lighter, Category.TOOLS, 1, false),
        Default("rope", R.string.deprem_item_rope, Category.TOOLS, 1, false),
        Default("tape", R.string.deprem_item_tape, Category.TOOLS, 1, false),
    )

    fun find(key: String?): Default? = if (key == null) null else defaults.firstOrNull { it.key == key }

    fun displayName(ctx: Context, item: KitItem): String =
        item.name.ifBlank { find(item.key)?.let { ctx.getString(it.nameRes) } ?: "?" }

    fun perishable(item: KitItem): Boolean = find(item.key)?.perishable ?: false

    fun categoryName(ctx: Context, c: Category): String = ctx.getString(
        when (c) {
            Category.WATER -> R.string.deprem_cat_water
            Category.FIRST_AID -> R.string.deprem_cat_first_aid
            Category.LIGHT -> R.string.deprem_cat_light
            Category.CLOTHING -> R.string.deprem_cat_clothing
            Category.DOCUMENTS -> R.string.deprem_cat_documents
            Category.HYGIENE -> R.string.deprem_cat_hygiene
            Category.TOOLS -> R.string.deprem_cat_tools
        }
    )
}
