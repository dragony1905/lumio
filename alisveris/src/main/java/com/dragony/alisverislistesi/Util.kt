package com.dragony.alisverislistesi

object Palette {
    val colors = intArrayOf(
        0xFF16A34A.toInt(), // yeşil
        0xFF0A84FF.toInt(), // mavi
        0xFFFF9500.toInt(), // turuncu
        0xFFFF2D55.toInt(), // pembe
        0xFFAF52DE.toInt(), // mor
        0xFF30B0C7.toInt(), // turkuaz
        0xFFD4A017.toInt(), // hardal
    )

    fun of(index: Int): Int = colors[((index % colors.size) + colors.size) % colors.size]
}
