package com.dragony.butcetakibi.notify

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dragony.butcetakibi.LocaleHelper
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.ui.MainActivity

/** Tek kanal: bütçe uyarıları. Alarm, arka plan servisi, açılışta başlatma yok. */
object Notifier {
    const val CH_BUDGET = "budget"
    private const val ID_TEST = 900_002
    private const val BRAND = 0xFF10B981.toInt()

    fun ensureChannels(ctx: Context) {
        val c = LocaleHelper.wrap(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH_BUDGET, c.getString(R.string.butce_ch_budget), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = c.getString(R.string.butce_ch_budget_desc)
            }
        )
    }

    fun budget(ctx: Context, id: Int, title: String, text: String) {
        val n = NotificationCompat.Builder(ctx, CH_BUDGET)
            .setSmallIcon(R.drawable.butce_ic_stat_budget)
            .setColor(BRAND)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .build()
        post(ctx, id, n)
    }

    /** Ayarlardaki "Deneme bildirimi gönder" için. */
    fun test(ctx: Context) {
        val c = LocaleHelper.wrap(ctx)
        budget(ctx, ID_TEST, c.getString(R.string.butce_notif_test_title), c.getString(R.string.butce_notif_test_text))
    }

    private fun openApp(ctx: Context): PendingIntent =
        PendingIntent.getActivity(
            ctx, 500_000,
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    @SuppressLint("MissingPermission")
    private fun post(ctx: Context, id: Int, n: android.app.Notification) {
        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return
        try {
            nm.notify(id, n)
        } catch (e: SecurityException) {
            // İzin verilmemiş; sessizce geç
        }
    }
}
