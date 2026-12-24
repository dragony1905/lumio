package com.dragony.sutakibi.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.dragony.sutakibi.data.SuSettings
import com.dragony.sutakibi.data.SuStore
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Reminders every N minutes between the start and end hour. Uses inexact alarms only
 * (setAndAllowWhileIdle), so no exact-alarm permission is needed; a reminder may arrive a few
 * minutes late, which is fine for drinking water.
 */
object SuReminders {
    private const val REQ = 7302

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx.applicationContext,
        REQ,
        Intent(ctx.applicationContext, SuReminderReceiver::class.java).setAction(SuReminderReceiver.ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Cancels and, if reminders are on, sets the next one. Safe to call any time. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx)
        am.cancel(pi)
        if (!SuSettings.remindersOn(ctx)) return
        val next = nextTime(
            ZonedDateTime.now(),
            SuSettings.startHour(ctx),
            SuSettings.endHour(ctx),
            SuSettings.interval(ctx),
        )
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pi)
        } catch (e: Exception) {
            // Some devices limit the number of alarms; fall back to a plain inexact one
            am.set(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pi)
        }
    }

    /** The first reminder slot after [now]: start, start + interval, ... up to the end hour. */
    fun nextTime(now: ZonedDateTime, startHour: Int, endHour: Int, intervalMin: Int): ZonedDateTime {
        val step = intervalMin.coerceAtLeast(15).toLong()
        val limit = now.plusSeconds(30)
        for (dayOffset in 0L..1L) {
            val date = now.toLocalDate().plusDays(dayOffset)
            val start = date.atTime(LocalTime.of(startHour, 0)).atZone(now.zone)
            val end = date.atTime(LocalTime.of(endHour, 0)).atZone(now.zone)
            var t = start
            while (!t.isAfter(end)) {
                if (t.isAfter(limit)) return t
                t = t.plusMinutes(step)
            }
        }
        return now.toLocalDate().plusDays(2).atTime(LocalTime.of(startHour, 0)).atZone(now.zone)
    }

    /** Whether a reminder that fires now should be shown. */
    fun shouldNotify(ctx: Context, now: ZonedDateTime = ZonedDateTime.now()): Boolean {
        if (!SuSettings.remindersOn(ctx)) return false
        val hour = now.hour
        val start = SuSettings.startHour(ctx)
        val end = SuSettings.endHour(ctx)
        val minutes = hour * 60 + now.minute
        // Inexact alarms can be late; allow 20 minutes past the end hour
        if (minutes < start * 60 - 5 || minutes > end * 60 + 20) return false
        if (SuStore.totalOn(ctx, now.toLocalDate()) >= SuSettings.goal(ctx)) return false
        val last = SuStore.lastEntryTime(ctx)
        val quiet = minOf(SuSettings.interval(ctx) / 2, 45) * 60_000L
        if (last != null && System.currentTimeMillis() - last < quiet) return false
        return true
    }
}
