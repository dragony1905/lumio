package com.dragony.ilachatirlatici.data

import java.time.DayOfWeek

enum class DoseStatus { TAKEN, SKIPPED, MISSED }

/**
 * Bir ilaç. [times] günün dakikası olarak tutulur (ör. 08:30 = 510).
 * [days] haftanın günleri için bit maskesi: Pazartesi = bit 0 ... Pazar = bit 6.
 * [stock] kalan adet; -1 ise takip edilmez.
 */
data class Medication(
    val id: Int,
    var name: String,
    var dose: String,
    var note: String,
    var times: MutableList<Int>,
    var days: Int,
    var color: Int,
    var active: Boolean = true,
    var stock: Int = -1,
    var type: String = "pill",
) {
    fun takesOn(day: DayOfWeek): Boolean = days and (1 shl (day.value - 1)) != 0

    companion object {
        const val ALL_DAYS = 0b1111111
    }
}

/** Bir dozun kaydı: alındı, atlandı ya da kaçırıldı. */
data class DoseRecord(
    val medId: Int,
    val medName: String,
    val dose: String,
    val scheduledAt: Long,
    var status: DoseStatus,
    var actedAt: Long,
) {
    val key: String get() = keyOf(medId, scheduledAt)

    companion object {
        fun keyOf(medId: Int, scheduledAt: Long) = "$medId@$scheduledAt"
    }
}

/** Bugünün listesinde gösterilen tek bir doz. */
data class Occurrence(
    val med: Medication,
    val minuteOfDay: Int,
    val at: Long,
    val record: DoseRecord?,
)
