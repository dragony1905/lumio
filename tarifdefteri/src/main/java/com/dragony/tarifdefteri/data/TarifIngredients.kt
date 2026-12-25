package com.dragony.tarifdefteri.data

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** One parsed ingredient line. [amount] is null when the line has no amount ("Tuz"). */
data class TarifIngredient(
    val raw: String,
    val isHeading: Boolean,
    val amount: Double?,
    /** Upper end of a range such as "2-3", else null. */
    val amountMax: Double?,
    /** The unit as typed ("su bardağı", "kg"), or "". */
    val unit: String,
    /** What it is ("kırmızı mercimek"). For a heading: the heading without ':'. */
    val name: String,
)

/**
 * Parses ingredient lines ("2 su bardağı kırmızı mercimek", "1,5 kg kuzu eti", "1/2 çay kaşığı tuz",
 * "yarım demet maydanoz", "500g yoğurt", "2-3 diş sarımsak", "Tuz"), scales them for another number
 * of servings and writes them back as text. Pure Kotlin.
 */
object TarifIngredients {

    private val TR = Locale("tr", "TR")
    private val WS = Regex("\\s+")
    private val MARKER = Regex("^(?:[-–—•·▪◦*+☐☑✓✔]+|\\d{1,2}[.)](?=\\s+\\D))\\s*")

    private const val VULGAR = "½¼¾⅓⅔⅛"
    private const val NUM = "(?:\\d+\\s+\\d+/\\d+|\\d+/\\d+|\\d+[$VULGAR]|\\d+(?:[.,]\\d+)?|[$VULGAR])"
    private val LEADING_NUMBER = Regex("^($NUM)(?:\\s*[-–]\\s*($NUM))?(?=\\s|$|[a-zA-ZçğıöşüÇĞİÖŞÜ])")

    /** Folded multi-word number phrases first, then single words. */
    private val NUMBER_WORDS: List<Pair<String, Double>> = listOf(
        "bir bucuk" to 1.5, "iki bucuk" to 2.5, "uc bucuk" to 3.5,
        "bucuk" to 0.5, "yarim" to 0.5, "ceyrek" to 0.25,
        "bir" to 1.0, "iki" to 2.0, "uc" to 3.0, "dort" to 4.0, "bes" to 5.0, "alti" to 6.0,
        "yedi" to 7.0, "sekiz" to 8.0, "dokuz" to 9.0, "on" to 10.0,
        "half a" to 0.5, "half" to 0.5, "a quarter" to 0.25, "one" to 1.0, "two" to 2.0,
        "three" to 3.0, "four" to 4.0, "five" to 5.0, "six" to 6.0,
    )

    /** Folded units, longest first so "su bardagi" wins over shorter ones. */
    private val UNITS: List<String> = listOf(
        "su bardagi", "su bardak", "cay bardagi", "cay bardak", "yemek kasigi", "yemek kasik",
        "tatli kasigi", "tatli kasik", "cay kasigi", "cay kasik", "kahve fincani", "kahve kasigi",
        "silme yemek kasigi", "tepeleme yemek kasigi", "kase", "fincan", "kepce",
        "tutam", "dis", "demet", "dal", "dilim", "adet", "tane", "bas", "avuc", "parca",
        "paket", "kutu", "kavanoz", "sise", "poset", "yaprak",
        "kg", "kilo", "kilogram", "gr", "gram", "g", "mg", "ml", "lt", "litre", "l", "cl",
        "tablespoons", "tablespoon", "teaspoons", "teaspoon", "tbsp", "tsp", "cups", "cup",
        "cloves", "clove", "pinch", "pinches", "pieces", "piece", "slices", "slice", "bunch",
        "cans", "can", "packs", "pack", "lb", "lbs", "oz", "handful", "sprigs", "sprig",
    ).sortedByDescending { it.length }

    /** Units the shopping list app understands right after the number ("2 kg domates"). */
    private val SHOP_UNITS = setOf(
        "kg", "kilo", "kilogram", "g", "gr", "gram", "mg", "l", "lt", "litre", "ml", "cl",
        "adet", "tane", "paket", "kutu", "kavanoz", "sise", "demet", "dilim", "poset",
        "can", "cans", "pack", "packs", "lb", "lbs", "oz",
    )
    private val GRAMS = setOf("g", "gr", "gram")
    private val MILLILITRES = setOf("ml")

    /** Things nearly every kitchen has; unticked by default when sending to the shopping list. */
    private val PANTRY = setOf(
        "su", "tuz", "sicak su", "ilik su", "soguk su", "kaynar su", "kaynamis su", "buzlu su",
        "water", "salt", "warm water", "hot water", "cold water", "boiling water",
    )

    fun parse(line: String): TarifIngredient {
        val raw = line.trim().replace(WS, " ")
        if (raw.endsWith(":") && raw.length > 1) {
            return TarifIngredient(raw, true, null, null, "", raw.dropLast(1).trim())
        }
        var s = raw
        while (true) {
            val m = MARKER.find(s) ?: break
            if (m.value.isEmpty()) break
            s = s.substring(m.value.length).trim()
        }
        if (s.isEmpty()) return TarifIngredient(raw, false, null, null, "", raw)

        var amount: Double? = null
        var amountMax: Double? = null
        var rest = s

        val num = LEADING_NUMBER.find(s)
        if (num != null) {
            amount = number(num.groupValues[1])
            amountMax = num.groupValues[2].takeIf { it.isNotEmpty() }?.let { number(it) }
            rest = s.substring(num.value.length).trim()
        } else {
            val folded = fold(s)
            for ((word, v) in NUMBER_WORDS) {
                if (folded == word || folded.startsWith("$word ")) {
                    // Only count a word as a number when a unit or a name follows.
                    val after = s.substring(word.length).trim()
                    if (after.isNotEmpty()) {
                        amount = v
                        rest = after
                    }
                    break
                }
            }
        }
        if (amount == null) return TarifIngredient(raw, false, null, null, "", s)

        // Unit right after the number ("500g" too)
        var unit = ""
        val foldedRest = fold(rest)
        for (u in UNITS) {
            if (foldedRest == u || foldedRest.startsWith("$u ") || foldedRest.startsWith("$u.")) {
                val words = u.split(' ').size
                val parts = rest.split(' ')
                unit = parts.take(words).joinToString(" ").trimEnd('.')
                rest = parts.drop(words).joinToString(" ").trim()
                break
            }
        }
        if (rest.startsWith("of ", ignoreCase = true)) rest = rest.substring(3).trim()
        if (rest.isEmpty() && unit.isNotEmpty()) {
            // "2 dilim" with nothing after it: keep the word as the name
            rest = unit; unit = ""
        }
        return TarifIngredient(raw, false, amount, amountMax, unit, rest)
    }

    fun parseAll(lines: List<String>): List<TarifIngredient> =
        lines.map { it.trim() }.filter { it.isNotEmpty() }.map { parse(it) }

    /** Servings factor: amounts were written for [from] people, now cooking for [to]. */
    fun factor(from: Int, to: Int): Double = if (from <= 0) 1.0 else to.toDouble() / from

    /**
     * The amount part for display, scaled: "1 ½ su bardağı", "750 g", "1,2 kg", "2-3 diş".
     * "" when the line has no amount.
     */
    fun amountText(ing: TarifIngredient, factor: Double, locale: Locale, fractions: Boolean = true): String {
        val a = ing.amount ?: return ""
        var unit = ing.unit
        var v = a * factor
        var vMax = ing.amountMax?.times(factor)
        val fu = fold(unit)
        if (fu in GRAMS && v >= 1000) { v /= 1000; vMax = vMax?.div(1000); unit = "kg" }
        else if (fu in MILLILITRES && v >= 1000) { v /= 1000; vMax = vMax?.div(1000); unit = if (locale.language == "tr") "lt" else "l" }
        val metricSmall = fold(unit) in GRAMS || fold(unit) in MILLILITRES
        fun f(x: Double) = if (metricSmall) roundMetric(x).toString() else formatNumber(x, locale, fractions)
        val n = if (vMax != null) f(v) + "-" + f(vMax) else f(v)
        return if (unit.isEmpty()) n else "$n $unit"
    }

    /** Whole line for display: amount (scaled) + name. */
    fun lineText(ing: TarifIngredient, factor: Double, locale: Locale): String {
        if (ing.isHeading) return ing.name
        val a = amountText(ing, factor, locale)
        return if (a.isEmpty()) ing.name else "$a ${ing.name}"
    }

    /**
     * One line for the Shopping List app. Units the shopping list knows go in front
     * ("2 kg domates"); kitchen measures go after the name so it is not read as part of it
     * ("Kırmızı mercimek · 2 su bardağı"). No amount: just the name. Headings: null.
     */
    fun shoppingLine(ing: TarifIngredient, factor: Double, locale: Locale): String? {
        if (ing.isHeading) return null
        val name = capitalize(ing.name, locale)
        if (ing.amount == null) return name
        val amt = amountText(ing, factor, locale, fractions = false)
        val unitNow = amt.substringAfter(' ', "")
        return if (ing.unit.isEmpty() || fold(unitNow) in SHOP_UNITS) "$amt ${ing.name}"
        else "$name · $amt"
    }

    /** "🛒 Mercimek Çorbası (4 kişilik)" followed by one line per ingredient. */
    fun shoppingText(header: String, lines: List<String>): String =
        "🛒 " + header + "\n\n" + lines.joinToString("\n")

    fun isPantryBasic(ing: TarifIngredient): Boolean = fold(ing.name) in PANTRY

    /* ---------------- numbers ---------------- */

    private fun number(t: String): Double? {
        val s = t.trim()
        // "1 1/2"
        Regex("^(\\d+)\\s+(\\d+)/(\\d+)$").matchEntire(s)?.let { m ->
            val d = m.groupValues[3].toDouble()
            return if (d == 0.0) null else m.groupValues[1].toDouble() + m.groupValues[2].toDouble() / d
        }
        Regex("^(\\d+)/(\\d+)$").matchEntire(s)?.let { m ->
            val d = m.groupValues[2].toDouble()
            return if (d == 0.0) null else m.groupValues[1].toDouble() / d
        }
        Regex("^(\\d*)([$VULGAR])$").matchEntire(s)?.let { m ->
            val whole = m.groupValues[1].toDoubleOrNull() ?: 0.0
            return whole + vulgar(m.groupValues[2][0])
        }
        return s.replace(',', '.').toDoubleOrNull()
    }

    private fun vulgar(c: Char): Double = when (c) {
        '½' -> 0.5; '¼' -> 0.25; '¾' -> 0.75; '⅓' -> 1.0 / 3; '⅔' -> 2.0 / 3; '⅛' -> 0.125
        else -> 0.0
    }

    private fun roundMetric(x: Double): Int = when {
        x >= 100 -> ((x / 10).roundToInt() * 10)
        x >= 20 -> ((x / 5).roundToInt() * 5)
        else -> maxOf(1, x.roundToInt())
    }

    /**
     * 1.5 -> "1 ½" (fractions) or "1,5" (tr) / "1.5"; 2.0 -> "2"; 0.333 -> "⅓".
     */
    fun formatNumber(x: Double, locale: Locale, fractions: Boolean = true): String {
        if (fractions) {
            val whole = floor(x)
            val frac = x - whole
            val options = listOf(0.0 to "", 0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾", 1.0 to "")
            val best = options.minByOrNull { abs(it.first - frac) }!!
            if (abs(best.first - frac) <= 0.05) {
                val w = (if (best.first == 1.0) whole + 1 else whole).toLong()
                val sym = best.second
                return when {
                    sym.isEmpty() -> w.toString()
                    w == 0L -> sym
                    else -> "$w $sym"
                }
            }
            if (x >= 10) return Math.round(x).toString()
        }
        val rounded = Math.round(x * 100) / 100.0
        var t = if (rounded == floor(rounded)) rounded.toLong().toString()
        else String.format(Locale.ROOT, "%.2f", rounded).trimEnd('0').trimEnd('.')
        if (locale.language == "tr" || locale.language == "de" || locale.language == "fr") t = t.replace('.', ',')
        return t
    }

    /* ---------------- text helpers ---------------- */

    fun fold(s: String): String {
        val lower = s.lowercase(TR)
        val sb = StringBuilder(lower.length)
        for (c in lower) {
            sb.append(
                when (c) {
                    'ç' -> 'c'; 'ğ' -> 'g'; 'ı' -> 'i'; 'ö' -> 'o'; 'ş' -> 's'; 'ü' -> 'u'
                    'â' -> 'a'; 'î' -> 'i'; 'û' -> 'u'; '\u0307' -> null
                    else -> c
                } ?: continue
            )
        }
        return sb.toString().trim()
    }

    private fun capitalize(s: String, locale: Locale): String {
        if (s.isEmpty() || !s[0].isLowerCase()) return s
        val loc = if (locale.language == "tr") TR else locale
        return s.substring(0, 1).uppercase(loc) + s.substring(1)
    }
}

/** Finds a cooking time inside a step ("15 dakika pişirin", "1 saat", "yarım saat", "10-12 minutes"). */
object TarifTimes {
    private val NUMERIC = Regex(
        "(\\d+)(?:\\s*[-–]\\s*(\\d+))?\\s*(dakika|dakka|dk\\.?|saat|minutes?|mins?|hours?|hrs?|h\\b)",
        RegexOption.IGNORE_CASE,
    )
    private val HALF_HOUR = Regex("yar[ıi]m\\s+saat|half\\s+an\\s+hour", RegexOption.IGNORE_CASE)
    private val HOUR_AND_HALF = Regex("bir\\s+buçuk\\s+saat|1,5\\s+saat|an\\s+hour\\s+and\\s+a\\s+half", RegexOption.IGNORE_CASE)

    /** Minutes for the first time found in [step], or 0 when there is none. Ranges use the upper end. */
    fun minutesIn(step: String): Int {
        if (HOUR_AND_HALF.containsMatchIn(step)) return 90
        val m = NUMERIC.find(step)
        if (m != null) {
            val a = m.groupValues[1].toIntOrNull() ?: 0
            val b = m.groupValues[2].toIntOrNull()
            val n = b ?: a
            val unit = m.groupValues[3].lowercase(Locale.ROOT)
            val minutes = if (unit.startsWith("saat") || unit.startsWith("h")) n * 60 else n
            if (minutes in 1..600) return minutes
        }
        if (HALF_HOUR.containsMatchIn(step)) return 30
        return 0
    }
}
