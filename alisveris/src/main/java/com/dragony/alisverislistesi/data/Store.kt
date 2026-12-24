package com.dragony.alisverislistesi.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Tüm veriler telefonda kalır. İnternet izni yok. */
object Store {
    private const val PREFS = "alis_data"
    private const val KEY_LISTS = "lists"
    private const val KEY_FREQ = "frequent"
    private const val KEY_NEXT_ID = "next_id"
    private const val MAX_FREQ = 200

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    @Synchronized
    fun newId(ctx: Context): Long {
        val p = prefs(ctx)
        val id = p.getLong(KEY_NEXT_ID, 1L)
        p.edit().putLong(KEY_NEXT_ID, id + 1).apply()
        return id
    }

    // ---------- Listeler ----------

    @Synchronized
    fun lists(ctx: Context): MutableList<ShopList> {
        val raw = prefs(ctx).getString(KEY_LISTS, null) ?: return mutableListOf()
        val arr = try { JSONArray(raw) } catch (e: Exception) { return mutableListOf() }
        val out = mutableListOf<ShopList>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val its = o.optJSONArray("items") ?: JSONArray()
            val items = mutableListOf<Item>()
            for (j in 0 until its.length()) {
                val io = its.optJSONObject(j) ?: continue
                items += Item(
                    id = io.optLong("id"),
                    name = io.optString("name"),
                    qty = io.optString("qty"),
                    category = io.optString("cat", "other").ifBlank { "other" },
                    note = io.optString("note"),
                    checked = io.optBoolean("checked"),
                    addedAt = io.optLong("added"),
                    checkedAt = io.optLong("checkedAt"),
                )
            }
            out += ShopList(
                id = o.optLong("id"),
                name = o.optString("name"),
                color = o.optInt("color"),
                items = items,
                createdAt = o.optLong("created"),
                updatedAt = o.optLong("updated"),
            )
        }
        return out
    }

    fun list(ctx: Context, id: Long): ShopList? = lists(ctx).firstOrNull { it.id == id }

    @Synchronized
    private fun saveAll(ctx: Context, lists: List<ShopList>) {
        val arr = JSONArray()
        lists.forEach { l ->
            val its = JSONArray()
            l.items.forEach { i ->
                its.put(JSONObject().apply {
                    put("id", i.id)
                    put("name", i.name)
                    put("qty", i.qty)
                    put("cat", i.category)
                    put("note", i.note)
                    put("checked", i.checked)
                    put("added", i.addedAt)
                    put("checkedAt", i.checkedAt)
                })
            }
            arr.put(JSONObject().apply {
                put("id", l.id)
                put("name", l.name)
                put("color", l.color)
                put("items", its)
                put("created", l.createdAt)
                put("updated", l.updatedAt)
            })
        }
        prefs(ctx).edit().putString(KEY_LISTS, arr.toString()).apply()
    }

    @Synchronized
    fun save(ctx: Context, list: ShopList) {
        list.updatedAt = System.currentTimeMillis()
        val all = lists(ctx)
        val i = all.indexOfFirst { it.id == list.id }
        if (i >= 0) all[i] = list else all += list
        saveAll(ctx, all)
    }

    /** Silinen listeyi geri almak için aynı sıraya koyar. */
    @Synchronized
    fun insertAt(ctx: Context, index: Int, list: ShopList) {
        val all = lists(ctx)
        all.removeAll { it.id == list.id }
        all.add(index.coerceIn(0, all.size), list)
        saveAll(ctx, all)
    }

    @Synchronized
    fun delete(ctx: Context, id: Long): Int {
        val all = lists(ctx)
        val i = all.indexOfFirst { it.id == id }
        if (i >= 0) {
            all.removeAt(i)
            saveAll(ctx, all)
        }
        return i
    }

    @Synchronized
    fun move(ctx: Context, from: Int, to: Int) {
        val all = lists(ctx)
        if (from !in all.indices || to !in all.indices) return
        val l = all.removeAt(from)
        all.add(to, l)
        saveAll(ctx, all)
    }

    @Synchronized
    fun duplicate(ctx: Context, id: Long, newName: String): ShopList? {
        val src = list(ctx, id) ?: return null
        val copy = ShopList(
            id = newId(ctx),
            name = newName,
            color = src.color,
            items = src.items.map { it.copy(id = newId(ctx), checked = false, checkedAt = 0L) }.toMutableList(),
        )
        val all = lists(ctx)
        val i = all.indexOfFirst { it.id == id }
        all.add(if (i >= 0) i + 1 else all.size, copy)
        saveAll(ctx, all)
        return copy
    }

    fun createList(ctx: Context, name: String, color: Int): ShopList {
        val l = ShopList(id = newId(ctx), name = name, color = color)
        val all = lists(ctx)
        all += l
        saveAll(ctx, all)
        return l
    }

    // ---------- Sık alınanlar ----------

    @Synchronized
    fun frequent(ctx: Context): MutableList<Frequent> {
        val raw = prefs(ctx).getString(KEY_FREQ, null) ?: return mutableListOf()
        val arr = try { JSONArray(raw) } catch (e: Exception) { return mutableListOf() }
        val out = mutableListOf<Frequent>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            out += Frequent(
                key = o.optString("k"),
                name = o.optString("n"),
                category = o.optString("c", "other"),
                count = o.optInt("x", 1),
                last = o.optLong("t"),
            )
        }
        return out
    }

    @Synchronized
    private fun saveFrequent(ctx: Context, list: List<Frequent>) {
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(JSONObject().apply {
                put("k", f.key); put("n", f.name); put("c", f.category); put("x", f.count); put("t", f.last)
            })
        }
        prefs(ctx).edit().putString(KEY_FREQ, arr.toString()).apply()
    }

    /** Ürün eklendiğinde sayacı artırır. */
    @Synchronized
    fun recordUse(ctx: Context, name: String, category: String) {
        val key = ItemParser.normalize(name)
        if (key.isBlank()) return
        val all = frequent(ctx)
        val i = all.indexOfFirst { it.key == key }
        val now = System.currentTimeMillis()
        if (i >= 0) {
            val f = all[i]
            all[i] = f.copy(name = name, category = category, count = f.count + 1, last = now)
        } else {
            all += Frequent(key, name, category, 1, now)
        }
        // En az kullanılan ve en eski olanlar düşer
        val trimmed = all.sortedWith(compareByDescending<Frequent> { it.count }.thenByDescending { it.last }).take(MAX_FREQ)
        saveFrequent(ctx, trimmed)
    }

    /** Kullanıcı kategoriyi değiştirince bir dahaki sefere o kategori kullanılsın. */
    @Synchronized
    fun rememberCategory(ctx: Context, name: String, category: String) {
        val key = ItemParser.normalize(name)
        val all = frequent(ctx)
        val i = all.indexOfFirst { it.key == key }
        if (i >= 0) {
            all[i] = all[i].copy(category = category)
            saveFrequent(ctx, all)
        }
    }

    @Synchronized
    fun forgetFrequent(ctx: Context, key: String) {
        saveFrequent(ctx, frequent(ctx).filter { it.key != key })
    }

    fun clearFrequent(ctx: Context) = prefs(ctx).edit().remove(KEY_FREQ).apply()

    /** Daha önce kullanıcı bu ürüne kategori verdiyse onu döndürür. */
    fun knownCategory(ctx: Context, name: String): String? {
        val key = ItemParser.normalize(name)
        return frequent(ctx).firstOrNull { it.key == key }?.category
    }

    /** Öneriler: en sık ve en yeni alınanlar önce. */
    fun suggestions(ctx: Context, exclude: Set<String>, limit: Int = 16): List<Frequent> {
        val now = System.currentTimeMillis()
        return frequent(ctx)
            .filter { it.key !in exclude }
            .sortedByDescending { f ->
                val days = ((now - f.last) / 86_400_000L).coerceAtLeast(0L).toDouble()
                f.count / (1.0 + days / 14.0)
            }
            .take(limit)
    }
}
