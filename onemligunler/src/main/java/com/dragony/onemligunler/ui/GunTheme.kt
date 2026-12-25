package com.dragony.onemligunler.ui

import android.app.Activity
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.dragony.onemligunler.data.GunPrefs
import com.dragony.onemligunler.R

/** Maps the shared [GunPrefs] choices (look and accent) to Gun's theme overlays. */
internal object GunTheme {

    private fun accentOverlay(id: String): Int = when (id) {
        "teal" -> R.style.ThemeOverlay_Gun_Teal
        "lavender" -> R.style.ThemeOverlay_Gun_Lavender
        "rose" -> R.style.ThemeOverlay_Gun_Rose
        "sunset" -> R.style.ThemeOverlay_Gun_Sunset
        else -> R.style.ThemeOverlay_Gun_Ocean
    }

    /** Call before super.onCreate so the views are inflated with the right colors. */
    fun apply(activity: Activity) {
        val theme = activity.theme
        theme.applyStyle(accentOverlay(GunPrefs.accent(activity)), true)
        when (GunPrefs.themeMode(activity)) {
            "black" -> theme.applyStyle(R.style.ThemeOverlay_Gun_Black, true)
            "white" -> theme.applyStyle(R.style.ThemeOverlay_Gun_White, true)
        }
    }
}

/**
 * Base for Gun's screens: applies the accent / plain overlays, draws edge-to-edge, and
 * recreates itself when the look was changed in Settings.
 */
abstract class GunBaseActivity : AppCompatActivity() {

    private var themeStamp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        GunTheme.apply(this)
        themeStamp = GunPrefs.stamp(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            val light = !gunIsNight()
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    override fun onResume() {
        super.onResume()
        val now = GunPrefs.stamp(this)
        if (themeStamp != null && themeStamp != now) {
            themeStamp = now
            recreate()
        }
    }
}
