package com.dragony.sutakibi.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArraySet

/** One logged drink. */
data class SuEntry(val id: Long, val time: Long, val ml: Int) {
    fun date(): LocalDate = Instant.ofEpochMilli(time).atZone(ZoneId.systemDefault()).toLocalDate()
}

/** A day's total and the goal that was set that day. */
data class SuDay(val total: Int, val goal: Int) {
    val reached: Boolean get() = goal > 0 && total >= goal
}

/**
 * Everything stays on the phone in one SharedPreferences file ("su_data"):
 * the drinks of the last few days, and a small total per day kept for the history and the streak.
 * Days roll over at local midnight because every drink is filed under its local date.
 */
object SuStore {
    private const val PREFS = "su_data"
    private const val KEEP_ENTRY_DAYS = 10L
    private const val KEEP_DAYS = 800

    fun interface Listener {
        fun onWaterChanged()
    }

    private val listeners = CopyOnWriteArraySet<Listener>()
    private val main = Handler(Looper.getMainLooper())

    private var loaded = false
    private val entries = mutableListOf<SuEntry>()
    private val days = sortedMapOf<String, SuDay>()

    fun addListener(l: Listener) = listeners.add(l)
    fun removeListener(l: Listener) = listeners.remove(l)

    private fun notifyListeners() {
        val run = Runnable { listeners.forEach { it.onWaterChanged() } }
        if (Looper.myLooper() == Looper.getMainLooper()) run.run() else main.post(run)
    }

    fun today(): LocalDate = LocalDate.now()

    @Synchronized
    private fun ensure(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        try {
            val arr = JSONArray(p.getString("entries", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val ml = o.optInt("ml", 0)
                if (ml > 0) entries += SuEntry(o.optLong("id"), o.optLong("t"), ml)
            }
        } catch (e: Exception) {
            entries.clear()
        }
        try {
            val obj = JSONObject(p.getString("days", "{}") ?: "{}")
            obj.keys().forEach { k ->
                val o = obj.optJSONObject(k) ?: return@forEach
                days[k] = SuDay(o.optInt("t", 0), o.optInt("g", 0))
            }
        } catch (e: Exception) {
            days.clear()
        }
    }

    @Synchronized
    private fun save(ctx: Context) {
        val arr = JSONArray()
        entries.forEach { e -> arr.put(JSONObject().put("id", e.id).put("t", e.time).put("ml", e.ml)) }
        val obj = JSONObject()
        days.forEach { (k, d) -> obj.put(k, JSONObject().put("t", d.total).put("g", d.goal)) }
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("entries", arr.toString())
            .putString("days", obj.toString())
            .apply()
    }

    /** Recomputes one day's total from its drinks; keeps the goal that day already had. */
    private fun refreshDay(ctx: Context, date: LocalDate) {
        val key = date.toString()
        val total = entries.filter { it.date() == date }.sumOf { it.ml }
        if (total <= 0) {
            days.remove(key)
            return
        }
        val goal = if (date == today()) SuSettings.goal(ctx) else (days[key]?.goal ?: SuSettings.goal(ctx))
        days[key] = SuDay(total, goal)
    }

    private fun prune() {
        val cutoff = today().minusDays(KEEP_ENTRY_DAYS)
        entries.removeAll { it.date().isBefore(cutoff) }
        while (days.size > KEEP_DAYS) days.remove(days.firstKey())
    }

    fun add(ctx: Context, ml: Int): SuEntry {
        val entry = synchronized(this) {
            ensure(ctx)
            val now = System.currentTimeMillis()
            val id = maxOf(now, (entries.maxOfOrNull { it.id } ?: 0L) + 1)
            val e = SuEntry(id, now, ml.coerceIn(1, SuSettings.GLASS_MAX))
            entries += e
            prune()
            refreshDay(ctx, e.date())
            save(ctx)
            e
        }
        notifyListeners()
        return entry
    }

    fun remove(ctx: Context, id: Long): SuEntry? {
        val removed = synchronized(this) {
            ensure(ctx)
            val r = entries.firstOrNull { it.id == id }
            if (r != null) {
                entries.remove(r)
                refreshDay(ctx, r.date())
                save(ctx)
            }
            r
        }
        if (removed != null) notifyListeners()
        return removed
    }

    /** Removes today's most recent drink. */
    fun undoLast(ctx: Context): SuEntry? {
        val last = synchronized(this) {
            ensure(ctx)
            val t = today()
            entries.filter { it.date() == t }.maxByOrNull { it.time }
        } ?: return null
        return remove(ctx, last.id)
    }

    /** Newest first. */
    @Synchronized
    fun entriesOn(ctx: Context, date: LocalDate): List<SuEntry> {
        ensure(ctx)
        return entries.filter { it.date() == date }.sortedByDescending { it.time }
    }

    @Synchronized
    fun totalOn(ctx: Context, date: LocalDate): Int {
        ensure(ctx)
        return days[date.toString()]?.total ?: 0
    }

    @Synchronized
    fun lastEntryTime(ctx: Context): Long? {
        ensure(ctx)
        return entries.maxOfOrNull { it.time }
    }

    /** The last [n] days, oldest first, ending today. Today's goal is the current one. */
    @Synchronized
    fun lastDays(ctx: Context, n: Int): List<Pair<LocalDate, SuDay>> {
        ensure(ctx)
        val t = today()
        val goalNow = SuSettings.goal(ctx)
        return (n - 1 downTo 0).map { back ->
            val d = t.minusDays(back.toLong())
            val day = days[d.toString()]
            val goal = if (back == 0) goalNow else (day?.goal ?: goalNow)
            d to SuDay(day?.total ?: 0, goal)
        }
    }

    /** Days in a row the goal was reached. Today counts once reached, but doesn't break the streak before. */
    @Synchronized
    fun streak(ctx: Context): Int {
        ensure(ctx)
        val t = today()
        var count = 0
        if ((days[t.toString()]?.total ?: 0) >= SuSettings.goal(ctx)) count++
        var d = t.minusDays(1)
        while (true) {
            val day = days[d.toString()] ?: break
            if (!day.reached) break
            count++
            d = d.minusDays(1)
        }
        return count
    }

    @Synchronized
    fun bestStreak(ctx: Context): Int {
        ensure(ctx)
        val t = today()
        val goalNow = SuSettings.goal(ctx)
        var best = 0
        var run = 0
        var prev: LocalDate? = null
        for ((k, day) in days) {
            val d = try { LocalDate.parse(k) } catch (e: Exception) { continue }
            val reached = if (d == t) day.total >= goalNow else day.reached
            run = if (reached && prev != null && prev.plusDays(1) == d) run + 1 else if (reached) 1 else 0
            if (!reached) run = 0
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /** Call after the goal changes so today's record uses the new goal. */
    fun goalChanged(ctx: Context) {
        synchronized(this) {
            ensure(ctx)
            val key = today().toString()
            val day = days[key]
            if (day != null) {
                days[key] = SuDay(day.total, SuSettings.goal(ctx))
                save(ctx)
            }
        }
        notifyListeners()
    }

    /** Lets open screens redraw after a setting such as the unit changed. */
    fun touch() = notifyListeners()
}
