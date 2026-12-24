package com.dragony.faturatakibi.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Bütün veriler telefonda, SharedPreferences içinde JSON olarak durur.
 * İnternete hiçbir şey gönderilmez.
 */
object Store {
    private const val PREFS = "fatura_data"
    private const val KEY_BILLS = "bills"
    private const val KEY_PAYMENTS = "payments"
    private const val KEY_NEXT_ID = "next_id"
    const val BACKUP_VERSION = 1

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- Faturalar ----------

    @Synchronized
    fun bills(ctx: Context): List<Bill> = readBills(ctx)

    /** Aktif olanlar, sıradaki ödeme gününe göre sıralı. */
    @Synchronized
    fun activeBills(ctx: Context): List<Bill> =
        readBills(ctx).filter { it.active }.sortedWith(compareBy({ it.nextDue }, { it.name.lowercase() }))

    @Synchronized
    fun bill(ctx: Context, id: Long): Bill? = readBills(ctx).firstOrNull { it.id == id }

    /** Yeni ise kimlik verir, varsa günceller. Kaydedilen faturayı döndürür. */
    @Synchronized
    fun upsert(ctx: Context, bill: Bill): Bill {
        val list = readBills(ctx).toMutableList()
        val saved = if (bill.id == 0L) bill.copy(id = newId(ctx)) else bill
        val i = list.indexOfFirst { it.id == saved.id }
        if (i >= 0) list[i] = saved else list.add(saved)
        writeBills(ctx, list)
        return saved
    }

    @Synchronized
    fun delete(ctx: Context, id: Long) {
        writeBills(ctx, readBills(ctx).filterNot { it.id == id })
    }

    // ---------- Ödemeler ----------

    /** En yeni en üstte. */
    @Synchronized
    fun payments(ctx: Context): List<Payment> =
        readPayments(ctx).sortedWith(compareByDescending<Payment> { it.paidOn }.thenByDescending { it.id })

    /**
     * Faturayı ödendi olarak işaretler: ödeme kaydı ekler ve sıradaki ödeme gününü ileri alır.
     * Tek seferlik ödemeler arşive kalkar.
     */
    @Synchronized
    fun markPaid(
        ctx: Context,
        billId: Long,
        amount: Double? = null,
        paidOn: LocalDate = LocalDate.now(),
        auto: Boolean = false,
    ): Payment? {
        val bill = bill(ctx, billId) ?: return null
        if (!bill.active) return null
        val payment = Payment(
            id = newId(ctx),
            billId = bill.id,
            billName = bill.name,
            category = bill.category,
            amount = amount ?: bill.amount,
            paidOn = paidOn,
            dueDate = bill.nextDue,
            auto = auto,
        )
        writePayments(ctx, readPayments(ctx) + payment)
        val updated = if (bill.period == Period.ONCE) {
            bill.copy(active = false)
        } else {
            bill.copy(nextDue = bill.period.advance(bill.nextDue, bill.dayOfMonth))
        }
        upsert(ctx, updated)
        return payment
    }

    /** Ödemeyi siler ve faturanın ödeme gününü eski haline getirir. */
    @Synchronized
    fun undoPayment(ctx: Context, paymentId: Long) {
        val payments = readPayments(ctx)
        val pay = payments.firstOrNull { it.id == paymentId } ?: return
        writePayments(ctx, payments.filterNot { it.id == paymentId })
        val bill = bill(ctx, pay.billId) ?: return
        // Sadece bu ödeme faturayı en son ilerlettiyse geri al
        val expected = if (bill.period == Period.ONCE) bill.nextDue
        else bill.period.advance(pay.dueDate, bill.dayOfMonth)
        if (bill.nextDue == expected || !bill.active) {
            upsert(ctx, bill.copy(nextDue = pay.dueDate, active = true))
        }
    }

    /** Sadece kaydı siler, faturaya dokunmaz. */
    @Synchronized
    fun deletePayment(ctx: Context, paymentId: Long) {
        writePayments(ctx, readPayments(ctx).filterNot { it.id == paymentId })
    }

    // ---------- Yedekleme ----------

    @Synchronized
    fun exportJson(ctx: Context): String {
        val o = JSONObject()
        o.put("app", "fatura-takibi")
        o.put("version", BACKUP_VERSION)
        o.put("exportedAt", System.currentTimeMillis())
        o.put(KEY_BILLS, JSONArray(readBills(ctx).map { billToJson(it) }))
        o.put(KEY_PAYMENTS, JSONArray(readPayments(ctx).map { paymentToJson(it) }))
        return o.toString(2)
    }

    /** Var olan verilerin yerine yedeği koyar. Dosya bozuksa hiçbir şeyi değiştirmez. */
    @Synchronized
    fun importJson(ctx: Context, text: String): Boolean = try {
        val o = JSONObject(text)
        val b = o.getJSONArray(KEY_BILLS)
        val pArr = o.optJSONArray(KEY_PAYMENTS) ?: JSONArray()
        val bills = (0 until b.length()).map { billFromJson(b.getJSONObject(it)) }
        val pays = (0 until pArr.length()).map { paymentFromJson(pArr.getJSONObject(it)) }
        writeBills(ctx, bills)
        writePayments(ctx, pays)
        val maxId = (bills.map { it.id } + pays.map { it.id }).maxOrNull() ?: 0L
        p(ctx).edit().putLong(KEY_NEXT_ID, maxOf(p(ctx).getLong(KEY_NEXT_ID, 1), maxId + 1)).apply()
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

    private fun readBills(ctx: Context): List<Bill> {
        val raw = p(ctx).getString(KEY_BILLS, null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { runCatching { billFromJson(a.getJSONObject(it)) }.getOrNull() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writeBills(ctx: Context, list: List<Bill>) {
        p(ctx).edit().putString(KEY_BILLS, JSONArray(list.map { billToJson(it) }).toString()).commit()
    }

    private fun readPayments(ctx: Context): List<Payment> {
        val raw = p(ctx).getString(KEY_PAYMENTS, null) ?: return emptyList()
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).mapNotNull { runCatching { paymentFromJson(a.getJSONObject(it)) }.getOrNull() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun writePayments(ctx: Context, list: List<Payment>) {
        p(ctx).edit().putString(KEY_PAYMENTS, JSONArray(list.map { paymentToJson(it) }).toString()).commit()
    }

    private fun billToJson(b: Bill) = JSONObject().apply {
        put("id", b.id)
        put("name", b.name)
        put("amount", b.amount)
        put("category", b.category.name)
        put("period", b.period.name)
        put("nextDue", b.nextDue.toEpochDay())
        put("dayOfMonth", b.dayOfMonth)
        put("remindDays", b.remindDays)
        put("autopay", b.autopay)
        put("note", b.note)
        put("active", b.active)
        put("createdAt", b.createdAt)
    }

    private fun billFromJson(o: JSONObject): Bill {
        val due = LocalDate.ofEpochDay(o.getLong("nextDue"))
        return Bill(
            id = o.getLong("id"),
            name = o.getString("name"),
            amount = o.getDouble("amount"),
            category = Category.of(o.optString("category")),
            period = Period.of(o.optString("period")),
            nextDue = due,
            dayOfMonth = o.optInt("dayOfMonth", due.dayOfMonth),
            remindDays = o.optInt("remindDays", 2),
            autopay = o.optBoolean("autopay", false),
            note = o.optString("note", ""),
            active = o.optBoolean("active", true),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        )
    }

    private fun paymentToJson(p: Payment) = JSONObject().apply {
        put("id", p.id)
        put("billId", p.billId)
        put("billName", p.billName)
        put("category", p.category.name)
        put("amount", p.amount)
        put("paidOn", p.paidOn.toEpochDay())
        put("dueDate", p.dueDate.toEpochDay())
        put("auto", p.auto)
    }

    private fun paymentFromJson(o: JSONObject) = Payment(
        id = o.getLong("id"),
        billId = o.getLong("billId"),
        billName = o.optString("billName"),
        category = Category.of(o.optString("category")),
        amount = o.getDouble("amount"),
        paidOn = LocalDate.ofEpochDay(o.getLong("paidOn")),
        dueDate = LocalDate.ofEpochDay(o.getLong("dueDate")),
        auto = o.optBoolean("auto", false),
    )
}
