package com.dragony.ilachatirlatici.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.dragony.ilachatirlatici.R
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.dragony.ilachatirlatici.ui.widget.GlassFab

interface Refreshable {
    fun refresh()
}

class MainActivity : BaseActivity() {

    private lateinit var toolbar: MaterialToolbar
    private lateinit var fab: GlassFab
    private lateinit var nav: BottomNavigationView

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { refreshCurrent() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.ilac_activity_main)
        toolbar = findViewById(R.id.toolbar)
        fab = findViewById(R.id.fab_add)
        nav = findViewById(R.id.bottom_nav)

        toolbar.inflateMenu(R.menu.ilac_main)
        toolbar.setOnMenuItemClickListener {
            if (it.itemId == R.id.action_settings) {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            } else false
        }
        fab.setOnClickListener { startActivity(Intent(this, EditMedActivity::class.java)) }

        nav.setOnItemSelectedListener { show(it.itemId); true }
        nav.setOnItemReselectedListener { refreshCurrent() }
        if (savedInstanceState == null) {
            // İlk sekme zaten seçili olduğu için dinleyici çalışmaz, ekranı elle aç
            show(R.id.nav_today)
        } else {
            updateChrome(nav.selectedItemId)
        }

        askNotificationPermission()
    }

    fun askNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun show(itemId: Int) {
        val fragment: Fragment = when (itemId) {
            R.id.nav_meds -> MedsFragment()
            R.id.nav_history -> HistoryFragment()
            else -> TodayFragment()
        }
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.content, fragment)
            .commit()
        updateChrome(itemId)
    }

    private fun updateChrome(itemId: Int) {
        toolbar.title = when (itemId) {
            R.id.nav_meds -> getString(R.string.ilac_tab_meds)
            R.id.nav_history -> getString(R.string.ilac_tab_history)
            else -> getString(R.string.ilac_app_name)
        }
        val show = itemId != R.id.nav_history
        if (show && fab.visibility != android.view.View.VISIBLE) {
            fab.visibility = android.view.View.VISIBLE
            fab.scaleX = 0.6f; fab.scaleY = 0.6f; fab.alpha = 0f
            fab.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220).start()
        } else if (!show) {
            fab.visibility = android.view.View.GONE
        }
    }

    private fun refreshCurrent() {
        (supportFragmentManager.findFragmentById(R.id.content) as? Refreshable)?.refresh()
    }

    override fun onResume() {
        super.onResume()
        refreshCurrent()
    }
}
