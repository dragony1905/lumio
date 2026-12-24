package com.dragony.depremcantasi.data

import org.json.JSONObject
import java.time.LocalDate

enum class Category(val emoji: String) {
    WATER("💧"),
    FIRST_AID("🩹"),
    LIGHT("🔦"),
    CLOTHING("🧥"),
    DOCUMENTS("📄"),
    HYGIENE("🧼"),
    TOOLS("🧰");

    companion object {
        fun of(name: String?): Category = values().firstOrNull { it.name == name } ?: TOOLS
    }
}

enum class ExpiryState { NONE, OK, SOON, EXPIRED }

/**
 * Çantadaki bir eşya. Hazır listeden gelen eşyalarda [key] doludur ve [name] boş kalabilir;
 * bu sayede dil değişince adı da değişir.
 */
data class KitItem(
    val id: Long,
    val key: String?,
    val name: String,
    val category: Category,
    val qty: Int,
    val packed: Boolean,
    val expiry: LocalDate?,
) {
    fun expiryState(today: LocalDate, remindDays: Int): ExpiryState = when {
        expiry == null -> ExpiryState.NONE
        expiry.isBefore(today) -> ExpiryState.EXPIRED
        !expiry.isAfter(today.plusDays(remindDays.toLong())) -> ExpiryState.SOON
        else -> ExpiryState.OK
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("key", key ?: "")
        put("name", name)
        put("cat", category.name)
        put("qty", qty)
        put("packed", packed)
        if (expiry != null) put("exp", expiry.toEpochDay())
    }

    companion object {
        fun fromJson(o: JSONObject) = KitItem(
            id = o.getLong("id"),
            key = o.optString("key").ifBlank { null },
            name = o.optString("name"),
            category = Category.of(o.optString("cat")),
            qty = o.optInt("qty", 1).coerceAtLeast(1),
            packed = o.optBoolean("packed", false),
            expiry = if (o.has("exp")) LocalDate.ofEpochDay(o.getLong("exp")) else null,
        )
    }
}

data class Contact(val id: Long, val name: String, val phone: String) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("phone", phone)
    }

    companion object {
        fun fromJson(o: JSONObject) = Contact(o.getLong("id"), o.optString("name"), o.optString("phone"))
    }
}
