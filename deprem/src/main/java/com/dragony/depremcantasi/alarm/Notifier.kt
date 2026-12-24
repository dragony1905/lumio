package com.dragony.depremcantasi.alarm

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
import com.dragony.depremcantasi.Dates
import com.dragony.depremcantasi.LocaleHelper
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.data.Catalog
import com.dragony.depremcantasi.data.ExpiryState
import com.dragony.depremcantasi.data.Settings
import com.dragony.depremcantasi.data.Store
import com.dragony.depremcantasi.ui.MainActivity

object Notifier {
    const val CH_EXPIRY = "expiry"
    private const val ID_EXPIRY = 1001

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(
            CH_EXPIRY, ctx.getString(R.string.deprem_channel_expiry), NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = ctx.getString(R.string.deprem_channel_expiry_desc) }
        nm.createNotificationChannel(ch)
    }

    fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    /** Tarihi geçen ya da yaklaşan eşya varsa bildirim gösterir. Gösterdiyse true döner. */
    fun checkExpiry(context: Context, force: Boolean = false): Boolean {
        val ctx = LocaleHelper.wrap(context)
        val today = Dates.today()
        val days = Settings.remindDays(ctx)
        val items = Store.items(ctx)
        val expired = items.filter { it.expiryState(today, days) == ExpiryState.EXPIRED }
        val soon = items.filter { it.expiryState(today, days) == ExpiryState.SOON }
        if (expired.isEmpty() && soon.isEmpty() && !force) return false
        if (!canNotify(ctx)) return false

        val title: String
        val text: String
        if (expired.isEmpty() && soon.isEmpty()) {
            title = ctx.getString(R.string.deprem_notif_all_ok_title)
            text = ctx.getString(R.string.deprem_notif_all_ok_text)
        } else {
            title = when {
                expired.isNotEmpty() && soon.isNotEmpty() ->
                    ctx.getString(R.string.deprem_notif_title_both, expired.size, soon.size)
                expired.isNotEmpty() -> ctx.getString(R.string.deprem_notif_title_expired, expired.size)
                else -> ctx.getString(R.string.deprem_notif_title_soon, soon.size)
            }
            text = (expired + soon).sortedBy { it.expiry }.joinToString(", ") {
                "${Catalog.displayName(ctx, it)} (${Dates.fmt(ctx, it.expiry!!)})"
            }
        }

        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CH_EXPIRY)
            .setSmallIcon(R.drawable.deprem_ic_stat_kit)
            .setColor(0xFFEA580C.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return try {
            NotificationManagerCompat.from(ctx).notify(ID_EXPIRY, n)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
