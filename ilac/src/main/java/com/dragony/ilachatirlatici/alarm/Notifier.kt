package com.dragony.ilachatirlatici.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dragony.ilachatirlatici.LocaleHelper
import com.dragony.ilachatirlatici.Palette
import com.dragony.ilachatirlatici.R
import com.dragony.ilachatirlatici.TimeUtil
import com.dragony.ilachatirlatici.data.DoseRecord
import com.dragony.ilachatirlatici.data.Medication
import com.dragony.ilachatirlatici.data.Settings
import com.dragony.ilachatirlatici.ui.MainActivity

object Notifier {
    const val CH_DOSE = "doses"
    const val CH_ALERT = "alerts"

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val dose = NotificationChannel(
            CH_DOSE, ctx.getString(R.string.ilac_channel_doses), NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = ctx.getString(R.string.ilac_channel_doses_desc)
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 700)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        val alert = NotificationChannel(
            CH_ALERT, ctx.getString(R.string.ilac_channel_alerts), NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = ctx.getString(R.string.ilac_channel_alerts_desc) }
        nm.createNotificationChannel(dose)
        nm.createNotificationChannel(alert)
    }

    fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    fun doseId(medId: Int, at: Long) = DoseRecord.keyOf(medId, at).hashCode()
    private fun missedId(medId: Int, at: Long) = doseId(medId, at) xor 0x5A5A5A
    private fun stockId(medId: Int) = 900_000 + medId

    private fun openApp(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0,
        Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun action(ctx: Context, action: String, medId: Int, at: Long): PendingIntent {
        val i = Intent(ctx, ActionReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("ilac://action/$action/$medId/$at")
            putExtra(Scheduler.EXTRA_MED, medId)
            putExtra(Scheduler.EXTRA_AT, at)
        }
        return PendingIntent.getBroadcast(
            ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    @Suppress("MissingPermission")
    fun showDose(context: Context, med: Medication, at: Long) {
        val ctx = LocaleHelper.wrap(context)
        if (!canNotify(ctx)) return
        val time = TimeUtil.fmtTime(at)
        val lines = buildList {
            add(if (med.dose.isNotBlank()) ctx.getString(R.string.ilac_notif_dose_text, med.dose, time) else time)
            if (med.note.isNotBlank()) add(med.note)
            if (med.stock in 0..Settings.lowStock(ctx)) add(ctx.getString(R.string.ilac_notif_stock_left, med.stock))
        }
        val n = NotificationCompat.Builder(ctx, CH_DOSE)
            .setSmallIcon(R.drawable.ilac_ic_stat_pill)
            .setColor(Palette.of(med.color))
            .setContentTitle(ctx.getString(R.string.ilac_notif_dose_title, med.name))
            .setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(at)
            .setShowWhen(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(false)
            .setContentIntent(openApp(ctx))
            .addAction(R.drawable.ilac_ic_check, ctx.getString(R.string.ilac_action_taken), action(ctx, ActionReceiver.TAKEN, med.id, at))
            .addAction(R.drawable.ilac_ic_snooze, ctx.getString(R.string.ilac_action_snooze_n, Settings.snoozeMinutes(ctx)), action(ctx, ActionReceiver.SNOOZE, med.id, at))
            .addAction(R.drawable.ilac_ic_skip, ctx.getString(R.string.ilac_action_skip), action(ctx, ActionReceiver.SKIP, med.id, at))
            .build()
        NotificationManagerCompat.from(ctx).notify(doseId(med.id, at), n)
    }

    fun cancelDose(ctx: Context, medId: Int, at: Long) {
        NotificationManagerCompat.from(ctx).cancel(doseId(medId, at))
    }

    fun familyShareIntent(ctx: Context, medName: String, at: Long): Intent {
        val family = Settings.familyName(ctx)
        val text = if (family.isNotBlank())
            ctx.getString(R.string.ilac_share_missed_named, family, medName, TimeUtil.fmtTime(at))
        else
            ctx.getString(R.string.ilac_share_missed, medName, TimeUtil.fmtTime(at))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        return Intent.createChooser(send, ctx.getString(R.string.ilac_share_title))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    @Suppress("MissingPermission")
    fun showMissed(context: Context, med: Medication, at: Long) {
        val ctx = LocaleHelper.wrap(context)
        if (!canNotify(ctx)) return
        val b = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ilac_ic_stat_pill)
            .setColor(Palette.of(med.color))
            .setContentTitle(ctx.getString(R.string.ilac_notif_missed_title, med.name))
            .setContentText(ctx.getString(R.string.ilac_notif_missed_text, TimeUtil.fmtTime(at)))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(R.drawable.ilac_ic_check, ctx.getString(R.string.ilac_action_taken_late), action(ctx, ActionReceiver.TAKEN, med.id, at))
        if (Settings.familyName(ctx).isNotBlank()) {
            val share = PendingIntent.getActivity(
                ctx, missedId(med.id, at), familyShareIntent(ctx, med.name, at),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            b.addAction(R.drawable.ilac_ic_family, ctx.getString(R.string.ilac_action_tell_family, Settings.familyName(ctx)), share)
        }
        NotificationManagerCompat.from(ctx).notify(missedId(med.id, at), b.build())
    }

    fun cancelMissed(ctx: Context, medId: Int, at: Long) {
        NotificationManagerCompat.from(ctx).cancel(missedId(medId, at))
    }

    @Suppress("MissingPermission")
    fun showLowStock(context: Context, med: Medication) {
        val ctx = LocaleHelper.wrap(context)
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_ALERT)
            .setSmallIcon(R.drawable.ilac_ic_stat_pill)
            .setColor(Palette.of(med.color))
            .setContentTitle(ctx.getString(R.string.ilac_notif_stock_title, med.name))
            .setContentText(ctx.getString(R.string.ilac_notif_stock_text, med.stock))
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        NotificationManagerCompat.from(ctx).notify(stockId(med.id), n)
    }

    @Suppress("MissingPermission")
    fun showTest(context: Context) {
        val ctx = LocaleHelper.wrap(context)
        if (!canNotify(ctx)) return
        val n = NotificationCompat.Builder(ctx, CH_DOSE)
            .setSmallIcon(R.drawable.ilac_ic_stat_pill)
            .setColor(Palette.of(0))
            .setContentTitle(ctx.getString(R.string.ilac_notif_test_title))
            .setContentText(ctx.getString(R.string.ilac_notif_test_text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        NotificationManagerCompat.from(ctx).notify(1, n)
    }
}
