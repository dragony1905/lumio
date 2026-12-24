package com.dragony.notlar.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** One line of a checklist. */
data class CheckItem(var text: String, var done: Boolean = false)

/**
 * One saved entry: a note, a checklist or a task.
 * [due] is the task's date and time in epoch millis (0 = none).
 */
data class Entry(
    val id: String = UUID.randomUUID().toString(),
    var kind: String = KIND_NOTE,
    var title: String = "",
    var body: String = "",
    val items: MutableList<CheckItem> = mutableListOf(),
    var pinned: Boolean = false,
    var color: Int = 0,
    var due: Long = 0L,
    var remind: Boolean = false,
    var done: Boolean = false,
    var created: Long = System.currentTimeMillis(),
    var updated: Long = System.currentTimeMillis(),
) {
    val isTask get() = kind == KIND_TASK
    val isList get() = kind == KIND_LIST

    /** Nothing typed yet: not worth saving. */
    fun isBlank(): Boolean =
        title.isBlank() && body.isBlank() && items.none { it.text.isNotBlank() }

    fun doneCount(): Int = items.count { it.done && it.text.isNotBlank() }
    fun itemCount(): Int = items.count { it.text.isNotBlank() }

    /** Search over the title, the text and the checklist lines. */
    fun matches(q: String): Boolean {
        if (q.isBlank()) return true
        val n = q.trim().lowercase()
        return title.lowercase().contains(n) || body.lowercase().contains(n) ||
            items.any { it.text.lowercase().contains(n) }
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind)
        put("title", title)
        put("body", body)
        put("items", JSONArray().apply {
            items.forEach { put(JSONObject().put("t", it.text).put("d", it.done)) }
        })
        put("pinned", pinned)
        put("color", color)
        put("due", due)
        put("remind", remind)
        put("done", done)
        put("created", created)
        put("updated", updated)
    }

    fun copyDeep(): Entry = fromJson(toJson())

    /** Plain text for sharing / copying. */
    fun asText(): String = buildString {
        if (title.isNotBlank()) append(title.trim())
        if (body.isNotBlank()) {
            if (isNotEmpty()) append("\n\n")
            append(body.trim())
        }
        val lines = items.filter { it.text.isNotBlank() }
        if (lines.isNotEmpty()) {
            if (isNotEmpty()) append("\n\n")
            append(lines.joinToString("\n") { (if (it.done) "☑ " else "☐ ") + it.text.trim() })
        }
    }

    companion object {
        const val KIND_NOTE = "note"
        const val KIND_LIST = "list"
        const val KIND_TASK = "task"

        fun fromJson(o: JSONObject): Entry {
            val items = mutableListOf<CheckItem>()
            o.optJSONArray("items")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val it = arr.optJSONObject(i) ?: continue
                    items.add(CheckItem(it.optString("t"), it.optBoolean("d")))
                }
            }
            val kind = o.optString("kind", KIND_NOTE).takeIf { it in listOf(KIND_NOTE, KIND_LIST, KIND_TASK) } ?: KIND_NOTE
            return Entry(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                kind = kind,
                title = o.optString("title"),
                body = o.optString("body"),
                items = items,
                pinned = o.optBoolean("pinned"),
                color = o.optInt("color", 0).coerceIn(0, 6),
                due = o.optLong("due", 0L),
                remind = o.optBoolean("remind"),
                done = o.optBoolean("done"),
                created = o.optLong("created", System.currentTimeMillis()),
                updated = o.optLong("updated", System.currentTimeMillis()),
            )
        }
    }
}

/**
 * All notes, lists and tasks, kept in one JSON file in the app's private storage
 * (on the phone only). Small enough to read and write whole.
 */
object NotlarStore {

    private const val FILE = "notlar_data.json"
    private const val PREFS = "notlar_prefs"

    @Volatile
    private var cache: MutableList<Entry>? = null

    fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, FILE)

    @Synchronized
    fun all(ctx: Context): List<Entry> {
        cache?.let { return it.map { e -> e.copyDeep() } }
        val list = mutableListOf<Entry>()
        try {
            val f = file(ctx)
            if (f.exists()) {
                val root = JSONObject(f.readText())
                val arr = root.optJSONArray("entries") ?: JSONArray()
                for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { list.add(Entry.fromJson(it)) }
            }
        } catch (e: Exception) {
            // A broken file must not crash the app; start empty and keep the file as a backup.
            try {
                file(ctx).copyTo(File(ctx.filesDir, "$FILE.bad"), overwrite = true)
            } catch (_: Exception) {
            }
        }
        cache = list
        return list.map { it.copyDeep() }
    }

    fun get(ctx: Context, id: String): Entry? = all(ctx).firstOrNull { it.id == id }

    @Synchronized
    private fun write(ctx: Context, list: List<Entry>) {
        cache = list.map { it.copyDeep() }.toMutableList()
        val root = JSONObject().put("version", 1).put("entries", JSONArray().apply { list.forEach { put(it.toJson()) } })
        val f = file(ctx)
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeText(root.toString())
        if (!tmp.renameTo(f)) {
            f.writeText(root.toString())
            tmp.delete()
        }
    }

    /** Adds or replaces an entry by id. */
    @Synchronized
    fun save(ctx: Context, e: Entry) {
        val list = all(ctx).toMutableList()
        val i = list.indexOfFirst { it.id == e.id }
        if (i >= 0) list[i] = e.copyDeep() else list.add(0, e.copyDeep())
        write(ctx, list)
    }

    @Synchronized
    fun delete(ctx: Context, id: String) {
        write(ctx, all(ctx).filterNot { it.id == id })
    }

    @Synchronized
    fun clearAll(ctx: Context) = write(ctx, emptyList())

    /** The whole list as a backup file's text. */
    fun exportJson(ctx: Context): String =
        JSONObject()
            .put("app", "notlar")
            .put("version", 1)
            .put("exported", System.currentTimeMillis())
            .put("entries", JSONArray().apply { all(ctx).forEach { put(it.toJson()) } })
            .toString(2)

    /**
     * Reads a backup and merges it: entries with the same id are replaced by the backup's,
     * new ones are added. Returns how many entries were read, or -1 if the file isn't a backup.
     */
    @Synchronized
    fun importJson(ctx: Context, text: String): Int {
        val arr = try {
            JSONObject(text).optJSONArray("entries")
        } catch (e: Exception) {
            null
        } ?: return -1
        val incoming = (0 until arr.length()).mapNotNull { arr.optJSONObject(it)?.let { o -> Entry.fromJson(o) } }
        val list = all(ctx).toMutableList()
        incoming.forEach { e ->
            val i = list.indexOfFirst { it.id == e.id }
            if (i >= 0) list[i] = e else list.add(e)
        }
        write(ctx, list)
        return incoming.size
    }
}
