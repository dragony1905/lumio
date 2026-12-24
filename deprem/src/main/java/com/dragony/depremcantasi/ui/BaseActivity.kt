package com.dragony.depremcantasi.ui

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.dragony.depremcantasi.ThemeHelper
import com.dragony.depremcantasi.data.Settings

/** Seçilen renk temasını ve düz beyaz / düz siyah görünümü her ekrana uygular. */
abstract class BaseActivity : AppCompatActivity() {
    private var applied: String? = null

    private fun signature() = Settings.colorTheme(this) + "|" + Settings.themeMode(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        theme.applyStyle(ThemeHelper.overlay(Settings.colorTheme(this)), true)
        ThemeHelper.pureOverlay(this)?.let { theme.applyStyle(it, true) }
        applied = signature()
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        if (applied != signature()) recreate()
    }
}
