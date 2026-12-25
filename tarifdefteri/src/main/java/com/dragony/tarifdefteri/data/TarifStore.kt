package com.dragony.tarifdefteri.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * All recipes, kept as one JSON file in the app's private storage (filesDir/tarif_recipes.json),
 * on the phone only. Photos live in [TarifPhotos]. Listeners are told on the main thread.
 */
object TarifStore {

    fun interface Listener {
        fun onRecipesChanged()
    }

    private const val FILE = "tarif_recipes.json"
    const val BACKUP_FORMAT = "tarif-defteri"
    private const val BACKUP_VERSION = 1

    @Volatile
    private var cache: List<TarifRecipe>? = null
    private val listeners = mutableSetOf<Listener>()
    private val main = Handler(Looper.getMainLooper())

    fun addListener(l: Listener) { synchronized(listeners) { listeners += l } }
    fun removeListener(l: Listener) { synchronized(listeners) { listeners -= l } }

    private fun notifyChanged() {
        val copy = synchronized(listeners) { listeners.toList() }
        main.post { copy.forEach { it.onRecipesChanged() } }
    }

    private fun file(ctx: Context) = File(ctx.filesDir, FILE)

    /** Every recipe, newest change first. Seeds the ready-made recipes on the very first call. */
    @Synchronized
    fun all(ctx: Context): List<TarifRecipe> {
        cache?.let { return it }
        val f = file(ctx)
        val list = if (!f.isFile) {
            if (!TarifPrefs.seeded(ctx)) {
                TarifPrefs.setSeeded(ctx)
                val seeds = TarifSamples.all(ctx)
                writeFile(ctx, seeds)
                seeds
            } else emptyList()
        } else try {
            fromJsonArray(JSONArray(f.readText(Charsets.UTF_8)))
        } catch (e: Exception) {
            emptyList()
        }
        TarifPrefs.setSeeded(ctx)
        cache = sorted(list)
        return cache!!
    }

    fun get(ctx: Context, id: String): TarifRecipe? = all(ctx).firstOrNull { it.id == id }

    fun newId(): String = "r_" + UUID.randomUUID().toString().replace("-", "").take(12)

    /** Adds or replaces (same id). Sets updatedAt. Deletes the old photo file if it changed. */
    @Synchronized
    fun save(ctx: Context, r: TarifRecipe) {
        val old = get(ctx, r.id)
        if (old != null && old.photo.isNotBlank() && old.photo != r.photo) TarifPhotos.delete(ctx, old.photo)
        val now = System.currentTimeMillis()
        val saved = r.copy(updatedAt = now, createdAt = old?.createdAt ?: r.createdAt)
        write(ctx, all(ctx).filter { it.id != r.id } + saved)
    }

    @Synchronized
    fun delete(ctx: Context, id: String) {
        get(ctx, id)?.let { if (it.photo.isNotBlank()) TarifPhotos.delete(ctx, it.photo) }
        write(ctx, all(ctx).filter { it.id != id })
    }

    /** Favorite and "cooked" marks don't move a recipe to the top (updatedAt stays). */
    @Synchronized
    fun setFavorite(ctx: Context, id: String, favorite: Boolean) {
        write(ctx, all(ctx).map { if (it.id == id) it.copy(favorite = favorite) else it })
    }

    @Synchronized
    fun markCooked(ctx: Context, id: String) {
        val now = System.currentTimeMillis()
        write(ctx, all(ctx).map { if (it.id == id) it.copy(lastCookedAt = now) else it })
    }

    @Synchronized
    fun clearAll(ctx: Context) {
        TarifPhotos.deleteAll(ctx)
        write(ctx, emptyList())
    }

    /** Adds the ready-made recipes that are not in the book (by id). Returns how many were added. */
    @Synchronized
    fun restoreSamples(ctx: Context): Int {
        val have = all(ctx).map { it.id }.toSet()
        val add = TarifSamples.all(ctx).filter { it.id !in have }
        if (add.isNotEmpty()) write(ctx, all(ctx) + add)
        return add.size
    }

    /** Recipes whose title, ingredients, notes or category name contain every word of [query]. */
    fun search(list: List<TarifRecipe>, query: String, categoryLabel: (TarifRecipe) -> String = { "" }): List<TarifRecipe> {
        val words = TarifIngredients.fold(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return list
        return list.filter { r ->
            val hay = TarifIngredients.fold(
                r.title + " " + r.ingredients.joinToString(" ") + " " + r.notes + " " + categoryLabel(r)
            )
            words.all { hay.contains(it) }
        }
    }

    fun sorted(list: List<TarifRecipe>): List<TarifRecipe> = list.sortedByDescending { it.updatedAt }

    @Synchronized
    private fun write(ctx: Context, list: List<TarifRecipe>) {
        cache = sorted(list)
        writeFile(ctx, list)
        notifyChanged()
    }

    private fun writeFile(ctx: Context, list: List<TarifRecipe>) {
        val f = file(ctx)
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeText(toJsonArray(list).toString(), Charsets.UTF_8)
        if (!tmp.renameTo(f)) {
            f.writeText(tmp.readText(Charsets.UTF_8), Charsets.UTF_8)
            tmp.delete()
        }
    }

    /* ---------------- Backup ---------------- */

    /** A backup with every recipe and its photo (base64). Call off the main thread. */
    fun exportJson(ctx: Context, withPhotos: Boolean = true): String {
        val arr = JSONArray()
        all(ctx).forEach { r ->
            val o = toJson(r)
            if (withPhotos && r.photo.isNotBlank()) TarifPhotos.toBase64(ctx, r.photo)?.let { o.put("photoData", it) }
            o.remove("photo")
            arr.put(o)
        }
        return JSONObject()
            .put("format", BACKUP_FORMAT)
            .put("version", BACKUP_VERSION)
            .put("exportedAt", System.currentTimeMillis())
            .put("recipes", arr)
            .toString()
    }

    /**
     * Restores a backup made by [exportJson]: recipes with the same id are replaced, the rest
     * are added. Returns how many recipes were read, or -1 when the text is not a backup.
     */
    @Synchronized
    fun importJson(ctx: Context, text: String): Int {
        val root = try { JSONObject(text) } catch (e: Exception) { return -1 }
        if (root.optString("format") != BACKUP_FORMAT) return -1
        val arr = root.optJSONArray("recipes") ?: return -1
        val read = mutableListOf<TarifRecipe>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            var r = fromJson(o) ?: continue
            val data = o.optString("photoData", "")
            r = r.copy(photo = if (data.isNotBlank()) TarifPhotos.fromBase64(ctx, data, r.id) ?: "" else "")
            read += r
        }
        val ids = read.map { it.id }.toSet()
        all(ctx).filter { it.id in ids && it.photo.isNotBlank() }.forEach { TarifPhotos.delete(ctx, it.photo) }
        write(ctx, all(ctx).filter { it.id !in ids } + read)
        return read.size
    }

    /* ---------------- JSON ---------------- */

    private fun toJsonArray(list: List<TarifRecipe>): JSONArray = JSONArray().apply { list.forEach { put(toJson(it)) } }

    private fun fromJsonArray(a: JSONArray): List<TarifRecipe> =
        (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { fromJson(it) } }

    private fun toJson(r: TarifRecipe): JSONObject = JSONObject()
        .put("id", r.id)
        .put("title", r.title)
        .put("category", r.category)
        .put("servings", r.servings)
        .put("prep", r.prepMinutes)
        .put("cook", r.cookMinutes)
        .put("ingredients", JSONArray(r.ingredients))
        .put("steps", JSONArray(r.steps))
        .put("notes", r.notes)
        .put("photo", r.photo)
        .put("favorite", r.favorite)
        .put("sample", r.sample)
        .put("createdAt", r.createdAt)
        .put("updatedAt", r.updatedAt)
        .put("lastCookedAt", r.lastCookedAt)

    private fun strings(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until a.length()).map { a.optString(it, "") }.filter { it.isNotBlank() }

    private fun fromJson(o: JSONObject): TarifRecipe? {
        val id = o.optString("id", "").ifBlank { return null }
        val title = o.optString("title", "").trim().ifBlank { return null }
        return TarifRecipe(
            id = id.take(64),
            title = title.take(120),
            category = TarifCategory.of(o.optString("category")).key,
            servings = o.optInt("servings", 4).coerceIn(1, 99),
            prepMinutes = o.optInt("prep", 0).coerceIn(0, 6000),
            cookMinutes = o.optInt("cook", 0).coerceIn(0, 6000),
            ingredients = strings(o.optJSONArray("ingredients")).take(200),
            steps = strings(o.optJSONArray("steps")).take(200),
            notes = o.optString("notes", "").take(5000),
            photo = o.optString("photo", ""),
            favorite = o.optBoolean("favorite", false),
            sample = o.optBoolean("sample", false),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            lastCookedAt = o.optLong("lastCookedAt", 0L),
        )
    }
}
