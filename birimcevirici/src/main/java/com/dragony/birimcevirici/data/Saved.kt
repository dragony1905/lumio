package com.dragony.birimcevirici.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Sık kullanılan çeviri çiftleri ve son çeviriler. Hepsi telefonda (SharedPreferences JSON). */
object Saved {

    const val KIND_UNIT = "unit"
    const val KIND_CURRENCY = "cur"

    /** [cat] birim kategorisi (para biriminde boş). */
    data class Pair(val kind: String, val cat: String, val from: String, val to: String) {
        val key get() = "$kind|$cat|$from|$to"
    }

    data class Entry(val pair: Pair, val input: Double, val output: Double, val at: Long)

    private const val PREFS = "birim_saved"
    private const val MAX_HISTORY = 40

    private fun p(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------------- Sık kullanılanlar ----------------

    fun favorites(ctx: Context): List<Pair> = readPairs(p(ctx).getString("favs", null))

    fun isFavorite(ctx: Context, pair: Pair): Boolean = favorites(ctx).any { it.key == pair.key }

    /** Ekler ya da çıkarır; yeni durumu döndürür. */
    fun toggleFavorite(ctx: Context, pair: Pair): Boolean {
        val list = favorites(ctx).toMutableList()
        val i = list.indexOfFirst { it.key == pair.key }
        val now = if (i >= 0) {
            list.removeAt(i); false
        } else {
            list.add(0, pair); true
        }
        p(ctx).edit().putString("favs", writePairs(list)).apply()
        return now
    }

    fun removeFavorite(ctx: Context, pair: Pair) {
        val list = favorites(ctx).filterNot { it.key == pair.key }
        p(ctx).edit().putString("favs", writePairs(list)).apply()
    }

    fun moveFavorite(ctx: Context, from: Int, to: Int) {
        val list = favorites(ctx).toMutableList()
        if (from !in list.indices || to !in list.indices) return
        list.add(to, list.removeAt(from))
        p(ctx).edit().putString("favs", writePairs(list)).apply()
    }

    // ---------------- Son çeviriler ----------------

    fun history(ctx: Context): List<Entry> {
        val raw = p(ctx).getString("history", null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val pair = pairOf(o) ?: return@mapNotNull null
                Entry(pair, o.getDouble("in"), o.getDouble("out"), o.getLong("at"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /**
     * Bir çeviriyi geçmişe yazar. Aynı çift az önce (2 dk içinde) yazıldıysa onun yerine geçer,
     * böylece yazarken her tuş ayrı kayıt olmaz.
     */
    fun addHistory(ctx: Context, pair: Pair, input: Double, output: Double) {
        if (input.isNaN() || output.isNaN() || output.isInfinite()) return
        val now = System.currentTimeMillis()
        val list = history(ctx).toMutableList()
        val first = list.firstOrNull()
        if (first != null && first.pair.key == pair.key && now - first.at < 120_000L) list.removeAt(0)
        list.removeAll { it.pair.key == pair.key && it.input == input }
        list.add(0, Entry(pair, input, output, now))
        while (list.size > MAX_HISTORY) list.removeAt(list.size - 1)
        val a = JSONArray()
        list.forEach { e ->
            a.put(pairJson(e.pair).put("in", e.input).put("out", e.output).put("at", e.at))
        }
        p(ctx).edit().putString("history", a.toString()).apply()
    }

    fun clearHistory(ctx: Context) = p(ctx).edit().remove("history").apply()

    fun clearAll(ctx: Context) = p(ctx).edit().clear().apply()

    // ---------------- Son seçimler (ekran açılınca kalınan yerden devam) ----------------

    fun lastUnitCategory(ctx: Context): String = p(ctx).getString("last_cat", Units.LENGTH.id) ?: Units.LENGTH.id
    fun setLastUnitCategory(ctx: Context, id: String) = p(ctx).edit().putString("last_cat", id).apply()

    /** Kategori başına son seçilen birimler: "from|to". */
    fun lastUnits(ctx: Context, cat: UnitCategory): kotlin.Pair<String, String> {
        val raw = p(ctx).getString("units_${cat.id}", null)
        val parts = raw?.split('|')
        val f = parts?.getOrNull(0)?.takeIf { cat.unit(it) != null } ?: cat.defaultFrom
        val t = parts?.getOrNull(1)?.takeIf { cat.unit(it) != null } ?: cat.defaultTo
        return f to t
    }

    fun setLastUnits(ctx: Context, cat: UnitCategory, from: String, to: String) =
        p(ctx).edit().putString("units_${cat.id}", "$from|$to").apply()

    fun lastInput(ctx: Context, key: String): String? = p(ctx).getString("input_$key", null)
    fun setLastInput(ctx: Context, key: String, text: String) = p(ctx).edit().putString("input_$key", text).apply()

    fun lastCurrencies(ctx: Context): kotlin.Pair<String, String> {
        val home = Settings.homeCurrency(ctx)
        val f = p(ctx).getString("cur_from", null) ?: if (home == "USD") "EUR" else "USD"
        val t = p(ctx).getString("cur_to", null) ?: home
        return f to t
    }

    fun setLastCurrencies(ctx: Context, from: String, to: String) =
        p(ctx).edit().putString("cur_from", from).putString("cur_to", to).apply()

    // ---------------- JSON ----------------

    private fun pairJson(p: Pair) = JSONObject().put("k", p.kind).put("c", p.cat).put("f", p.from).put("t", p.to)

    private fun pairOf(o: JSONObject): Pair? {
        val k = o.optString("k"); val f = o.optString("f"); val t = o.optString("t")
        if (k.isBlank() || f.isBlank() || t.isBlank()) return null
        return Pair(k, o.optString("c"), f, t)
    }

    private fun readPairs(raw: String?): List<Pair> {
        if (raw == null) return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { pairOf(a.getJSONObject(it)) }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writePairs(list: List<Pair>): String {
        val a = JSONArray()
        list.forEach { a.put(pairJson(it)) }
        return a.toString()
    }
}
