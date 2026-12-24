package com.dragony.butcetakibi.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.notify.BudgetAlerts
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : ThemedActivity() {

    companion object {
        private const val PREFS = "butce_ui"
        private const val KEY_ASKED_NOTIF = "asked_notifications"
        private const val TAG_OVERVIEW = "tab_overview"
        private const val TAG_TX = "tab_transactions"
        private const val TAG_STATS = "tab_stats"
        private const val TAG_BUDGET = "tab_budget"
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var fab: GlassFab
    private lateinit var nav: BottomNavigationView
    private lateinit var navCard: View

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.butce_activity_main)
        toolbar = findViewById(R.id.toolbar)
        fab = findViewById(R.id.fab_add)
        nav = findViewById(R.id.bottom_nav)
        navCard = findViewById(R.id.nav_card)

        applyEdgeToEdge(this, findViewById(R.id.top_bar), null)
        setupFloatingInsets()

        toolbar.inflateMenu(R.menu.butce_main)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_settings) {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            } else {
                false
            }
        }
        fab.setOnClickListener { openEditTx(this) }

        if (savedInstanceState == null) {
            // Pick the start tab before listeners are attached, so this only sets the checked state
            nav.selectedItemId = R.id.nav_overview
            show(R.id.nav_overview)
        } else {
            // The fragment is restored by the FragmentManager, the nav selection by the view state
            updateChrome(itemIdForTag(supportFragmentManager.findFragmentById(R.id.content)?.tag))
        }

        nav.setOnItemSelectedListener { item ->
            show(item.itemId)
            true
        }
        nav.setOnItemReselectedListener { refreshAll() }

        maybeAskNotifications()
    }

    override fun onResume() {
        super.onResume()
        // Adds due monthly items (salary, rent…) and warns if that crossed a limit
        BudgetAlerts.onAppOpen(this).firstOrNull()?.let {
            Toast.makeText(this, "${it.title}\n${it.text}", Toast.LENGTH_LONG).show()
        }
        refreshAll()
    }

    /** Switches the bottom tab (used by the Overview's "see all" links). */
    fun selectTab(itemId: Int) {
        if (nav.selectedItemId != itemId) nav.selectedItemId = itemId
    }

    /** Refreshes the visible tab (after a payment, an edit, an import…). */
    fun refreshAll() {
        (supportFragmentManager.findFragmentById(R.id.content) as? Refreshable)?.refresh()
    }

    private fun tagFor(itemId: Int): String = when (itemId) {
        R.id.nav_transactions -> TAG_TX
        R.id.nav_stats -> TAG_STATS
        R.id.nav_budget -> TAG_BUDGET
        else -> TAG_OVERVIEW
    }

    private fun show(itemId: Int) {
        val tag = tagFor(itemId)
        val current = supportFragmentManager.findFragmentById(R.id.content)
        if (current != null && current.tag == tag) {
            (current as? Refreshable)?.refresh()
            updateChrome(itemId)
            return
        }
        val fragment: Fragment = when (itemId) {
            R.id.nav_transactions -> TransactionsFragment()
            R.id.nav_stats -> StatsFragment()
            R.id.nav_budget -> BudgetFragment()
            else -> OverviewFragment()
        }
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.content, fragment, tag)
            .commit()
        updateChrome(itemId)
    }

    private fun itemIdForTag(tag: String?): Int = when (tag) {
        TAG_TX -> R.id.nav_transactions
        TAG_STATS -> R.id.nav_stats
        TAG_BUDGET -> R.id.nav_budget
        else -> R.id.nav_overview
    }

    private fun updateChrome(itemId: Int) {
        toolbar.title = getString(
            when (itemId) {
                R.id.nav_transactions -> R.string.butce_tab_transactions
                R.id.nav_stats -> R.string.butce_tab_stats
                R.id.nav_budget -> R.string.butce_tab_budget
                else -> R.string.butce_app_name
            }
        )
        if (itemId == R.id.nav_stats || itemId == R.id.nav_budget) fab.hide() else fab.show()
    }

    /** Lifts the floating nav pill and the FAB above the system navigation bar. */
    private fun setupFloatingInsets() {
        val navMargin = resources.getDimensionPixelSize(R.dimen.butce_nav_margin)
        val navHeight = resources.getDimensionPixelSize(R.dimen.butce_nav_height)
        val fabGap = resources.getDimensionPixelSize(R.dimen.butce_fab_gap)
        ViewCompat.setOnApplyWindowInsetsListener(navCard) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = navMargin + bars.bottom
                leftMargin = navMargin + bars.left
                rightMargin = navMargin + bars.right
            }
            fab.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = navMargin + navHeight + fabGap + bars.bottom
                rightMargin = resources.getDimensionPixelSize(R.dimen.butce_screen_padding) + bars.right
            }
            insets
        }
        // BottomNavigationView pads itself for the nav bar by default; inside the pill it must not.
        ViewCompat.setOnApplyWindowInsetsListener(nav) { _, insets -> insets }
        requestInsetsWhenAttached(navCard)
    }

    private fun maybeAskNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED_NOTIF, false)) return
        prefs.edit().putBoolean(KEY_ASKED_NOTIF, true).apply()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
