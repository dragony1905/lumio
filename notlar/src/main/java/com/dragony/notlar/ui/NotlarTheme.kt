package com.dragony.notlar.ui

import android.app.Activity
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.dragony.notlar.data.NotlarPrefs
import com.dragony.notlar.R

/** Maps the shared [NotlarPrefs] choices (look and accent) to Notlar's theme overlays. */
internal object NotlarTheme {

    private fun accentOverlay(id: String): Int = when (id) {
        "teal" -> R.style.ThemeOverlay_Notlar_Teal
        "lavender" -> R.style.ThemeOverlay_Notlar_Lavender
        "rose" -> R.style.ThemeOverlay_Notlar_Rose
        "sunset" -> R.style.ThemeOverlay_Notlar_Sunset
        else -> R.style.ThemeOverlay_Notlar_Ocean
    }

    /** Call before super.onCreate so the views are inflated with the right colors. */
    fun apply(activity: Activity) {
        val theme = activity.theme
        theme.applyStyle(accentOverlay(NotlarPrefs.accent(activity)), true)
        when (NotlarPrefs.themeMode(activity)) {
            "black" -> theme.applyStyle(R.style.ThemeOverlay_Notlar_Black, true)
            "white" -> theme.applyStyle(R.style.ThemeOverlay_Notlar_White, true)
        }
    }
}

/**
 * Base for Notlar's screens: applies the accent / plain overlays, draws edge-to-edge, and
 * recreates itself when the look was changed in Settings.
 */
abstract class NotlarBaseActivity : AppCompatActivity() {

    private var themeStamp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        NotlarTheme.apply(this)
        themeStamp = NotlarPrefs.stamp(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            val light = !notlarIsNight()
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    override fun onResume() {
        super.onResume()
        val now = NotlarPrefs.stamp(this)
        if (themeStamp != null && themeStamp != now) {
            themeStamp = now
            recreate()
        }
    }
}
