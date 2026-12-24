package com.dragony.notlar.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.dragony.notlar.data.Entry
import com.dragony.notlar.data.NotlarStore

/**
 * One alarm per task with a reminder. Exact when the phone allows it, so the reminder comes
 * at the minute that was picked; otherwise a close inexact one.
 */
object NotlarReminders {

    const val SNOOZE_MIN = 10

    fun requestCode(id: String): Int = id.hashCode()

    private fun pending(ctx: Context, id: String, create: Boolean): PendingIntent? {
        val intent = Intent(ctx.applicationContext, NotlarReminderReceiver::class.java)
            .setAction(NotlarReminderReceiver.ACTION_FIRE)
            .putExtra(NotlarReminderReceiver.EXTRA_ID, id)
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(ctx.applicationContext, requestCode(id), intent, flags)
    }

    fun cancel(ctx: Context, id: String) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        pending(ctx, id, false)?.let {
            am.cancel(it)
            it.cancel()
        }
    }

    /** Sets (or clears) the alarm for one entry after it was saved. */
    fun schedule(ctx: Context, e: Entry) {
        cancel(ctx, e.id)
        if (!e.isTask || !e.remind || e.done || e.due <= System.currentTimeMillis()) return
        setAt(ctx, e.id, e.due)
    }

    /** Rings again in [SNOOZE_MIN] minutes without moving the task's date. */
    fun snooze(ctx: Context, id: String) {
        setAt(ctx, id, System.currentTimeMillis() + SNOOZE_MIN * 60_000L)
    }

    private fun setAt(ctx: Context, id: String, at: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(ctx, id, true) ?: return
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: Exception) {
            am.set(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    /** Puts every future reminder back (after a restart, an update or a clock change). */
    fun syncAll(ctx: Context) {
        NotlarStore.all(ctx).forEach { schedule(ctx, it) }
    }
}
