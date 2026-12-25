package com.dragony.tarifdefteri.ui

import android.app.Activity
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.dragony.tarifdefteri.data.TarifPrefs
import com.dragony.tarifdefteri.R

/** Maps the shared [TarifPrefs] choices (look and accent) to Gun's theme overlays. */
internal object TarifTheme {

    private fun accentOverlay(id: String): Int = when (id) {
        "teal" -> R.style.ThemeOverlay_Tarif_Teal
        "lavender" -> R.style.ThemeOverlay_Tarif_Lavender
        "rose" -> R.style.ThemeOverlay_Tarif_Rose
        "sunset" -> R.style.ThemeOverlay_Tarif_Sunset
        else -> R.style.ThemeOverlay_Tarif_Ocean
    }

    /** Call before super.onCreate so the views are inflated with the right colors. */
    fun apply(activity: Activity) {
        val theme = activity.theme
        theme.applyStyle(accentOverlay(TarifPrefs.accent(activity)), true)
        when (TarifPrefs.themeMode(activity)) {
            "black" -> theme.applyStyle(R.style.ThemeOverlay_Tarif_Black, true)
            "white" -> theme.applyStyle(R.style.ThemeOverlay_Tarif_White, true)
        }
    }
}

/**
 * Base for Gun's screens: applies the accent / plain overlays, draws edge-to-edge, and
 * recreates itself when the look was changed in Settings.
 */
abstract class TarifBaseActivity : AppCompatActivity() {

    private var themeStamp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        TarifTheme.apply(this)
        themeStamp = TarifPrefs.stamp(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            val light = !tarifIsNight()
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    override fun onResume() {
        super.onResume()
        val now = TarifPrefs.stamp(this)
        if (themeStamp != null && themeStamp != now) {
            themeStamp = now
            recreate()
        }
    }
}
