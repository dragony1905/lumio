package com.dragony.lumio.su.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dragony.lumio.core.LumioPrefs
import com.dragony.lumio.su.R
import com.dragony.lumio.su.data.SuSettings
import com.dragony.lumio.su.data.SuStore
import com.dragony.lumio.su.data.SuUnits
import com.dragony.lumio.su.ui.MainActivity
import java.util.Locale

/** The reminder notification with its "+250 ml" button. */
object SuNotifier {
    const val CHANNEL = "su_reminders"
    const val NOTIFICATION_ID = 7301
    const val QUICK_ML = 250

    /** Strings in the language picked in Lumio's settings, also from a receiver. */
    fun localized(ctx: Context): Context {
        val tag = LumioPrefs.language(ctx)
        if (tag.isBlank()) return ctx
        val config = Configuration(ctx.resources.configuration)
        config.setLocale(Locale.forLanguageTag(tag))
        return ctx.createConfigurationContext(config)
    }

    fun createChannel(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val c = localized(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL,
            c.getString(R.string.su_channel_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = c.getString(R.string.su_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx,
        7303,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun showReminder(context: Context) {
        val ctx = context.applicationContext
        createChannel(ctx)
        val c = localized(ctx)
        val unit = SuSettings.unit(ctx)
        val total = SuStore.totalOn(ctx, SuStore.today())
        val goal = SuSettings.goal(ctx)
        val add = PendingIntent.getBroadcast(
            ctx,
            7304,
            Intent(ctx, SuActionReceiver::class.java)
                .setAction(SuActionReceiver.ACTION_ADD)
                .putExtra(SuActionReceiver.EXTRA_ML, QUICK_ML),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.su_ic_notification)
            .setContentTitle(c.getString(R.string.su_notif_title))
            .setContentText(c.getString(R.string.su_notif_text, SuUnits.format(total, unit), SuUnits.format(goal, unit)))
            .setProgress(goal, total.coerceAtMost(goal), false)
            .setColor(0xFF2563EB.toInt())
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp(ctx))
            .addAction(R.drawable.su_ic_plus, c.getString(R.string.su_notif_action, SuUnits.format(QUICK_ML, unit)), add)
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n)
        } catch (e: SecurityException) {
            // Permission was revoked in the meantime
        }
    }

    /** Replaces the reminder with a short confirmation after the "+250 ml" button. */
    fun showAdded(context: Context, ml: Int) {
        val ctx = context.applicationContext
        val c = localized(ctx)
        val unit = SuSettings.unit(ctx)
        val total = SuStore.totalOn(ctx, SuStore.today())
        val goal = SuSettings.goal(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.su_ic_notification)
            .setContentTitle(
                c.getString(R.string.su_notif_added, SuUnits.format(ml, unit), SuUnits.format(total, unit), SuUnits.format(goal, unit)),
            )
            .setProgress(goal, total.coerceAtMost(goal), false)
            .setColor(0xFF2563EB.toInt())
            .setSilent(true)
            .setAutoCancel(true)
            .setTimeoutAfter(4_000L)
            .setContentIntent(openApp(ctx))
            .build()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            NotificationManagerCompat.from(ctx).notify(NOTIFICATION_ID, n)
        } catch (e: SecurityException) {
            NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)
        }
    }

    fun cancel(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(NOTIFICATION_ID)
}
