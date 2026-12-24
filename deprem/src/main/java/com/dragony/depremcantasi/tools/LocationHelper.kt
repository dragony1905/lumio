package com.dragony.depremcantasi.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat

/**
 * Google Play Hizmetleri olmadan, telefonun kendi konum servisinden tek seferlik konum alır.
 * İzin sadece kullanıcı "Konumumu gönder"e bastığında istenir.
 */
object LocationHelper {
    private const val FRESH_MS = 2 * 60 * 1000L
    private const val TIMEOUT_MS = 15_000L

    fun hasPermission(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun isEnabled(ctx: Context): Boolean {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm.isLocationEnabled
        else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
    }

    @SuppressLint("MissingPermission")
    fun lastKnown(ctx: Context): Location? {
        if (!hasPermission(ctx)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        return lm.allProviders.mapNotNull { p ->
            try { lm.getLastKnownLocation(p) } catch (e: Exception) { null }
        }.maxByOrNull { it.time }
    }

    /** Sonucu ana iş parçacığında bir kez [done] ile verir (bulunamazsa null). Bekleme iptal edilebilir. */
    @SuppressLint("MissingPermission")
    fun get(ctx: Context, done: (Location?) -> Unit): () -> Unit {
        val handler = Handler(Looper.getMainLooper())
        val last = lastKnown(ctx)
        if (last != null && System.currentTimeMillis() - last.time < FRESH_MS) {
            handler.post { done(last) }
            return {}
        }
        val lm = ctx.getSystemService(LocationManager::class.java)
        if (lm == null || !hasPermission(ctx)) {
            handler.post { done(last) }
            return {}
        }
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { try { lm.isProviderEnabled(it) } catch (e: Exception) { false } }
        if (providers.isEmpty()) {
            handler.post { done(last) }
            return {}
        }

        var finished = false
        var best: Location? = null
        val signals = mutableListOf<CancellationSignal>()
        val listeners = mutableListOf<LocationListener>()

        fun cleanup() {
            signals.forEach { it.cancel() }
            listeners.forEach { l -> try { lm.removeUpdates(l) } catch (e: Exception) { } }
            handler.removeCallbacksAndMessages(null)
        }

        fun finish(loc: Location?) {
            if (finished) return
            finished = true
            cleanup()
            done(loc ?: best ?: last)
        }

        fun onLocation(loc: Location?) {
            if (loc == null || finished) return
            if (best == null || loc.accuracy < best!!.accuracy) best = loc
            // GPS'ten gelen ya da yeterince isabetli konum gelince hemen bitir
            if (loc.provider == LocationManager.GPS_PROVIDER || loc.accuracy <= 50f) finish(best)
        }

        for (p in providers) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val signal = CancellationSignal()
                    signals += signal
                    lm.getCurrentLocation(p, signal, ContextCompat.getMainExecutor(ctx)) { onLocation(it) }
                } else {
                    val l = object : LocationListener {
                        override fun onLocationChanged(location: Location) = onLocation(location)
                        @Deprecated("Deprecated in Java")
                        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                        override fun onProviderEnabled(provider: String) {}
                        override fun onProviderDisabled(provider: String) {}
                    }
                    listeners += l
                    @Suppress("DEPRECATION")
                    lm.requestSingleUpdate(p, l, Looper.getMainLooper())
                }
            } catch (e: Exception) {
                // bu sağlayıcı çalışmadı, diğerini dene
            }
        }
        handler.postDelayed({ finish(best) }, TIMEOUT_MS)
        return { if (!finished) { finished = true; cleanup() } }
    }
}
