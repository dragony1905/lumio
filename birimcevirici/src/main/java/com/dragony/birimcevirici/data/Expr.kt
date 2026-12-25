package com.dragony.birimcevirici.data

import kotlin.math.sqrt

/**
 * Hesap makinesi ifadelerini hesaplayan küçük bir özyinelemeli iniş (recursive-descent) çözücü.
 *
 * Girdi ondalık işareti olarak '.' kullanır. Desteklenenler:
 *  - + − × ÷ (ayrıca - * /), ^ üs (sağdan birleşir), parantezler, tekli eksi/artı
 *  - √ önek (karekök), % sonek: "50%" = 0,5; iOS gibi "200+10%" = 220, "200−10%" = 180, "200×10%" = 20
 *  - örtük çarpma: "2(3)", "2√9", "(1+1)(2)"
 *  - bilimsel sayılar: "1.5E20", "2E-7"
 *
 * Hatalı girdi: [IllegalArgumentException]. Sıfıra bölme: ArithmeticException("div0");
 * tanımsız sonuç (negatif kök vb.): ArithmeticException("domain"); taşma: ArithmeticException("overflow").
 */
object Expr {

    const val ERR_DIV_ZERO = "div0"
    const val ERR_DOMAIN = "domain"
    const val ERR_OVERFLOW = "overflow"

    /** Hesaplar; hata durumunda istisna atar. */
    fun eval(expr: String): Double {
        val s = normalize(expr)
        if (s.isEmpty()) throw IllegalArgumentException("empty expression")
        val v = Parser(s).parse()
        if (v.isNaN()) throw ArithmeticException(ERR_DOMAIN)
        if (v.isInfinite()) throw ArithmeticException(ERR_OVERFLOW)
        return if (v == 0.0) 0.0 else v // -0 yerine 0
    }

    /**
     * Canlı önizleme için: sondaki işleci yok sayar, eksik ')' parantezlerini kapatır.
     * Hesaplanamıyorsa null döner, asla istisna atmaz.
     */
    fun tryEval(expr: String): Double? {
        if (expr.isBlank()) return null
        val c = complete(expr)
        if (c.isEmpty()) return null
        return try {
            eval(c)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * İfadeyi hesaplanabilir hâle getirir (sembolleri değiştirmeden): sondaki işleçleri, '(' ve '√'
     * işaretlerini atar, açık kalan parantezleri kapatır. "12×(3+" → "12×(3)"
     */
    fun complete(expr: String): String {
        var s = expr.trim()
        while (s.isNotEmpty() && s.last() in TRAILING_JUNK) {
            // "1.5E-" gibi yarım üsleri de temizle
            s = s.dropLast(1).trimEnd()
        }
        if (s.isEmpty()) return ""
        val open = s.count { it == '(' } - s.count { it == ')' }
        return if (open > 0) s + ")".repeat(open) else s
    }

    private const val TRAILING_JUNK = "+-−–*×·/÷:^√(E e"

    private fun normalize(s: String): String {
        val b = StringBuilder(s.length)
        for (c in s) {
            when (c) {
                ' ', '\u00A0', '\u202F', '\t', '\n' -> Unit
                '−', '–' -> b.append('-')
                '×', '·', 'x', 'X' -> b.append('*')
                '÷', ':' -> b.append('/')
                ',' -> b.append('.')
                'e' -> b.append('E')
                else -> b.append(c)
            }
        }
        return b.toString()
    }

    /** Değer ve "bu terim tek başına bir yüzde mi" bilgisi (iOS tarzı 200+10% için). */
    private class V(val v: Double, val pct: Boolean)

    private class Parser(private val s: String) {
        private var i = 0

        fun parse(): Double {
            val v = expr().v
            if (i != s.length) throw IllegalArgumentException("Unexpected '${s[i]}' at $i")
            return v
        }

        private fun peek(): Char? = if (i < s.length) s[i] else null

        private fun isDigit(c: Char) = c in '0'..'9'

        // expr := term (('+' | '-') term)*
        private fun expr(): V {
            var left = term()
            while (true) {
                val c = peek() ?: break
                if (c != '+' && c != '-') break
                i++
                val r = term()
                // "a + b%" → a + a·b/100
                val rv = if (r.pct) left.v * r.v else r.v
                left = V(if (c == '+') left.v + rv else left.v - rv, false)
            }
            return left
        }

        // term := unary (('*' | '/') unary | <örtük çarpma> unary)*
        private fun term(): V {
            var left = unary()
            while (true) {
                val c = peek() ?: break
                left = when {
                    c == '*' -> {
                        i++
                        V(left.v * unary().v, false)
                    }
                    c == '/' -> {
                        i++
                        val r = unary().v
                        if (r == 0.0) throw ArithmeticException(ERR_DIV_ZERO)
                        V(left.v / r, false)
                    }
                    c == '(' || c == '√' || isDigit(c) || c == '.' -> V(left.v * unary().v, false)
                    else -> return left
                }
            }
            return left
        }

        // unary := ('-' | '+' | '√') unary | power
        private fun unary(): V {
            val c = peek() ?: throw IllegalArgumentException("Expected a value")
            return when (c) {
                '-' -> {
                    i++
                    val r = unary()
                    V(-r.v, r.pct)
                }
                '+' -> {
                    i++
                    unary()
                }
                '√' -> {
                    i++
                    val r = unary()
                    if (r.v < 0) throw ArithmeticException(ERR_DOMAIN)
                    V(sqrt(r.v), false)
                }
                else -> power()
            }
        }

        // power := postfix ('^' unary)?   (sağdan birleşir: 2^3^2 = 2^9)
        private fun power(): V {
            val base = postfix()
            if (peek() == '^') {
                i++
                val e = unary()
                val r = Math.pow(base.v, e.v)
                if (r.isNaN()) throw ArithmeticException(ERR_DOMAIN)
                return V(r, false)
            }
            return base
        }

        // postfix := primary '%'*
        private fun postfix(): V {
            var v = primary()
            var pct = false
            while (peek() == '%') {
                i++
                v /= 100.0
                pct = true
            }
            return V(v, pct)
        }

        // primary := number | '(' expr ')'
        private fun primary(): Double {
            val c = peek() ?: throw IllegalArgumentException("Expected a value")
            if (c == '(') {
                i++
                val v = expr().v
                if (peek() != ')') throw IllegalArgumentException("Missing ')'")
                i++
                return v
            }
            if (isDigit(c) || c == '.') return number()
            throw IllegalArgumentException("Unexpected '$c' at $i")
        }

        private fun number(): Double {
            val start = i
            var dots = 0
            var digits = 0
            while (i < s.length && (isDigit(s[i]) || s[i] == '.')) {
                if (s[i] == '.') dots++ else digits++
                i++
            }
            if (digits == 0 || dots > 1) throw IllegalArgumentException("Bad number")
            if (i < s.length && s[i] == 'E') {
                var j = i + 1
                if (j < s.length && (s[j] == '+' || s[j] == '-')) j++
                val ds = j
                while (j < s.length && isDigit(s[j])) j++
                if (j == ds) throw IllegalArgumentException("Bad exponent")
                i = j
            }
            return s.substring(start, i).toDoubleOrNull()
                ?: throw IllegalArgumentException("Bad number")
        }
    }
}
