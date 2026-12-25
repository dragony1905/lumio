package com.dragony.birimcevirici.ui

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.Fragment
import com.dragony.birimcevirici.R
import com.dragony.birimcevirici.data.Saved
import com.dragony.birimcevirici.data.Settings
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : ThemedActivity() {

    companion object {
        private const val TAG_CONVERT = "tab_convert"
        private const val TAG_CURRENCY = "tab_currency"
        private const val TAG_CALC = "tab_calc"
        private const val TAG_FAVS = "tab_favorites"
        private val TAB_IDS = listOf(R.id.nav_convert, R.id.nav_currency, R.id.nav_calc, R.id.nav_favorites)
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var nav: BottomNavigationView
    private lateinit var navCard: View

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.birim_activity_main)
        toolbar = findViewById(R.id.toolbar)
        nav = findViewById(R.id.bottom_nav)
        navCard = findViewById(R.id.nav_card)

        applyEdgeToEdge(this, findViewById(R.id.top_bar), null)
        setupFloatingInsets()

        toolbar.inflateMenu(R.menu.birim_main)
        toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_settings) {
                startActivity(Intent(this, SettingsActivity::class.java))
                true
            } else {
                false
            }
        }

        if (savedInstanceState == null) {
            val start = TAB_IDS.getOrElse(Settings.lastTab(this)) { R.id.nav_convert }
            nav.selectedItemId = start
            show(start)
        } else {
            updateChrome(itemIdForTag(supportFragmentManager.findFragmentById(R.id.content)?.tag))
        }

        nav.setOnItemSelectedListener { item ->
            hideKeyboard()
            show(item.itemId)
            true
        }
        nav.setOnItemReselectedListener { refreshAll() }
    }

    /** Sık kullanılan ya da geçmişteki bir çifti uygun sekmede açar. */
    fun openPair(pair: Saved.Pair, value: Double?) {
        if (pair.kind == Saved.KIND_UNIT) {
            Nav.unitPair = pair
            Nav.unitValue = value
            select(R.id.nav_convert)
        } else {
            Nav.currencyPair = pair
            Nav.currencyValue = value
            select(R.id.nav_currency)
        }
    }

    fun sendToConverter(value: Double) {
        Nav.unitValue = value
        select(R.id.nav_convert)
    }

    fun sendToCurrency(value: Double) {
        Nav.currencyValue = value
        select(R.id.nav_currency)
    }

    private fun select(itemId: Int) {
        if (nav.selectedItemId != itemId) nav.selectedItemId = itemId else refreshAll()
    }

    fun refreshAll() {
        (supportFragmentManager.findFragmentById(R.id.content) as? Refreshable)?.refresh()
    }

    private fun tagFor(itemId: Int): String = when (itemId) {
        R.id.nav_currency -> TAG_CURRENCY
        R.id.nav_calc -> TAG_CALC
        R.id.nav_favorites -> TAG_FAVS
        else -> TAG_CONVERT
    }

    private fun itemIdForTag(tag: String?): Int = when (tag) {
        TAG_CURRENCY -> R.id.nav_currency
        TAG_CALC -> R.id.nav_calc
        TAG_FAVS -> R.id.nav_favorites
        else -> R.id.nav_convert
    }

    private fun show(itemId: Int) {
        val tag = tagFor(itemId)
        Settings.setLastTab(this, TAB_IDS.indexOf(itemId).coerceAtLeast(0))
        val current = supportFragmentManager.findFragmentById(R.id.content)
        if (current != null && current.tag == tag) {
            (current as? Refreshable)?.refresh()
            updateChrome(itemId)
            return
        }
        val fragment: Fragment = when (itemId) {
            R.id.nav_currency -> CurrencyFragment()
            R.id.nav_calc -> CalcFragment()
            R.id.nav_favorites -> FavoritesFragment()
            else -> ConvertFragment()
        }
        supportFragmentManager.beginTransaction()
            .setReorderingAllowed(true)
            .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out)
            .replace(R.id.content, fragment, tag)
            .commit()
        updateChrome(itemId)
    }

    private fun updateChrome(itemId: Int) {
        toolbar.title = getString(
            when (itemId) {
                R.id.nav_currency -> R.string.birim_tab_currency_title
                R.id.nav_calc -> R.string.birim_tab_calc_title
                R.id.nav_favorites -> R.string.birim_tab_favorites_title
                else -> R.string.birim_tab_convert_title
            }
        )
    }

    private fun hideKeyboard() {
        val v = currentFocus ?: return
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
        v.clearFocus()
    }

    /** Lifts the floating nav pill above the system navigation bar. */
    private fun setupFloatingInsets() {
        val navMargin = resources.getDimensionPixelSize(R.dimen.birim_nav_margin)
        ViewCompat.setOnApplyWindowInsetsListener(navCard) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = navMargin + bars.bottom
                leftMargin = navMargin + bars.left
                rightMargin = navMargin + bars.right
            }
            // Klavye açıkken alttaki menü gizlensin, yazı alanını kapatmasın
            val imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime())
            v.visibility = if (imeVisible) View.GONE else View.VISIBLE
            insets
        }
        ViewCompat.setOnApplyWindowInsetsListener(nav) { _, insets -> insets }
        requestInsetsWhenAttached(navCard)
    }
}
