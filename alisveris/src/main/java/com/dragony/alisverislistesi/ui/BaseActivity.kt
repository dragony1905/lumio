package com.dragony.alisverislistesi.ui

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.dragony.alisverislistesi.ThemeHelper
import com.dragony.alisverislistesi.data.Settings

/** Seçilen renk temasını ve düz siyah/beyaz modunu her ekrana uygular. */
abstract class BaseActivity : AppCompatActivity() {
    private var appliedKey: String? = null

    private fun currentKey(): String = Settings.colorTheme(this) + "/" + Settings.themeMode(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        theme.applyStyle(ThemeHelper.overlay(Settings.colorTheme(this)), true)
        val mode = Settings.themeMode(this)
        val modeOverlay = ThemeHelper.modeOverlay(mode)
        if (modeOverlay != 0) theme.applyStyle(modeOverlay, true)
        appliedKey = currentKey()
        super.onCreate(savedInstanceState)
        when (mode) {
            "black" -> window.setBackgroundDrawable(ColorDrawable(0xFF000000.toInt()))
            "white" -> window.setBackgroundDrawable(ColorDrawable(0xFFFFFFFF.toInt()))
        }
    }

    override fun onResume() {
        super.onResume()
        if (appliedKey != currentKey()) recreate()
    }
}
