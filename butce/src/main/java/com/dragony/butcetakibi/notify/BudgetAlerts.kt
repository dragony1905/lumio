package com.dragony.butcetakibi.notify

import android.content.Context
import com.dragony.butcetakibi.Calc
import com.dragony.butcetakibi.LocaleHelper
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.Settings
import com.dragony.butcetakibi.data.Store

/**
 * Bir harcama eklendikten sonra çağrılır. Bu dönemde bütçenin uyarı eşiğini (örn. %80) ya da
 * tamamını geçen toplam / kategori limitleri için, her biri dönem başına bir kez,
 * bildirim gösterir. Gösterilen uyarıların metnini döndürür (uygulama içinde de göstermek için).
 */
object BudgetAlerts {

    data class Alert(val title: String, val text: String, val exceeded: Boolean)

    fun check(ctx: Context): List<Alert> {
        val c = LocaleHelper.wrap(ctx)
        val p = Calc.period(ctx, 0)
        val warn = Settings.warnPercent(ctx)
        val warned = Settings.warnedKeys(ctx)
        val out = ArrayList<Alert>()

        fun consider(scope: String, name: String, spent: Double, limit: Double, notifId: Int) {
            if (limit <= 0) return
            val pct = spent / limit * 100.0
            val level = when {
                pct >= 100.0 -> 100
                pct >= warn -> warn
                else -> return
            }
            val key = "${p.start}:$scope:$level"
            if (key in warned) return
            // %100 geçildiyse, aynı dönemin eşik uyarısını da gösterilmiş say
            Settings.addWarnedKey(ctx, key)
            if (level == 100) Settings.addWarnedKey(ctx, "${p.start}:$scope:$warn")
            val alert = if (level == 100) {
                Alert(
                    c.getString(R.string.butce_alert_over_title, name),
                    c.getString(R.string.butce_alert_over_text, Money.format(c, spent), Money.format(c, limit), Money.format(c, spent - limit)),
                    true,
                )
            } else {
                Alert(
                    c.getString(R.string.butce_alert_near_title, name, pct.toInt()),
                    c.getString(R.string.butce_alert_near_text, Money.format(c, limit - spent), p.daysLeft),
                    false,
                )
            }
            out.add(alert)
            if (Settings.notificationsOn(ctx)) Notifier.budget(ctx, notifId, alert.title, alert.text)
        }

        val s = Calc.summary(ctx, p)
        consider("total", c.getString(R.string.butce_alert_total_name), s.expense, s.limit, 800_000)
        Calc.categoryBudgets(ctx, p).forEach { ct ->
            consider(ct.category.name, "${ct.category.emoji} ${c.getString(ct.category.labelRes)}", ct.amount, ct.limit, 800_100 + ct.category.ordinal)
        }
        return out
    }

    /** Uygulama açılınca: günü gelen düzenli kayıtları ekler ve gerekirse uyarır. */
    fun onAppOpen(ctx: Context): List<Alert> {
        val created = Store.processRecurring(ctx)
        return if (created.isNotEmpty()) check(ctx) else emptyList()
    }
}
