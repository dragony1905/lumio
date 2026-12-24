package com.dragony.faturatakibi.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.dragony.faturatakibi.data.Settings
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Her gün belirlenen saatte bir kontrol alarmı kurar.
 * Tam zamanlı alarm izni GEREKMEZ: fatura için birkaç dakikalık oynama sorun değil.
 */
object Scheduler {
    private const val REQ_DAILY = 1001

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = dailyIntent(ctx)
        if (!Settings.notificationsOn(ctx)) {
            am.cancel(pi)
            return
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, nextTrigger(ctx), pi)
    }

    fun nextTrigger(ctx: Context): Long {
        val minute = Settings.reminderMinute(ctx)
        val zone = ZoneId.systemDefault()
        val now = LocalDateTime.now()
        var at = LocalDate.now().atStartOfDay().plusMinutes(minute.toLong())
        if (!at.isAfter(now)) at = at.plusDays(1)
        return at.atZone(zone).toInstant().toEpochMilli()
    }

    /** Bugünün hatırlatma saati geçtiyse ve bugün kontrol yapılmadıysa true. */
    fun missedToday(ctx: Context): Boolean {
        val minute = Settings.reminderMinute(ctx)
        val at = LocalDate.now().atStartOfDay().plusMinutes(minute.toLong())
        return LocalDateTime.now().isAfter(at) && Settings.lastCheckDay(ctx) != LocalDate.now().toEpochDay()
    }

    private fun dailyIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, REQ_DAILY,
            Intent(ctx, ReminderReceiver::class.java).setAction(ReminderReceiver.ACTION_DAILY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
