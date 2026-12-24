package com.dragony.alisverislistesi

import android.content.Context
import com.dragony.alisverislistesi.data.Item
import com.dragony.alisverislistesi.data.ItemParser
import com.dragony.alisverislistesi.data.ShopList

/** Listeyi WhatsApp gibi uygulamalara metin olarak gönderir, gelen metni de listeye çevirir. */
object ShareText {
    private const val BOX = "☐"
    private const val CHECK = "☑"
    private const val SEP = " · "

    fun build(ctx: Context, list: ShopList, onlyRemaining: Boolean, grouped: Boolean): String {
        val items = list.items.filter { !onlyRemaining || !it.checked }
        val sb = StringBuilder()
        sb.append("🛒 ").append(list.name).append('\n')
        if (items.isEmpty()) {
            sb.append('\n').append(ctx.getString(R.string.alis_share_empty))
            return sb.toString()
        }
        fun line(i: Item) {
            sb.append(if (i.checked) CHECK else BOX).append(' ').append(i.name)
            if (i.qty.isNotBlank()) sb.append(SEP).append(i.qty)
            if (i.note.isNotBlank()) sb.append(" (").append(i.note).append(')')
            sb.append('\n')
        }
        if (grouped) {
            items.groupBy { it.category }
                .toSortedMap(compareBy { Categories.rank(it) })
                .forEach { (cat, its) ->
                    sb.append('\n').append(ctx.getString(Categories.label(cat))).append('\n')
                    its.sortedBy { it.checked }.forEach { line(it) }
                }
        } else {
            sb.append('\n')
            items.sortedBy { it.checked }.forEach { line(it) }
        }
        sb.append('\n').append(ctx.getString(R.string.alis_share_footer))
        return sb.toString().trimEnd()
    }

    data class Imported(val name: String, val qty: String, val category: String?, val checked: Boolean, val note: String)

    /** Satır satır ürünlere çevirir; reyon başlığı satırları bir sonraki ürünlere kategori olur. */
    fun parse(ctx: Context, text: String): List<Imported> {
        val out = mutableListOf<Imported>()
        var currentCat: String? = null
        val footer = ctx.getString(R.string.alis_share_footer)
        text.lines().forEach { raw ->
            var line = raw.trim()
            if (line.isEmpty() || line.startsWith("🛒") || line == footer) return@forEach
            val headerCat = Categories.fromLabel(ctx, line)
            if (headerCat != null) { currentCat = headerCat; return@forEach }
            var checked = false
            if (line.startsWith(CHECK) || line.startsWith("✅") || line.startsWith("✔") ||
                line.startsWith("✓") || line.startsWith("[x]", ignoreCase = true)) checked = true
            // Notu ayır: "Domates · 2 kg (olgun)"
            var note = ""
            val noteMatch = Regex("\\(([^()]*)\\)\\s*$").find(line)
            line = ItemParserMarkers.strip(line)
            if (line.isEmpty()) return@forEach
            val parts = line.split(SEP)
            val name: String
            val qty: String
            if (parts.size >= 2) {
                var q = parts.drop(1).joinToString(SEP).trim()
                if (noteMatch != null && q.endsWith(noteMatch.value.trim())) {
                    note = noteMatch.groupValues[1].trim()
                    q = q.removeSuffix(noteMatch.value.trim()).trim()
                }
                name = parts[0].trim()
                qty = q
            } else {
                val p = ItemParser.parse(line)
                name = p.name
                qty = p.qty
            }
            if (name.isBlank()) return@forEach
            out += Imported(name.take(80), qty.take(40), currentCat, checked, note.take(120))
        }
        return out
    }

    private object ItemParserMarkers {
        private val MARKER = Regex("^(?:[-•*·☐☑✅✔✓▢□■◻]+|\\[[ xX✓]?]|\\d{1,3}[.)](?=\\s))\\s*")
        fun strip(s: String): String {
            var t = s.trim()
            while (true) {
                val m = MARKER.find(t) ?: break
                if (m.value.isEmpty()) break
                t = t.substring(m.value.length).trim()
            }
            return t
        }
    }
}
