package com.dragony.lumio.ui

import android.app.Activity
import android.os.Bundle
import androidx.annotation.ColorInt
import androidx.annotation.StringRes
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.dragony.lumio.R
import com.dragony.lumio.core.LumioPrefs

/** Maps the shared [LumioPrefs] choices to this app's theme overlays. */
object LumioTheme {

    class Accent(
        val id: String,
        @ColorInt val primary: Int,
        @ColorInt val secondary: Int,
        @StyleRes val overlay: Int,
        @StringRes val label: Int,
    )

    /** Same order and ids as [LumioPrefs.accents]. */
    val accents: List<Accent> = listOf(
        Accent("ocean", 0xFF2563EB.toInt(), 0xFF06B6D4.toInt(), R.style.ThemeOverlay_Lumio_Ocean, R.string.lumio_accent_ocean),
        Accent("teal", 0xFF0D9488.toInt(), 0xFF34D399.toInt(), R.style.ThemeOverlay_Lumio_Teal, R.string.lumio_accent_teal),
        Accent("lavender", 0xFF7C3AED.toInt(), 0xFFEC4899.toInt(), R.style.ThemeOverlay_Lumio_Lavender, R.string.lumio_accent_lavender),
        Accent("rose", 0xFFE11D48.toInt(), 0xFFF472B6.toInt(), R.style.ThemeOverlay_Lumio_Rose, R.string.lumio_accent_rose),
        Accent("sunset", 0xFFEA580C.toInt(), 0xFFF59E0B.toInt(), R.style.ThemeOverlay_Lumio_Sunset, R.string.lumio_accent_sunset),
    )

    /** The saved accent; an id this app doesn't know (another module's extra color) falls back to ocean. */
    fun accent(activity: Activity): Accent =
        LumioPrefs.accent(activity).let { id -> accents.firstOrNull { it.id == id } } ?: accents[0]

    /** Call before super.onCreate so the views are inflated with the right colors. */
    fun apply(activity: Activity) {
        val theme = activity.theme
        theme.applyStyle(accent(activity).overlay, true)
        when (LumioPrefs.themeMode(activity)) {
            "black" -> theme.applyStyle(R.style.ThemeOverlay_Lumio_Black, true)
            "white" -> theme.applyStyle(R.style.ThemeOverlay_Lumio_White, true)
        }
    }
}

/**
 * Base for Lumio's own screens: applies the accent / plain overlays, draws edge-to-edge, and
 * recreates itself when the theme was changed somewhere else (a module's settings, for example).
 */
open class LumioActivity : AppCompatActivity() {

    private var themeStamp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        LumioTheme.apply(this)
        themeStamp = LumioPrefs.stamp(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            val light = !isNight()
            isAppearanceLightStatusBars = light
            isAppearanceLightNavigationBars = light
        }
    }

    override fun onResume() {
        super.onResume()
        val now = LumioPrefs.stamp(this)
        if (themeStamp != null && themeStamp != now) {
            themeStamp = now
            recreate()
        }
    }
}
