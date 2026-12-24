package com.dragony.sutakibi.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.annotation.ColorInt
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.dragony.sutakibi.data.AppPrefs
import com.dragony.sutakibi.R

/** Maps the saved [AppPrefs] choices (accent, black / white) to the theme overlays. */
object SuTheme {

    class Accent(val id: String, @ColorInt val primary: Int, @StyleRes val overlay: Int, @androidx.annotation.StringRes val label: Int)

    /** Accent ids stored by [AppPrefs.accent]. */
    val accents: List<Accent> = listOf(
        Accent("ocean", 0xFF2563EB.toInt(), R.style.ThemeOverlay_Su_Ocean, R.string.su_accent_ocean),
        Accent("teal", 0xFF0D9488.toInt(), R.style.ThemeOverlay_Su_Teal, R.string.su_accent_teal),
        Accent("lavender", 0xFF7C3AED.toInt(), R.style.ThemeOverlay_Su_Lavender, R.string.su_accent_lavender),
        Accent("rose", 0xFFE11D48.toInt(), R.style.ThemeOverlay_Su_Rose, R.string.su_accent_rose),
        Accent("sunset", 0xFFEA580C.toInt(), R.style.ThemeOverlay_Su_Sunset, R.string.su_accent_sunset),
    )

    /** The saved accent; an unknown id falls back to ocean. */
    fun accent(ctx: Context): Accent =
        AppPrefs.accent(ctx).let { id -> accents.firstOrNull { it.id == id } } ?: accents[0]

    /** Call before super.onCreate so the views are inflated with the right colors. */
    fun apply(activity: Activity) {
        val theme = activity.theme
        theme.applyStyle(accent(activity).overlay, true)
        when (AppPrefs.themeMode(activity)) {
            "black" -> theme.applyStyle(R.style.ThemeOverlay_Su_Black, true)
            "white" -> theme.applyStyle(R.style.ThemeOverlay_Su_White, true)
        }
    }
}

/**
 * Base for the water tracker's screens: applies the shared accent and plain modes, draws
 * edge-to-edge, and recreates itself when the theme or language was changed in settings.
 */
open class SuActivity : AppCompatActivity() {

    private var themeStamp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        SuTheme.apply(this)
        themeStamp = AppPrefs.stamp(this)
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
        val now = AppPrefs.stamp(this)
        if (themeStamp != null && themeStamp != now) {
            themeStamp = now
            recreate()
        }
    }
}
