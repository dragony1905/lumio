package com.dragony.lumio

import android.app.Application
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.depremcantasi.DepremModule
import com.dragony.faturatakibi.FaturaModule
import com.dragony.ilachatirlatici.IlacModule
import com.dragony.lumio.core.LumioPrefs
import com.dragony.lumio.core.account.LumioAccount

/**
 * Lumio: one app that hosts every mini app as a module.
 * Shared theme and language come from [LumioPrefs]; each module then sets up its own
 * notification channels and alarms. A failing module is logged and skipped, never fatal.
 */
class LumioApp : Application() {

    override fun onCreate() {
        super.onCreate()
        LumioPrefs.applyNightMode(this)
        val lang = LumioPrefs.language(this)
        if (lang.isNotBlank() && AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
        }
        // Ana iş parçacığında kalması gerekenler: Günlük kilidi ekranlar açılmadan kurulur,
        // odak zamanlayıcısı açık ekranlara haber verdiği için burada geri yüklenir.
        initSafely("gunluk-lock") { com.dragony.gunluk.lock.GnlLock.install(this) }
        initSafely("odak") { com.dragony.odakzamanlayici.OdakModule.init(this) }
        // Bildirim kanalları ve hatırlatma alarmları diske dokunur: açılışı yavaşlatmasın diye arka planda
        val app = this
        Thread({
            initSafely("ilac") { IlacModule.init(app) }
            initSafely("deprem") { DepremModule.init(app) }
            initSafely("fatura") { FaturaModule.init(app) }
            initSafely("su") { com.dragony.sutakibi.SuModule.init(app) }
            initSafely("notlar") { com.dragony.notlar.NotlarModule.init(app) }
            initSafely("butce") { com.dragony.butcetakibi.ButceModule.init(app) }
            initSafely("uyku") { com.dragony.uykualarm.UykuModule.init(app) }
            initSafely("gunler") { com.dragony.onemligunler.GunModule.init(app) }
            initSafely("gunluk") { com.dragony.gunluk.GnlModule.init(app) }
            initSafely("habit") { com.dragony.aliskanliktakibi.HabitModule.init(app) }
            initSafely("arac") { com.dragony.aracbakim.AracModule.init(app) }
            initSafely("bitki") { com.dragony.bitkibakimi.BitkiModule.init(app) }
        }, "lumio-init").start()
        // Keep the shared ORBİT account session fresh; runs in the background, errors ignored
        initSafely("account") { LumioAccount.refreshIfNeeded(this) }
    }

    private inline fun initSafely(name: String, block: () -> Unit) {
        try {
            block()
        } catch (t: Throwable) {
            Log.e(TAG, "Module '$name' could not be initialised", t)
        }
    }

    private companion object {
        const val TAG = "Lumio"
    }
}
