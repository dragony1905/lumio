package com.dragony.onemligunler.remind

import android.Manifest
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
import com.dragony.onemligunler.R
import com.dragony.onemligunler.data.GunDates
import com.dragony.onemligunler.data.GunEvent
import com.dragony.onemligunler.data.GunKind
import com.dragony.onemligunler.data.GunPrefs
import com.dragony.onemligunler.ui.EditActivity
import com.dragony.onemligunler.ui.MainActivity
import com.dragony.onemligunler.ui.GunText

/** The reminder notifications ("Tomorrow: Mom's birthday, turns 60"). */
object GunNotifier {

    const val CHANNEL = "gun_reminders"
    private const val TAG = "gun"

    fun createChannels(base: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val ctx = GunPrefs.localized(base)
        val nm = base.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CHANNEL, ctx.getString(R.string.gun_channel), NotificationManager.IMPORTANCE_HIGH,
        ).apply { description = ctx.getString(R.string.gun_channel_desc) }
        nm.createNotificationChannel(ch)
    }

    fun canPost(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun notificationId(e: GunEvent, offset: Int): Int = (e.id * 64 + offset).toInt()

    fun show(base: Context, due: GunReminders.Due) {
        if (!canPost(base)) return
        val ctx = GunPrefs.localized(base)
        val e = due.event
        val title = "${e.kind.emoji}  ${e.title}"
        val left = java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.now(), due.date).coerceAtLeast(0)
        val whenText = GunText.relative(ctx, left)
        val kindText = GunText.kindLabel(ctx, e.kind)
        val count = GunDates.countAtNext(e, due.date)
        val parts = mutableListOf("$whenText · $kindText")
        if (count != null) parts += GunText.countPhrase(ctx, e.kind, count)
        if (left > 0) parts += GunText.longDate(ctx, due.date)
        val text = parts.joinToString(" · ")
        val big = if (e.note.isNotBlank()) text + "\n" + e.note.trim() else text

        val open = PendingIntent.getActivity(
            base, notificationId(e, due.offset),
            Intent(base, EditActivity::class.java).putExtra(EditActivity.EXTRA_ID, e.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(base, CHANNEL)
            .setSmallIcon(R.drawable.gun_ic_stat)
            .setColor(if (e.kind == GunKind.OTHER) GunPrefs.accentColor(base) else e.kind.color)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(big))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setWhen(due.at)
            .setShowWhen(true)
            .build()
        try {
            NotificationManagerCompat.from(base).notify(TAG, notificationId(e, due.offset), n)
        } catch (se: SecurityException) {
            // permission was taken away in the meantime
        }
    }

    /** A sample reminder for the soonest day, from Settings ("Send a test notification"). */
    fun showTest(base: Context, e: GunEvent): Boolean {
        if (!canPost(base)) return false
        val date = GunDates.next(e)
        val days = GunDates.daysUntil(e).coerceAtLeast(0).toInt()
        show(base, GunReminders.Due(e, date, days, System.currentTimeMillis()))
        return true
    }

    @Suppress("unused")
    private fun mainIntent(ctx: Context) = Intent(ctx, MainActivity::class.java)
}
