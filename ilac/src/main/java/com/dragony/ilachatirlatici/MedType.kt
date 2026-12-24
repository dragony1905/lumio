package com.dragony.ilachatirlatici

/** İlaç türleri ve simgeleri */
object MedType {
    val keys = listOf("pill", "capsule", "syrup", "drops", "injection", "cream", "inhaler", "vitamin")

    fun icon(key: String): Int = when (key) {
        "capsule" -> R.drawable.ilac_med_capsule
        "syrup" -> R.drawable.ilac_med_syrup
        "drops" -> R.drawable.ilac_med_drops
        "injection" -> R.drawable.ilac_med_injection
        "cream" -> R.drawable.ilac_med_cream
        "inhaler" -> R.drawable.ilac_med_inhaler
        "vitamin" -> R.drawable.ilac_med_vitamin
        else -> R.drawable.ilac_med_pill
    }

    fun label(key: String): Int = when (key) {
        "capsule" -> R.string.ilac_type_capsule
        "syrup" -> R.string.ilac_type_syrup
        "drops" -> R.string.ilac_type_drops
        "injection" -> R.string.ilac_type_injection
        "cream" -> R.string.ilac_type_cream
        "inhaler" -> R.string.ilac_type_inhaler
        "vitamin" -> R.string.ilac_type_vitamin
        else -> R.string.ilac_type_pill
    }
}
