package com.dragony.faturatakibi.alarm

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dragony.faturatakibi.LocaleHelper
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.data.Bill
import com.dragony.faturatakibi.data.Category
import com.dragony.faturatakibi.data.Period
import com.dragony.faturatakibi.ui.MainActivity
import java.time.LocalDate

object Notifier {
    const val CH_DUE = "due"
    const val CH_AUTO = "autopay"
    private const val ID_AUTO = 900_001
    private const val ID_TEST = 900_002
    private const val BRAND = 0xFF7C3AED.toInt()

    fun idFor(billId: Long): Int = (billId % 800_000).toInt() + 1

    fun ensureChannels(ctx: Context) {
        val c = LocaleHelper.wrap(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(
            NotificationChannel(CH_DUE, c.getString(R.string.fatura_ch_due), NotificationManager.IMPORTANCE_HIGH).apply {
                description = c.getString(R.string.fatura_ch_due_desc)
                enableVibration(true)
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_AUTO, c.getString(R.string.fatura_ch_auto), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = c.getString(R.string.fatura_ch_auto_desc)
            }
        )
    }

    /** [days]: 0 bugün, >0 kalan gün, <0 gecikme. */
    fun due(ctx: Context, bill: Bill, days: Long) {
        val c = LocaleHelper.wrap(ctx)
        val amount = Money.format(c, bill.amount)
        val title = "${bill.category.emoji}  ${bill.name}"
        val text = when {
            days == 0L -> c.getString(R.string.fatura_notif_due_today, amount)
            days > 0 -> c.resources.getQuantityString(R.plurals.fatura_notif_due_in, days.toInt(), amount, days.toInt())
            else -> c.resources.getQuantityString(R.plurals.fatura_notif_overdue, (-days).toInt(), amount, (-days).toInt())
        }
        val paid = PendingIntent.getBroadcast(
            ctx, idFor(bill.id),
            Intent(ctx, ActionReceiver::class.java)
                .setAction(ActionReceiver.ACTION_PAID)
                .putExtra(ActionReceiver.EXTRA_BILL, bill.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CH_DUE)
            .setSmallIcon(R.drawable.fatura_ic_stat_bill)
            .setColor(BRAND)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(
                if (bill.note.isBlank()) text else "$text\n${bill.note}"
            ))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(openApp(ctx, bill.id))
            .setAutoCancel(true)
            .addAction(R.drawable.fatura_ic_stat_bill, c.getString(R.string.fatura_action_mark_paid), paid)
            .build()
        post(ctx, idFor(bill.id), n)
    }

    fun autopaid(ctx: Context, bills: List<Bill>) {
        val c = LocaleHelper.wrap(ctx)
        val names = bills.joinToString(", ") { it.name }
        val n = NotificationCompat.Builder(ctx, CH_AUTO)
            .setSmallIcon(R.drawable.fatura_ic_stat_bill)
            .setColor(BRAND)
            .setContentTitle(c.resources.getQuantityString(R.plurals.fatura_notif_autopaid_title, bills.size, bills.size))
            .setContentText(names)
            .setStyle(NotificationCompat.BigTextStyle().bigText(c.getString(R.string.fatura_notif_autopaid_text, names)))
            .setContentIntent(openApp(ctx, 0))
            .setAutoCancel(true)
            .build()
        post(ctx, ID_AUTO, n)
    }

    /** Ayarlardaki "Deneme bildirimi gönder" için. */
    fun test(ctx: Context) {
        val c = LocaleHelper.wrap(ctx)
        val sample = Bill(
            id = 0,
            name = c.getString(R.string.fatura_cat_electricity),
            amount = 450.0,
            category = Category.ELECTRICITY,
            period = Period.MONTHLY,
            nextDue = LocalDate.now().plusDays(2),
        )
        val amount = Money.format(c, sample.amount)
        val n = NotificationCompat.Builder(ctx, CH_DUE)
            .setSmallIcon(R.drawable.fatura_ic_stat_bill)
            .setColor(BRAND)
            .setContentTitle("${sample.category.emoji}  ${sample.name}")
            .setContentText(c.resources.getQuantityString(R.plurals.fatura_notif_due_in, 2, amount, 2))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(openApp(ctx, 0))
            .setAutoCancel(true)
            .build()
        post(ctx, ID_TEST, n)
    }

    private fun openApp(ctx: Context, billId: Long): PendingIntent =
        PendingIntent.getActivity(
            ctx, 500_000 + idFor(billId),
            Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_BILL, billId),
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
