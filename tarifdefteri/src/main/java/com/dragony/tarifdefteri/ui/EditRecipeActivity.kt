package com.dragony.tarifdefteri.ui

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.NestedScrollView
import androidx.core.widget.doAfterTextChanged
import com.dragony.tarifdefteri.R
import com.dragony.tarifdefteri.data.TarifCategory
import com.dragony.tarifdefteri.data.TarifIngredients
import com.dragony.tarifdefteri.data.TarifPhotos
import com.dragony.tarifdefteri.data.TarifRecipe
import com.dragony.tarifdefteri.data.TarifStore
import com.dragony.tarifdefteri.data.TarifTimes

/**
 * Add or edit one recipe: photo, name, category, servings and times, ingredients, steps, notes.
 * Every text box is an XML EditText with an id, so Android keeps what was typed across a rotation;
 * the rest (category, photo, which time the minute pills fill) is kept in the saved state.
 */
class EditRecipeActivity : TarifBaseActivity() {

    companion object {
        const val EXTRA_ID = "recipe_id"

        /** Result code when the recipe was deleted here (the detail screen also re-checks in onResume). */
        const val RESULT_DELETED = Activity.RESULT_FIRST_USER + 1

        fun intent(ctx: Context, id: String? = null): Intent =
            Intent(ctx, EditRecipeActivity::class.java).apply { if (id != null) putExtra(EXTRA_ID, id) }

        private const val S_DRAFT_ID = "draft_id"
        private const val S_CATEGORY = "category"
        private const val S_PHOTO = "photo"
        private const val S_MINUTES_TO_COOK = "minutes_to_cook"

        private const val RED = 0xFFFF3B30.toInt()
        private const val PHOTO_PX = 1200
        private const val DEFAULT_SERVINGS = 4
        private val SERVING_PRESETS = listOf(1, 2, 4, 6, 8)
        private val MINUTE_PRESETS = listOf(5, 10, 15, 20, 30, 45, 60, 90)
    }

    /** The recipe being edited, or null for a new one. */
    private var editing: TarifRecipe? = null
    /** The id a new recipe will get (also names its photo file). */
    private var draftId: String = ""
    private val recipeId: String get() = editing?.id ?: draftId

    private var category = TarifCategory.OTHER
    /** The photo shown now ("" = none). A name other than the saved recipe's is a new, unsaved file. */
    private var photo = ""
    private var photoBitmap: Bitmap? = null
    private var importing = false
    /** Which time box the minute pills fill: prep (false) or cook (true). */
    private var minutesToCook = false
    private var saved = false

    private lateinit var root: FrameLayout
    private lateinit var scroll: NestedScrollView
    private lateinit var content: LinearLayout
    private lateinit var titleCard: View
    private lateinit var titleField: EditText
    private lateinit var titleError: TextView
    private lateinit var servingsField: EditText
    private lateinit var prepField: EditText
    private lateinit var cookField: EditText
    private lateinit var servingsBox: View
    private lateinit var prepBox: View
    private lateinit var cookBox: View
    private lateinit var totalText: TextView
    private lateinit var servingsNote: TextView
    private lateinit var minutesLabel: TextView
    private lateinit var ingredientsField: EditText
    private lateinit var ingredientsInfo: TextView
    private lateinit var stepsField: EditText
    private lateinit var stepsInfo: TextView
    private lateinit var notesField: EditText

    private lateinit var photoCard: FrameLayout
    private lateinit var photoImage: ImageView
    private lateinit var photoEmpty: View
    private lateinit var photoBusy: TextView
    private lateinit var photoRemove: ImageView
    private lateinit var photoChange: TextView

    private val categoryChips = mutableMapOf<TarifCategory, TextView>()
    private val servingChips = mutableMapOf<Int, TextView>()
    private val minuteChips = mutableMapOf<Int, TextView>()
    private var dialog: Dialog? = null
    private var imeOpen = false

    private val photoPicker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        if (uri != null) importPhoto(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tarif_activity_edit_recipe)

        val id = intent.getStringExtra(EXTRA_ID)
        if (id != null) {
            editing = TarifStore.get(this, id)
            if (editing == null) {
                // Deleted meanwhile: nothing to edit.
                finish()
                return
            }
        }
        val e = editing
        draftId = savedInstanceState?.getString(S_DRAFT_ID) ?: TarifStore.newId()

        bindViews()
        setUpInsets()
        setUpChrome(e)

        // Starting values: the saved recipe, or what was on screen before a rotation.
        category = e?.categoryEnum ?: TarifCategory.OTHER
        photo = e?.photo ?: ""
        if (savedInstanceState == null) {
            if (e != null) fill(e)
        } else {
            category = TarifCategory.of(savedInstanceState.getString(S_CATEGORY))
            photo = savedInstanceState.getString(S_PHOTO) ?: photo
            minutesToCook = savedInstanceState.getBoolean(S_MINUTES_TO_COOK, false)
        }
        if (photo.isNotEmpty() && !TarifPhotos.exists(this, photo)) photo = ""

        buildCategories()
        buildPresets()
        setUpFields()
        loadPhoto()
        refreshNumbers()
        updateIngredientsInfo()
        updateStepsInfo()

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = attemptExit()
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(S_DRAFT_ID, draftId)
        outState.putString(S_CATEGORY, category.key)
        outState.putString(S_PHOTO, photo)
        outState.putBoolean(S_MINUTES_TO_COOK, minutesToCook)
    }

    override fun onDestroy() {
        dialog?.dismiss()
        dialog = null
        // Leaving without saving: a photo picked here was never used, so remove its file.
        if (isFinishing && !saved && isNewPhoto(photo)) TarifPhotos.delete(applicationContext, photo)
        super.onDestroy()
    }

    /* ---------------- Set-up ---------------- */

    private fun bindViews() {
        root = findViewById(R.id.tarif_edit_root)
        scroll = findViewById(R.id.tarif_edit_scroll)
        content = findViewById(R.id.tarif_edit_content)
        titleCard = findViewById(R.id.tarif_edit_title_card)
        titleField = findViewById(R.id.tarif_edit_title)
        titleError = findViewById(R.id.tarif_edit_title_error)
        servingsField = findViewById(R.id.tarif_edit_servings)
        prepField = findViewById(R.id.tarif_edit_prep)
        cookField = findViewById(R.id.tarif_edit_cook)
        servingsBox = findViewById(R.id.tarif_edit_servings_box)
        prepBox = findViewById(R.id.tarif_edit_prep_box)
        cookBox = findViewById(R.id.tarif_edit_cook_box)
        totalText = findViewById(R.id.tarif_edit_total)
        servingsNote = findViewById(R.id.tarif_edit_servings_note)
        minutesLabel = findViewById(R.id.tarif_edit_minutes_row_label)
        ingredientsField = findViewById(R.id.tarif_edit_ingredients)
        ingredientsInfo = findViewById(R.id.tarif_edit_ing_info)
        stepsField = findViewById(R.id.tarif_edit_steps)
        stepsInfo = findViewById(R.id.tarif_edit_steps_info)
        notesField = findViewById(R.id.tarif_edit_notes)
        photoCard = findViewById(R.id.tarif_edit_photo)
        photoImage = findViewById(R.id.tarif_edit_photo_image)
        photoEmpty = findViewById(R.id.tarif_edit_photo_empty)
        photoBusy = findViewById(R.id.tarif_edit_photo_busy)
        photoRemove = findViewById(R.id.tarif_edit_photo_remove)
        photoChange = findViewById(R.id.tarif_edit_photo_change)
    }

    private fun setUpInsets() {
        val side = tarifDp(20)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            val open = ime.bottom > bars.bottom
            // The window draws edge-to-edge, so adjustResize alone does not shrink anything:
            // end the scroll view at the keyboard's top so a focused field can scroll above it.
            val lp = scroll.layoutParams as FrameLayout.LayoutParams
            val want = if (open) ime.bottom else 0
            if (lp.bottomMargin != want) {
                lp.bottomMargin = want
                scroll.layoutParams = lp
            }
            content.setPadding(
                bars.left + side,
                bars.top,
                bars.right + side,
                if (open) tarifDp(28) else bars.bottom + tarifDp(40),
            )
            if (open && !imeOpen) scroll.post { revealFocused() }
            imeOpen = open
            insets
        }
    }

    private fun setUpChrome(e: TarifRecipe?) {
        findViewById<TextView>(R.id.tarif_edit_heading)
            .setText(if (e == null) R.string.tarif_edit_new else R.string.tarif_edit_heading_edit)
        findViewById<ImageView>(R.id.tarif_edit_back).apply {
            background = TarifGlass.circle(this@EditRecipeActivity)
            tarifPressSpring(0.9f)
            setOnClickListener { attemptExit() }
        }
        findViewById<TextView>(R.id.tarif_edit_save).apply {
            background = TarifGlass.accentPill(this@EditRecipeActivity)
            tarifPressSpring()
            setOnClickListener { save() }
        }

        photoCard.background = TarifGlass.card(this, 26f)
        // Clip the picture to the card's rounded corners.
        photoCard.clipToOutline = true
        photoCard.tarifPressSpring(0.98f)
        photoCard.setOnClickListener { if (!importing) pickPhoto() }
        findViewById<View>(R.id.tarif_edit_photo_icon).background =
            TarifGlass.iconTile(this, tarifColor(R.attr.tarif_accent, Color.BLUE), 27f)
        photoBusy.background = TarifGlass.pill(this)
        photoRemove.background = TarifGlass.circle(this)
        photoRemove.tarifPressSpring(0.9f)
        photoRemove.setOnClickListener { removePhoto() }
        photoChange.background = TarifGlass.pill(this)
        photoChange.tarifPressSpring()
        photoChange.setOnClickListener { if (!importing) pickPhoto() }

        listOf(R.id.tarif_edit_title_card, R.id.tarif_edit_ingredients_card, R.id.tarif_edit_steps_card, R.id.tarif_edit_notes_card)
            .forEach { findViewById<View>(it).background = TarifGlass.card(this, 22f) }

        if (e != null) {
            findViewById<TextView>(R.id.tarif_edit_delete).apply {
                visibility = View.VISIBLE
                background = TarifGlass.pill(this@EditRecipeActivity)
                tarifPressSpring()
                setOnClickListener { confirmDelete() }
            }
        }
    }

    /** First open of an existing recipe: put its values in the boxes. */
    private fun fill(r: TarifRecipe) {
        titleField.setText(r.title)
        servingsField.setText(r.servings.toString())
        if (r.prepMinutes > 0) prepField.setText(r.prepMinutes.toString())
        if (r.cookMinutes > 0) cookField.setText(r.cookMinutes.toString())
        ingredientsField.setText(r.ingredients.joinToString("\n") { it.trim() })
        stepsField.setText(r.steps.joinToString("\n") { it.trim() })
        notesField.setText(r.notes)
    }

    private fun setUpFields() {
        servingsField.hint = DEFAULT_SERVINGS.toString()
        prepField.hint = "0"
        cookField.hint = "0"

        titleField.doAfterTextChanged { titleError.visibility = View.GONE }
        titleField.setOnEditorActionListener { v, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(v)
                true
            } else false
        }
        cookField.setOnEditorActionListener { v, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(v)
                true
            } else false
        }

        for (f in listOf(servingsField, prepField, cookField)) f.doAfterTextChanged { refreshNumbers() }
        prepField.setOnFocusChangeListener { _, has ->
            if (has) minutesToCook = false
            refreshNumbers()
        }
        cookField.setOnFocusChangeListener { _, has ->
            if (has) minutesToCook = true
            refreshNumbers()
        }
        servingsField.setOnFocusChangeListener { _, _ -> refreshNumbers() }

        // Tapping anywhere on a box types into its number.
        servingsBox.setOnClickListener { focusAndType(servingsField, selectAll = true) }
        prepBox.setOnClickListener { focusAndType(prepField, selectAll = true) }
        cookBox.setOnClickListener { focusAndType(cookField, selectAll = true) }

        minutesLabel.background = TarifGlass.pill(this)
        minutesLabel.tarifPressSpring()
        minutesLabel.isClickable = true
        minutesLabel.isFocusable = true
        minutesLabel.setOnClickListener {
            minutesToCook = !minutesToCook
            refreshNumbers()
        }

        ingredientsField.doAfterTextChanged { updateIngredientsInfo() }
        stepsField.doAfterTextChanged { updateStepsInfo() }

        // A tall box that gets focus while the keyboard is already up: bring the cursor into view.
        for (f in listOf(titleField, ingredientsField, stepsField, notesField)) {
            f.setOnFocusChangeListener { _, has -> if (has && imeOpen) scroll.postDelayed({ revealFocused() }, 120L) }
        }
    }

    /* ---------------- Category ---------------- */

    private fun buildCategories() {
        val flow = findViewById<TarifFlowLayout>(R.id.tarif_edit_categories)
        flow.removeAllViews()
        categoryChips.clear()
        for (c in TarifCategory.values()) {
            val chip = TarifChips.make(this, TarifText.categoryWithEmoji(this, c), 40)
            chip.setOnClickListener {
                category = c
                refreshCategories()
            }
            categoryChips[c] = chip
            flow.addView(chip)
        }
        refreshCategories()
    }

    private fun refreshCategories() = categoryChips.forEach { (c, v) -> TarifChips.style(v, c == category) }

    /* ---------------- Servings and times ---------------- */

    private fun buildPresets() {
        val servingRow = findViewById<LinearLayout>(R.id.tarif_edit_servings_presets)
        servingChips.clear()
        for (n in SERVING_PRESETS) {
            val chip = presetChip(n.toString())
            chip.contentDescription = TarifText.servings(this, n)
            chip.setOnClickListener { setNumber(servingsField, n) }
            servingChips[n] = chip
            servingRow.addView(chip)
        }
        val minuteRow = findViewById<LinearLayout>(R.id.tarif_edit_minute_presets)
        minuteChips.clear()
        for (m in MINUTE_PRESETS) {
            val chip = presetChip(TarifText.duration(this, m))
            chip.contentDescription = getString(R.string.tarif_edit_preset_minutes_cd, m)
            chip.setOnClickListener { setNumber(if (minutesToCook) cookField else prepField, m) }
            minuteChips[m] = chip
            minuteRow.addView(chip)
        }
    }

    private fun presetChip(label: String): TextView {
        val chip = TarifChips.make(this, label, 36)
        chip.textSize = 13f
        chip.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, tarifDp(36)).apply {
            marginEnd = tarifDp(8)
        }
        return chip
    }

    private fun setNumber(field: EditText, value: Int) {
        field.setText(value.toString())
        if (field.hasFocus()) field.setSelection(field.text.length)
    }

    private fun focusAndType(field: EditText, selectAll: Boolean = false) {
        field.requestFocus()
        if (selectAll) field.selectAll() else field.setSelection(field.text.length)
        getSystemService(InputMethodManager::class.java)?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun typed(field: EditText): Int? = field.text.toString().trim().toIntOrNull()

    private fun servings(): Int = TarifEditLines.number(servingsField.text, DEFAULT_SERVINGS, 1, 99)
    private fun prep(): Int = TarifEditLines.number(prepField.text, 0, 0, 6000)
    private fun cook(): Int = TarifEditLines.number(cookField.text, 0, 0, 6000)

    private fun refreshNumbers() {
        servingsBox.background = boxBackground(servingsField.hasFocus())
        prepBox.background = boxBackground(prepField.hasFocus())
        cookBox.background = boxBackground(cookField.hasFocus())

        val total = prep() + cook()
        totalText.text = if (total > 0) getString(R.string.tarif_edit_total_fmt, TarifText.duration(this, total))
        else getString(R.string.tarif_edit_total_none)
        totalText.setTextColor(
            if (total > 0) tarifColor(R.attr.tarif_accent, Color.BLUE) else tarifColor(R.attr.tarif_textMuted, Color.GRAY)
        )
        servingsNote.visibility = if (servingsField.text.isBlank()) View.VISIBLE else View.GONE

        val servingsNow = typed(servingsField)
        servingChips.forEach { (n, v) -> TarifChips.style(v, n == servingsNow) }
        val target = if (minutesToCook) cookField else prepField
        val minutesNow = typed(target)
        minuteChips.forEach { (m, v) -> TarifChips.style(v, m == minutesNow) }

        val targetName = getString(if (minutesToCook) R.string.tarif_cook else R.string.tarif_prep)
        minutesLabel.setText(if (minutesToCook) R.string.tarif_edit_row_cook else R.string.tarif_edit_row_prep)
        minutesLabel.setTextColor(tarifColor(R.attr.tarif_accent, Color.BLUE))
        minutesLabel.contentDescription = getString(R.string.tarif_edit_row_switch_cd, targetName)
    }

    /** Glass box; the one being typed in gets an accent ring. */
    private fun boxBackground(active: Boolean): Drawable {
        val card = TarifGlass.card(this, 20f)
        if (!active) return card
        val ring = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = tarifDpf(20f)
            setColor(Color.TRANSPARENT)
            setStroke(tarifDp(2), tarifColor(R.attr.tarif_accent, Color.BLUE))
        }
        return LayerDrawable(arrayOf(card, ring))
    }

    /* ---------------- Ingredients and steps ---------------- */

    private fun updateIngredientsInfo() {
        val items = TarifIngredients.parseAll(TarifEditLines.lines(ingredientsField.text)).filter { !it.isHeading }
        if (items.isEmpty()) {
            ingredientsInfo.visibility = View.GONE
            return
        }
        val locale = TarifText.locale(this)
        val accent = tarifColor(R.attr.tarif_accent, Color.BLUE)
        val sb = SpannableStringBuilder()
        sb.append(resources.getQuantityString(R.plurals.tarif_ingredient_count, items.size, items.size))
        val withAmount = items.count { it.amount != null }
        if (withAmount > 0) {
            sb.append(" · ").append(resources.getQuantityString(R.plurals.tarif_edit_scalable_count, withAmount, withAmount))
        }
        sb.append('\n').append(getString(R.string.tarif_edit_ing_preview_title))
        for (ing in items.take(3)) {
            sb.append("\n•  ")
            val amount = TarifIngredients.amountText(ing, 1.0, locale)
            val line = TarifIngredients.lineText(ing, 1.0, locale)
            if (amount.isNotEmpty() && line.startsWith(amount)) {
                val start = sb.length
                sb.append(amount)
                sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(ForegroundColorSpan(accent), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.append(line.substring(amount.length))
            } else {
                sb.append(line)
            }
        }
        ingredientsInfo.text = sb
        ingredientsInfo.visibility = View.VISIBLE
    }

    private fun updateStepsInfo() {
        val steps = TarifEditLines.steps(stepsField.text)
        if (steps.isEmpty()) {
            stepsInfo.visibility = View.GONE
            return
        }
        var text = resources.getQuantityString(R.plurals.tarif_step_count, steps.size, steps.size)
        val timed = steps.count { TarifTimes.minutesIn(it) > 0 }
        if (timed > 0) text += " · " + resources.getQuantityString(R.plurals.tarif_edit_timer_count, timed, timed)
        stepsInfo.text = text
        stepsInfo.visibility = View.VISIBLE
    }

    /* ---------------- Photo ---------------- */

    private fun isNewPhoto(name: String): Boolean = name.isNotEmpty() && name != (editing?.photo ?: "")

    private fun pickPhoto() {
        try {
            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (ex: Exception) {
            TarifDialogs.toast(this, getString(R.string.tarif_edit_photo_failed))
        }
    }

    private fun importPhoto(uri: Uri) {
        importing = true
        renderPhoto()
        val app = applicationContext
        val rid = recipeId
        Thread {
            val name = TarifPhotos.importFromUri(app, uri, rid)
            val bmp = if (name != null) TarifPhotos.load(app, name, PHOTO_PX) else null
            runOnUiThread { onPhotoImported(name, bmp) }
        }.start()
    }

    private fun onPhotoImported(name: String?, bmp: Bitmap?) {
        if (isFinishing || isDestroyed) {
            // The screen went away meanwhile: this file is not used by anything.
            if (name != null) TarifPhotos.delete(applicationContext, name)
            return
        }
        importing = false
        if (name == null || bmp == null) {
            if (name != null) TarifPhotos.delete(this, name)
            renderPhoto()
            TarifDialogs.toast(this, getString(R.string.tarif_edit_photo_failed))
            return
        }
        // Replacing a photo picked earlier on this screen: that one was never saved.
        if (isNewPhoto(photo) && photo != name) TarifPhotos.delete(this, photo)
        photo = name
        photoBitmap = bmp
        renderPhoto()
        photoImage.alpha = 0f
        photoImage.animate().alpha(1f).setDuration(260L).start()
    }

    private fun removePhoto() {
        if (importing) return
        // A new, unsaved file goes now; the saved recipe's photo is removed by TarifStore.save.
        if (isNewPhoto(photo)) TarifPhotos.delete(this, photo)
        photo = ""
        photoBitmap = null
        renderPhoto()
    }

    private fun loadPhoto() {
        val name = photo
        photoBitmap = null
        if (name.isEmpty()) {
            renderPhoto()
            return
        }
        renderPhoto()
        val app = applicationContext
        Thread {
            val bmp = TarifPhotos.load(app, name, PHOTO_PX)
            runOnUiThread {
                if (isDestroyed || photo != name) return@runOnUiThread
                if (bmp == null) photo = ""
                photoBitmap = bmp
                renderPhoto()
            }
        }.start()
    }

    private fun renderPhoto() {
        val bmp = photoBitmap
        val shown = !importing && photo.isNotEmpty() && bmp != null
        photoBusy.visibility = if (importing) View.VISIBLE else View.GONE
        photoEmpty.visibility = if (!importing && photo.isEmpty()) View.VISIBLE else View.GONE
        photoImage.visibility = if (shown) View.VISIBLE else View.GONE
        photoImage.setImageBitmap(if (shown) bmp else null)
        photoRemove.visibility = if (shown) View.VISIBLE else View.GONE
        photoChange.visibility = if (shown) View.VISIBLE else View.GONE
        if (importing) {
            photoBusy.alpha = 0.55f
            photoBusy.animate().alpha(1f).setDuration(700L).withEndAction {
                if (importing) photoBusy.animate().alpha(0.55f).setDuration(700L).withEndAction { if (importing) renderPhoto() }.start()
            }.start()
        } else {
            photoBusy.animate().cancel()
            photoBusy.alpha = 1f
        }
    }

    /* ---------------- Save / leave / delete ---------------- */

    /** What the boxes say now, as a recipe (title may be empty). */
    private fun build(): TarifRecipe {
        val base = editing
        val now = System.currentTimeMillis()
        return TarifRecipe(
            id = recipeId,
            title = titleField.text.toString().replace(Regex("\\s+"), " ").trim().take(80),
            category = category.key,
            servings = servings(),
            prepMinutes = prep(),
            cookMinutes = cook(),
            ingredients = TarifEditLines.lines(ingredientsField.text),
            steps = TarifEditLines.steps(stepsField.text),
            notes = notesField.text.toString().trim(),
            photo = photo,
            favorite = base?.favorite ?: false,
            sample = base?.sample ?: false,
            createdAt = base?.createdAt ?: now,
            updatedAt = now,
            lastCookedAt = base?.lastCookedAt ?: 0L,
        )
    }

    private fun hasChanges(): Boolean {
        if (importing) return true
        val now = build()
        val base = editing ?: TarifRecipe(id = recipeId, title = "", servings = DEFAULT_SERVINGS)
        return now.title != base.title.replace(Regex("\\s+"), " ").trim() ||
            now.category != base.category ||
            now.servings != base.servings ||
            now.prepMinutes != base.prepMinutes ||
            now.cookMinutes != base.cookMinutes ||
            now.ingredients != TarifEditLines.lines(base.ingredients.joinToString("\n")) ||
            now.steps != TarifEditLines.steps(base.steps.joinToString("\n")) ||
            now.notes != base.notes.trim() ||
            now.photo != base.photo
    }

    private fun save() {
        val r = build()
        if (r.title.isEmpty()) {
            titleError.visibility = View.VISIBLE
            scroll.smoothScrollTo(0, maxOf(0, titleCard.top - tarifDp(80)))
            titleCard.animate().cancel()
            titleCard.animate().translationX(tarifDpf(8f)).setDuration(60L).withEndAction {
                titleCard.animate().translationX(0f).setDuration(240L).setInterpolator(OvershootInterpolator(4f)).start()
            }.start()
            focusAndType(titleField)
            return
        }
        TarifStore.save(this, r)
        saved = true
        hideKeyboard(currentFocus ?: titleField)
        if (editing == null) startActivity(RecipeActivity.intent(this, r.id))
        setResult(Activity.RESULT_OK)
        finish()
    }

    private fun attemptExit() {
        if (dialog?.isShowing == true) return
        if (!hasChanges()) {
            finish()
            return
        }
        hideKeyboard(currentFocus ?: titleField)
        dialog = TarifDialogs.confirm(
            this,
            getString(R.string.tarif_edit_discard_title),
            getString(R.string.tarif_edit_discard_message),
            getString(R.string.tarif_edit_discard_confirm),
            true,
        ) { finish() }
    }

    private fun confirmDelete() {
        val e = editing ?: return
        if (dialog?.isShowing == true) return
        hideKeyboard(currentFocus ?: titleField)
        dialog = TarifDialogs.confirm(
            this,
            getString(R.string.tarif_edit_delete_title),
            getString(R.string.tarif_edit_delete_message, e.title),
            getString(R.string.tarif_delete),
            true,
        ) {
            TarifStore.delete(this, e.id)
            setResult(RESULT_DELETED)
            finish()
        }
    }

    /* ---------------- Keyboard ---------------- */

    private fun hideKeyboard(v: View) {
        v.clearFocus()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
    }

    /**
     * Scrolls so the focused box shows above the keyboard: the whole box when it fits,
     * otherwise the line with the cursor (plus a little room under it).
     */
    private fun revealFocused() {
        val f = currentFocus as? EditText ?: return
        val pad = tarifDp(16)
        val r = Rect()
        val layout = f.layout
        if (layout == null || f.height + tarifDp(72) <= scroll.height) {
            r.set(0, -pad, f.width, f.height + pad)
        } else {
            val line = layout.getLineForOffset(maxOf(0, f.selectionEnd))
            val top = layout.getLineTop(line) + f.totalPaddingTop - f.scrollY
            val bottom = layout.getLineBottom(line) + f.totalPaddingTop - f.scrollY
            r.set(0, top - pad, f.width, bottom + tarifDp(56))
        }
        f.requestRectangleOnScreen(r, false)
    }
}
