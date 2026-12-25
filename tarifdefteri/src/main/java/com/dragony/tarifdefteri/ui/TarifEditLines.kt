package com.dragony.tarifdefteri.ui

/** Turns the edit screen's multi-line text boxes into the lists a recipe keeps. Pure Kotlin. */
internal object TarifEditLines {

    private val WS = Regex("[ \\t\\u00A0]+")

    /** "1. ", "2) ", "3)Soğanı", "4.Soğanı" or a bullet the user typed in front of a step. */
    private val STEP_NUMBER = Regex(
        "^(?:\\d{1,3}\\s*[.)]\\s+|\\d{1,3}\\)(?=\\S)|\\d{1,3}\\.(?=\\p{L})|[-–—•·*]+\\s*)"
    )

    /** One entry per non-blank line, trimmed, inner spaces collapsed. */
    fun lines(text: CharSequence?): List<String> =
        (text ?: "").toString()
            .split('\n')
            .map { it.replace(WS, " ").trim() }
            .filter { it.isNotEmpty() }
            .take(200)

    /** Like [lines], but also drops the numbering ("1.", "2)", "-") the user may have typed. */
    fun steps(text: CharSequence?): List<String> =
        lines(text).map { stripNumber(it) }.filter { it.isNotEmpty() }

    fun stripNumber(line: String): String {
        var s = line.trim()
        repeat(2) {
            val m = STEP_NUMBER.find(s) ?: return s
            if (m.value.isEmpty()) return s
            s = s.substring(m.value.length).trim()
        }
        return s
    }

    /** A typed whole number, or [empty] when the box is blank / not a number; clamped to min..max. */
    fun number(text: CharSequence?, empty: Int, min: Int, max: Int): Int {
        val v = (text ?: "").toString().trim().toIntOrNull() ?: return empty
        return v.coerceIn(min, max)
    }
}
