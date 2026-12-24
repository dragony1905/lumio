package com.dragony.ilachatirlatici.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** Tüm veriler telefonda kalır. İnternet izni yok. */
object Store {
    private const val PREFS = "ilac_data"
    private const val KEY_MEDS = "meds"
    private const val KEY_RECORDS = "records"
    private const val KEY_NEXT_ID = "next_id"
    private const val KEEP_DAYS = 120L

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---------- İlaçlar ----------

    @Synchronized
    fun meds(ctx: Context): MutableList<Medication> {
        val raw = prefs(ctx).getString(KEY_MEDS, null) ?: return mutableListOf()
        val arr = try { JSONArray(raw) } catch (e: Exception) { return mutableListOf() }
        val out = mutableListOf<Medication>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val t = o.optJSONArray("times") ?: JSONArray()
            val times = MutableList(t.length()) { t.getInt(it) }
            out += Medication(
                id = o.getInt("id"),
                name = o.optString("name"),
                dose = o.optString("dose"),
                note = o.optString("note"),
                times = times,
                days = o.optInt("days", Medication.ALL_DAYS),
                color = o.optInt("color", 0),
                active = o.optBoolean("active", true),
                stock = o.optInt("stock", -1),
                type = o.optString("type", "pill").ifBlank { "pill" },
            )
        }
        return out
    }

    fun med(ctx: Context, id: Int): Medication? = meds(ctx).firstOrNull { it.id == id }

    @Synchronized
    private fun saveMeds(ctx: Context, list: List<Medication>) {
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("name", m.name)
                put("dose", m.dose)
                put("note", m.note)
                put("times", JSONArray(m.times.sorted()))
                put("days", m.days)
                put("color", m.color)
                put("active", m.active)
                put("stock", m.stock)
                put("type", m.type)
            })
        }
        prefs(ctx).edit().putString(KEY_MEDS, arr.toString()).apply()
    }

    @Synchronized
    fun newId(ctx: Context): Int {
        val p = prefs(ctx)
        val id = p.getInt(KEY_NEXT_ID, 1)
        p.edit().putInt(KEY_NEXT_ID, id + 1).apply()
        return id
    }

    @Synchronized
    fun upsertMed(ctx: Context, med: Medication) {
        val list = meds(ctx)
        val i = list.indexOfFirst { it.id == med.id }
        if (i >= 0) list[i] = med else list += med
        saveMeds(ctx, list)
    }

    @Synchronized
    fun deleteMed(ctx: Context, id: Int) {
        saveMeds(ctx, meds(ctx).filter { it.id != id })
    }

    // ---------- Doz kayıtları ----------

    @Synchronized
    fun records(ctx: Context): MutableList<DoseRecord> {
        val raw = prefs(ctx).getString(KEY_RECORDS, null) ?: return mutableListOf()
        val arr = try { JSONArray(raw) } catch (e: Exception) { return mutableListOf() }
        val out = mutableListOf<DoseRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val status = try {
                DoseStatus.valueOf(o.optString("status"))
            } catch (e: Exception) { continue }
            out += DoseRecord(
                medId = o.getInt("medId"),
                medName = o.optString("medName"),
                dose = o.optString("dose"),
                scheduledAt = o.getLong("at"),
                status = status,
                actedAt = o.optLong("acted", 0L),
            )
        }
        return out
    }

    fun record(ctx: Context, medId: Int, at: Long): DoseRecord? =
        records(ctx).firstOrNull { it.medId == medId && it.scheduledAt == at }

    @Synchronized
    private fun saveRecords(ctx: Context, list: List<DoseRecord>) {
        val cutoff = System.currentTimeMillis() - KEEP_DAYS * 24L * 60 * 60 * 1000
        val arr = JSONArray()
        list.filter { it.scheduledAt >= cutoff }
            .sortedBy { it.scheduledAt }
            .forEach { r ->
                arr.put(JSONObject().apply {
                    put("medId", r.medId)
                    put("medName", r.medName)
                    put("dose", r.dose)
                    put("at", r.scheduledAt)
                    put("status", r.status.name)
                    put("acted", r.actedAt)
                })
            }
        prefs(ctx).edit().putString(KEY_RECORDS, arr.toString()).apply()
    }

    /** Kaydı ekler ya da günceller. Önceki durumu döndürür (yoksa null). */
    @Synchronized
    fun setRecord(ctx: Context, record: DoseRecord): DoseStatus? {
        val list = records(ctx)
        val i = list.indexOfFirst { it.key == record.key }
        val previous = if (i >= 0) list[i].status else null
        if (i >= 0) list[i] = record else list += record
        saveRecords(ctx, list)
        return previous
    }

    /** Kaydı siler. Silinen durumu döndürür (yoksa null). */
    @Synchronized
    fun clearRecord(ctx: Context, medId: Int, at: Long): DoseStatus? {
        val list = records(ctx)
        val i = list.indexOfFirst { it.medId == medId && it.scheduledAt == at }
        if (i < 0) return null
        val previous = list[i].status
        list.removeAt(i)
        saveRecords(ctx, list)
        return previous
    }
}
