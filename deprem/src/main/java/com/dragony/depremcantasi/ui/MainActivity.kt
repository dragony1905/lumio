package com.dragony.depremcantasi.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.dragony.depremcantasi.R
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView

interface Refreshable {
    fun refresh()
}

class MainActivity : BaseActivity() {

    private lateinit var toolbar: MaterialToolbar
    private lateinit var fab: View
    private lateinit var nav: BottomNavigationView

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.deprem_activity_main)
        toolbar = findViewById(R.id.toolbar)
        fab = findViewById(R.id.fab_add)
        nav = findViewById(R.id.bottom_nav)

        toolbar.inflateMenu(R.menu.deprem_main)
        toolbar.setOnMenuItemClickListener {
            if (it.itemId == R.id.action_settings) {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            } else false
        }
        Press.attach(fab)
        fab.setOnClickListener { startActivity(Intent(this, EditItemActivity::class.java)) }

        nav.setOnItemSelectedListener { show(it.itemId); true }
        nav.setOnItemReselectedListener { refreshCurrent() }
        if (savedInstanceState == null) {
            show(R.id.nav_kit)
        } else {
            updateChrome(nav.selectedItemId)
        }

        // Bildirim izni sadece son kullanma uyarıları için, ilk açılışta bir kez sorulur
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            val prefs = getSharedPreferences("deprem_ui", MODE_PRIVATE)
            if (!prefs.getBoolean("asked_notif", false)) {
                prefs.edit().putBoolean("asked_notif", true).apply()
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun show(itemId: Int) {
        val fragment: Fragment = when (itemId) {
            R.id.nav_sos -> SosFragment()
            R.id.nav_guide -> GuideFragment()
            else -> KitFragment()
        }
        supportFragmentManager.beginTransaction()
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.content, fragment)
            .commit()
        updateChrome(itemId)
    }

    private fun updateChrome(itemId: Int) {
        toolbar.title = when (itemId) {
            R.id.nav_sos -> getString(R.string.deprem_tab_sos_title)
            R.id.nav_guide -> getString(R.string.deprem_tab_guide)
            else -> getString(R.string.deprem_app_name)
        }
        if (itemId == R.id.nav_kit) {
            fab.visibility = View.VISIBLE
            fab.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200).start()
        } else {
            fab.visibility = View.GONE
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
