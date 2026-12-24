package com.dragony.alisverislistesi.data

import java.util.Locale

data class ParsedItem(val name: String, val qty: String)

/**
 * Turns quick-add text into a name + quantity, guesses a shopping category and
 * produces a folded key for duplicate detection. Pure Kotlin, no Android imports.
 */
object ItemParser {

    /** Category keys used by the app. */
    val CATEGORIES = listOf(
        "produce", "dairy", "meat", "bakery", "staples", "drinks", "snacks",
        "frozen", "cleaning", "care", "baby", "pet", "other"
    )

    private const val OTHER = "other"
    private const val MIN_PREFIX = 4

    private val TR: Locale = Locale("tr", "TR")
    private const val TURKISH_CHARS = "çğışöüÇĞİŞÖÜ"

    private val WHITESPACE = Regex("\\s+")
    private val TOKEN_SPLIT = Regex("[^\\p{L}\\p{N}]+")

    /** "-", "•", "*", "☐", "☑", "✓", "✔", "[ ]", "[x]", "1.", "1)" ... at the start. */
    private val LIST_MARKER =
        Regex("^(?:[-–—•·▪◦‣*+>☐☑☒□■✓✔✗✘]+|\\[\\s*[xX✓✔]?\\s*\\]|\\d{1,3}[.)](?=\\s))\\s*")

    private val NUMBER = Regex("\\d+(?:[.,]\\d+)?|\\d+/\\d+")
    /** x2, 2x, ×2, 2× (matched on the folded token). */
    private val MULTIPLIER = Regex("[x×](\\d+)|(\\d+)[x×]")
    /** 500g, 1,5lt, 2kg. (matched on the original token). */
    private val GLUED_UNIT = Regex("(\\d+(?:[.,]\\d+)?)(\\p{L}+)\\.?")
    /** 30'lu, 10'li, 6lı, 5'lik (matched on the folded token). */
    private val PACK_SIZE = Regex("\\d+['’`´]?l[iu]k?")
    /** "süt (2 adet)" */
    private val PAREN_TAIL = Regex("(.*?\\S)\\s*\\(([^()]+)\\)")
    private val EDGE_SEPARATORS = Regex("^[\\s,;:/|·•.\\-–—]+|[\\s,;:/|·•.\\-–—]+$")

    /** Folded unit words (see [fold]). */
    private val UNITS: Set<String> = hashSetOf(
        "kg", "kilo", "kilogram", "g", "gr", "gram", "mg",
        "l", "lt", "litre", "liter", "litres", "liters", "ml", "cl",
        "adet", "ad", "tane", "paket", "pkt", "kutu", "sise", "kavanoz", "demet", "bag",
        "koli", "poset", "dilim", "porsiyon", "duzine", "rulo", "teneke", "tup",
        "pcs", "pc", "pack", "packs", "bottle", "bottles", "can", "cans", "box", "boxes",
        "bags", "dozen", "lb", "lbs", "oz"
    )

    /** Number words accepted only when directly followed by a unit ("yarım kg"). */
    private val NUMBER_WORDS: Set<String> = hashSetOf(
        "yarim", "bir", "iki", "uc", "dort", "bes", "alti", "yedi", "sekiz", "dokuz", "on",
        "a", "half", "one", "two", "three", "four", "five", "six"
    )

    // ---------------------------------------------------------------------------------
    // parse
    // ---------------------------------------------------------------------------------

    fun parse(input: String): ParsedItem {
        val collapsed = input.trim().replace(WHITESPACE, " ")
        if (collapsed.isEmpty()) return ParsedItem("", "")

        val s = stripListMarkers(collapsed).trim()
        if (s.isEmpty()) return ParsedItem(collapsed, "")

        // "süt (2 adet)"
        PAREN_TAIL.matchEntire(s)?.let { m ->
            val qty = wholeQuantity(m.groupValues[2].trim().split(' '))
            val namePart = cleanName(m.groupValues[1])
            if (qty != null && hasLetter(namePart)) return ParsedItem(capitalize(namePart), qty)
        }

        val tokens = s.split(' ')

        leadingQuantity(tokens)?.let { (qty, used) ->
            var start = used
            if (start < tokens.size && fold(tokens[start]) == "of") start++ // "2 bags of rice"
            val name = cleanName(tokens.subList(start, tokens.size).joinToString(" "))
            if (hasLetter(name)) return ParsedItem(capitalize(name), qty)
        }

        if (tokens.size >= 2) {
            trailingQuantity(tokens)?.let { (qty, used) ->
                val name = cleanName(tokens.subList(0, tokens.size - used).joinToString(" "))
                if (hasLetter(name)) return ParsedItem(capitalize(name), qty)
            }
        }

        val name = cleanName(s).ifEmpty { s }
        return ParsedItem(capitalize(name), "")
    }

    private fun stripListMarkers(s: String): String {
        var cur = s
        while (true) {
            val m = LIST_MARKER.find(cur) ?: return cur
            if (m.value.isEmpty()) return cur
            cur = cur.substring(m.range.last + 1)
        }
    }

    /** Quantity at the start; returns (quantity text, tokens used). */
    private fun leadingQuantity(tokens: List<String>): Pair<String, Int>? {
        if (tokens.isEmpty()) return null
        val t0 = tokens[0]
        single(t0)?.let { return it to 1 }
        val f0 = fold(t0)
        if (tokens.size >= 2) {
            val t1 = tokens[1]
            val f1 = fold(t1)
            if ((isNumber(t0) || f0 in NUMBER_WORDS) && isUnit(f1)) return "$t0 ${cleanUnit(t1)}" to 2
            if (isNumber(t0) && (f1 == "x" || f1 == "×")) return t0 to 2
        }
        if (isNumber(t0)) return t0 to 1
        return null
    }

    /** Quantity at the end; returns (quantity text, tokens used from the end). */
    private fun trailingQuantity(tokens: List<String>): Pair<String, Int>? {
        val n = tokens.size
        if (n == 0) return null
        val last = tokens[n - 1]
        single(last)?.let { return it to 1 }
        if (n >= 2) {
            val prev = tokens[n - 2]
            val fPrev = fold(prev)
            if ((isNumber(prev) || fPrev in NUMBER_WORDS) && isUnit(fold(last))) {
                return "$prev ${cleanUnit(last)}" to 2
            }
            if ((fPrev == "x" || fPrev == "×") && isNumber(last)) return last to 2
        }
        if (isNumber(last)) return last to 1
        return null
    }

    /** One token that is a complete quantity on its own: x2, 2x, 30'lu, 500g. */
    private fun single(token: String): String? {
        val f = fold(token)
        MULTIPLIER.matchEntire(f)?.let { m ->
            return m.groupValues[1].ifEmpty { m.groupValues[2] }
        }
        if (PACK_SIZE.matches(f)) return token
        GLUED_UNIT.matchEntire(token)?.let { m ->
            if (isUnit(fold(m.groupValues[2]))) return "${m.groupValues[1]} ${m.groupValues[2]}"
        }
        return null
    }

    /** The whole token list is exactly one quantity, e.g. inside parentheses. */
    private fun wholeQuantity(tokens: List<String>): String? {
        val lead = leadingQuantity(tokens) ?: return null
        return if (lead.second == tokens.size) lead.first else null
    }

    private fun isNumber(token: String): Boolean = NUMBER.matches(token)

    private fun isUnit(folded: String): Boolean = folded.trimEnd('.') in UNITS

    private fun cleanUnit(token: String): String = token.trimEnd('.')

    private fun cleanName(s: String): String =
        s.replace(EDGE_SEPARATORS, "").replace(WHITESPACE, " ").trim()

    private fun hasLetter(s: String): Boolean = s.any { it.isLetter() }

    private fun capitalize(name: String): String {
        if (name.isEmpty()) return name
        val first = name[0]
        if (!first.isLowerCase()) return name
        val locale = if (first == 'i' && looksTurkish(name)) TR else Locale.ROOT
        return name.substring(0, 1).uppercase(locale) + name.substring(1)
    }

    private fun looksTurkish(name: String): Boolean {
        if (name.any { it in TURKISH_CHARS }) return true
        val words = index.trWords
        for (t in tokenize(normalize(name))) {
            if (t in words) return true
            var len = t.length - 1
            while (len >= MIN_PREFIX) {
                if (t.substring(0, len) in words) return true
                len--
            }
        }
        return false
    }

    // ---------------------------------------------------------------------------------
    // normalize
    // ---------------------------------------------------------------------------------

    fun normalize(name: String): String =
        fold(name).trim().replace(WHITESPACE, " ")

    /** Turkish-aware lowercase + fold ç ğ ı ö ş ü (and a few accents) to ASCII. */
    private fun fold(s: String): String {
        val lower = s.lowercase(TR)
        val sb = StringBuilder(lower.length)
        for (c in lower) {
            when (c) {
                'ç' -> sb.append('c')
                'ğ' -> sb.append('g')
                'ı' -> sb.append('i')
                'ö' -> sb.append('o')
                'ş' -> sb.append('s')
                'ü' -> sb.append('u')
                'â', 'à', 'á', 'ä' -> sb.append('a')
                'î', 'ì', 'í', 'ï' -> sb.append('i')
                'û', 'ù', 'ú' -> sb.append('u')
                'é', 'è', 'ê', 'ë' -> sb.append('e')
                'ô', 'ò', 'ó' -> sb.append('o')
                '\u0307' -> Unit // combining dot above ("i̇")
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun tokenize(normalized: String): List<String> =
        normalized.split(TOKEN_SPLIT).filter { it.isNotEmpty() }

    // ---------------------------------------------------------------------------------
    // guessCategory
    // ---------------------------------------------------------------------------------

    /**
     * Picks a category. Priority: multi-word phrase > marker word (frozen / baby / pet)
     * > single keyword. Ties: more words, then the right-most match (Turkish and English
     * compounds put the head noun last: "domates salçası", "orange juice"), then the
     * longest keyword.
     */
    fun guessCategory(name: String): String {
        val toks = tokenize(normalize(name))
        if (toks.isEmpty()) return OTHER
        val idx = index
        var best: Candidate? = null

        for (kw in idx.phrases) {
            val k = kw.tokens.size
            if (k > toks.size) continue
            for (start in 0..toks.size - k) {
                if (phraseAt(kw, toks, start)) {
                    val c = Candidate(kw.category, 2, k, start + k - 1, kw.length)
                    if (c.beats(best)) best = c
                }
            }
        }
        for (i in toks.indices) {
            val t = toks[i]
            lookup(idx.markers, t)?.let {
                val c = Candidate(it.category, 1, 1, i, it.length)
                if (c.beats(best)) best = c
            }
            lookup(idx.singles, t)?.let {
                val c = Candidate(it.category, 0, 1, i, it.length)
                if (c.beats(best)) best = c
            }
        }
        return best?.category ?: OTHER
    }

    private class Candidate(
        val category: String,
        val tier: Int,
        val words: Int,
        val end: Int,
        val length: Int
    ) {
        fun beats(o: Candidate?): Boolean {
            if (o == null) return true
            if (tier != o.tier) return tier > o.tier
            if (words != o.words) return words > o.words
            if (end != o.end) return end > o.end
            return length > o.length
        }
    }

    private class Entry(val category: String, val prefixOk: Boolean, val length: Int)

    private class Phrase(
        val category: String,
        val tokens: List<String>,
        val tr: Boolean,
        val length: Int
    )

    private class Index(
        val singles: Map<String, Entry>,
        val markers: Map<String, Entry>,
        val phrases: List<Phrase>,
        val trWords: Set<String>
    )

    private val index: Index by lazy { buildIndex() }

    /** Exact token, or the longest keyword that is a prefix of the token (if allowed). */
    private fun lookup(map: Map<String, Entry>, token: String): Entry? {
        map[token]?.let { return it }
        var len = token.length - 1
        while (len >= MIN_PREFIX) {
            val e = map[token.substring(0, len)]
            if (e != null && e.prefixOk) return e
            len--
        }
        return null
    }

    private fun phraseAt(p: Phrase, toks: List<String>, start: Int): Boolean {
        for (j in p.tokens.indices) {
            if (!tokenMatches(p.tokens[j], p.tr, toks[start + j])) return false
        }
        return true
    }

    private fun tokenMatches(kw: String, tr: Boolean, tok: String): Boolean {
        if (tok == kw) return true
        if (!prefixAllowed(kw)) return false
        if (tok.startsWith(kw)) return true
        if (tr && tok.length >= kw.length) {
            val soft = soften(kw[kw.length - 1]) ?: return false
            return tok.regionMatches(0, kw, 0, kw.length - 1) && tok[kw.length - 1] == soft
        }
        return false
    }

    private fun prefixAllowed(word: String): Boolean =
        word.length >= MIN_PREFIX && word !in EXACT_ONLY

    /** Turkish consonant softening before a vowel suffix: ekmek → ekmeği, kağıt → kağıdı. */
    private fun soften(c: Char): Char? = when (c) {
        'k' -> 'g'
        't' -> 'd'
        'p' -> 'b'
        else -> null
    }

    /** Folded keywords of 4+ letters that must still match only as whole words. */
    private val EXACT_ONLY: Set<String> = hashSetOf(
        "suyu", "yagi", "bali", "sutu", "cayi", "sosu", "budu", "kale", "roll", "wrap",
        "pads", "mayo", "dates", "unu", "eti"
    )

    private fun buildIndex(): Index {
        val singles = HashMap<String, Entry>(2048)
        val markers = HashMap<String, Entry>(64)
        val phrases = ArrayList<Phrase>(512)
        val trWords = HashSet<String>(2048)
        val softened = ArrayList<Triple<String, String, Int>>() // key, category, length

        fun addAll(category: String, tr: Boolean, list: String, target: HashMap<String, Entry>) {
            for (raw in list.split(',')) {
                val norm = normalize(raw)
                if (norm.isEmpty()) continue
                val toks = tokenize(norm)
                if (toks.isEmpty()) continue
                if (tr) trWords.addAll(toks)
                if (toks.size > 1) {
                    phrases.add(Phrase(category, toks, tr, norm.length))
                    continue
                }
                val w = toks[0]
                val ok = prefixAllowed(w)
                if (!target.containsKey(w)) target[w] = Entry(category, ok, w.length)
                if (tr && ok) {
                    val soft = soften(w[w.length - 1])
                    if (soft != null && target === singles) {
                        softened.add(Triple(w.substring(0, w.length - 1) + soft, category, w.length))
                    } else if (soft != null) {
                        val key = w.substring(0, w.length - 1) + soft
                        if (!target.containsKey(key)) target[key] = Entry(category, true, w.length)
                    }
                }
            }
        }

        for ((category, tr, list) in DICTIONARY) addAll(category, tr, list, singles)
        for ((category, tr, list) in MARKERS) addAll(category, tr, list, markers)
        // Softened forms go in last so they never shadow a real keyword.
        for ((key, category, len) in softened) {
            if (!singles.containsKey(key)) singles[key] = Entry(category, true, len)
        }
        // Longer phrases first: cheaper early wins, deterministic order.
        phrases.sortByDescending { it.tokens.size }
        return Index(singles, markers, phrases, trWords)
    }

    /** Words that decide the category on their own: "dondurulmuş bezelye", "kedi ödülü". */
    private val MARKERS: List<Triple<String, Boolean, String>> = listOf(
        Triple("frozen", true, "dondurulmuş, donmuş, donuk"),
        Triple("frozen", false, "frozen"),
        Triple("baby", true, "bebek"),
        Triple("pet", true, "kedi, köpek, kuş"),
        Triple("pet", false, "cat, dog, puppy, kitten")
    )

    /** (category, isTurkish, comma separated keywords). Multi-word entries become phrases. */
    private val DICTIONARY: List<Triple<String, Boolean, String>> = listOf(
        // ----- produce -----
        Triple(
            "produce", true,
            "domates, salatalık, hıyar, biber, sivri biber, çarliston, kapya, patlıcan, soğan, " +
                "taze soğan, sarımsak, patates, havuç, marul, kıvırcık, göbek marul, maydanoz, " +
                "dereotu, nane, roka, tere, semizotu, ıspanak, pazı, limon, elma, armut, ayva, " +
                "muz, portakal, mandalina, greyfurt, nar, üzüm, çilek, karpuz, kavun, kiraz, " +
                "vişne, şeftali, nektarin, kayısı, erik, incir, dut, böğürtlen, ahududu, " +
                "yaban mersini, kivi, ananas, mango, hurma, kabak, bal kabağı, brokoli, " +
                "karnabahar, lahana, brüksel lahanası, pırasa, kereviz, mantar, avokado, enginar, " +
                "bamya, bezelye, taze fasulye, bakla, börülce, turp, pancar, mısır, zencefil, " +
                "fesleğen, reyhan, kuşkonmaz, yeşillik, sebze, meyve, salata, cherry domates, " +
                "kuzukulağı, ebegümeci, kestane"
        ),
        Triple(
            "produce", false,
            "tomato, cucumber, pepper, bell pepper, chili, chilli, eggplant, aubergine, onion, " +
                "spring onion, garlic, potato, carrot, lettuce, parsley, dill, mint, arugula, " +
                "spinach, lemon, lime, apple, pear, banana, orange, tangerine, grapefruit, " +
                "pomegranate, grape, strawberry, strawberries, watermelon, melon, honeydew, cherry, " +
                "cherries, peach, apricot, plum, fig, kiwi, pineapple, avocado, zucchini, " +
                "courgette, pumpkin, butternut, broccoli, cauliflower, cabbage, leek, celery, " +
                "mushroom, artichoke, okra, peas, green beans, radish, beet, beetroot, corn, " +
                "ginger, basil, asparagus, kale, berries, blueberry, blueberries, raspberry, " +
                "raspberries, blackberries, vegetable, veggies, fruit, salad, herbs, cilantro, " +
                "coriander, scallion, shallot, sweet potato, dates"
        ),
        // ----- dairy & breakfast -----
        Triple(
            "dairy", true,
            "süt, sütü, yoğurt, süzme yoğurt, ayran, kefir, peynir, kaşar, beyaz peynir, tulum, " +
                "krem peynir, labne, lor, çökelek, hellim, mozzarella, parmesan, cheddar, " +
                "tereyağ, margarin, kaymak, krema, yumurta, zeytin, bal, balı, reçel, marmelat, " +
                "tahin, pekmez, helva, tahin helvası, kahvaltılık, fındık ezmesi, fıstık ezmesi, " +
                "çikolata kreması, fındık kreması, nutella, sürülebilir çikolata, otlu peynir, " +
                "dil peyniri, örgü peyniri, keçi peyniri"
        ),
        Triple(
            "dairy", false,
            "milk, yogurt, yoghurt, cheese, butter, margarine, cream, sour cream, cream cheese, " +
                "heavy cream, whipped cream, egg, eggs, honey, jam, marmalade, olive, olives, feta, " +
                "ricotta, cottage cheese, ghee, buttermilk, peanut butter, creamer, custard"
        ),
        // ----- meat & fish -----
        Triple(
            "meat", true,
            "et, eti, kırmızı et, dana, kuzu, kıyma, kuşbaşı, biftek, bonfile, antrikot, " +
                "pirzola, kaburga, tavuk, göğüs, göğsü, kanat, but, budu, köfte, sucuk, salam, " +
                "sosis, pastırma, kavurma, jambon, hindi, balık, hamsi, somon, levrek, çipura, " +
                "palamut, lüfer, istavrit, sardalya, uskumru, alabalık, mezgit, karides, " +
                "kalamar, midye, ahtapot, ton balığı, ciğer, işkembe, döner, şnitzel, " +
                "hamburger, hamburger köftesi, kanat, bonfile, külbastı, dil, beyin, " +
                "köpek balığı, hot dog"
        ),
        Triple(
            "meat", false,
            "meat, beef, steak, chicken, breast, wings, thigh, thighs, drumstick, drumsticks, " +
                "mince, minced, ground beef, lamb, pork, veal, sausage, salami, ham, bacon, turkey, " +
                "fish, salmon, tuna, cod, shrimp, prawn, prawns, squid, mussels, sardines, anchovy, " +
                "anchovies, meatballs, burger, patty, pepperoni, liver, ribs, chorizo, prosciutto"
        ),
        // ----- bakery -----
        Triple(
            "bakery", true,
            "ekmek, simit, gevrek, poğaça, açma, pide, lavaş, yufka, bazlama, tortilla, kek, " +
                "pasta, yaş pasta, börek, çörek, tost ekmeği, galeta, grissini, kruvasan, " +
                "baget ekmek, francala, somun, ramazan pidesi, lahmacun, peksimet, kurabiye, " +
                "turta, ekler, profiterol, baklava, revani, sandviç ekmeği, hamburger ekmeği"
        ),
        Triple(
            "bakery", false,
            "bread, baguette, bagel, croissant, wrap, wraps, bun, buns, roll, rolls, cake, " +
                "cheesecake, muffin, donut, doughnut, pita, naan, toast, sourdough, brioche, " +
                "pie, pastry, pastries, scone"
        ),
        // ----- staples / pantry -----
        Triple(
            "staples", true,
            "pirinç, bulgur, makarna, spagetti, erişte, şehriye, mantı, un, unu, şeker, " +
                "toz şeker, küp şeker, tuz, yağ, yağı, zeytinyağ, zeytin yağı, ayçiçek, " +
                "ayçiçek yağı, mercimek, nohut, fasulye, kuru fasulye, barbunya, salça, " +
                "domates salçası, biber salçası, baharat, karabiber, kara biber, pul biber, " +
                "toz biber, kimyon, kekik, tarçın, zerdeçal, köri, sumak, isot, defne, vanilya, " +
                "kabartma tozu, karbonat, sirke, limon sosu, ketçap, mayonez, hardal, soya sosu, " +
                "sos, sosu, konserve, irmik, nişasta, maya, kuru maya, yulaf, mısır gevreği, " +
                "kahvaltılık gevrek, müsli, granola, galeta unu, kakao, nar ekşisi, bulyon, " +
                "çorba, hazır çorba, tarhana, kuskus, kinoa, chia, susam, çörek otu, biberiye, " +
                "hindistan cevizi, hindistancevizi, turşu, kapari, bezelye konservesi, " +
                "jöle, krem şanti, et suyu, tavuk suyu, kemik suyu"
        ),
        Triple(
            "staples", false,
            "rice, spaghetti, noodles, noodle, macaroni, penne, flour, sugar, salt, oil, olive oil, " +
                "sunflower oil, vegetable oil, lentils, chickpeas, beans, kidney beans, " +
                "tomato paste, tomato sauce, sauce, paste, spices, spice, black pepper, cumin, " +
                "paprika, cinnamon, oregano, thyme, rosemary, vinegar, ketchup, mayonnaise, mayo, " +
                "mustard, soy sauce, canned, oats, oatmeal, cereal, cornflakes, muesli, yeast, " +
                "baking powder, baking soda, cornstarch, starch, semolina, couscous, quinoa, " +
                "soup, broth, bouillon, cocoa, breadcrumbs, coconut, pickles, vanilla"
        ),
        // ----- drinks -----
        Triple(
            "drinks", true,
            "su, suyu, maden suyu, soda, sade soda, kola, gazoz, meyve suyu, portakal suyu, " +
                "nektar, çay, çayı, yeşil çay, bitki çayı, kahve, türk kahvesi, filtre kahve, " +
                "nescafe, hazır kahve, limonata, şalgam, enerji içeceği, içecek, buzlu çay, " +
                "şarap, bira, rakı, viski, votka, cin, likör, şampanya, boza, sahlep, salep, " +
                "kombucha, sıcak çikolata, damacana"
        ),
        Triple(
            "drinks", false,
            "water, sparkling water, mineral water, juice, tea, teabags, iced tea, ice tea, " +
                "coffee, espresso, cola, coke, lemonade, beer, wine, whiskey, whisky, vodka, gin, " +
                "rum, champagne, energy drink, drinks, smoothie, hot chocolate, sprite, fanta, pepsi"
        ),
        // ----- snacks -----
        Triple(
            "snacks", true,
            "cips, çikolata, bisküvi, gofret, kraker, kuruyemiş, fındık, fıstık, yer fıstığı, " +
                "antep fıstığı, ceviz, badem, kaju, leblebi, çekirdek, ay çekirdeği, " +
                "kabak çekirdeği, sakız, şekerleme, lokum, çubuk kraker, patlamış mısır, " +
                "patates cipsi, mısır cipsi, jelibon, lolipop, bonbon, draje, bar, protein bar, " +
                "sütlaç, kuru üzüm, kuru kayısı, kuru incir, kuru meyve, atıştırmalık, " +
                "kedi dili, çerez, kestane şekeri, pişmaniye, tatlı, puding"
        ),
        Triple(
            "snacks", false,
            "chips, crisps, chocolate, cookie, cookies, biscuit, biscuits, crackers, cracker, " +
                "wafer, wafers, nuts, peanut, peanuts, almond, almonds, walnut, walnuts, hazelnut, " +
                "hazelnuts, cashew, cashews, pistachio, pistachios, seeds, sunflower seeds, candy, " +
                "sweets, gum, popcorn, pretzel, pretzels, snack, snacks, granola bar, raisins, " +
                "dried fruit, marshmallow, marshmallows, gummy, gummies, pudding"
        ),
        // ----- frozen -----
        Triple(
            "frozen", true,
            "dondurma, buz, pizza, hazır pizza, nugget, parmak patates, patates kızartması, " +
                "milföy, hazır yemek, sigara böreği, buz kalıbı, külah dondurma, dondurulmuş sebze, " +
                "dondurulmuş meyve, donuk hamur"
        ),
        Triple(
            "frozen", false,
            "ice cream, ice, ice cubes, fries, french fries, fish sticks, fish fingers, popsicle, " +
                "sorbet, gelato, puff pastry"
        ),
        // ----- cleaning & household -----
        Triple(
            "cleaning", true,
            "deterjan, çamaşır deterjanı, bulaşık deterjanı, çamaşır suyu, yumuşatıcı, bulaşık, " +
                "bulaşık tableti, makine tableti, sünger, bez, temizlik bezi, mikrofiber, " +
                "çöp torbası, çöp poşeti, peçete, tuvalet, tuvalet kağıt, kağıt havlu, havlu kağıt, " +
                "cam sil, camsil, yüzey temizleyici, temizleyici, ovma tozu, kireç çözücü, " +
                "tuz ruhu, arap sabunu, sabun tozu, leke çıkarıcı, oda kokusu, hava tazeleyici, " +
                "eldiven, mop, paspas, alüminyum folyo, folyo, streç film, pişirme kağıdı, " +
                "buzdolabı poşeti, saklama kabı, temizlik, çamaşır, ağartıcı, kireç önleyici, " +
                "çamaşır makinesi, matik"
        ),
        Triple(
            "cleaning", false,
            "detergent, laundry, dish soap, dishwasher, bleach, fabric softener, softener, " +
                "sponge, sponges, trash bags, garbage bags, bin bags, paper towel, paper towels, " +
                "toilet paper, toilet roll, napkins, napkin, cleaner, glass cleaner, disinfectant, " +
                "cleaning wipes, disinfecting wipes, aluminum foil, aluminium foil, foil, " +
                "cling film, plastic wrap, gloves, broom, air freshener"
        ),
        // ----- personal care -----
        Triple(
            "care", true,
            "şampuan, saç kremi, sabun, sıvı sabun, duş jeli, diş macunu, diş fırçası, diş ipi, " +
                "ağız gargarası, gargara, deodorant, deo, roll on, tıraş, tıraş köpüğü, jilet, " +
                "krem, el kremi, nemlendirici, losyon, güneş kremi, pamuk, kulak çubuğu, ped, " +
                "hijyenik ped, tampon, mendil, ıslak mendil, kağıt mendil, parfüm, kolonya, " +
                "makyaj, ruj, oje, aseton, tarak, saç boyası, vazelin, dudak kremi, prezervatif, " +
                "kozmetik, ağda, saç spreyi, saç jölesi, vitamin"
        ),
        Triple(
            "care", false,
            "shampoo, conditioner, soap, hand soap, body wash, shower gel, toothpaste, " +
                "toothbrush, floss, mouthwash, razor, razors, shaving cream, lotion, moisturizer, " +
                "sunscreen, cotton, cotton pads, q tips, pads, tissues, tissue, wet wipes, wipes, " +
                "perfume, makeup, lip balm, nail polish, hair dye, condoms, hand cream"
        ),
        // ----- baby -----
        Triple(
            "baby", true,
            "bebek bezi, bebek maması, mama, biberon, emzik, bebek şampuanı, bebek bisküvisi, " +
                "pişik kremi, devam sütü, bebek sütü, hazır mama, bebek ıslak mendil, alıştırma külodu, " +
                "bebek pudrası, bebek yağı, bebek kremi, göğüs pedi, kaşık mama"
        ),
        Triple(
            "baby", false,
            "diaper, diapers, nappy, nappies, formula, baby food, baby wipes, baby formula, " +
                "baby shampoo, baby oil, baby powder, pacifier, baby bottle, teether"
        ),
        // ----- pet -----
        Triple(
            "pet", true,
            "kedi maması, köpek maması, kedi kumu, kum, kuş yemi, balık yemi, yem, ödül maması, " +
                "tasma, mama kabı, kedi ödülü, köpek ödülü, hamster yemi, akvaryum"
        ),
        Triple(
            "pet", false,
            "cat food, dog food, pet food, cat litter, litter, kibble, dog treats, cat treats, " +
                "pet, bird seed, fish food"
        )
    )
}
