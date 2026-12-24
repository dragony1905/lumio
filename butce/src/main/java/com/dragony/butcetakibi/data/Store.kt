package com.dragony.butcetakibi.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Bütün veriler telefonda, SharedPreferences içinde JSON olarak durur.
 * İnternete hiçbir şey gönderilmez, banka bağlantısı yok.
 */
object Store {
    private const val PREFS = "butce_data"
    private const val KEY_TX = "transactions"
    private const val KEY_REC = "recurring"
    private const val KEY_TOTAL_LIMIT = "budget_total"
    private const val KEY_CAT_LIMITS = "budget_categories"
    private const val KEY_NEXT_ID = "next_id"
    const val BACKUP_VERSION = 1

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- Hareketler ----------

    /** En yeni en üstte. */
    @Synchronized
    fun transactions(ctx: Context): List<Transaction> =
        readTx(ctx).sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.createdAt })

    /** [from]..[to] (ikisi de dahil) arasındakiler, en yeni en üstte. */
    @Synchronized
    fun transactions(ctx: Context, from: LocalDate, to: LocalDate): List<Transaction> =
        transactions(ctx).filter { !it.date.isBefore(from) && !it.date.isAfter(to) }

    @Synchronized
    fun transaction(ctx: Context, id: Long): Transaction? = readTx(ctx).firstOrNull { it.id == id }

    /** Yeni ise kimlik verir, varsa günceller. */
    @Synchronized
    fun upsert(ctx: Context, tx: Transaction): Transaction {
        val list = readTx(ctx).toMutableList()
        val saved = if (tx.id == 0L) tx.copy(id = newId(ctx)) else tx
        val i = list.indexOfFirst { it.id == saved.id }
        if (i >= 0) list[i] = saved else list.add(saved)
        writeTx(ctx, list)
        return saved
    }

    @Synchronized
    fun delete(ctx: Context, id: Long) {
        writeTx(ctx, readTx(ctx).filterNot { it.id == id })
    }

    /** Geri al için: silinen kaydı aynı kimlikle geri koyar. */
    @Synchronized
    fun restore(ctx: Context, tx: Transaction) {
        writeTx(ctx, readTx(ctx).filterNot { it.id == tx.id } + tx)
    }

    // ---------- Düzenli (her ay) ----------

    @Synchronized
    fun recurring(ctx: Context): List<Recurring> =
        readRec(ctx).sortedWith(compareBy({ it.type != TxType.INCOME }, { it.dayOfMonth }))

    @Synchronized
    fun recurringItem(ctx: Context, id: Long): Recurring? = readRec(ctx).firstOrNull { it.id == id }

    @Synchronized
    fun upsertRecurring(ctx: Context, r: Recurring): Recurring {
        val list = readRec(ctx).toMutableList()
        val saved = if (r.id == 0L) r.copy(id = newId(ctx)) else r
        val i = list.indexOfFirst { it.id == saved.id }
        if (i >= 0) list[i] = saved else list.add(saved)
        writeRec(ctx, list)
        return saved
    }

    /** Düzenli kaydı siler; daha önce oluşmuş hareketler kalır. */
    @Synchronized
    fun deleteRecurring(ctx: Context, id: Long) {
        writeRec(ctx, readRec(ctx).filterNot { it.id == id })
    }

    /**
     * Günü gelmiş (bugün dahil) düzenli kayıtlar için hareket oluşturur.
     * Uygulama birkaç ay açılmadıysa kaçan ayları da ekler (en fazla 24).
     * Oluşan hareketleri döndürür.
     */
    @Synchronized
    fun processRecurring(ctx: Context, today: LocalDate = LocalDate.now()): List<Transaction> {
        val recs = readRec(ctx)
        if (recs.isEmpty()) return emptyList()
        val created = ArrayList<Transaction>()
        val txs = readTx(ctx).toMutableList()
        val updated = recs.map { r ->
            if (!r.active) return@map r
            var next = r.nextDate
            var guard = 0
            while (!next.isAfter(today) && guard < 24) {
                val tx = Transaction(
                    id = newId(ctx),
                    type = r.type,
                    amount = r.amount,
                    category = r.category,
                    date = next,
                    note = r.note,
                    recurringId = r.id,
                )
                txs.add(tx)
                created.add(tx)
                next = Recurring.advance(next, r.dayOfMonth)
                guard++
            }
            if (next != r.nextDate) r.copy(nextDate = next) else r
        }
        if (created.isNotEmpty()) {
            writeTx(ctx, txs)
            writeRec(ctx, updated)
        }
        return created
    }

    // ---------- Bütçe ----------

    /** Dönem başına toplam harcama limiti; 0 = limit yok. */
    fun totalLimit(ctx: Context): Double =
        java.lang.Double.longBitsToDouble(p(ctx).getLong(KEY_TOTAL_LIMIT, java.lang.Double.doubleToRawLongBits(0.0)))

    fun setTotalLimit(ctx: Context, v: Double) {
        p(ctx).edit().putLong(KEY_TOTAL_LIMIT, java.lang.Double.doubleToRawLongBits(maxOf(0.0, v))).apply()
    }

    /** Kategori limitleri (sadece gider kategorileri, 0'dan büyük olanlar). */
    @Synchronized
    fun categoryLimits(ctx: Context): Map<Category, Double> {
        val raw = p(ctx).getString(KEY_CAT_LIMITS, null) ?: return emptyMap()
        return try {
            val o = JSONObject(raw)
            o.keys().asSequence().mapNotNull { k ->
                val c = Category.values().firstOrNull { it.name == k } ?: return@mapNotNull null
                val v = o.optDouble(k, 0.0)
                if (v > 0) c to v else null
            }.toMap()
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** [limit] 0 ise kategorinin limitini kaldırır. */
    @Synchronized
    fun setCategoryLimit(ctx: Context, category: Category, limit: Double) {
        val m = categoryLimits(ctx).toMutableMap()
        if (limit > 0) m[category] = limit else m.remove(category)
        writeLimits(ctx, m)
    }

    private fun writeLimits(ctx: Context, m: Map<Category, Double>) {
        val o = JSONObject()
        m.forEach { (c, v) -> o.put(c.name, v) }
        p(ctx).edit().putString(KEY_CAT_LIMITS, o.toString()).apply()
    }

    // ---------- Yedekleme ----------

    @Synchronized
    fun exportJson(ctx: Context): String {
        val o = JSONObject()
        o.put("app", "butce-takibi")
        o.put("version", BACKUP_VERSION)
        o.put("exportedAt", System.currentTimeMillis())
        o.put(KEY_TX, JSONArray(readTx(ctx).map { txToJson(it) }))
        o.put(KEY_REC, JSONArray(readRec(ctx).map { recToJson(it) }))
        o.put(KEY_TOTAL_LIMIT, totalLimit(ctx))
        val lim = JSONObject()
        categoryLimits(ctx).forEach { (c, v) -> lim.put(c.name, v) }
        o.put(KEY_CAT_LIMITS, lim)
        return o.toString(2)
    }

    /** Hareketleri CSV olarak verir (Excel / Sheets için). */
    @Synchronized
    fun exportCsv(ctx: Context, labelOf: (Category) -> String, typeLabel: (TxType) -> String): String {
        val sb = StringBuilder("date,type,category,amount,note\n")
        transactions(ctx).sortedBy { it.date }.forEach { t ->
            sb.append(t.date).append(',')
                .append(csv(typeLabel(t.type))).append(',')
                .append(csv(labelOf(t.category))).append(',')
                .append(java.math.BigDecimal.valueOf(t.amount).toPlainString()).append(',')
                .append(csv(t.note)).append('\n')
        }
        return sb.toString()
    }

    private fun csv(s: String): String =
        if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s

    /** Var olan verilerin yerine yedeği koyar. Dosya bozuksa hiçbir şeyi değiştirmez. */
    @Synchronized
    fun importJson(ctx: Context, text: String): Boolean = try {
        val o = JSONObject(text)
        val tArr = o.getJSONArray(KEY_TX)
        val rArr = o.optJSONArray(KEY_REC) ?: JSONArray()
        val txs = (0 until tArr.length()).map { txFromJson(tArr.getJSONObject(it)) }
        val recs = (0 until rArr.length()).map { recFromJson(rArr.getJSONObject(it)) }
        val limObj = o.optJSONObject(KEY_CAT_LIMITS) ?: JSONObject()
        val limits = limObj.keys().asSequence().mapNotNull { k ->
            val c = Category.values().firstOrNull { it.name == k } ?: return@mapNotNull null
            val v = limObj.optDouble(k, 0.0)
            if (v > 0) c to v else null
        }.toMap()
        val total = o.optDouble(KEY_TOTAL_LIMIT, 0.0)
        writeTx(ctx, txs)
        writeRec(ctx, recs)
        writeLimits(ctx, limits)
        setTotalLimit(ctx, if (total.isNaN()) 0.0 else total)
        val maxId = (txs.map { it.id } + recs.map { it.id }).maxOrNull() ?: 0L
        p(ctx).edit().putLong(KEY_NEXT_ID, maxOf(p(ctx).getLong(KEY_NEXT_ID, 1), maxId + 1)).apply()
        Settings.clearWarnedKeys(ctx)
        true
    } catch (e: Exception) {
        false
    }

    // ---------- İç işler ----------

    private fun newId(ctx: Context): Long {
        val prefs = p(ctx)
        val id = prefs.getLong(KEY_NEXT_ID, 1)
        prefs.edit().putLong(KEY_NEXT_ID, id + 1).commit()
        return id
    }

    private fun readTx(ctx: Context): List<Transaction> {
        val raw = p(ctx).getString(KEY_TX, null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { runCatching { txFromJson(a.getJSONObject(it)) }.getOrNull() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeTx(ctx: Context, list: List<Transaction>) {
        p(ctx).edit().putString(KEY_TX, JSONArray(list.map { txToJson(it) }).toString()).commit()
    }

    private fun readRec(ctx: Context): List<Recurring> {
        val raw = p(ctx).getString(KEY_REC, null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { runCatching { recFromJson(a.getJSONObject(it)) }.getOrNull() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeRec(ctx: Context, list: List<Recurring>) {
        p(ctx).edit().putString(KEY_REC, JSONArray(list.map { recToJson(it) }).toString()).commit()
    }

    private fun txToJson(t: Transaction) = JSONObject().apply {
        put("id", t.id)
        put("type", t.type.name)
        put("amount", t.amount)
        put("category", t.category.name)
        put("date", t.date.toEpochDay())
        put("note", t.note)
        put("recurringId", t.recurringId)
        put("createdAt", t.createdAt)
    }

    private fun txFromJson(o: JSONObject): Transaction {
        val type = TxType.of(o.optString("type"))
        val cat = Category.of(o.optString("category")).let {
            if (it.type == type) it else Category.defaultFor(type)
        }
        return Transaction(
            id = o.getLong("id"),
            type = type,
            amount = o.getDouble("amount"),
            category = cat,
            date = LocalDate.ofEpochDay(o.getLong("date")),
            note = o.optString("note", ""),
            recurringId = o.optLong("recurringId", 0L),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun recToJson(r: Recurring) = JSONObject().apply {
        put("id", r.id)
        put("type", r.type.name)
        put("amount", r.amount)
        put("category", r.category.name)
        put("dayOfMonth", r.dayOfMonth)
        put("note", r.note)
        put("nextDate", r.nextDate.toEpochDay())
        put("active", r.active)
    }

    private fun recFromJson(o: JSONObject): Recurring {
        val type = TxType.of(o.optString("type"))
        val next = LocalDate.ofEpochDay(o.getLong("nextDate"))
        return Recurring(
            id = o.getLong("id"),
            type = type,
            amount = o.getDouble("amount"),
            category = Category.of(o.optString("category")).let {
                if (it.type == type) it else Category.defaultFor(type)
            },
            dayOfMonth = o.optInt("dayOfMonth", next.dayOfMonth).coerceIn(1, 31),
            note = o.optString("note", ""),
            nextDate = next,
            active = o.optBoolean("active", true),
        )
    }
}
