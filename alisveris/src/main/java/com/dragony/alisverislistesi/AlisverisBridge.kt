package com.dragony.alisverislistesi

import android.content.Context
import android.content.Intent
import com.dragony.alisverislistesi.data.Item
import com.dragony.alisverislistesi.data.ItemParser
import com.dragony.alisverislistesi.data.Settings
import com.dragony.alisverislistesi.data.Store
import com.dragony.alisverislistesi.ui.ListActivity

/**
 * Lumio içindeki diğer modüllerin (ör. Tarif Defteri) alışveriş listesine doğrudan ürün eklemesi için.
 * Aynı adlı liste varsa ona ekler, yoksa yeni liste açar; aynı ürünü iki kez eklemez.
 */
object AlisverisBridge {

    class Result(val listId: Long, val added: Int)

    @Synchronized
    fun addLines(ctx: Context, listName: String, lines: List<String>): Result {
        val name = listName.trim().ifEmpty { "Liste" }.take(60)
        val list = Store.lists(ctx).firstOrNull { it.name.equals(name, ignoreCase = true) }
            ?: Store.createList(ctx, name, Store.lists(ctx).size % Palette.colors.size)
        var added = 0
        for (line in lines) {
            val p = ItemParser.parse(line)
            val clean = p.name.trim().take(80)
            if (clean.isEmpty()) continue
            val key = ItemParser.normalize(clean)
            val existing = list.items.firstOrNull { ItemParser.normalize(it.name) == key }
            if (existing != null) {
                if (existing.checked) { existing.checked = false; existing.checkedAt = 0L }
                if (p.qty.isNotBlank()) existing.qty = p.qty
                continue
            }
            val cat = if (Settings.autoCategory(ctx)) ItemParser.guessCategory(clean) else "other"
            list.items += Item(id = Store.newId(ctx), name = clean, qty = p.qty, category = cat)
            added++
        }
        Store.save(ctx, list)
        return Result(list.id, added)
    }

    fun listIntent(ctx: Context, listId: Long): Intent =
        Intent(ctx, ListActivity::class.java).putExtra(ListActivity.EXTRA_ID, listId)
}
