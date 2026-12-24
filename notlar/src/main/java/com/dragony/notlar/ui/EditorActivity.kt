package com.dragony.notlar.ui

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import com.dragony.notlar.R
import com.dragony.notlar.alarm.NotlarNotifier
import com.dragony.notlar.alarm.NotlarReminders
import com.dragony.notlar.data.CheckItem
import com.dragony.notlar.data.Entry
import com.dragony.notlar.data.NotlarStore
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Writing screen for one note, checklist or task. Saves by itself when you leave;
 * an empty new entry is simply dropped.
 */
class EditorActivity : NotlarBaseActivity() {

    private lateinit var entry: Entry
    private var isNew = false
    private var deleted = false
    private var original = ""

    private lateinit var content: LinearLayout
    private lateinit var titleEdit: EditText
    private var bodyEdit: EditText? = null
    private var itemsBox: LinearLayout? = null
    private var taskBox: LinearLayout? = null
    private lateinit var pinButton: ImageView
    private lateinit var colorButton: ImageView

    private val askNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) Toast.makeText(this, R.string.notlar_notif_permission, Toast.LENGTH_LONG).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val id = savedInstanceState?.getString(K_ID) ?: intent.getStringExtra(EXTRA_ID)
        val stored = id?.let { NotlarStore.get(this, it) }
        if (stored != null) {
            entry = stored
            if (entry.isList && entry.items.isEmpty()) entry.items.add(CheckItem(""))
            isNew = savedInstanceState?.getBoolean(K_NEW) ?: false
        } else {
            val kind = intent.getStringExtra(EXTRA_KIND) ?: Entry.KIND_NOTE
            entry = Entry(kind = kind)
            if (entry.isList) entry.items.add(CheckItem(""))
            isNew = true
            if (id != null && savedInstanceState == null && intent.hasExtra(EXTRA_ID)) {
                // Opened from a notification for something that was deleted meanwhile.
                Toast.makeText(this, R.string.notlar_not_found, Toast.LENGTH_SHORT).show()
                finish()
                return
            }
        }
        original = entry.toJson().toString()

        val root = FrameLayout(this)
        root.addView(NotlarBlobsView(this), FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val scroll = NestedScrollView(this).apply {
            isFillViewport = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
            clipToPadding = false
        }
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.notlarApplyInsets(content, notlarDp(20), 0, notlarDp(40))
        setContentView(root)

        buildBar()
        buildTitle()
        when (entry.kind) {
            Entry.KIND_LIST -> buildList()
            Entry.KIND_TASK -> buildTask()
            else -> buildNote()
        }
        buildFooter()

        if (isNew && savedInstanceState == null) {
            titleEdit.post {
                val target = if (entry.isList) titleEdit else (bodyEdit.takeIf { entry.kind == Entry.KIND_NOTE } ?: titleEdit)
                target.requestFocus()
                getSystemService(InputMethodManager::class.java)?.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        commit()
        super.onSaveInstanceState(outState)
        outState.putString(K_ID, entry.id)
        outState.putBoolean(K_NEW, isNew)
    }

    override fun onPause() {
        commit()
        super.onPause()
    }

    /* ---------------- Saving ---------------- */

    private fun commit() {
        if (deleted || !::entry.isInitialized || !::titleEdit.isInitialized) return
        entry.title = titleEdit.text.toString()
        bodyEdit?.let { entry.body = it.text.toString() }
        if (entry.isBlank()) {
            if (NotlarStore.get(this, entry.id) != null) {
                NotlarStore.delete(this, entry.id)
                NotlarReminders.cancel(this, entry.id)
                original = ""
            }
            return
        }
        val json = entry.toJson().toString()
        if (json == original) return
        entry.updated = System.currentTimeMillis()
        // Drop empty checklist lines, except one to keep typing into
        NotlarStore.save(this, entry.copyDeep().also { c -> c.items.removeAll { it.text.isBlank() } })
        NotlarReminders.schedule(this, entry)
        if (entry.done) NotlarNotifier.cancel(this, entry.id)
        original = entry.toJson().toString()
    }

    /* ---------------- Top bar ---------------- */

    private fun buildBar() {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, notlarDp(8), 0, 0)
        }
        val back = notlarCircleButton(R.drawable.notlar_ic_back, R.string.notlar_back)
        back.setOnClickListener { finish() }
        bar.addView(back)
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        pinButton = notlarCircleButton(R.drawable.notlar_ic_pin, R.string.notlar_pin)
        pinButton.setOnClickListener {
            entry.pinned = !entry.pinned
            refreshBar()
            Toast.makeText(this, if (entry.pinned) R.string.notlar_pinned_toast else R.string.notlar_unpinned_toast, Toast.LENGTH_SHORT).show()
        }
        colorButton = notlarCircleButton(R.drawable.notlar_ic_palette, R.string.notlar_color_label)
        colorButton.setOnClickListener {
            MainActivity.pickColor(this, entry.color) { c ->
                entry.color = c
                refreshBar()
            }
        }
        val share = notlarCircleButton(R.drawable.notlar_ic_share, R.string.notlar_share)
        share.setOnClickListener {
            commit()
            MainActivity.share(this, entry)
        }
        val trash = notlarCircleButton(R.drawable.notlar_ic_trash, R.string.notlar_delete, NotlarSheet.RED)
        trash.setOnClickListener { confirmDelete() }
        listOf(pinButton, colorButton, share, trash).forEach {
            bar.addView(it, LinearLayout.LayoutParams(notlarDp(44), notlarDp(44)).apply { marginStart = notlarDp(8) })
        }
        content.addView(bar)
        refreshBar()

        val (kindText, kindColor, kindIcon) = when (entry.kind) {
            Entry.KIND_LIST -> Triple(R.string.notlar_kind_list, 0xFF34C759.toInt(), R.drawable.notlar_ic_list)
            Entry.KIND_TASK -> Triple(R.string.notlar_kind_task, 0xFFFF9500.toInt(), R.drawable.notlar_ic_task)
            else -> Triple(R.string.notlar_kind_note, notlarColor(R.attr.notlar_accent, Color.BLUE), R.drawable.notlar_ic_note)
        }
        content.addView(
            notlarChip(getString(kindText), kindColor, kindIcon),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = notlarDp(22)
                marginStart = notlarDp(2)
            },
        )
    }

    private fun refreshBar() {
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)
        val primary = notlarColor(R.attr.notlar_textPrimary, Color.BLACK)
        pinButton.imageTintList = ColorStateList.valueOf(if (entry.pinned) accent else primary)
        pinButton.contentDescription = getString(if (entry.pinned) R.string.notlar_unpin else R.string.notlar_pin)
        val label = NotlarLabels.color(entry.color)
        colorButton.imageTintList = ColorStateList.valueOf(if (label != 0) label else primary)
        // The checks of a task or list take the label color
        val checkColor = if (label != 0) label else accent
        itemsBox?.let { box ->
            for (i in 0 until box.childCount) {
                (box.getChildAt(i) as? ViewGroup)?.let { row ->
                    (row.getChildAt(0) as? NotlarCheck)?.accent = checkColor
                }
            }
        }
    }

    private fun confirmDelete() {
        if (isNew && entry.isBlank()) {
            deleted = true
            finish()
            return
        }
        NotlarSheet(this)
            .title(getString(R.string.notlar_delete_q))
            .action(R.drawable.notlar_ic_trash, getString(R.string.notlar_delete), destructive = true) {
                deleted = true
                NotlarStore.delete(this, entry.id)
                NotlarReminders.cancel(this, entry.id)
                NotlarNotifier.cancel(this, entry.id)
                Toast.makeText(this, R.string.notlar_deleted, Toast.LENGTH_SHORT).show()
                finish()
            }
            .action(R.drawable.notlar_ic_close, getString(R.string.notlar_set_cancel), notlarColor(R.attr.notlar_textMuted, Color.GRAY)) {}
            .show()
    }

    /* ---------------- Fields ---------------- */

    private fun plainEdit(hint: Int, sizeSp: Float, font: Int): EditText = EditText(this).apply {
        background = null
        setPadding(0, notlarDp(6), 0, notlarDp(6))
        setHint(hint)
        typeface = notlarFont(font)
        textSize = sizeSp
        includeFontPadding = false
        setTextColor(notlarColor(R.attr.notlar_textPrimary, Color.BLACK))
        setHintTextColor(notlarAlpha(notlarColor(R.attr.notlar_textMuted, Color.GRAY), 0.8f))
        highlightColor = notlarAlpha(notlarColor(R.attr.notlar_accent, Color.BLUE), 0.3f)
        importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            textCursorDrawable = GradientDrawable().apply {
                setColor(notlarColor(R.attr.notlar_accent, Color.BLUE))
                setSize(notlarDp(2), notlarDp(20))
            }
        }
    }

    private fun buildTitle() {
        titleEdit = plainEdit(
            when (entry.kind) {
                Entry.KIND_TASK -> R.string.notlar_hint_task_title
                Entry.KIND_LIST -> R.string.notlar_hint_list_title
                else -> R.string.notlar_hint_title
            },
            26f, R.font.inter_bold,
        ).apply {
            letterSpacing = -0.015f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            imeOptions = EditorInfo.IME_ACTION_NEXT
            setRawInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            setText(entry.title)
            setOnEditorActionListener { _, action, ev ->
                if (action == EditorInfo.IME_ACTION_NEXT || ev?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    focusAfterTitle()
                    true
                } else false
            }
        }
        content.addView(titleEdit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = notlarDp(10)
        })
    }

    private fun focusAfterTitle() {
        val box = itemsBox
        val target: View? = when {
            box != null -> (box.getChildAt(0) as? ViewGroup)?.getChildAt(1)
            else -> bodyEdit
        }
        target?.requestFocus()
    }

    private fun buildNote() {
        bodyEdit = plainEdit(R.string.notlar_hint_body, 16.5f, R.font.inter_regular).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 10
            gravity = Gravity.TOP or Gravity.START
            setLineSpacing(notlarDpf(5f), 1f)
            setText(entry.body)
        }
        content.addView(bodyEdit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = notlarDp(6)
        })
    }

    /* ---------------- Checklist ---------------- */

    private fun buildList() {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = NotlarGlass.card(this@EditorActivity, 22f)
            setPadding(notlarDp(14), notlarDp(8), notlarDp(8), notlarDp(8))
        }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        itemsBox = box
        card.addView(box)

        // "Add item" row
        val add = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = notlarDp(48)
            isClickable = true
            isFocusable = true
            notlarAsButton()
            notlarPressSpring(0.97f)
            setOnClickListener { addItem(entry.items.indexOfLast { !it.done } + 1) }
        }
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)
        add.addView(ImageView(this).apply {
            setImageResource(R.drawable.notlar_ic_plus_line)
            imageTintList = ColorStateList.valueOf(accent)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(notlarDp(22), notlarDp(22)).apply { marginStart = notlarDp(1) })
        add.addView(TextView(this).apply {
            setText(R.string.notlar_add_item)
            typeface = notlarFont(R.font.inter_medium)
            textSize = 16f
            includeFontPadding = false
            setTextColor(accent)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = notlarDp(12)
        })
        card.addView(add)

        content.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = notlarDp(14)
        })
        rebuildItems(focus = -1)
    }

    private fun rebuildItems(focus: Int) {
        val box = itemsBox ?: return
        box.removeAllViews()
        entry.items.forEachIndexed { i, item -> box.addView(itemRow(item, i == focus)) }
        refreshBar()
    }

    private fun itemRow(item: CheckItem, focus: Boolean): View {
        val muted = notlarColor(R.attr.notlar_textMuted, Color.GRAY)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = notlarDp(46)
        }
        val check = NotlarCheck(this).apply {
            setChecked(item.done, false)
            contentDescription = item.text
        }
        row.addView(check, LinearLayout.LayoutParams(notlarDp(24), notlarDp(24)))

        val edit = plainEdit(R.string.notlar_hint_item, 16f, R.font.inter_regular).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            setRawInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
            imeOptions = EditorInfo.IME_ACTION_NEXT
            setText(item.text)
            styleDone(this, item.done)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    item.text = s?.toString().orEmpty()
                }
            })
            setOnEditorActionListener { _, action, ev ->
                if (action == EditorInfo.IME_ACTION_NEXT || ev?.keyCode == KeyEvent.KEYCODE_ENTER) {
                    addItem(entry.items.indexOf(item) + 1)
                    true
                } else false
            }
            setOnKeyListener { _, keyCode, ev ->
                // Backspace on an empty line removes it and goes back to the line above
                if (keyCode == KeyEvent.KEYCODE_DEL && ev.action == KeyEvent.ACTION_DOWN && text.isEmpty() && entry.items.size > 1) {
                    val i = entry.items.indexOf(item)
                    entry.items.remove(item)
                    rebuildItems(focus = (i - 1).coerceAtLeast(0))
                    true
                } else false
            }
        }
        row.addView(edit, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = notlarDp(12)
        })

        val remove = ImageView(this).apply {
            setImageResource(R.drawable.notlar_ic_close)
            imageTintList = ColorStateList.valueOf(notlarAlpha(muted, 0.75f))
            setPadding(notlarDp(10), notlarDp(10), notlarDp(10), notlarDp(10))
            contentDescription = getString(R.string.notlar_remove_item)
            isClickable = true
            isFocusable = true
            notlarPressSpring(0.85f)
            setOnClickListener {
                entry.items.remove(item)
                if (entry.items.isEmpty()) entry.items.add(CheckItem(""))
                rebuildItems(focus = -1)
            }
        }
        row.addView(remove, LinearLayout.LayoutParams(notlarDp(38), notlarDp(38)))

        check.setOnClickListener {
            item.done = !item.done
            check.setChecked(item.done, true)
            styleDone(edit, item.done)
            check.performHapticFeedback(android.view.HapticFeedbackConstants.CONTEXT_CLICK)
            // Finished lines sink to the bottom
            row.postDelayed({
                if (isFinishing) return@postDelayed
                val sorted = entry.items.sortedBy { it.done }
                if (sorted != entry.items) {
                    entry.items.clear()
                    entry.items.addAll(sorted)
                    rebuildItems(focus = -1)
                }
            }, 360L)
        }
        if (focus) edit.post {
            edit.requestFocus()
            edit.setSelection(edit.text.length)
        }
        return row
    }

    private fun styleDone(edit: EditText, done: Boolean) {
        edit.setTextColor(
            if (done) notlarColor(R.attr.notlar_textMuted, Color.GRAY)
            else notlarColor(R.attr.notlar_textPrimary, Color.BLACK)
        )
        edit.paintFlags = if (done) edit.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else edit.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
    }

    private fun addItem(at: Int) {
        val i = at.coerceIn(0, entry.items.size)
        entry.items.add(i, CheckItem(""))
        rebuildItems(focus = i)
    }

    /* ---------------- Task ---------------- */

    private fun buildTask() {
        bodyEdit = plainEdit(R.string.notlar_hint_task_body, 16f, R.font.inter_regular).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 2
            gravity = Gravity.TOP or Gravity.START
            setLineSpacing(notlarDpf(4f), 1f)
            setText(entry.body)
        }
        content.addView(bodyEdit, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = notlarDp(2)
        })
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        taskBox = box
        content.addView(box)
        renderTask()
    }

    private fun renderTask() {
        val box = taskBox ?: return
        box.removeAllViews()
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)

        box.addView(sectionLabel(R.string.notlar_section_when))
        val card = groupCard()
        box.addView(card)

        // Date row
        val dateRow = settingRow(card, R.drawable.notlar_ic_calendar, getString(R.string.notlar_due), accent)
        val value = dateRow.findViewById<TextView>(R.id.notlar_set_row_value)
        value.visibility = View.VISIBLE
        val late = !entry.done && entry.due in 1 until System.currentTimeMillis()
        value.text = if (entry.due > 0) NotlarDates.label(this, entry.due) else getString(R.string.notlar_no_date)
        value.setTextColor(
            when {
                entry.due == 0L -> notlarColor(R.attr.notlar_textMuted, Color.GRAY)
                late -> NotlarSheet.RED
                else -> accent
            }
        )
        dateRow.findViewById<View>(R.id.notlar_set_row_chevron).visibility = View.VISIBLE
        tappable(dateRow) { showDateSheet() }

        // Quick picks
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(notlarDp(14), notlarDp(2), notlarDp(14), notlarDp(14))
        }
        val hs = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(chips)
        }
        listOf(
            R.string.notlar_quick_evening to { NotlarDates.thisEvening() },
            R.string.notlar_quick_tomorrow to { NotlarDates.tomorrowMorning() },
            R.string.notlar_quick_next_week to { NotlarDates.nextWeek() },
        ).forEach { (label, time) ->
            chips.addView(quickChip(getString(label)) { setDue(NotlarDates.toMillis(time())) })
        }
        if (entry.due > 0) {
            chips.addView(quickChip(getString(R.string.notlar_clear_date), NotlarSheet.RED) {
                entry.due = 0L
                entry.remind = false
                renderTask()
            })
        }
        card.addView(hs)

        if (entry.due > 0) {
            hairline(card)
            switchRow(card, R.drawable.notlar_ic_bell, R.string.notlar_remind, R.string.notlar_remind_sub, entry.remind) {
                entry.remind = it
                if (it) ensureNotificationPermission()
            }
        }

        box.addView(sectionLabel(R.string.notlar_section_status))
        val status = groupCard()
        box.addView(status)
        switchRow(status, R.drawable.notlar_ic_check, R.string.notlar_done_switch, 0, entry.done, 0xFF34C759.toInt()) {
            entry.done = it
            if (it) NotlarNotifier.cancel(this, entry.id)
            titleEdit.paintFlags = if (it) titleEdit.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            else titleEdit.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        if (entry.done) titleEdit.paintFlags = titleEdit.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
    }

    private fun setDue(ms: Long) {
        val first = entry.due == 0L
        entry.due = ms
        if (first) {
            entry.remind = true
            ensureNotificationPermission()
        }
        renderTask()
    }

    private fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (!NotlarNotifier.canPost(this)) {
            Toast.makeText(this, R.string.notlar_notif_permission, Toast.LENGTH_LONG).show()
        }
    }

    private fun quickChip(text: String, color: Int = notlarColor(R.attr.notlar_accent, Color.BLUE), onTap: () -> Unit): View =
        notlarChip(text, color).apply {
            textSize = 13.5f
            setPadding(notlarDp(13), notlarDp(8), notlarDp(13), notlarDp(8))
            isClickable = true
            isFocusable = true
            notlarAsButton()
            notlarPressSpring(0.92f)
            setOnClickListener { onTap() }
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = notlarDp(8)
            }
        }

    private fun sectionLabel(text: Int): View = TextView(this).apply {
        setText(text)
        setTextAppearance(R.style.Notlar_Text_Section)
        androidx.core.view.ViewCompat.setAccessibilityHeading(this, true)
        setPadding(notlarDp(16), notlarDp(26), notlarDp(16), notlarDp(8))
    }

    private fun groupCard(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = NotlarGlass.card(this@EditorActivity, 22f)
        clipToOutline = true
    }

    private fun hairline(card: LinearLayout) {
        card.addView(View(this).apply {
            setBackgroundColor(notlarHairline())
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, notlarDp(1).coerceAtMost(2)).apply {
            marginStart = notlarDp(58)
        })
    }

    private fun settingRow(card: LinearLayout, icon: Int, title: String, tint: Int, subtitle: String? = null): View {
        val row = layoutInflater.inflate(R.layout.notlar_item_setting_row, card, false)
        row.findViewById<View>(R.id.notlar_set_row_tile).background = NotlarGlass.iconTile(this, tint, 9f)
        row.findViewById<ImageView>(R.id.notlar_set_row_icon).apply {
            setImageResource(icon)
            imageTintList = ColorStateList.valueOf(tint)
        }
        row.findViewById<TextView>(R.id.notlar_set_row_title).text = title
        if (subtitle != null) {
            row.findViewById<TextView>(R.id.notlar_set_row_subtitle).apply {
                text = subtitle
                visibility = View.VISIBLE
            }
        }
        card.addView(row)
        return row
    }

    private fun tappable(row: View, onTap: () -> Unit) {
        row.isClickable = true
        row.isFocusable = true
        row.notlarAsButton()
        row.notlarPressSpring(0.98f)
        row.setOnClickListener { onTap() }
    }

    private fun switchRow(
        card: LinearLayout,
        icon: Int,
        title: Int,
        subtitle: Int,
        checked: Boolean,
        tint: Int = notlarColor(R.attr.notlar_accent, Color.BLUE),
        onChange: (Boolean) -> Unit,
    ) {
        val row = settingRow(card, icon, getString(title), tint, if (subtitle != 0) getString(subtitle) else null)
        val sw = row.findViewById<NotlarSwitch>(R.id.notlar_set_row_switch)
        sw.visibility = View.VISIBLE
        sw.setChecked(checked, false)
        sw.contentDescription = getString(title)
        sw.onCheckedChange = onChange
        row.notlarPressSpring(0.98f)
        row.setOnClickListener { sw.performClick() }
        row.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /* ---------------- Date & time sheet ---------------- */

    private fun showDateSheet() {
        val start = if (entry.due > 0) NotlarDates.toLocal(entry.due)
        else NotlarDates.tomorrowMorning()
        var day: LocalDate = start.toLocalDate()
        var hour = start.hour
        var minute = start.minute - start.minute % 5

        val sheet = NotlarSheet(this).title(getString(R.string.notlar_pick_date))
        val accent = notlarColor(R.attr.notlar_accent, Color.BLUE)
        val primary = notlarColor(R.attr.notlar_textPrimary, Color.BLACK)
        val muted = notlarColor(R.attr.notlar_textMuted, Color.GRAY)

        val dayLabel = TextView(this).apply {
            typeface = notlarFont(R.font.inter_semibold)
            textSize = 15f
            includeFontPadding = false
            setTextColor(accent)
            setPadding(notlarDp(12), 0, notlarDp(12), notlarDp(10))
        }
        val pills = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(notlarDp(8), 0, notlarDp(8), 0)
        }
        val pillScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(pills)
        }

        lateinit var drawPills: () -> Unit
        fun updateLabel() {
            dayLabel.text = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(NotlarDates.locale(this)))
        }
        drawPills = {
            pills.removeAllViews()
            val today = NotlarDates.today()
            val days = (0L until 45L).map { today.plusDays(it) }.toMutableList()
            if (day !in days) days.add(0, day)
            days.forEach { d ->
                val (top, bottom) = NotlarDates.pill(this, d)
                val selected = d == day
                val pill = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(notlarDp(12), notlarDp(9), notlarDp(12), notlarDp(9))
                    background = if (selected) NotlarGlass.accentPill(this@EditorActivity)
                    else NotlarGlass.card(this@EditorActivity, 16f)
                    isClickable = true
                    isFocusable = true
                    notlarAsButton()
                    notlarPressSpring(0.92f)
                    contentDescription = "$top $bottom"
                    setOnClickListener {
                        day = d
                        updateLabel()
                        drawPills()
                    }
                }
                pill.addView(TextView(this).apply {
                    text = top
                    typeface = notlarFont(R.font.inter_semibold)
                    textSize = 13f
                    includeFontPadding = false
                    setTextColor(if (selected) Color.WHITE else primary)
                    gravity = Gravity.CENTER
                })
                pill.addView(TextView(this).apply {
                    text = bottom
                    typeface = notlarFont(R.font.inter_regular)
                    textSize = 12f
                    includeFontPadding = false
                    setTextColor(if (selected) 0xE6FFFFFF.toInt() else muted)
                    gravity = Gravity.CENTER
                    setPadding(0, notlarDp(4), 0, 0)
                })
                pills.addView(pill, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = notlarDp(8)
                })
            }
        }
        updateLabel()
        drawPills()
        sheet.add(dayLabel)
        sheet.add(pillScroll)

        // Time: two steppers
        val timeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, notlarDp(18), 0, notlarDp(6))
        }
        val hourText = bigNumber()
        val minText = bigNumber()
        fun showTime() {
            hourText.text = String.format("%02d", hour)
            minText.text = String.format("%02d", minute)
            hourText.contentDescription = getString(R.string.notlar_hour, hour)
            minText.contentDescription = getString(R.string.notlar_minute, minute)
        }
        timeRow.addView(stepper(hourText, R.string.notlar_hour_less, R.string.notlar_hour_more) { d ->
            hour = (hour + d + 24) % 24
            showTime()
        })
        timeRow.addView(TextView(this).apply {
            text = ":"
            typeface = notlarFont(R.font.inter_bold)
            textSize = 30f
            setTextColor(primary)
            setPadding(notlarDp(6), 0, notlarDp(6), notlarDp(4))
        })
        timeRow.addView(stepper(minText, R.string.notlar_minute_less, R.string.notlar_minute_more) { d ->
            minute = (minute + d * 5 + 60) % 60
            showTime()
        })
        showTime()
        sheet.add(timeRow)

        // Common times
        val times = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, notlarDp(6), 0, notlarDp(14))
        }
        listOf(9 to 0, 12 to 0, 18 to 0, 21 to 0).forEach { (h, m) ->
            times.addView(quickChip(NotlarDates.time(this, LocalDateTime.of(day, java.time.LocalTime.of(h, m)))) {
                hour = h
                minute = m
                showTime()
            })
        }
        sheet.add(times)

        // Buttons
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(notlarDp(4), 0, notlarDp(4), notlarDp(4))
        }
        val other = notlarGlassPill(getString(R.string.notlar_other_date))
        other.setOnClickListener {
            DatePickerDialog(this, { _, y, mo, d ->
                day = LocalDate.of(y, mo + 1, d)
                updateLabel()
                drawPills()
            }, day.year, day.monthValue - 1, day.dayOfMonth).apply {
                datePicker.minDate = System.currentTimeMillis() - 1000
            }.show()
        }
        buttons.addView(other, LinearLayout.LayoutParams(0, notlarDp(52), 1f).apply { marginEnd = notlarDp(8) })
        val save = notlarAccentPill(getString(R.string.notlar_save))
        save.setOnClickListener {
            sheet.dismiss()
            val at = LocalDateTime.of(day, java.time.LocalTime.of(hour, minute))
            setDue(NotlarDates.toMillis(at))
            if (at.isBefore(LocalDateTime.now())) {
                Toast.makeText(this, R.string.notlar_past_date, Toast.LENGTH_SHORT).show()
            }
        }
        buttons.addView(save, LinearLayout.LayoutParams(0, notlarDp(52), 1.3f))
        sheet.add(buttons)
        sheet.show()
        // Bring the chosen day into view
        pillScroll.post {
            val today = NotlarDates.today()
            val pos = if (day.isBefore(today) || day.isAfter(today.plusDays(44))) 0
            else java.time.temporal.ChronoUnit.DAYS.between(today, day).toInt()
            pills.getChildAt(pos)?.let { pillScroll.smoothScrollTo((it.left - notlarDp(40)).coerceAtLeast(0), 0) }
        }
    }

    private fun bigNumber(): TextView = TextView(this).apply {
        typeface = notlarFont(R.font.inter_bold)
        textSize = 34f
        fontFeatureSettings = "tnum"
        includeFontPadding = false
        gravity = Gravity.CENTER
        setTextColor(notlarColor(R.attr.notlar_textPrimary, Color.BLACK))
        minWidth = notlarDp(64)
    }

    private fun stepper(value: TextView, less: Int, more: Int, onStep: (Int) -> Unit): View {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        fun arrow(up: Boolean, desc: Int) = ImageView(this).apply {
            setImageResource(R.drawable.notlar_ic_chevron_right)
            rotation = if (up) -90f else 90f
            imageTintList = ColorStateList.valueOf(notlarColor(R.attr.notlar_accent, Color.BLUE))
            background = NotlarGlass.circle(this@EditorActivity)
            setPadding(notlarDp(9), notlarDp(9), notlarDp(9), notlarDp(9))
            contentDescription = getString(desc)
            isClickable = true
            isFocusable = true
            notlarPressSpring(0.85f)
            setOnClickListener {
                onStep(if (up) 1 else -1)
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            }
        }
        box.addView(arrow(true, more), LinearLayout.LayoutParams(notlarDp(40), notlarDp(40)))
        box.addView(value, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = notlarDp(8)
            bottomMargin = notlarDp(8)
        })
        box.addView(arrow(false, less), LinearLayout.LayoutParams(notlarDp(40), notlarDp(40)))
        return box
    }

    /* ---------------- Footer ---------------- */

    private fun buildFooter() {
        if (isNew) return
        val f = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withLocale(NotlarDates.locale(this))
        content.addView(TextView(this).apply {
            text = getString(
                R.string.notlar_edited,
                NotlarDates.toLocal(entry.updated).format(f),
            )
            setTextAppearance(R.style.Notlar_Text_Muted)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, notlarDp(30), 0, 0)
        })
    }

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_KIND = "kind"
        private const val K_ID = "entry_id"
        private const val K_NEW = "is_new"

        fun newIntent(ctx: Context, kind: String): Intent =
            Intent(ctx, EditorActivity::class.java).putExtra(EXTRA_KIND, kind)

        fun openIntent(ctx: Context, id: String): Intent =
            Intent(ctx, EditorActivity::class.java).putExtra(EXTRA_ID, id)
    }
}
