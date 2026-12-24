package com.dragony.depremcantasi.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.dragony.depremcantasi.data.Settings
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Günde bir kez (sabah 10 civarı) çantadaki eşyaların tarihine bakar.
 * Tam saat gerekmediği için kesin alarm izni istemez.
 */
object Scheduler {
    private const val REQ = 4201

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, REQ, Intent(ctx, ExpiryReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx)
        am.cancel(pi)
        if (!Settings.dailyCheck(ctx)) return
        val zone = ZoneId.systemDefault()
        var first = ZonedDateTime.of(LocalDate.now(zone), LocalTime.of(10, 0), zone)
        if (!first.isAfter(ZonedDateTime.now(zone))) first = first.plusDays(1)
        am.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            first.toInstant().toEpochMilli(),
            AlarmManager.INTERVAL_DAY,
            pi
        )
    }
}
