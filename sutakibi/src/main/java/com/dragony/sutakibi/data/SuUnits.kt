package com.dragony.sutakibi.data

import android.content.Context
import java.text.NumberFormat
import kotlin.math.roundToInt

/** Converts and formats amounts for the unit picked in settings. */
object SuUnits {
    const val ML_PER_OZ = 29.5735

    fun label(unit: String): String = if (unit == "oz") "oz" else "ml"

    fun toUnit(ml: Int, unit: String): Double = if (unit == "oz") ml / ML_PER_OZ else ml.toDouble()

    fun fromUnit(value: Double, unit: String): Int =
        if (unit == "oz") (value * ML_PER_OZ).roundToInt() else value.roundToInt()

    /** Just the number, e.g. "1,250" or "8.5". */
    fun number(ml: Int, unit: String): String {
        val nf = NumberFormat.getNumberInstance()
        if (unit == "oz") {
            nf.maximumFractionDigits = 1
            nf.minimumFractionDigits = 0
        } else {
            nf.maximumFractionDigits = 0
        }
        return nf.format(toUnit(ml, unit))
    }

    /** A number for a text field: "250" or "8.5", no grouping. */
    fun plain(ml: Int, unit: String): String =
        if (unit == "oz") {
            String.format(java.util.Locale.ROOT, "%.1f", toUnit(ml, unit)).trimEnd('0').trimEnd('.')
        } else {
            ml.toString()
        }

    /** Number with its unit, e.g. "250 ml". */
    fun format(ml: Int, unit: String): String = number(ml, unit) + "\u00A0" + label(unit)

    fun format(ctx: Context, ml: Int): String = format(ml, SuSettings.unit(ctx))

    /** Parses what was typed in the current unit (accepts both "," and "." as the decimal mark). */
    fun parse(text: String, unit: String): Int? {
        val v = text.trim().replace(',', '.').toDoubleOrNull() ?: return null
        if (v.isNaN() || v.isInfinite() || v <= 0.0) return null
        return fromUnit(v, unit)
    }
}
