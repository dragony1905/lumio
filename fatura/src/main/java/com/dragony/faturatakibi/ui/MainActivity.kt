package com.dragony.faturatakibi.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.alarm.Scheduler
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : ThemedActivity() {

    companion object {
        const val EXTRA_BILL = "bill_id"
        private const val PREFS = "fatura_ui"
        private const val KEY_ASKED_NOTIF = "asked_notifications"
        private const val TAG_SUMMARY = "tab_summary"
        private const val TAG_BILLS = "tab_bills"
        private const val TAG_STATS = "tab_stats"
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var fab: GlassFab
    private lateinit var nav: BottomNavigationView
    private lateinit var navCard: View

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) Scheduler.schedule(this)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.fatura_activity_main)
        toolbar = findViewById(R.id.toolbar)
        fab = findViewById(R.id.fab_add)
        nav = findViewById(R.id.bottom_nav)
        navCard = findViewById(R.id.nav_card)

        applyEdgeToEdge(this, findViewById(R.id.top_bar), null)
        setupFloatingInsets()

        toolbar.inflateMenu(R.menu.fatura_main)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_settings) {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            } else {
                false
            }
        }
        fab.setOnClickListener { openEditBill(this) }

        if (savedInstanceState == null) {
            // Pick the start tab before listeners are attached, so this only sets the checked state
            val start = if (intent.getLongExtra(EXTRA_BILL, 0L) > 0L) R.id.nav_bills else R.id.nav_summary
            nav.selectedItemId = start
            show(start)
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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getLongExtra(EXTRA_BILL, 0L) > 0L) {
            if (nav.selectedItemId == R.id.nav_bills) {
                refreshAll()
            } else {
                nav.selectedItemId = R.id.nav_bills
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    /** Refreshes the visible tab (after a payment, an edit, an import…). */
    fun refreshAll() {
        (supportFragmentManager.findFragmentById(R.id.content) as? Refreshable)?.refresh()
    }

    fun showPayDialog(billId: Long) {
        PayDialog.show(this, billId) { refreshAll() }
    }

    private fun show(itemId: Int) {
        val tag = when (itemId) {
            R.id.nav_bills -> TAG_BILLS
            R.id.nav_stats -> TAG_STATS
            else -> TAG_SUMMARY
        }
        val current = supportFragmentManager.findFragmentById(R.id.content)
        if (current != null && current.tag == tag) {
            (current as? Refreshable)?.refresh()
            updateChrome(itemId)
            return
        }
        val fragment: Fragment = when (itemId) {
            R.id.nav_bills -> BillsFragment()
            R.id.nav_stats -> StatsFragment()
            else -> SummaryFragment()
        }
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.content, fragment, tag)
            .commit()
        updateChrome(itemId)
    }

    private fun itemIdForTag(tag: String?): Int = when (tag) {
        TAG_BILLS -> R.id.nav_bills
        TAG_STATS -> R.id.nav_stats
        else -> R.id.nav_summary
    }

    private fun updateChrome(itemId: Int) {
        toolbar.title = getString(
            when (itemId) {
                R.id.nav_bills -> R.string.fatura_tab_bills
                R.id.nav_stats -> R.string.fatura_tab_stats
                else -> R.string.fatura_tab_summary
            }
        )
        if (itemId == R.id.nav_stats) fab.hide() else fab.show()
    }

    /** Lifts the floating nav pill and the FAB above the system navigation bar. */
    private fun setupFloatingInsets() {
        val navMargin = resources.getDimensionPixelSize(R.dimen.fatura_nav_margin)
        val navHeight = resources.getDimensionPixelSize(R.dimen.fatura_nav_height)
        val fabGap = resources.getDimensionPixelSize(R.dimen.fatura_fab_gap)
        ViewCompat.setOnApplyWindowInsetsListener(navCard) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = navMargin + bars.bottom
                leftMargin = navMargin + bars.left
                rightMargin = navMargin + bars.right
            }
            fab.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = navMargin + navHeight + fabGap + bars.bottom
                rightMargin = resources.getDimensionPixelSize(R.dimen.fatura_screen_padding) + bars.right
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
