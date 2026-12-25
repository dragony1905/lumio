package com.dragony.birimcevirici.data

import android.content.Context
import androidx.annotation.DrawableRes
import com.dragony.birimcevirici.Num
import com.dragony.birimcevirici.R

/** İki dilli metin: uygulamanın diline göre seçilir. */
class Txt(val tr: String, val en: String) {
    fun get(ctx: Context): String = if (Num.locale(ctx).language == "tr") tr else en
}

/**
 * Bir birim. [toBase] değeri kategorinin temel birimine, [fromBase] temel birimden bu birime çevirir.
 * Doğrusal birimlerde ikisi de çarpan; sıcaklık ve yakıt tüketimi gibi doğrusal olmayanlarda formül.
 */
class UnitDef(
    val id: String,
    val symbol: String,
    val name: Txt,
    val toBase: (Double) -> Double,
    val fromBase: (Double) -> Double,
    /** Arama için ek kelimeler (iki dilde de). */
    val keywords: String = "",
)

class UnitCategory(
    val id: String,
    val name: Txt,
    @DrawableRes val icon: Int,
    /** Kategori rengi (ikon kutusu). */
    val color: Int,
    val units: List<UnitDef>,
    val defaultFrom: String,
    val defaultTo: String,
) {
    fun unit(id: String): UnitDef? = units.firstOrNull { it.id == id }
}

object Units {

    private fun lin(id: String, symbol: String, tr: String, en: String, factor: Double, kw: String = "") =
        UnitDef(id, symbol, Txt(tr, en), { it * factor }, { it / factor }, kw)

    /** Tüketim: temel L/100 km, diğerleri ters orantılı (k / değer). */
    private fun inv(id: String, symbol: String, tr: String, en: String, k: Double, kw: String = "") =
        UnitDef(id, symbol, Txt(tr, en), { if (it == 0.0) Double.POSITIVE_INFINITY else k / it },
            { if (it == 0.0) Double.POSITIVE_INFINITY else k / it }, kw)

    val LENGTH = UnitCategory(
        "length", Txt("Uzunluk", "Length"), R.drawable.birim_ic_cat_length, 0xFF0A84FF.toInt(),
        listOf(
            lin("mm", "mm", "Milimetre", "Millimeter", 0.001),
            lin("cm", "cm", "Santimetre", "Centimeter", 0.01),
            lin("dm", "dm", "Desimetre", "Decimeter", 0.1),
            lin("m", "m", "Metre", "Meter", 1.0),
            lin("km", "km", "Kilometre", "Kilometer", 1000.0),
            lin("in", "in", "İnç", "Inch", 0.0254, "inch inç parmak"),
            lin("ft", "ft", "Fit (ayak)", "Foot", 0.3048, "feet ayak"),
            lin("yd", "yd", "Yarda", "Yard", 0.9144),
            lin("mi", "mi", "Mil", "Mile", 1609.344, "mile"),
            lin("nmi", "nmi", "Deniz mili", "Nautical mile", 1852.0),
            lin("um", "µm", "Mikrometre", "Micrometer", 1e-6, "micron mikron"),
            lin("nm", "nm", "Nanometre", "Nanometer", 1e-9),
            lin("au", "AU", "Astronomik birim", "Astronomical unit", 1.495978707e11),
            lin("ly", "ly", "Işık yılı", "Light-year", 9.4607304725808e15),
        ),
        "cm", "in",
    )

    val MASS = UnitCategory(
        "mass", Txt("Ağırlık", "Weight"), R.drawable.birim_ic_cat_mass, 0xFF30B158.toInt(),
        listOf(
            lin("mg", "mg", "Miligram", "Milligram", 1e-6),
            lin("g", "g", "Gram", "Gram", 0.001),
            lin("kg", "kg", "Kilogram", "Kilogram", 1.0, "kilo"),
            lin("t", "t", "Ton", "Metric ton", 1000.0, "tonne"),
            lin("oz", "oz", "Ons", "Ounce", 0.028349523125, "ounce"),
            lin("lb", "lb", "Libre (pound)", "Pound", 0.45359237, "pound"),
            lin("st", "st", "Stone", "Stone", 6.35029318),
            lin("ct", "ct", "Karat (taş)", "Carat", 0.0002, "carat kırat"),
            lin("ozt", "oz t", "Troy ons (altın)", "Troy ounce", 0.0311034768, "gold altın"),
            lin("ust", "US t", "Kısa ton (ABD)", "Short ton (US)", 907.18474),
            lin("ukt", "UK t", "Uzun ton (İngiltere)", "Long ton (UK)", 1016.0469088),
        ),
        "kg", "lb",
    )

    val TEMPERATURE = UnitCategory(
        "temperature", Txt("Sıcaklık", "Temperature"), R.drawable.birim_ic_cat_temp, 0xFFFF3B30.toInt(),
        listOf(
            UnitDef("c", "°C", Txt("Santigrat", "Celsius"), { it }, { it }, "celsius derece"),
            UnitDef("f", "°F", Txt("Fahrenhayt", "Fahrenheit"), { (it - 32.0) * 5.0 / 9.0 }, { it * 9.0 / 5.0 + 32.0 }),
            UnitDef("k", "K", Txt("Kelvin", "Kelvin"), { it - 273.15 }, { it + 273.15 }),
            UnitDef("r", "°R", Txt("Rankine", "Rankine"), { (it - 491.67) * 5.0 / 9.0 }, { (it + 273.15) * 9.0 / 5.0 }),
        ),
        "c", "f",
    )

    val VOLUME = UnitCategory(
        "volume", Txt("Hacim", "Volume"), R.drawable.birim_ic_cat_volume, 0xFF30B0C7.toInt(),
        listOf(
            lin("ml", "mL", "Mililitre", "Milliliter", 0.001),
            lin("cl", "cL", "Santilitre", "Centiliter", 0.01),
            lin("dl", "dL", "Desilitre", "Deciliter", 0.1),
            lin("l", "L", "Litre", "Liter", 1.0, "litre liter"),
            lin("m3", "m³", "Metreküp", "Cubic meter", 1000.0, "metre küp"),
            lin("cm3", "cm³", "Santimetreküp", "Cubic centimeter", 0.001, "cc"),
            lin("trglass", "s.b.", "Su bardağı (200 mL)", "Turkish water glass (200 mL)", 0.2, "bardak glass"),
            lin("trtea", "ç.b.", "Çay bardağı (100 mL)", "Turkish tea glass (100 mL)", 0.1, "bardak glass"),
            lin("trtbsp", "y.k.", "Yemek kaşığı (15 mL)", "Tablespoon (15 mL)", 0.015, "kaşık spoon"),
            lin("trdsp", "t.k.", "Tatlı kaşığı (10 mL)", "Dessert spoon (10 mL)", 0.01, "kaşık spoon"),
            lin("trtsp", "ç.k.", "Çay kaşığı (5 mL)", "Teaspoon (5 mL)", 0.005, "kaşık spoon"),
            lin("cup", "cup", "Cup (ABD)", "Cup (US)", 0.2365882365, "fincan"),
            lin("floz", "fl oz", "Sıvı ons (ABD)", "Fluid ounce (US)", 0.0295735295625),
            lin("pt", "pt", "Pint (ABD)", "Pint (US)", 0.473176473),
            lin("qt", "qt", "Quart (ABD)", "Quart (US)", 0.946352946),
            lin("gal", "gal", "Galon (ABD)", "Gallon (US)", 3.785411784, "gallon"),
            lin("ukpt", "UK pt", "Pint (İngiltere)", "Pint (UK)", 0.56826125),
            lin("ukgal", "UK gal", "Galon (İngiltere)", "Gallon (UK)", 4.54609, "gallon"),
            lin("bbl", "bbl", "Varil (petrol)", "Barrel (oil)", 158.987294928, "barrel"),
        ),
        "l", "gal",
    )

    val AREA = UnitCategory(
        "area", Txt("Alan", "Area"), R.drawable.birim_ic_cat_area, 0xFF5856D6.toInt(),
        listOf(
            lin("mm2", "mm²", "Milimetrekare", "Square millimeter", 1e-6),
            lin("cm2", "cm²", "Santimetrekare", "Square centimeter", 1e-4),
            lin("m2", "m²", "Metrekare", "Square meter", 1.0, "metre kare"),
            lin("donum", "dönüm", "Dönüm", "Dönüm (1000 m²)", 1000.0, "donum dekar"),
            lin("ha", "ha", "Hektar", "Hectare", 1e4),
            lin("km2", "km²", "Kilometrekare", "Square kilometer", 1e6),
            lin("in2", "in²", "İnçkare", "Square inch", 0.00064516),
            lin("ft2", "ft²", "Fitkare", "Square foot", 0.09290304, "sqft"),
            lin("yd2", "yd²", "Yardakare", "Square yard", 0.83612736),
            lin("acre", "ac", "Akre", "Acre", 4046.8564224),
            lin("mi2", "mi²", "Milkare", "Square mile", 2589988.110336),
        ),
        "m2", "ft2",
    )

    val SPEED = UnitCategory(
        "speed", Txt("Hız", "Speed"), R.drawable.birim_ic_cat_speed, 0xFFFF9500.toInt(),
        listOf(
            lin("kmh", "km/h", "Kilometre/saat", "Kilometers per hour", 1.0 / 3.6, "kmh km/h"),
            lin("ms", "m/s", "Metre/saniye", "Meters per second", 1.0, "m/s"),
            lin("mph", "mph", "Mil/saat", "Miles per hour", 0.44704),
            lin("kn", "kn", "Knot (deniz mili/saat)", "Knot", 1852.0 / 3600.0, "knot düğüm"),
            lin("fts", "ft/s", "Fit/saniye", "Feet per second", 0.3048),
            lin("mach", "Mach", "Mach (ses hızı)", "Mach (speed of sound)", 343.0, "ses sound"),
        ),
        "kmh", "mph",
    )

    val DATA = UnitCategory(
        "data", Txt("Veri boyutu", "Data size"), R.drawable.birim_ic_cat_data, 0xFF8E8E93.toInt(),
        listOf(
            lin("bit", "bit", "Bit", "Bit", 0.125),
            lin("b", "B", "Bayt", "Byte", 1.0, "byte"),
            lin("kb", "KB", "Kilobayt", "Kilobyte", 1e3),
            lin("mb", "MB", "Megabayt", "Megabyte", 1e6),
            lin("gb", "GB", "Gigabayt", "Gigabyte", 1e9),
            lin("tb", "TB", "Terabayt", "Terabyte", 1e12),
            lin("pb", "PB", "Petabayt", "Petabyte", 1e15),
            lin("kib", "KiB", "Kibibayt (1024)", "Kibibyte (1024)", 1024.0),
            lin("mib", "MiB", "Mebibayt", "Mebibyte", 1048576.0),
            lin("gib", "GiB", "Gibibayt", "Gibibyte", 1073741824.0),
            lin("tib", "TiB", "Tebibayt", "Tebibyte", 1099511627776.0),
            lin("kbit", "kbit", "Kilobit", "Kilobit", 125.0),
            lin("mbit", "Mbit", "Megabit", "Megabit", 125000.0, "mbps internet"),
            lin("gbit", "Gbit", "Gigabit", "Gigabit", 1.25e8),
        ),
        "gb", "mb",
    )

    val TIME = UnitCategory(
        "time", Txt("Zaman", "Time"), R.drawable.birim_ic_cat_time, 0xFFFF2D55.toInt(),
        listOf(
            lin("ms", "ms", "Milisaniye", "Millisecond", 0.001),
            lin("s", "s", "Saniye", "Second", 1.0, "second"),
            lin("min", "min", "Dakika", "Minute", 60.0, "minute"),
            lin("h", "h", "Saat", "Hour", 3600.0, "hour"),
            lin("d", "d", "Gün", "Day", 86400.0, "day"),
            lin("wk", "wk", "Hafta", "Week", 604800.0, "week"),
            lin("mo", "mo", "Ay (ortalama)", "Month (average)", 2629746.0, "month"),
            lin("yr", "yr", "Yıl", "Year", 31556952.0, "year"),
            lin("dec", "dec", "On yıl", "Decade", 315569520.0),
            lin("cen", "c", "Yüzyıl", "Century", 3155695200.0),
            lin("us", "µs", "Mikrosaniye", "Microsecond", 1e-6),
            lin("ns", "ns", "Nanosaniye", "Nanosecond", 1e-9),
        ),
        "h", "min",
    )

    val PRESSURE = UnitCategory(
        "pressure", Txt("Basınç", "Pressure"), R.drawable.birim_ic_cat_pressure, 0xFF0A84FF.toInt(),
        listOf(
            lin("pa", "Pa", "Paskal", "Pascal", 1.0),
            lin("hpa", "hPa", "Hektopaskal", "Hectopascal", 100.0),
            lin("kpa", "kPa", "Kilopaskal", "Kilopascal", 1000.0),
            lin("mpa", "MPa", "Megapaskal", "Megapascal", 1e6),
            lin("bar", "bar", "Bar", "Bar", 1e5, "lastik tyre tire"),
            lin("mbar", "mbar", "Milibar", "Millibar", 100.0),
            lin("atm", "atm", "Atmosfer", "Atmosphere", 101325.0),
            lin("psi", "psi", "PSI", "PSI", 6894.757293168, "lastik tyre tire"),
            lin("mmhg", "mmHg", "Milimetre cıva", "Millimeter of mercury", 133.322387415, "tansiyon"),
            lin("inhg", "inHg", "İnç cıva", "Inch of mercury", 3386.389),
        ),
        "bar", "psi",
    )

    val ENERGY = UnitCategory(
        "energy", Txt("Enerji", "Energy"), R.drawable.birim_ic_cat_energy, 0xFFF2B100.toInt(),
        listOf(
            lin("j", "J", "Jul", "Joule", 1.0),
            lin("kj", "kJ", "Kilojul", "Kilojoule", 1000.0),
            lin("mj", "MJ", "Megajul", "Megajoule", 1e6),
            lin("cal", "cal", "Kalori", "Calorie", 4.184),
            lin("kcal", "kcal", "Kilokalori", "Kilocalorie", 4184.0, "kalori calorie besin"),
            lin("wh", "Wh", "Watt-saat", "Watt-hour", 3600.0),
            lin("kwh", "kWh", "Kilowatt-saat", "Kilowatt-hour", 3.6e6, "elektrik"),
            lin("btu", "BTU", "BTU", "BTU", 1055.05585262, "klima"),
            lin("ev", "eV", "Elektronvolt", "Electronvolt", 1.602176634e-19),
            lin("ftlb", "ft·lbf", "Fit-libre kuvvet", "Foot-pound", 1.3558179483),
        ),
        "kcal", "kj",
    )

    val POWER = UnitCategory(
        "power", Txt("Güç", "Power"), R.drawable.birim_ic_cat_power, 0xFFFF9500.toInt(),
        listOf(
            lin("w", "W", "Watt", "Watt", 1.0),
            lin("kw", "kW", "Kilowatt", "Kilowatt", 1000.0),
            lin("mw", "MW", "Megawatt", "Megawatt", 1e6),
            lin("hp", "HP", "Beygir gücü (PS)", "Metric horsepower (PS)", 735.49875, "beygir horse ps"),
            lin("bhp", "hp", "Beygir gücü (mekanik)", "Mechanical horsepower", 745.69987158227022, "beygir horse"),
            lin("btuh", "BTU/h", "BTU/saat", "BTU per hour", 0.29307107017, "klima"),
            lin("kcalh", "kcal/h", "Kilokalori/saat", "Kilocalorie per hour", 1.163),
        ),
        "kw", "hp",
    )

    val ANGLE = UnitCategory(
        "angle", Txt("Açı", "Angle"), R.drawable.birim_ic_cat_angle, 0xFF5856D6.toInt(),
        listOf(
            lin("deg", "°", "Derece", "Degree", 1.0),
            lin("rad", "rad", "Radyan", "Radian", 180.0 / Math.PI),
            lin("grad", "grad", "Grad", "Gradian", 0.9),
            lin("arcmin", "′", "Açı dakikası", "Arcminute", 1.0 / 60.0),
            lin("arcsec", "″", "Açı saniyesi", "Arcsecond", 1.0 / 3600.0),
            lin("turn", "rev", "Tam tur", "Turn", 360.0),
        ),
        "deg", "rad",
    )

    val FUEL = UnitCategory(
        "fuel", Txt("Yakıt tüketimi", "Fuel economy"), R.drawable.birim_ic_cat_fuel, 0xFF30B158.toInt(),
        listOf(
            lin("l100", "L/100 km", "Litre/100 km", "Liters per 100 km", 1.0, "yakıt benzin"),
            inv("kml", "km/L", "Kilometre/litre", "Kilometers per liter", 100.0),
            inv("mpg", "mpg", "Mil/galon (ABD)", "Miles per gallon (US)", 235.2145833),
            inv("ukmpg", "UK mpg", "Mil/galon (İngiltere)", "Miles per gallon (UK)", 282.4809363),
        ),
        "l100", "kml",
    )

    val ALL: List<UnitCategory> = listOf(
        LENGTH, MASS, TEMPERATURE, VOLUME, AREA, SPEED, DATA, TIME, PRESSURE, ENERGY, POWER, ANGLE, FUEL,
    )

    fun category(id: String?): UnitCategory? = ALL.firstOrNull { it.id == id }

    fun convert(cat: UnitCategory, from: UnitDef, to: UnitDef, value: Double): Double {
        if (from.id == to.id) return value
        return to.fromBase(from.toBase(value))
    }

    fun convert(catId: String, fromId: String, toId: String, value: Double): Double? {
        val c = category(catId) ?: return null
        val f = c.unit(fromId) ?: return null
        val t = c.unit(toId) ?: return null
        return convert(c, f, t, value)
    }
}
