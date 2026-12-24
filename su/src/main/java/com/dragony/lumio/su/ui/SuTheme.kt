package com.dragony.lumio.su.ui

import android.app.Activity
import android.content.Context
import android.os.Bundle
import androidx.annotation.ColorInt
import androidx.annotation.StyleRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.dragony.lumio.core.LumioPrefs
import com.dragony.lumio.su.R

/** Maps the shared [LumioPrefs] choices (accent, black / white) to this module's theme overlays. */
object SuTheme {

    class Accent(val id: String, @ColorInt val primary: Int, @StyleRes val overlay: Int)

    /** Same ids as [LumioPrefs.accents]. */
    val accents: List<Accent> = listOf(
        Accent("ocean", 0xFF2563EB.toInt(), R.style.ThemeOverlay_Su_Ocean),
        Accent("teal", 0xFF0D9488.toInt(), R.style.ThemeOverlay_Su_Teal),
        Accent("lavender", 0xFF7C3AED.toInt(), R.style.ThemeOverlay_Su_Lavender),
        Accent("rose", 0xFFE11D48.toInt(), R.style.ThemeOverlay_Su_Rose),
        Accent("sunset", 0xFFEA580C.toInt(), R.style.ThemeOverlay_Su_Sunset),
    )

    /** The saved accent; an unknown id falls back to ocean. */
    fun accent(ctx: Context): Accent =
        LumioPrefs.accent(ctx).let { id -> accents.firstOrNull { it.id == id } } ?: accents[0]

    /** Call before super.onCreate so the views are inflated with the right colors. */
    fun apply(activity: Activity) {
        val theme = activity.theme
        theme.applyStyle(accent(activity).overlay, true)
        when (LumioPrefs.themeMode(activity)) {
            "black" -> theme.applyStyle(R.style.ThemeOverlay_Su_Black, true)
            "white" -> theme.applyStyle(R.style.ThemeOverlay_Su_White, true)
        }
    }
}

/**
 * Base for the water tracker's screens: applies the shared accent and plain modes, draws
 * edge-to-edge, and recreates itself when the theme was changed somewhere else in Lumio.
 */
open class SuActivity : AppCompatActivity() {

    private var themeStamp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        SuTheme.apply(this)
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
