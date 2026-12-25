package com.dragony.onemligunler.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** All important days, kept as one JSON array in SharedPreferences (on the phone only). */
object GunStore {

    private const val K_EVENTS = "events"
    private const val K_NEXT_ID = "next_id"
    private const val BACKUP_FORMAT = "onemli-gunler"

    @Volatile
    private var cache: List<GunEvent>? = null

    private fun prefs(ctx: Context) = GunPrefs.prefs(ctx)

    @Synchronized
    fun all(ctx: Context): List<GunEvent> {
        cache?.let { return it }
        val raw = prefs(ctx).getString(K_EVENTS, null)
        val list = try {
            if (raw.isNullOrBlank()) emptyList() else fromJson(JSONArray(raw))
        } catch (e: Exception) {
            emptyList()
        }
        cache = list
        return list
    }

    fun get(ctx: Context, id: Long): GunEvent? = all(ctx).firstOrNull { it.id == id }

    @Synchronized
    fun newId(ctx: Context): Long {
        val p = prefs(ctx)
        val id = maxOf(p.getLong(K_NEXT_ID, 1L), (all(ctx).maxOfOrNull { it.id } ?: 0L) + 1)
        p.edit().putLong(K_NEXT_ID, id + 1).apply()
        return id
    }

    /** Adds or replaces (same id). */
    @Synchronized
    fun save(ctx: Context, e: GunEvent) {
        val list = all(ctx).filter { it.id != e.id } + e
        write(ctx, list)
    }

    @Synchronized
    fun delete(ctx: Context, id: Long) = write(ctx, all(ctx).filter { it.id != id })

    @Synchronized
    fun clearAll(ctx: Context) = write(ctx, emptyList())

    @Synchronized
    private fun write(ctx: Context, list: List<GunEvent>) {
        cache = list
        prefs(ctx).edit().putString(K_EVENTS, toJson(list).toString()).apply()
    }

    /* ---------------- Backup ---------------- */

    /** A backup file's text (pretty JSON with a small header). */
    fun exportJson(ctx: Context): String = JSONObject().apply {
        put("format", BACKUP_FORMAT)
        put("version", 1)
        put("exportedAt", System.currentTimeMillis())
        put("events", toJson(all(ctx)))
    }.toString(2)

    /**
     * Reads a backup and adds its days, skipping ones already here (same title and date).
     * Returns how many were added, or -1 when the text is not a backup of this app.
     */
    @Synchronized
    fun importJson(ctx: Context, text: String): Int {
        val arr = try {
            val trimmed = text.trim()
            if (trimmed.startsWith("[")) JSONArray(trimmed)
            else JSONObject(trimmed).optJSONArray("events") ?: return -1
        } catch (e: Exception) {
            return -1
        }
        val incoming = fromJson(arr)
        if (incoming.isEmpty() && arr.length() > 0) return -1
        val current = all(ctx).toMutableList()
        var added = 0
        for (e in incoming) {
            val dup = current.any {
                it.title.equals(e.title, true) && it.day == e.day && it.month == e.month &&
                    it.year == e.year && it.rule == e.rule
            }
            if (dup) continue
            current += e.copy(id = newId(ctx))
            added++
        }
        write(ctx, current)
        return added
    }

    /* ---------------- JSON ---------------- */

    private fun toJson(list: List<GunEvent>): JSONArray = JSONArray().apply {
        list.forEach { e ->
            put(JSONObject().apply {
                put("id", e.id)
                put("title", e.title)
                put("kind", e.kind.id)
                put("day", e.day)
                put("month", e.month)
                put("year", e.year)
                put("yearly", e.yearly)
                e.rule?.let { put("rule", it.encode()) }
                put("reminders", JSONArray(e.reminders))
                put("note", e.note)
                put("createdAt", e.createdAt)
            })
        }
    }

    private fun fromJson(arr: JSONArray): List<GunEvent> {
        val out = ArrayList<GunEvent>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            val month = o.optInt("month", 0)
            val day = o.optInt("day", 0)
            val year = o.optInt("year", 0).coerceAtLeast(0)
            val yearly = o.optBoolean("yearly", true)
            val rule = GunRule.decode(o.optString("rule", ""))
            if (title.isEmpty()) continue
            if (rule == null && !GunDates.isValid(day, month, year)) continue
            if (!yearly && year <= 0) continue
            val rem = o.optJSONArray("reminders")
            val reminders = if (rem == null) GunEvent.DEFAULT_REMINDERS else
                (0 until rem.length()).map { rem.optInt(it, -1) }.filter { it in 0..365 }.distinct().sorted()
            out += GunEvent(
                id = o.optLong("id", (i + 1).toLong()),
                title = title,
                kind = GunKind.of(o.optString("kind")),
                day = if (rule != null) 1 else day,
                month = rule?.month ?: month,
                year = year,
                yearly = yearly || rule != null,
                rule = rule,
                reminders = reminders,
                note = o.optString("note", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            )
        }
        return out
    }
}
