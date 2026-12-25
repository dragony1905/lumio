package com.dragony.onemligunler.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.dragony.onemligunler.R
import com.dragony.onemligunler.data.GunDates
import com.dragony.onemligunler.data.GunEvent
import com.dragony.onemligunler.data.GunKind
import com.dragony.onemligunler.data.GunPrefs
import com.dragony.onemligunler.data.GunPresets
import com.dragony.onemligunler.data.GunStore
import com.dragony.onemligunler.remind.GunNotifier
import com.dragony.onemligunler.remind.GunReminders
import java.time.LocalDate

/** The list of important days: next-up hero with a ring, search, filter, grouped countdown cards. */
class MainActivity : GunBaseActivity() {

    private lateinit var content: LinearLayout
    private lateinit var summary: TextView
    private lateinit var notifBanner: View
    private lateinit var hero: View
    private lateinit var heroLabel: TextView
    private lateinit var heroTitle: TextView
    private lateinit var heroSub: TextView
    private lateinit var heroWhen: TextView
    private lateinit var heroRing: GunDaysRing
    private lateinit var confetti: GunConfettiView
    private lateinit var searchBox: View
    private lateinit var search: EditText
    private lateinit var searchClear: ImageView
    private lateinit var filter: View
    private val filterChips = mutableListOf<TextView>()
    private lateinit var list: LinearLayout
    private lateinit var filterEmpty: View
    private lateinit var empty: View
    private lateinit var fab: View

    private var filterIndex = 0
    private var query = ""
    private var celebratedId: Long = -1L
    private var renderedDay: LocalDate? = null

    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        GunPrefs.setAskedNotifications(this)
        updateNotifBanner()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.gun_activity_main)
        filterIndex = savedInstanceState?.getInt(K_FILTER, 0) ?: 0

        content = findViewById(R.id.gun_main_content)
        summary = findViewById(R.id.gun_main_summary)
        notifBanner = findViewById(R.id.gun_main_notif)
        hero = findViewById(R.id.gun_hero)
        heroLabel = findViewById(R.id.gun_hero_label)
        heroTitle = findViewById(R.id.gun_hero_title)
        heroSub = findViewById(R.id.gun_hero_sub)
        heroWhen = findViewById(R.id.gun_hero_when)
        heroRing = findViewById(R.id.gun_hero_ring)
        confetti = findViewById(R.id.gun_hero_confetti)
        searchBox = findViewById(R.id.gun_search_box)
        search = findViewById(R.id.gun_search)
        searchClear = findViewById(R.id.gun_search_clear)
        filter = findViewById(R.id.gun_filter)
        list = findViewById(R.id.gun_list)
        filterEmpty = findViewById(R.id.gun_filter_empty)
        empty = findViewById(R.id.gun_empty)
        fab = findViewById(R.id.gun_fab)

        val side = gunDp(20)
        val fabMargin = gunDp(22)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.gun_main_root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            content.setPadding(bars.left + side, bars.top, bars.right + side, maxOf(bars.bottom, ime.bottom) + gunDp(120))
            fab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = bars.bottom + gunDp(24)
                marginEnd = bars.right + fabMargin
            }
            insets
        }

        // Glass surfaces
        hero.background = GunGlass.card(this, 28f)
        hero.clipToOutline = true
        hero.gunPressSpring(0.98f)
        notifBanner.background = GunGlass.card(this, 20f)
        findViewById<ImageView>(R.id.gun_main_notif_icon).imageTintList =
            ColorStateList.valueOf(gunColor(R.attr.gun_accent, Color.BLUE))
        findViewById<TextView>(R.id.gun_main_notif_action).apply {
            background = GunGlass.accentPill(this@MainActivity)
            gunPressSpring()
            setOnClickListener { enableNotifications() }
        }
        searchBox.background = GunGlass.pill(this)
        val settings = findViewById<ImageView>(R.id.gun_main_settings)
        settings.background = GunGlass.circle(this)
        settings.gunPressSpring(0.9f)
        settings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        fab.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(gunColor(R.attr.gun_accent, Color.BLUE), gunColor(R.attr.gun_accent2, Color.BLUE)),
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(gunDp(1), 0x40FFFFFF)
        }
        fab.gunPressSpring(0.88f)
        fab.setOnClickListener { openEditor(null) }

        findViewById<TextView>(R.id.gun_empty_add).apply {
            background = GunGlass.accentPill(this@MainActivity)
            gunPressSpring()
            setOnClickListener { openEditor(null) }
        }
        findViewById<TextView>(R.id.gun_empty_presets).apply {
            background = GunGlass.pill(this@MainActivity)
            gunPressSpring()
            setOnClickListener { addPresets() }
        }
        empty.background = GunGlass.card(this, 28f)

        val chipRow = findViewById<LinearLayout>(R.id.gun_filter_chips)
        listOf(
            getString(R.string.gun_filter_all),
            "${GunKind.BIRTHDAY.emoji}  " + getString(R.string.gun_filter_birthdays),
            "${GunKind.ANNIVERSARY.emoji}  " + getString(R.string.gun_filter_anniversaries),
            "${GunKind.HOLIDAY.emoji}  " + getString(R.string.gun_filter_other),
        ).forEachIndexed { i, label ->
            val chip = GunChips.make(this, label, 38)
            chip.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, gunDp(38)).apply {
                if (i > 0) marginStart = gunDp(8)
            }
            chip.setOnClickListener {
                filterIndex = i
                refreshFilterChips()
                renderList()
            }
            filterChips += chip
            chipRow.addView(chip)
        }
        refreshFilterChips()

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim() ?: ""
                searchClear.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
                renderList()
            }
        })
        search.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard(v)
                true
            } else false
        }
        searchClear.setOnClickListener {
            search.setText("")
            hideKeyboard(search)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(K_FILTER, filterIndex)
    }

    private fun refreshFilterChips() =
        filterChips.forEachIndexed { i, c -> GunChips.style(c, i == filterIndex) }

    override fun onResume() {
        super.onResume()
        render()
        updateNotifBanner()
        maybeAskNotificationsOnce()
    }

    private fun openEditor(e: GunEvent?) {
        val i = Intent(this, EditActivity::class.java)
        if (e != null) i.putExtra(EditActivity.EXTRA_ID, e.id)
        startActivity(i)
    }

    private fun hideKeyboard(v: View) {
        v.clearFocus()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
    }

    /* ---------------- Notifications ---------------- */

    private fun needsPermission(): Boolean = Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    private fun updateNotifBanner() {
        val show = GunStore.all(this).isNotEmpty() && !GunNotifier.canPost(this) &&
            (GunPrefs.askedNotifications(this) || Build.VERSION.SDK_INT < 33)
        notifBanner.visibility = if (show) View.VISIBLE else View.GONE
    }

    /** Asks once, after the first day was added (the reason is clear then). */
    private fun maybeAskNotificationsOnce() {
        if (GunStore.all(this).isEmpty() || GunPrefs.askedNotifications(this)) return
        if (needsPermission()) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            GunPrefs.setAskedNotifications(this)
        }
    }

    private fun enableNotifications() {
        if (needsPermission() && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val intents = listOf(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName),
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
        )
        for (i in intents) {
            try {
                startActivity(i)
                return
            } catch (e: ActivityNotFoundException) {
                // next
            }
        }
    }

    /* ---------------- Presets ---------------- */

    private fun addPresets() {
        var added = 0
        val have = GunStore.all(this)
        for (p in GunPresets.all) {
            val title = getString(p.title)
            if (have.any { it.title.equals(title, true) }) continue
            val gift = p.title in GunPresets.starter
            GunStore.save(
                this,
                GunEvent(
                    id = GunStore.newId(this), title = title, kind = p.kind, day = p.day, month = p.month,
                    yearly = true, rule = p.rule, reminders = if (gift) listOf(0, 7) else listOf(0),
                ),
            )
            added++
        }
        GunReminders.schedule(this)
        Toast.makeText(this, getString(R.string.gun_presets_added, added), Toast.LENGTH_SHORT).show()
        render()
        maybeAskNotificationsOnce()
    }

    /* ---------------- Rendering ---------------- */

    private fun render() {
        val today = LocalDate.now()
        renderedDay = today
        val all = GunStore.all(this)
        val hasAny = all.isNotEmpty()
        empty.visibility = if (hasAny) View.GONE else View.VISIBLE
        searchBox.visibility = if (all.size >= 6) View.VISIBLE else View.GONE
        if (all.size < 6 && query.isNotEmpty()) search.setText("")
        filter.visibility = if (hasAny) View.VISIBLE else View.GONE
        fab.visibility = if (hasAny) View.VISIBLE else View.GONE

        val thisMonth = all.count {
            val d = GunDates.next(it, today)
            !d.isBefore(today) && d.year == today.year && d.month == today.month
        }
        summary.text = if (hasAny) getString(R.string.gun_count_summary, all.size, thisMonth) else ""
        summary.visibility = if (hasAny) View.VISIBLE else View.GONE

        renderHero(all, today)
        renderList()
    }

    private fun renderHero(all: List<GunEvent>, today: LocalDate) {
        val next = GunDates.sorted(all, today).firstOrNull { GunDates.daysUntil(it, today) >= 0 }
        if (next == null) {
            hero.visibility = View.GONE
            return
        }
        hero.visibility = View.VISIBLE
        val days = GunDates.daysUntil(next, today)
        val tint = tintFor(next.kind)
        heroLabel.text = if (days == 0L) getString(R.string.gun_today_celebrate) else getString(R.string.gun_next_up)
        heroTitle.text = "${next.kind.emoji}  ${next.title}"
        heroSub.text = GunText.subtitle(this, next, today)
        heroWhen.text = GunText.relative(this, days)
        heroWhen.background = GradientDrawable().apply {
            cornerRadius = gunDpf(999f)
            setColor(tint)
        }
        val (num, unit) = GunText.countdown(this, days)
        heroRing.number = num
        heroRing.unit = if (days == 0L) "" else unit
        heroRing.setColors(gunColor(R.attr.gun_accent, tint), gunColor(R.attr.gun_accent2, tint))
        heroRing.setProgress(GunDates.progress(next, today))
        hero.contentDescription = getString(
            R.string.gun_card_desc, next.title, GunText.relative(this, days), heroSub.text,
        )
        hero.setOnClickListener { openEditor(next) }
        if (days == 0L && celebratedId != next.id) {
            celebratedId = next.id
            confetti.burst()
        }
    }

    private fun matchesFilter(e: GunEvent): Boolean = when (filterIndex) {
        1 -> e.kind == GunKind.BIRTHDAY
        2 -> e.kind == GunKind.ANNIVERSARY
        3 -> e.kind != GunKind.BIRTHDAY && e.kind != GunKind.ANNIVERSARY
        else -> true
    }

    private fun matchesQuery(e: GunEvent): Boolean {
        if (query.isEmpty()) return true
        val loc = GunText.locale(this)
        return e.title.lowercase(loc).contains(query.lowercase(loc)) ||
            e.note.lowercase(loc).contains(query.lowercase(loc))
    }

    private fun renderList() {
        list.removeAllViews()
        val today = renderedDay ?: LocalDate.now()
        val all = GunStore.all(this)
        val shown = GunDates.sorted(all, today).filter { matchesFilter(it) && matchesQuery(it) }
        filterEmpty.visibility = if (all.isNotEmpty() && shown.isEmpty()) View.VISIBLE else View.GONE
        var lastSection = -1
        for (e in shown) {
            val days = GunDates.daysUntil(e, today)
            val section = when {
                days < 0 -> 4
                days == 0L -> 0
                days <= 7 -> 1
                days <= 31 -> 2
                else -> 3
            }
            if (section != lastSection) {
                lastSection = section
                list.addView(sectionHeader(section))
            }
            list.addView(card(e, days, today))
        }
    }

    private fun sectionHeader(section: Int): View = TextView(this).apply {
        setTextAppearance(R.style.Gun_Text_Section)
        setText(
            when (section) {
                0 -> R.string.gun_section_today
                1 -> R.string.gun_section_week
                2 -> R.string.gun_section_month
                3 -> R.string.gun_section_later
                else -> R.string.gun_section_past
            }
        )
        isAllCaps = true
        setTextColor(gunColor(R.attr.gun_textMuted, Color.GRAY))
        typeface = gunFont(R.font.inter_semibold)
        ViewCompat.setAccessibilityHeading(this, true)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = gunDp(24)
            marginStart = gunDp(6)
            bottomMargin = gunDp(2)
        }
    }

    private fun tintFor(k: GunKind): Int =
        if (k == GunKind.OTHER) gunColor(R.attr.gun_accent, k.color) else k.color

    private fun card(e: GunEvent, days: Long, today: LocalDate): View {
        val v = layoutInflater.inflate(R.layout.gun_item_day, list, false)
        val tint = tintFor(e.kind)
        v.background = if (days == 0L) {
            val base = GunGlass.card(this, 22f)
            val ring = GradientDrawable().apply {
                cornerRadius = gunDpf(22f)
                setColor(Color.TRANSPARENT)
                setStroke(gunDp(2), gunAlpha(tint, 0.85f))
            }
            android.graphics.drawable.LayerDrawable(arrayOf(base, ring))
        } else GunGlass.card(this, 22f)
        if (days < 0) v.alpha = 0.6f
        v.findViewById<View>(R.id.gun_day_tile).background = GunGlass.iconTile(this, tint, 14f)
        v.findViewById<TextView>(R.id.gun_day_emoji).text = e.kind.emoji
        v.findViewById<TextView>(R.id.gun_day_title).text = e.title
        val sub = GunText.subtitle(this, e, today)
        v.findViewById<TextView>(R.id.gun_day_sub).text = sub
        val (num, unit) = GunText.countdown(this, days)
        v.findViewById<TextView>(R.id.gun_day_count).apply {
            text = num
            setTextColor(if (days in 0..7) tint else gunColor(R.attr.gun_textPrimary, Color.BLACK))
            textSize = if (days == 0L || days < 0) 20f else 22f
        }
        v.findViewById<TextView>(R.id.gun_day_unit).text = unit
        v.contentDescription = getString(R.string.gun_card_desc, e.title, GunText.relative(this, days), sub)
        v.gunPressSpring(0.97f)
        v.setOnClickListener { openEditor(e) }
        return v
    }

    private companion object {
        const val K_FILTER = "filter"
    }
}
