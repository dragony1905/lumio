package com.dragony.notlar.ui

import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.core.widget.NestedScrollView
import com.dragony.notlar.R
import com.dragony.notlar.alarm.NotlarNotifier
import com.dragony.notlar.alarm.NotlarReminders
import com.dragony.notlar.data.Entry
import com.dragony.notlar.data.NotlarPrefs
import com.dragony.notlar.data.NotlarStore
import java.time.LocalDate

/**
 * The list screen: search, four tabs (All, Notes, Lists, Tasks), pinned entries on top,
 * tasks grouped by date, and a floating glass + button for something new.
 */
class MainActivity : NotlarBaseActivity() {

    private lateinit var list: LinearLayout
    private lateinit var empty: View
    private lateinit var subtitle: TextView
    private lateinit var tabs: NotlarSegmentedControl
    private lateinit var search: EditText
    private lateinit var undo: View
    private lateinit var scroll: NestedScrollView

    private var tab = TAB_ALL
    private var query = ""
    private var firstRender = true
    private var undoEntry: Entry? = null
    private val hideUndo = Runnable { hideUndoPill() }

    private val changed = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) = render()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.notlar_activity_main)
        tab = savedInstanceState?.getInt(K_TAB, TAB_ALL) ?: TAB_ALL

        list = findViewById(R.id.notlar_main_list)
        empty = findViewById(R.id.notlar_main_empty)
        subtitle = findViewById(R.id.notlar_main_subtitle)
        scroll = findViewById(R.id.notlar_main_scroll)
        undo = findViewById(R.id.notlar_main_undo)

        val root = findViewById<View>(R.id.notlar_main_root)
        val content = findViewById<View>(R.id.notlar_main_content)
        val fab = findViewById<View>(R.id.notlar_main_fab)
        val side = notlarDp(20)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            content.setPadding(bars.left + side, bars.top, bars.right + side, bars.bottom + notlarDp(120))
            fab.updateLayoutParams<FrameLayout.LayoutParams> {
                marginEnd = bars.right + notlarDp(22)
                bottomMargin = bars.bottom + notlarDp(22)
            }
            undo.updateLayoutParams<FrameLayout.LayoutParams> {
                bottomMargin = bars.bottom + notlarDp(30)
            }
            insets
        }

        findViewById<ImageView>(R.id.notlar_main_settings).apply {
            background = NotlarGlass.circle(this@MainActivity)
            notlarPressSpring(0.9f)
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }

        // Search pill
        findViewById<View>(R.id.notlar_main_search_box).background = NotlarGlass.pill(this)
        search = findViewById(R.id.notlar_main_search)
        val clear = findViewById<ImageView>(R.id.notlar_main_search_clear)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString().orEmpty()
                clear.visibility = if (query.isEmpty()) View.GONE else View.VISIBLE
                render()
            }
        })
        search.setOnEditorActionListener { v, id, _ ->
            if (id == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard(v)
                true
            } else false
        }
        clear.setOnClickListener {
            search.setText("")
            hideKeyboard(search)
        }

        tabs = findViewById(R.id.notlar_main_tabs)
        tabs.setSegments(
            listOf(
                getString(R.string.notlar_tab_all),
                getString(R.string.notlar_tab_notes),
                getString(R.string.notlar_tab_lists),
                getString(R.string.notlar_tab_tasks),
            )
        )
        tabs.setSelectedIndex(tab)
        tabs.setOnSegmentSelectedListener {
            tab = it
            firstRender = true
            render()
        }

        // Floating + button: accent gradient circle with a glass sheen and a soft shadow
        fab.background = fabBackground()
        fab.elevation = notlarDpf(10f)
        fab.notlarPressSpring(0.88f)
        fab.notlarAsButton()
        fab.setOnClickListener { showNewSheet() }

        // Undo pill
        undo.background = NotlarGlass.pill(this).let { glass ->
            val solid = GradientDrawable().apply {
                cornerRadius = notlarDpf(999f)
                setColor(notlarColor(android.R.attr.colorBackground, Color.WHITE))
            }
            LayerDrawable(arrayOf(solid, glass))
        }
        undo.elevation = notlarDpf(8f)
        findViewById<View>(R.id.notlar_main_undo_button).apply {
            notlarPressSpring(0.92f)
            notlarAsButton()
            setOnClickListener { undoDelete() }
        }

        findViewById<View>(R.id.notlar_main_empty_tile).background =
            NotlarGlass.iconTile(this, notlarColor(R.attr.notlar_accent, Color.BLUE), 24f)
        findViewById<ImageView>(R.id.notlar_main_empty_icon).imageTintList =
            ColorStateList.valueOf(notlarColor(R.attr.notlar_accent, Color.BLUE))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(K_TAB, tab)
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this, changed, IntentFilter(NotlarNotifier.ACTION_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun onStop() {
        try {
            unregisterReceiver(changed)
        } catch (_: Exception) {
        }
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        undo.removeCallbacks(hideUndo)
        super.onDestroy()
    }

    private fun hideKeyboard(v: View) {
        v.clearFocus()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
    }

    private fun fabBackground(): Drawable {
        val a1 = notlarColor(R.attr.notlar_accent, Color.BLUE)
        val a2 = notlarColor(R.attr.notlar_accent2, a1)
        val base = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(a1, a2)).apply {
            shape = GradientDrawable.OVAL
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(0x59FFFFFF, 0x00FFFFFF, 0x00FFFFFF),
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(notlarDp(1), 0x40FFFFFF)
        }
        return LayerDrawable(arrayOf<Drawable>(base, sheen))
    }

    /* ---------------- New entry ---------------- */

    private fun showNewSheet() {
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)
        NotlarSheet(this)
            .title(getString(R.string.notlar_new))
            .action(R.drawable.notlar_ic_note, getString(R.string.notlar_kind_note), accent, subtitle = getString(R.string.notlar_kind_note_sub)) {
                openNew(Entry.KIND_NOTE)
            }
            .action(R.drawable.notlar_ic_list, getString(R.string.notlar_kind_list), 0xFF34C759.toInt(), subtitle = getString(R.string.notlar_kind_list_sub)) {
                openNew(Entry.KIND_LIST)
            }
            .action(R.drawable.notlar_ic_task, getString(R.string.notlar_kind_task), 0xFFFF9500.toInt(), subtitle = getString(R.string.notlar_kind_task_sub)) {
                openNew(Entry.KIND_TASK)
            }
            .show()
    }

    private fun openNew(kind: String) {
        startActivity(EditorActivity.newIntent(this, kind))
    }

    /* ---------------- List ---------------- */

    private fun render() {
        if (!::list.isInitialized) return
        val all = NotlarStore.all(this)
        val now = System.currentTimeMillis()
        val openTasks = all.count { it.isTask && !it.done }
        val overdue = all.count { it.isTask && !it.done && it.due in 1 until now }
        subtitle.text = when {
            all.isEmpty() -> getString(R.string.notlar_subtitle_empty)
            overdue > 0 -> resources.getQuantityString(R.plurals.notlar_subtitle_overdue, overdue, overdue)
            openTasks > 0 -> resources.getQuantityString(R.plurals.notlar_subtitle_open, openTasks, openTasks)
            else -> resources.getQuantityString(R.plurals.notlar_subtitle_count, all.size, all.size)
        }

        val showDone = NotlarPrefs.showDone(this)
        val shown = all.filter { e ->
            when (tab) {
                TAB_NOTES -> e.kind == Entry.KIND_NOTE
                TAB_LISTS -> e.kind == Entry.KIND_LIST
                TAB_TASKS -> e.isTask
                else -> true
            } && e.matches(query) && (showDone || !(e.isTask && e.done))
        }

        list.removeAllViews()
        if (shown.isEmpty()) {
            showEmpty(all.isEmpty())
            return
        }
        empty.visibility = View.GONE

        val sections = if (tab == TAB_TASKS) taskSections(shown, now) else generalSections(shown)
        var index = 0
        sections.forEach { (title, entries) ->
            if (entries.isEmpty()) return@forEach
            if (title != null) list.addView(sectionTitle(title.first, title.second))
            entries.forEach { e ->
                val card = card(e, now)
                list.addView(card)
                if (firstRender) {
                    card.alpha = 0f
                    card.translationY = notlarDpf(14f)
                    card.animate().alpha(1f).translationY(0f)
                        .setStartDelay((index * 28L).coerceAtMost(280L))
                        .setDuration(320L)
                        .start()
                }
                index++
            }
        }
        firstRender = false
    }

    private fun showEmpty(nothingAtAll: Boolean) {
        empty.visibility = View.VISIBLE
        val title = findViewById<TextView>(R.id.notlar_main_empty_title)
        val text = findViewById<TextView>(R.id.notlar_main_empty_text)
        val icon = findViewById<ImageView>(R.id.notlar_main_empty_icon)
        when {
            query.isNotBlank() -> {
                icon.setImageResource(R.drawable.notlar_ic_search)
                title.setText(R.string.notlar_empty_search)
                text.text = getString(R.string.notlar_empty_search_sub, query.trim())
            }
            nothingAtAll -> {
                icon.setImageResource(R.drawable.notlar_ic_note)
                title.setText(R.string.notlar_empty_title)
                text.setText(R.string.notlar_empty_sub)
            }
            tab == TAB_TASKS -> {
                icon.setImageResource(R.drawable.notlar_ic_task)
                title.setText(R.string.notlar_empty_tasks)
                text.setText(R.string.notlar_empty_tasks_sub)
            }
            tab == TAB_LISTS -> {
                icon.setImageResource(R.drawable.notlar_ic_list)
                title.setText(R.string.notlar_empty_lists)
                text.setText(R.string.notlar_empty_lists_sub)
            }
            else -> {
                icon.setImageResource(R.drawable.notlar_ic_note)
                title.setText(R.string.notlar_empty_notes)
                text.setText(R.string.notlar_empty_notes_sub)
            }
        }
    }

    /** Pinned first, then the rest; open tasks before finished ones, newest edits first. */
    private fun generalSections(shown: List<Entry>): List<Pair<Pair<String, Int>?, List<Entry>>> {
        val order = compareBy<Entry> { it.isTask && it.done }.thenByDescending { it.updated }
        val pinned = shown.filter { it.pinned }.sortedWith(order)
        val rest = shown.filterNot { it.pinned }.sortedWith(order)
        if (pinned.isEmpty()) return listOf(null to rest)
        return listOf(
            (getString(R.string.notlar_section_pinned) to R.drawable.notlar_ic_pin) to pinned,
            (getString(R.string.notlar_section_others) to 0) to rest,
        )
    }

    /** Tasks by date: overdue, today, upcoming, no date, done. */
    private fun taskSections(shown: List<Entry>, now: Long): List<Pair<Pair<String, Int>?, List<Entry>>> {
        val open = shown.filterNot { it.done }
        val today = LocalDate.now()
        fun dayOf(e: Entry) = NotlarDates.toLocal(e.due).toLocalDate()
        val byDue = compareByDescending<Entry> { it.pinned }.thenBy { it.due }
        val overdue = open.filter { it.due in 1 until now }.sortedWith(byDue)
        val todayList = open.filter { it.due >= now && dayOf(it) == today }.sortedWith(byDue)
        val upcoming = open.filter { it.due >= now && dayOf(it).isAfter(today) }.sortedWith(byDue)
        val noDate = open.filter { it.due == 0L }
            .sortedWith(compareByDescending<Entry> { it.pinned }.thenByDescending { it.updated })
        val done = shown.filter { it.done }.sortedByDescending { it.updated }
        return listOf(
            (getString(R.string.notlar_section_overdue) to R.drawable.notlar_ic_clock) to overdue,
            (getString(R.string.notlar_section_today) to R.drawable.notlar_ic_sun) to todayList,
            (getString(R.string.notlar_section_upcoming) to R.drawable.notlar_ic_calendar) to upcoming,
            (getString(R.string.notlar_section_nodate) to R.drawable.notlar_ic_task) to noDate,
            (getString(R.string.notlar_section_done) to R.drawable.notlar_ic_check) to done,
        )
    }

    private fun sectionTitle(text: String, icon: Int): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(notlarDp(6), notlarDp(24), notlarDp(6), notlarDp(10))
        }
        if (icon != 0) {
            row.addView(ImageView(this).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(notlarColor(R.attr.notlar_textMuted, Color.GRAY))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }, LinearLayout.LayoutParams(notlarDp(15), notlarDp(15)).apply { marginEnd = notlarDp(7) })
        }
        row.addView(TextView(this).apply {
            this.text = text
            setTextAppearance(R.style.Notlar_Text_Section)
            ViewCompat.setAccessibilityHeading(this, true)
        })
        return row
    }

    /* ---------------- Cards ---------------- */

    private fun card(e: Entry, now: Long): View {
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)
        val primary = notlarColor(R.attr.notlar_textPrimary, Color.BLACK)
        val muted = notlarColor(R.attr.notlar_textMuted, Color.GRAY)
        val label = NotlarLabels.color(e.color)

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBackground(label)
            setPadding(notlarDp(16), notlarDp(14), notlarDp(14), notlarDp(15))
            isClickable = true
            isFocusable = true
            notlarPressSpring(0.975f)
            setOnClickListener { startActivity(EditorActivity.openIntent(this@MainActivity, e.id)) }
            setOnLongClickListener {
                performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                showActions(e)
                true
            }
        }
        card.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = notlarDp(10)
        }

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
        }
        card.addView(top)

        if (e.isTask) {
            val check = NotlarCheck(this).apply {
                setChecked(e.done, false)
                if (label != 0) this.accent = label
                contentDescription = e.title.ifBlank { getString(R.string.notlar_untitled_task) }
                setOnClickListener { toggleTask(e, this) }
            }
            top.addView(check, LinearLayout.LayoutParams(notlarDp(26), notlarDp(26)).apply {
                marginEnd = notlarDp(12)
                topMargin = notlarDp(-2)
            })
        }

        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        top.addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val hasTitle = e.title.isNotBlank()
        val titleText = when {
            hasTitle -> e.title.trim()
            e.kind == Entry.KIND_NOTE && e.body.isNotBlank() -> null
            e.isTask -> getString(R.string.notlar_untitled_task)
            e.isList -> getString(R.string.notlar_untitled_list)
            else -> getString(R.string.notlar_untitled_note)
        }
        if (titleText != null) {
            texts.addView(TextView(this).apply {
                text = titleText
                typeface = notlarFont(R.font.inter_semibold)
                textSize = 16.5f
                includeFontPadding = false
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(if (e.isTask && e.done) muted else primary)
                if (e.isTask && e.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                setLineSpacing(notlarDpf(2f), 1f)
            })
        }

        // Body preview
        if (e.body.isNotBlank() && !e.isList) {
            texts.addView(TextView(this).apply {
                text = e.body.trim()
                typeface = notlarFont(if (titleText == null) R.font.inter_medium else R.font.inter_regular)
                textSize = if (titleText == null) 15.5f else 14f
                includeFontPadding = false
                maxLines = if (e.isTask) 2 else 5
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(if (titleText == null) primary else muted)
                setLineSpacing(notlarDpf(3f), 1f)
                if (titleText != null) setPadding(0, notlarDp(6), 0, 0)
            })
        }

        // Pin + color dot
        if (e.pinned || label != 0) {
            val marks = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            if (label != 0) {
                marks.addView(View(this).apply {
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(label)
                    }
                    contentDescription = getString(NotlarLabels.names[e.color])
                }, LinearLayout.LayoutParams(notlarDp(9), notlarDp(9)).apply { marginStart = notlarDp(8) })
            }
            if (e.pinned) {
                marks.addView(ImageView(this).apply {
                    setImageResource(R.drawable.notlar_ic_pin)
                    imageTintList = ColorStateList.valueOf(muted)
                    contentDescription = getString(R.string.notlar_pinned)
                }, LinearLayout.LayoutParams(notlarDp(16), notlarDp(16)).apply { marginStart = notlarDp(6) })
            }
            top.addView(marks, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, notlarDp(20)))
        }

        // Checklist preview
        if (e.isList) addListPreview(card, e, accent, primary, muted)

        // Task date chip
        if (e.isTask && e.due > 0L) {
            val late = !e.done && e.due < now
            val color = when {
                e.done -> muted
                late -> RED
                else -> accent
            }
            val chip = notlarChip(
                NotlarDates.label(this, e.due),
                color,
                if (e.remind) R.drawable.notlar_ic_bell else R.drawable.notlar_ic_calendar,
            )
            card.addView(chip, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = notlarDp(10)
                marginStart = notlarDp(38)
            })
        }
        return card
    }

    private fun cardBackground(label: Int): Drawable {
        val glass = NotlarGlass.card(this, 22f)
        if (label == 0) return glass
        // A faint wash of the label color over the glass
        val tint = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(notlarAlpha(label, if (notlarIsNight()) 0.16f else 0.12f), notlarAlpha(label, 0.03f)),
        ).apply { cornerRadius = notlarDpf(22f) }
        return LayerDrawable(arrayOf(glass, tint))
    }

    private fun addListPreview(card: LinearLayout, e: Entry, accent: Int, primary: Int, muted: Int) {
        val items = e.items.filter { it.text.isNotBlank() }
        val total = items.size
        val doneCount = items.count { it.done }
        val visible = items.sortedBy { it.done }.take(5)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, notlarDp(8), 0, 0)
        }
        visible.forEach { item ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, notlarDp(4), 0, notlarDp(4))
            }
            val check = NotlarCheck(this).apply {
                setChecked(item.done, false)
                isClickable = false
                isFocusable = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            row.addView(check, LinearLayout.LayoutParams(notlarDp(19), notlarDp(19)).apply { marginEnd = notlarDp(10) })
            row.addView(TextView(this).apply {
                text = item.text.trim()
                typeface = notlarFont(R.font.inter_regular)
                textSize = 14.5f
                includeFontPadding = false
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(if (item.done) muted else primary)
                if (item.done) paintFlags = paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            // Tap a line to tick it right here
            row.isClickable = true
            row.contentDescription = item.text
            row.setOnClickListener {
                val fresh = NotlarStore.get(this, e.id) ?: return@setOnClickListener
                fresh.items.firstOrNull { it.text == item.text && it.done == item.done }?.let { it.done = !it.done }
                fresh.items.sortBy { it.done }
                fresh.updated = System.currentTimeMillis()
                NotlarStore.save(this, fresh)
                check.setChecked(!item.done, true)
                list.postDelayed({ render() }, 380L)
            }
            box.addView(row)
        }
        card.addView(box)

        if (total > 0) {
            val foot = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, notlarDp(8), 0, 0)
            }
            // Progress bar
            val track = FrameLayout(this).apply {
                background = GradientDrawable().apply {
                    cornerRadius = notlarDpf(99f)
                    setColor(notlarColor(R.attr.notlar_trackFill, 0x14000000))
                }
            }
            val fill = View(this).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(accent, notlarColor(R.attr.notlar_accent2, accent)),
                ).apply { cornerRadius = notlarDpf(99f) }
            }
            track.addView(fill, FrameLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT))
            track.post {
                fill.updateLayoutParams<FrameLayout.LayoutParams> {
                    width = (track.width * doneCount / total.toFloat()).toInt()
                }
            }
            foot.addView(track, LinearLayout.LayoutParams(0, notlarDp(5), 1f))
            foot.addView(TextView(this).apply {
                text = getString(R.string.notlar_progress, doneCount, total)
                typeface = notlarFont(R.font.inter_semibold)
                textSize = 12.5f
                fontFeatureSettings = "tnum"
                includeFontPadding = false
                setTextColor(muted)
            }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = notlarDp(10)
            })
            if (total > visible.size) {
                foot.addView(TextView(this).apply {
                    text = getString(R.string.notlar_more_items, total - visible.size)
                    typeface = notlarFont(R.font.inter_medium)
                    textSize = 12.5f
                    includeFontPadding = false
                    setTextColor(accent)
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginStart = notlarDp(10)
                })
            }
            card.addView(foot)
        }
    }

    private fun toggleTask(e: Entry, check: NotlarCheck) {
        val fresh = NotlarStore.get(this, e.id) ?: return
        fresh.done = !fresh.done
        fresh.updated = System.currentTimeMillis()
        NotlarStore.save(this, fresh)
        NotlarReminders.schedule(this, fresh)
        if (fresh.done) NotlarNotifier.cancel(this, fresh.id)
        check.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
        check.setChecked(fresh.done, true)
        list.postDelayed({ render() }, 420L)
    }

    /* ---------------- Long press ---------------- */

    private fun showActions(e: Entry) {
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)
        val sheet = NotlarSheet(this)
            .title(e.title.ifBlank { e.body.lineSequence().firstOrNull().orEmpty() }.take(60).ifBlank { getString(R.string.notlar_actions) })
            .action(
                R.drawable.notlar_ic_pin,
                getString(if (e.pinned) R.string.notlar_unpin else R.string.notlar_pin),
                accent,
            ) {
                update(e.id) { it.pinned = !it.pinned }
            }
            .action(R.drawable.notlar_ic_palette, getString(R.string.notlar_color_label), accent) {
                pickColor(this, e.color) { c -> update(e.id) { it.color = c } }
            }
        if (e.isTask) {
            sheet.action(
                R.drawable.notlar_ic_check,
                getString(if (e.done) R.string.notlar_mark_open else R.string.notlar_mark_done),
                0xFF34C759.toInt(),
            ) {
                update(e.id) {
                    it.done = !it.done
                    if (it.done) NotlarNotifier.cancel(this, it.id)
                }
            }
        }
        sheet.action(R.drawable.notlar_ic_copy, getString(R.string.notlar_copy), accent) {
            val cm = getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText(e.title, e.asText()))
            Toast.makeText(this, R.string.notlar_copied, Toast.LENGTH_SHORT).show()
        }
            .action(R.drawable.notlar_ic_share, getString(R.string.notlar_share), accent) { share(this, e) }
            .action(R.drawable.notlar_ic_trash, getString(R.string.notlar_delete), destructive = true) { delete(e) }
            .show()
    }

    private fun update(id: String, change: (Entry) -> Unit) {
        val fresh = NotlarStore.get(this, id) ?: return
        change(fresh)
        fresh.updated = System.currentTimeMillis()
        NotlarStore.save(this, fresh)
        NotlarReminders.schedule(this, fresh)
        render()
    }

    private fun delete(e: Entry) {
        val saved = NotlarStore.get(this, e.id) ?: return
        NotlarStore.delete(this, e.id)
        NotlarReminders.cancel(this, e.id)
        NotlarNotifier.cancel(this, e.id)
        undoEntry = saved
        render()
        findViewById<TextView>(R.id.notlar_main_undo_text).setText(
            when (saved.kind) {
                Entry.KIND_TASK -> R.string.notlar_deleted_task
                Entry.KIND_LIST -> R.string.notlar_deleted_list
                else -> R.string.notlar_deleted_note
            }
        )
        undo.removeCallbacks(hideUndo)
        if (undo.visibility != View.VISIBLE) {
            undo.visibility = View.VISIBLE
            undo.alpha = 0f
            undo.translationY = notlarDpf(30f)
            undo.animate().alpha(1f).translationY(0f).setDuration(260L).start()
        }
        undo.postDelayed(hideUndo, 4500L)
    }

    private fun undoDelete() {
        val e = undoEntry ?: return
        undoEntry = null
        NotlarStore.save(this, e)
        NotlarReminders.schedule(this, e)
        hideUndoPill()
        render()
    }

    private fun hideUndoPill() {
        undo.removeCallbacks(hideUndo)
        undo.animate().alpha(0f).translationY(notlarDpf(30f)).setDuration(200L)
            .withEndAction { undo.visibility = View.GONE }
            .start()
    }

    companion object {
        private const val K_TAB = "tab"
        const val TAB_ALL = 0
        const val TAB_NOTES = 1
        const val TAB_LISTS = 2
        const val TAB_TASKS = 3
        private const val RED = 0xFFFF3B30.toInt()

        /** Shares an entry as plain text through the phone's share sheet. */
        fun share(activity: android.app.Activity, e: Entry) {
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, e.asText())
            if (e.title.isNotBlank()) send.putExtra(Intent.EXTRA_SUBJECT, e.title.trim())
            try {
                activity.startActivity(Intent.createChooser(send, null))
            } catch (_: Exception) {
            }
        }

        /** The color label picker sheet. */
        fun pickColor(activity: android.app.Activity, current: Int, onPick: (Int) -> Unit) {
            val sheet = NotlarSheet(activity).title(activity.getString(R.string.notlar_color_label))
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(activity.notlarDp(6), activity.notlarDp(4), activity.notlarDp(6), activity.notlarDp(14))
            }
            NotlarLabels.colors.forEachIndexed { i, c ->
                val cell = FrameLayout(activity)
                val dot = FrameLayout(activity).apply {
                    val fillColor = if (c == 0) activity.notlarColor(R.attr.notlar_trackFill, 0x14000000) else c
                    val fill = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(fillColor)
                        if (c == 0) setStroke(activity.notlarDp(1), activity.notlarHairline())
                    }
                    background = if (i == current) {
                        val ring = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setStroke(activity.notlarDp(2), if (c == 0) activity.notlarColor(R.attr.notlar_textMuted, Color.GRAY) else c)
                        }
                        LayerDrawable(arrayOf<Drawable>(ring, fill)).apply {
                            val inset = activity.notlarDp(5)
                            setLayerInset(1, inset, inset, inset, inset)
                        }
                    } else fill
                    val name = activity.getString(NotlarLabels.names[i])
                    contentDescription = if (i == current) activity.getString(R.string.notlar_selected, name) else name
                    isClickable = true
                    isFocusable = true
                    notlarAsButton()
                    notlarPressSpring(0.85f)
                    setOnClickListener {
                        sheet.dismiss()
                        onPick(i)
                    }
                }
                if (c == 0) {
                    dot.addView(ImageView(activity).apply {
                        setImageResource(R.drawable.notlar_ic_close)
                        imageTintList = ColorStateList.valueOf(activity.notlarColor(R.attr.notlar_textMuted, Color.GRAY))
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }, FrameLayout.LayoutParams(activity.notlarDp(16), activity.notlarDp(16), Gravity.CENTER))
                }
                cell.addView(dot, FrameLayout.LayoutParams(activity.notlarDp(40), activity.notlarDp(40), Gravity.CENTER))
                row.addView(cell, LinearLayout.LayoutParams(0, activity.notlarDp(48), 1f))
            }
            sheet.add(row).show()
        }
    }
}
