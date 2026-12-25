package com.dragony.birimcevirici.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Döviz kurları. Anahtar gerektirmeyen ücretsiz kaynaklardan indirilir, telefonda saklanır;
 * internet yoksa son indirilen kurlar kullanılır. Kurlar 1 USD karşılığı olarak tutulur.
 *
 * Kaynaklar (sırayla denenir):
 *  1) open.er-api.com (ExchangeRate-API açık uç noktası, günlük)
 *  2) Frankfurter (Avrupa Merkez Bankası kurları, iş günlerinde)
 *  3) fawazahmed0/currency-api (jsDelivr)
 */
object Rates {

    class Snapshot(
        /** Kod → 1 USD kaç birim. */
        val perUsd: Map<String, Double>,
        /** İndirildiği an (ms). */
        val fetchedAt: Long,
        /** Kaynağın kendi güncelleme zamanı (ms), bilinmiyorsa 0. */
        val sourceTime: Long,
        val source: String,
    ) {
        val isEmpty get() = perUsd.isEmpty()

        /** [amount] [from] → [to]; kurlardan biri yoksa null. */
        fun convert(amount: Double, from: String, to: String): Double? {
            if (from == to) return amount
            val f = perUsd[from] ?: return null
            val t = perUsd[to] ?: return null
            if (f == 0.0) return null
            return amount / f * t
        }
    }

    sealed class Result {
        class Ok(val snapshot: Snapshot) : Result()
        class Failed(val reason: String) : Result()
    }

    private const val PREFS = "birim_rates"
    private const val KEY = "snapshot"
    /** Bu süreden eski kurlar açılışta kendiliğinden yenilenir. */
    const val STALE_MS = 12L * 60 * 60 * 1000

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var cached: Snapshot? = null
    @Volatile var loading = false
        private set

    fun current(ctx: Context): Snapshot {
        cached?.let { return it }
        val s = load(ctx)
        cached = s
        return s
    }

    fun isStale(ctx: Context): Boolean {
        val s = current(ctx)
        return s.isEmpty || System.currentTimeMillis() - s.fetchedAt > STALE_MS
    }

    /** Kurları arka planda indirir; sonuç ana iş parçacığında [done]'a gelir. */
    fun refresh(ctx: Context, done: (Result) -> Unit) {
        val app = ctx.applicationContext
        if (loading) return
        loading = true
        io.execute {
            val result = fetchAny()
            if (result is Result.Ok) {
                save(app, result.snapshot)
                cached = result.snapshot
            }
            main.post {
                loading = false
                done(result)
            }
        }
    }

    // ---------------- İndirme ----------------

    private fun fetchAny(): Result {
        var last = "network"
        for (f in listOf(::erApi, ::frankfurter, ::fawaz)) {
            try {
                val s = f()
                if (s != null && s.perUsd.size >= 10) return Result.Ok(s)
            } catch (e: Exception) {
                last = e.javaClass.simpleName
            }
        }
        return Result.Failed(last)
    }

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.instanceFollowRedirects = true
        c.setRequestProperty("Accept", "application/json")
        c.setRequestProperty("User-Agent", "BirimCevirici-Android")
        try {
            val code = c.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    private fun erApi(): Snapshot? {
        val o = JSONObject(get("https://open.er-api.com/v6/latest/USD"))
        if (o.optString("result") != "success") return null
        val rates = o.getJSONObject("rates")
        val map = HashMap<String, Double>()
        rates.keys().forEach { k -> map[k.uppercase()] = rates.getDouble(k) }
        map["USD"] = 1.0
        val t = o.optLong("time_last_update_unix", 0L) * 1000L
        return Snapshot(map, System.currentTimeMillis(), t, "ExchangeRate-API")
    }

    private fun frankfurter(): Snapshot? {
        val o = JSONObject(get("https://api.frankfurter.app/latest?from=USD"))
        val rates = o.getJSONObject("rates")
        val map = HashMap<String, Double>()
        rates.keys().forEach { k -> map[k.uppercase()] = rates.getDouble(k) }
        map["USD"] = 1.0
        val t = parseDate(o.optString("date"))
        return Snapshot(map, System.currentTimeMillis(), t, "Frankfurter (ECB)")
    }

    private fun fawaz(): Snapshot? {
        val o = JSONObject(get("https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@latest/v1/currencies/usd.json"))
        val rates = o.getJSONObject("usd")
        val map = HashMap<String, Double>()
        val known = Currencies.ALL.map { it.code }.toSet()
        rates.keys().forEach { k ->
            val code = k.uppercase()
            if (code in known) map[code] = rates.getDouble(k)
        }
        map["USD"] = 1.0
        val t = parseDate(o.optString("date"))
        return Snapshot(map, System.currentTimeMillis(), t, "currency-api")
    }

    private fun parseDate(s: String?): Long = try {
        if (s.isNullOrBlank()) 0L
        else java.time.LocalDate.parse(s).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
    } catch (e: Exception) {
        0L
    }

    // ---------------- Saklama ----------------

    private fun save(ctx: Context, s: Snapshot) {
        val r = JSONObject()
        s.perUsd.forEach { (k, v) -> r.put(k, v) }
        val o = JSONObject()
            .put("rates", r)
            .put("fetched", s.fetchedAt)
            .put("time", s.sourceTime)
            .put("source", s.source)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, o.toString()).apply()
    }

    private fun load(ctx: Context): Snapshot {
        val raw = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return Snapshot(emptyMap(), 0L, 0L, "")
        return try {
            val o = JSONObject(raw)
            val r = o.getJSONObject("rates")
            val map = HashMap<String, Double>()
            r.keys().forEach { k -> map[k] = r.getDouble(k) }
            Snapshot(map, o.optLong("fetched"), o.optLong("time"), o.optString("source"))
        } catch (e: Exception) {
            Snapshot(emptyMap(), 0L, 0L, "")
        }
    }
}
