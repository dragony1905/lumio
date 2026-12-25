package com.dragony.onemligunler.remind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.dragony.onemligunler.data.GunDates
import com.dragony.onemligunler.data.GunEvent
import com.dragony.onemligunler.data.GunPrefs
import com.dragony.onemligunler.data.GunStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Reminder timing. One alarm is kept for the earliest reminder still to come; when it fires
 * (or the app opens, or the phone restarts) every reminder whose moment fell between the last
 * check and now is shown, then the next alarm is set. No exact-alarm permission is needed:
 * setAndAllowWhileIdle may arrive a few minutes late, which is fine for date reminders.
 */
object GunReminders {

    /** One reminder moment: [event]'s occurrence on [date], [offset] days before it. */
    data class Due(val event: GunEvent, val date: LocalDate, val offset: Int, val at: Long)

    private fun millis(date: LocalDate, minuteOfDay: Int): Long =
        LocalDateTime.of(date, java.time.LocalTime.of(minuteOfDay / 60, minuteOfDay % 60))
            .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Occurrences worth looking at around [from]: the next one and, for yearly days, the one after. */
    private fun occurrences(e: GunEvent, from: LocalDate): List<LocalDate> {
        val first = GunDates.next(e, from)
        return if (e.yearly) listOf(first, GunDates.inYear(e, first.year + 1)) else listOf(first)
    }

    /** Reminder moments in (afterMillis, untilMillis], for occurrences not yet past. */
    fun dueBetween(ctx: Context, afterMillis: Long, untilMillis: Long): List<Due> {
        val minute = GunPrefs.remindMinute(ctx)
        val today = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val start = java.time.Instant.ofEpochMilli(afterMillis).atZone(zone).toLocalDate()
        val out = ArrayList<Due>()
        for (e in GunStore.all(ctx)) {
            for (date in occurrences(e, start)) {
                if (date.isBefore(today)) continue
                for (off in e.reminders) {
                    val at = millis(date.minusDays(off.toLong()), minute)
                    if (at in (afterMillis + 1)..untilMillis) out += Due(e, date, off, at)
                }
            }
        }
        return out.sortedBy { it.at }
    }

    /** The earliest reminder moment after [now], or null when there is none. */
    fun nextMoment(ctx: Context, now: Long = System.currentTimeMillis()): Long? {
        val minute = GunPrefs.remindMinute(ctx)
        val today = LocalDate.now()
        var best: Long? = null
        for (e in GunStore.all(ctx)) {
            for (date in occurrences(e, today)) {
                if (date.isBefore(today)) continue
                for (off in e.reminders) {
                    val at = millis(date.minusDays(off.toLong()), minute)
                    if (at > now && (best == null || at < best)) best = at
                }
            }
        }
        return best
    }

    /**
     * Shows what came due since the last check (when [notifyMissed]) and sets the next alarm.
     * Called on app start, from the alarm, after a restart and when the clock changes.
     */
    fun sync(ctx: Context, notifyMissed: Boolean = true) {
        val app = ctx.applicationContext
        val now = System.currentTimeMillis()
        val last = GunPrefs.lastCheck(app)
        if (last == 0L) {
            GunPrefs.setLastCheck(app, now)
        } else if (now > last) {
            if (notifyMissed) {
                // Skip reminders for days already gone; a phone that was off for a week
                // should not flood the shade.
                dueBetween(app, last, now)
                    .groupBy { it.event.id to it.date }
                    .values.map { it.last() }
                    .forEach { GunNotifier.show(app, it) }
            }
            GunPrefs.setLastCheck(app, now)
        }
        schedule(app)
    }

    /** Sets (or clears) the single alarm for the next reminder moment. */
    fun schedule(ctx: Context) {
        val app = ctx.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            app, 1, Intent(app, GunAlarmReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val at = nextMoment(app)
        if (at == null) {
            am.cancel(pi)
            return
        }
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: Exception) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    const val ACTION_FIRE = "com.dragony.onemligunler.action.REMIND"
}
