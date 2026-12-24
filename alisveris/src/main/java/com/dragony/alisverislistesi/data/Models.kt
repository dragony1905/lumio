package com.dragony.alisverislistesi.data

data class Item(
    val id: Long,
    var name: String,
    var qty: String = "",
    var category: String = "other",
    var note: String = "",
    var checked: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
    var checkedAt: Long = 0L,
)

data class ShopList(
    val id: Long,
    var name: String,
    var color: Int = 0,
    val items: MutableList<Item> = mutableListOf(),
    val createdAt: Long = System.currentTimeMillis(),
    var updatedAt: Long = System.currentTimeMillis(),
) {
    val total: Int get() = items.size
    val done: Int get() = items.count { it.checked }
    val left: Int get() = total - done
}

/** Sık alınan ürün: adı, son kategorisi ve kaç kez eklendiği. */
data class Frequent(
    val key: String,
    val name: String,
    val category: String,
    val count: Int,
    val last: Long,
)
