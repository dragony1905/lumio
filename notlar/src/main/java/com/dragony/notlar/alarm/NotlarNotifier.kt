package com.dragony.notlar.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dragony.notlar.R
import com.dragony.notlar.data.Entry
import com.dragony.notlar.data.NotlarPrefs
import com.dragony.notlar.ui.EditorActivity

/** The task reminder notification with its "Done" and "Snooze 10 min" buttons. */
object NotlarNotifier {

    const val CHANNEL = "notlar_reminders"
    const val ACTION_CHANGED = "com.dragony.notlar.CHANGED"

    /** [localize] false when [ctx] already carries the wanted language (Settings' language switch). */
    fun createChannels(ctx: Context, localize: Boolean = true) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val c = if (localize) NotlarPrefs.localized(ctx) else ctx
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, c.getString(R.string.notlar_channel), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.notlar_channel_desc)
                enableVibration(true)
            }
        )
    }

    fun canPost(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun notificationId(id: String) = id.hashCode()

    fun cancel(ctx: Context, id: String) {
        NotificationManagerCompat.from(ctx).cancel(notificationId(id))
    }

    /** Tells an open list screen to reload (a task was finished from the notification). */
    fun notifyChanged(ctx: Context) {
        ctx.sendBroadcast(Intent(ACTION_CHANGED).setPackage(ctx.packageName))
    }

    @SuppressLint("MissingPermission")
    fun showReminder(context: Context, e: Entry) {
        val ctx = context.applicationContext
        if (!canPost(ctx)) return
        createChannels(ctx)
        val c = NotlarPrefs.localized(ctx)
        val code = notificationId(e.id)

        val open = PendingIntent.getActivity(
            ctx, code,
            EditorActivity.openIntent(ctx, e.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun action(act: String, req: Int) = PendingIntent.getBroadcast(
            ctx, req,
            Intent(ctx, NotlarReminderReceiver::class.java).setAction(act)
                .putExtra(NotlarReminderReceiver.EXTRA_ID, e.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val title = e.title.ifBlank { c.getString(R.string.notlar_untitled_task) }
        val text = e.body.trim().ifBlank { c.getString(R.string.notlar_notif_due_now) }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.notlar_ic_stat)
            .setColor(NotlarPrefs.accentColor(ctx))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, c.getString(R.string.notlar_notif_done), action(NotlarReminderReceiver.ACTION_DONE, code + 1))
            .addAction(
                0,
                c.getString(R.string.notlar_notif_snooze, NotlarReminders.SNOOZE_MIN),
                action(NotlarReminderReceiver.ACTION_SNOOZE, code + 2),
            )
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(code, n)
        } catch (_: SecurityException) {
        }
    }
}
