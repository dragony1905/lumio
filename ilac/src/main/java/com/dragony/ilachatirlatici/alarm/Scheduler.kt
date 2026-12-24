package com.dragony.ilachatirlatici.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.dragony.ilachatirlatici.TimeUtil
import com.dragony.ilachatirlatici.data.Medication
import com.dragony.ilachatirlatici.data.Settings
import com.dragony.ilachatirlatici.data.Store

object Scheduler {
    const val ACTION_FIRE = "com.dragony.ilachatirlatici.FIRE"
    const val ACTION_SNOOZE_FIRE = "com.dragony.ilachatirlatici.SNOOZE_FIRE"
    const val ACTION_MISSED = "com.dragony.ilachatirlatici.MISSED"
    const val EXTRA_MED = "med"
    const val EXTRA_AT = "at"
    const val EXTRA_MINUTE = "minute"

    private const val MAX_SLOTS = 24

    private fun am(ctx: Context) = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am(ctx).canScheduleExactAlarms()

    private fun set(ctx: Context, at: Long, pi: PendingIntent) {
        val am = am(ctx)
        try {
            if (canExact(ctx)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun broadcast(ctx: Context, action: String, uri: String, build: (Intent) -> Unit = {}): PendingIntent {
        val intent = Intent(ctx, AlarmReceiver::class.java).apply {
            this.action = action
            data = Uri.parse(uri)
            build(this)
        }
        return PendingIntent.getBroadcast(
            ctx, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun firePi(ctx: Context, medId: Int, slot: Int, at: Long = 0L, minute: Int = 0) =
        broadcast(ctx, ACTION_FIRE, "ilac://fire/$medId/$slot") {
            it.putExtra(EXTRA_MED, medId)
            it.putExtra(EXTRA_AT, at)
            it.putExtra(EXTRA_MINUTE, minute)
        }

    private fun missedPi(ctx: Context, medId: Int, at: Long) =
        broadcast(ctx, ACTION_MISSED, "ilac://missed/$medId/$at") {
            it.putExtra(EXTRA_MED, medId)
            it.putExtra(EXTRA_AT, at)
        }

    private fun snoozePi(ctx: Context, medId: Int, at: Long) =
        broadcast(ctx, ACTION_SNOOZE_FIRE, "ilac://snooze/$medId/$at") {
            it.putExtra(EXTRA_MED, medId)
            it.putExtra(EXTRA_AT, at)
        }

    fun rescheduleAll(ctx: Context) {
        Store.meds(ctx).forEach { schedule(ctx, it) }
    }

    /** İlacın her saati için bir sonraki alarmı kurar. */
    fun schedule(ctx: Context, med: Medication, after: Long = System.currentTimeMillis()) {
        cancel(ctx, med.id)
        if (!med.active) return
        med.times.sorted().take(MAX_SLOTS).forEachIndexed { slot, minute ->
            val at = TimeUtil.next(med, minute, after) ?: return@forEachIndexed
            set(ctx, at, firePi(ctx, med.id, slot, at, minute))
        }
    }

    fun cancel(ctx: Context, medId: Int) {
        val am = am(ctx)
        for (slot in 0 until MAX_SLOTS) {
            val pi = firePi(ctx, medId, slot)
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun scheduleMissedCheck(ctx: Context, medId: Int, at: Long, from: Long = at) {
        val delay = Settings.missedAfterMinutes(ctx) * 60_000L
        set(ctx, maxOf(from, System.currentTimeMillis()) + delay, missedPi(ctx, medId, at))
    }

    fun cancelMissedCheck(ctx: Context, medId: Int, at: Long) {
        val pi = missedPi(ctx, medId, at)
        am(ctx).cancel(pi)
        pi.cancel()
    }

    fun snooze(ctx: Context, medId: Int, at: Long) {
        val fireAt = System.currentTimeMillis() + Settings.snoozeMinutes(ctx) * 60_000L
        set(ctx, fireAt, snoozePi(ctx, medId, at))
        cancelMissedCheck(ctx, medId, at)
        scheduleMissedCheck(ctx, medId, at, from = fireAt)
    }

    fun cancelSnooze(ctx: Context, medId: Int, at: Long) {
        val pi = snoozePi(ctx, medId, at)
        am(ctx).cancel(pi)
        pi.cancel()
    }
}
