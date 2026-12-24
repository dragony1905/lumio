package com.dragony.depremcantasi.data

import android.content.Context
import org.json.JSONArray

/** Tüm veriler telefonda, SharedPreferences içinde JSON olarak durur. */
object Store {
    private const val PREFS = "deprem_data"

    private fun p(ctx: Context) =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun newId(ctx: Context): Long {
        val prefs = p(ctx)
        val next = prefs.getLong("next_id", 1L)
        prefs.edit().putLong("next_id", next + 1).apply()
        return next
    }

    // ---- Eşyalar ----

    @Synchronized
    fun items(ctx: Context): List<KitItem> {
        val prefs = p(ctx)
        if (!prefs.getBoolean("seeded", false)) {
            val seeded = Catalog.defaults.map {
                KitItem(newId(ctx), it.key, "", it.category, it.qty, false, null)
            }
            saveItems(ctx, seeded)
            prefs.edit().putBoolean("seeded", true).apply()
            return seeded
        }
        val raw = prefs.getString("items", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                try { KitItem.fromJson(arr.getJSONObject(i)) } catch (e: Exception) { null }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun saveItems(ctx: Context, list: List<KitItem>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        p(ctx).edit().putString("items", arr.toString()).apply()
    }

    fun item(ctx: Context, id: Long): KitItem? = items(ctx).firstOrNull { it.id == id }

    fun upsert(ctx: Context, item: KitItem) {
        val list = items(ctx).toMutableList()
        val i = list.indexOfFirst { it.id == item.id }
        if (i >= 0) list[i] = item else list.add(item)
        saveItems(ctx, list)
    }

    fun delete(ctx: Context, id: Long) = saveItems(ctx, items(ctx).filterNot { it.id == id })

    fun setPacked(ctx: Context, id: Long, packed: Boolean) {
        saveItems(ctx, items(ctx).map { if (it.id == id) it.copy(packed = packed) else it })
    }

    /** Silinmiş hazır eşyaları geri ekler, kaç tane eklendiğini döner. */
    fun restoreDefaults(ctx: Context): Int {
        val list = items(ctx).toMutableList()
        val have = list.mapNotNull { it.key }.toSet()
        val missing = Catalog.defaults.filter { it.key !in have }
        missing.forEach { list.add(KitItem(newId(ctx), it.key, "", it.category, it.qty, false, null)) }
        saveItems(ctx, list)
        return missing.size
    }

    // ---- Yakınlar ----

    @Synchronized
    fun contacts(ctx: Context): List<Contact> {
        val raw = p(ctx).getString("contacts", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                try { Contact.fromJson(arr.getJSONObject(i)) } catch (e: Exception) { null }
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    @Synchronized
    private fun saveContacts(ctx: Context, list: List<Contact>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        p(ctx).edit().putString("contacts", arr.toString()).apply()
    }

    fun addContact(ctx: Context, name: String, phone: String) {
        val clean = phone.trim()
        if (clean.isEmpty()) return
        val list = contacts(ctx)
        if (list.any { normalize(it.phone) == normalize(clean) }) return
        saveContacts(ctx, list + Contact(newId(ctx), name.trim().ifBlank { clean }, clean))
    }

    fun removeContact(ctx: Context, id: Long) = saveContacts(ctx, contacts(ctx).filterNot { it.id == id })

    fun normalize(phone: String): String = phone.filter { it.isDigit() || it == '+' }
}
