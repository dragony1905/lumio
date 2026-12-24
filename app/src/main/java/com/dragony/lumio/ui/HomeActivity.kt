package com.dragony.lumio.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.text.format.DateFormat
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.StringRes
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.core.view.updatePadding
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.lumio.LumioCategory
import com.dragony.lumio.LumioModule
import com.dragony.lumio.Modules
import com.dragony.lumio.R
import com.dragony.lumio.core.account.LumioAccount
import java.text.Normalizer
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max

/**
 * Lumio's home: one tab per [LumioCategory] in a floating glass tab bar. Each tab shows the
 * category name as the title, a search field that looks through every module, the recently
 * opened modules and the category's modules as wide glass cards. Swipe left / right to change tabs.
 *
 * Start with the int extra [EXTRA_TAB] (0..4) to open a given tab.
 */
class HomeActivity : LumioActivity() {

    private lateinit var prefs: SharedPreferences
    private lateinit var header: View
    private lateinit var titleView: TextView
    private lateinit var greeting: TextView
    private lateinit var date: TextView
    private lateinit var account: View
    private lateinit var accountIcon: View
    private lateinit var accountInitial: TextView
    private lateinit var search: EditText
    private lateinit var searchClear: View
    private lateinit var focusSink: View
    private lateinit var list: RecyclerView
    private lateinit var tabs: LumioTabBar
    private lateinit var adapter: LumioHomeAdapter

    private val categories: List<LumioCategory> = LumioCategory.entries
    private var tab = 0
    private var query = ""
    private var tabsHidden = false

    private val accountListener = LumioAccount.Listener { updateAccount() }

    /** While there is a search, Back clears it first. */
    private val clearSearchOnBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            clearSearch(hideKeyboard = true)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.lumio_activity_home)
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE)

        val root = findViewById<View>(R.id.lumio_home_root)
        header = findViewById(R.id.lumio_home_header)
        titleView = findViewById(R.id.lumio_home_title)
        greeting = findViewById(R.id.lumio_home_greeting)
        date = findViewById(R.id.lumio_home_date)
        list = findViewById(R.id.lumio_home_list)
        tabs = findViewById(R.id.lumio_home_tabs)
        focusSink = findViewById(R.id.lumio_home_focus_sink)

        val settings = findViewById<View>(R.id.lumio_home_settings)
        settings.background = LumioGlass.circle(this)
        settings.pressSpring(0.88f)
        settings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        account = findViewById(R.id.lumio_home_account)
        accountIcon = findViewById(R.id.lumio_home_account_icon)
        accountInitial = findViewById(R.id.lumio_home_account_initial)
        account.background = LumioGlass.circle(this)
        accountInitial.background = LumioAccountUi.avatar(this)
        account.pressSpring(0.88f)
        account.setOnClickListener { startActivity(Intent(this, AccountActivity::class.java)) }
        LumioAccount.addListener(accountListener)

        setUpSearch()

        adapter = LumioHomeAdapter { open(it) }
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        list.itemAnimator = null
        list.addOnItemTouchListener(SwipeTabs())
        list.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING) hideKeyboard()
            }
        })

        tabs.setTabs(categories.map { LumioTabBar.Tab(it.icon, getString(it.title)) })
        tabs.setOnTabSelectedListener { i ->
            if (query.isNotEmpty()) clearSearch(hideKeyboard = true)
            selectTab(i, animate = true)
        }
        tabs.setOnTabReselectedListener {
            if (query.isNotEmpty()) clearSearch(hideKeyboard = true) else list.smoothScrollToPosition(0)
        }

        tab = initialTab(savedInstanceState)
        tabs.setSelectedIndex(tab, animate = false)
        titleView.setText(categories[tab].title)
        render()

        val headerPad = dp(20)
        val listPad = dp(14)
        val barHeight = dp(64)
        val barGap = dp(12)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            header.updatePadding(
                left = bars.left + headerPad,
                top = bars.top + dp(12),
                right = bars.right + headerPad,
            )
            tabs.updateLayoutParams<FrameLayout.LayoutParams> {
                leftMargin = bars.left + dp(16)
                rightMargin = bars.right + dp(16)
                bottomMargin = bars.bottom + barGap
            }
            // Enough room to scroll the last card above the floating bar (or the keyboard)
            val underBar = bars.bottom + barGap + barHeight + dp(20)
            list.updatePadding(
                left = bars.left + listPad,
                right = bars.right + listPad,
                bottom = max(underBar, ime.bottom + dp(16)),
            )
            setTabBarHidden(insets.isVisible(WindowInsetsCompat.Type.ime()))
            insets
        }

        if (savedInstanceState == null) {
            header.alpha = 0f
            header.translationY = dpf(10f)
            header.animate().alpha(1f).translationY(0f).setDuration(420L)
                .setInterpolator(DecelerateInterpolator(2f)).start()
            list.alpha = 0f
            list.translationY = dpf(22f)
            list.animate().alpha(1f).translationY(0f).setStartDelay(90L).setDuration(460L)
                .setInterpolator(DecelerateInterpolator(2f)).start()
            tabs.alpha = 0f
            tabs.translationY = dpf(36f)
            tabs.animate().alpha(1f).translationY(0f).setStartDelay(140L).setDuration(520L)
                .setInterpolator(DecelerateInterpolator(2.2f)).start()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val target = tabFromIntent(intent) ?: return
        if (query.isNotEmpty()) clearSearch(hideKeyboard = true)
        selectTab(target, animate = true)
    }

    override fun onResume() {
        super.onResume()
        // The time of day may have changed while Lumio was in the background
        greeting.setText(greetingRes())
        date.text = todayText()
        updateAccount()
        // A module opened from here moves to the front of "Recently opened"
        render()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_TAB, tab)
    }

    override fun onDestroy() {
        LumioAccount.removeListener(accountListener)
        super.onDestroy()
    }

    /* ---------------- Tabs ---------------- */

    private fun initialTab(savedInstanceState: Bundle?): Int {
        val saved = savedInstanceState?.getInt(STATE_TAB, -1) ?: -1
        if (saved in categories.indices) return saved
        tabFromIntent(intent)?.let { return it }
        return prefs.getInt(KEY_TAB, 0).coerceIn(0, categories.size - 1)
    }

    private fun tabFromIntent(intent: Intent?): Int? {
        if (intent == null || !intent.hasExtra(EXTRA_TAB)) return null
        return intent.getIntExtra(EXTRA_TAB, -1).takeIf { it in categories.indices }
    }

    private fun selectTab(index: Int, animate: Boolean) {
        val i = index.coerceIn(0, categories.size - 1)
        tabs.setSelectedIndex(i, animate)
        if (i == tab) return
        val forward = i > tab
        tab = i
        prefs.edit().putInt(KEY_TAB, i).apply()

        if (!animate) {
            titleView.setText(categories[i].title)
            render()
            list.scrollToPosition(0)
            return
        }

        // Quick crossfade: the old page slides out a little, the new one slides in from the other side
        val rtl = list.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val shift = dpf(28f) * (if (forward) 1f else -1f) * (if (rtl) -1f else 1f)
        list.animate().cancel()
        list.animate().alpha(0f).translationX(-shift).translationY(0f).setStartDelay(0L).setDuration(110L)
            .setInterpolator(AccelerateInterpolator())
            .withEndAction {
                render()
                list.scrollToPosition(0)
                list.translationX = shift
                list.animate().alpha(1f).translationX(0f).setDuration(260L)
                    .setInterpolator(DecelerateInterpolator(2f)).start()
            }
            .start()
        titleView.animate().cancel()
        titleView.animate().alpha(0f).setStartDelay(0L).setDuration(100L)
            .withEndAction {
                titleView.setText(categories[tab].title)
                titleView.animate().alpha(1f).setDuration(220L).start()
            }
            .start()
    }

    private fun setTabBarHidden(hidden: Boolean) {
        if (hidden == tabsHidden) return
        tabsHidden = hidden
        tabs.animate().cancel()
        if (hidden) {
            tabs.animate().alpha(0f).translationY(dpf(24f)).setStartDelay(0L).setDuration(150L)
                .withEndAction { tabs.visibility = View.INVISIBLE }
                .start()
        } else {
            tabs.visibility = View.VISIBLE
            tabs.animate().alpha(1f).translationY(0f).setStartDelay(0L).setDuration(240L)
                .setInterpolator(DecelerateInterpolator(2f)).start()
        }
    }

    /**
     * Swipe left / right on the list to move to the next / previous tab. A clearly horizontal drag
     * is taken from the cards (so it doesn't open one); vertical scrolling is untouched.
     */
    private inner class SwipeTabs : RecyclerView.OnItemTouchListener {
        private val slop = ViewConfiguration.get(this@HomeActivity).scaledTouchSlop
        private val minFling = ViewConfiguration.get(this@HomeActivity).scaledMinimumFlingVelocity * 4
        private var downX = 0f
        private var downY = 0f
        private var swiping = false
        private var tracker: VelocityTracker? = null

        override fun onInterceptTouchEvent(rv: RecyclerView, e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x
                    downY = e.y
                    swiping = false
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().also { it.addMovement(e) }
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(e)
                    if (query.isNotEmpty() || rv.scrollState == RecyclerView.SCROLL_STATE_DRAGGING) return false
                    val dx = e.x - downX
                    val dy = e.y - downY
                    if (abs(dx) > slop * 2 && abs(dx) > abs(dy) * 1.6f) {
                        swiping = true
                        rv.parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.recycle()
                    tracker = null
                }
            }
            return false
        }

        override fun onTouchEvent(rv: RecyclerView, e: MotionEvent) {
            if (!swiping) return
            tracker?.addMovement(e)
            val dx = e.x - downX
            when (e.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    // Follows the finger with resistance
                    rv.translationX = dx * 0.22f
                    rv.alpha = 1f - (abs(dx) / rv.width.coerceAtLeast(1)).coerceAtMost(0.4f)
                }
                MotionEvent.ACTION_UP -> {
                    val t = tracker
                    t?.computeCurrentVelocity(1000)
                    val vx = t?.xVelocity ?: 0f
                    val far = abs(dx) > rv.width * 0.22f
                    val fast = abs(vx) > minFling && abs(dx) > slop * 3
                    val rtl = rv.layoutDirection == View.LAYOUT_DIRECTION_RTL
                    var target = tab
                    if (far || fast) {
                        val towardNext = (dx < 0) != rtl
                        val step = if (towardNext) 1 else -1
                        target = (tab + step).coerceIn(0, categories.size - 1)
                    }
                    finish(rv)
                    if (target != tab) {
                        rv.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        selectTab(target, animate = true)
                    } else {
                        springBack(rv)
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    finish(rv)
                    springBack(rv)
                }
            }
        }

        override fun onRequestDisallowInterceptTouchEvent(disallowIntercept: Boolean) = Unit

        private fun springBack(rv: RecyclerView) {
            rv.animate().translationX(0f).alpha(1f).setStartDelay(0L).setDuration(220L)
                .setInterpolator(DecelerateInterpolator(2f)).start()
        }

        private fun finish(rv: RecyclerView) {
            swiping = false
            tracker?.recycle()
            tracker = null
            rv.parent?.requestDisallowInterceptTouchEvent(false)
        }
    }

    /* ---------------- Content ---------------- */

    /** Builds the list for the current tab, or the search results across every module. */
    private fun render() {
        val rows = ArrayList<LumioHomeAdapter.Row>()
        if (query.isNotEmpty()) {
            val terms = normalize(query).split(' ').filter { it.isNotEmpty() }
            val hits = categories.flatMap { Modules.inCategory(it) }.filter { matches(it, terms) }
            if (hits.isEmpty()) {
                rows += LumioHomeAdapter.Row.Empty(
                    R.drawable.lumio_ic_search,
                    R.string.lumio_search_empty_title,
                    R.string.lumio_search_empty_text,
                )
            } else {
                rows += LumioHomeAdapter.Row.Section(getString(R.string.lumio_search_results))
                hits.forEach { rows += LumioHomeAdapter.Row.Card(it, showCategory = true) }
            }
        } else {
            val recent = recentModules()
            if (recent.isNotEmpty()) {
                rows += LumioHomeAdapter.Row.Section(getString(R.string.lumio_recent))
                rows += LumioHomeAdapter.Row.Recent(recent)
            }
            val category = categories[tab]
            val modules = Modules.inCategory(category)
            rows += LumioHomeAdapter.Row.Section(getString(R.string.lumio_home_section))
            if (modules.isEmpty()) {
                rows += LumioHomeAdapter.Row.Empty(
                    category.icon,
                    R.string.lumio_empty_title,
                    R.string.lumio_empty_text,
                )
            } else {
                modules.forEach { rows += LumioHomeAdapter.Row.Card(it, showCategory = false) }
            }
        }
        adapter.submit(rows)
    }

    /* ---------------- Search ---------------- */

    private fun setUpSearch() {
        val box = findViewById<View>(R.id.lumio_home_search_box)
        search = findViewById(R.id.lumio_home_search)
        searchClear = findViewById(R.id.lumio_home_search_clear)
        box.background = LumioGlass.card(this, 25f)
        // Tapping anywhere on the glass pill puts the cursor in the field
        box.setOnClickListener { showKeyboard() }
        box.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        searchClear.pressSpring(0.85f)
        searchClear.setOnClickListener { clearSearch(hideKeyboard = false) }
        search.doAfterTextChanged { onQueryChanged(it?.toString().orEmpty()) }
        search.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard()
                true
            } else {
                false
            }
        }
        onBackPressedDispatcher.addCallback(this, clearSearchOnBack)
    }

    private fun onQueryChanged(text: String) {
        searchClear.isVisible = text.isNotEmpty()
        clearSearchOnBack.isEnabled = text.isNotEmpty()
        val q = text.trim()
        if (q == query) return
        query = q
        // A tab change may have left the list mid-animation
        list.animate().cancel()
        list.alpha = 1f
        list.translationX = 0f
        list.translationY = 0f
        render()
        list.scrollToPosition(0)
    }

    private fun clearSearch(hideKeyboard: Boolean) {
        if (search.text.isNotEmpty()) search.setText("")
        if (hideKeyboard) hideKeyboard()
    }

    private fun showKeyboard() {
        search.requestFocus()
        search.setSelection(search.text.length)
        WindowCompat.getInsetsController(window, search).show(WindowInsetsCompat.Type.ime())
    }

    private fun hideKeyboard() {
        if (!search.hasFocus()) return
        WindowCompat.getInsetsController(window, search).hide(WindowInsetsCompat.Type.ime())
        search.clearFocus()
        focusSink.requestFocus()
    }

    /** Every term must appear in the module's title, subtitle or category name. */
    private fun matches(module: LumioModule, terms: List<String>): Boolean {
        if (terms.isEmpty()) return true
        val haystack = normalize(
            getString(module.title) + " " + getString(module.subtitle) + " " + getString(module.category.title),
        )
        return terms.all { haystack.contains(it) }
    }

    /* ---------------- Recently opened ---------------- */

    private fun recentIds(): List<String> =
        prefs.getString(KEY_RECENT, null).orEmpty().split(',').filter { it.isNotBlank() }

    private fun recentModules(): List<LumioModule> =
        recentIds().mapNotNull { id -> Modules.all.firstOrNull { it.id == id } }
            .take(LumioHomeAdapter.RECENT_SLOTS)

    private fun remember(module: LumioModule) {
        val ids = recentIds().toMutableList()
        ids.remove(module.id)
        ids.add(0, module.id)
        prefs.edit().putString(KEY_RECENT, ids.take(RECENT_KEEP).joinToString(",")).apply()
    }

    private fun open(module: LumioModule) {
        try {
            startActivity(module.open(this))
            remember(module)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, R.string.lumio_open_failed, Toast.LENGTH_SHORT).show()
        } catch (e: SecurityException) {
            Toast.makeText(this, R.string.lumio_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /* ---------------- Header ---------------- */

    /** The header's account button: the username initial when signed in, a person icon when not. */
    private fun updateAccount() {
        val name = LumioAccount.username(this)
        val letter = if (name != null) LumioAccountUi.initial(this, name) ?: "O" else null
        accountInitial.isVisible = letter != null
        accountIcon.isVisible = letter == null
        accountInitial.text = letter ?: ""
        account.contentDescription = if (name.isNullOrBlank()) {
            getString(R.string.lumio_cd_account)
        } else {
            getString(R.string.lumio_cd_account) + ", " + name
        }
    }

    @StringRes
    private fun greetingRes(): Int = when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> R.string.lumio_greeting_morning
        in 12..17 -> R.string.lumio_greeting_day
        in 18..21 -> R.string.lumio_greeting_evening
        else -> R.string.lumio_greeting_night
    }

    /** For example "Perşembe, 24 Aralık" / "Thursday, December 24", in the app's language. */
    private fun todayText(): String {
        val locale = resources.configuration.locales[0]
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM")
        return java.text.SimpleDateFormat(pattern, locale).format(Date())
    }

    companion object {
        /** Int extra 0..4: the tab to open (Sağlık, Güvenlik, Para, Araçlar, Eğlence). */
        const val EXTRA_TAB = "lumio_tab"

        private const val PREFS = "lumio_home"
        private const val KEY_TAB = "tab"
        private const val KEY_RECENT = "recent"
        private const val STATE_TAB = "lumio_home_tab"
        private const val RECENT_KEEP = 8

        private val TURKISH: Locale = Locale.forLanguageTag("tr")
        private val MARKS = Regex("\\p{Mn}+")
        private val SPACES = Regex("\\s+")

        /** Lowercase (Turkish rules), no accents, dotless ı as i: "İlaç" and "ILAC" both become "ilac". */
        fun normalize(s: String): String =
            Normalizer.normalize(s.lowercase(TURKISH), Normalizer.Form.NFD)
                .replace(MARKS, "")
                .replace('ı', 'i')
                .replace(SPACES, " ")
                .trim()
    }
}
