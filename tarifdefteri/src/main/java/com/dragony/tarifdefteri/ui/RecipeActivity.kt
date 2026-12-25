package com.dragony.tarifdefteri.ui

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.widget.NestedScrollView
import com.dragony.tarifdefteri.R
import com.dragony.tarifdefteri.data.TarifIngredient
import com.dragony.tarifdefteri.data.TarifIngredients
import com.dragony.tarifdefteri.data.TarifPhotos
import com.dragony.tarifdefteri.data.TarifRecipe
import com.dragony.tarifdefteri.data.TarifStore
import com.dragony.tarifdefteri.data.TarifTimes

/**
 * One recipe: photo hero, title, prep / cook / total, servings that scale every amount,
 * ingredients you can tick off, numbered steps with times, notes, and "Start cooking".
 */
class RecipeActivity : TarifBaseActivity(), TarifDialogs.ToastHost {

    companion object {
        const val EXTRA_ID = "recipe_id"
        private const val STATE_SERVINGS = "tarif_detail_state_servings"
        private const val STATE_TOUCHED = "tarif_detail_state_touched"
        private const val STATE_GATHERED = "tarif_detail_state_gathered"
        private const val HERO_DP = 280
        private val PRESETS = listOf(1, 2, 4, 6, 8, 10)

        fun intent(ctx: Context, id: String): Intent =
            Intent(ctx, RecipeActivity::class.java).putExtra(EXTRA_ID, id)
    }

    private class IngRow(
        val index: Int,
        val ing: TarifIngredient,
        val row: View,
        val check: ImageView,
        val amount: TextView,
        val name: TextView,
    )

    private lateinit var recipeId: String
    private var recipe: TarifRecipe? = null
    private var currentServings = 4
    /** True when the user picked a number other than the recipe's own. */
    private var servingsTouched = false
    private val gathered = HashSet<Int>()
    private val ingRows = ArrayList<IngRow>()
    private var activeDialog: Dialog? = null
    private var photoName: String? = null
    private var lastBottomInset = 0

    private lateinit var root: View
    private lateinit var scroll: NestedScrollView
    private lateinit var content: View
    private lateinit var hero: FrameLayout
    private lateinit var photo: ImageView
    private lateinit var emoji: TextView
    private lateinit var heroFade: View
    private lateinit var body: View
    private lateinit var topbar: View
    private lateinit var favButton: ImageView
    private lateinit var title: TextView
    private lateinit var badges: TarifFlowLayout
    private lateinit var stats: LinearLayout
    private lateinit var servingsPill: TextView
    private lateinit var minus: ImageView
    private lateinit var plus: ImageView
    private lateinit var servingsNote: View
    private lateinit var servingsNoteText: TextView
    private lateinit var ingCard: View
    private lateinit var ingCount: TextView
    private lateinit var ingList: LinearLayout
    private var tapHint: TextView? = null
    private lateinit var shopButton: View
    private lateinit var stepsCard: View
    private lateinit var stepsCount: TextView
    private lateinit var stepsList: LinearLayout
    private lateinit var notesCard: View
    private lateinit var notesText: TextView
    private lateinit var bottomBar: View

    override val tarifToastBottomOffset: Int
        get() = if (::bottomBar.isInitialized) (bottomBar.height - lastBottomInset).coerceAtLeast(0) else 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent?.getStringExtra(EXTRA_ID)
        val r = if (id.isNullOrBlank()) null else TarifStore.get(this, id)
        if (id.isNullOrBlank() || r == null) {
            finish()
            return
        }
        recipeId = id
        setContentView(R.layout.tarif_activity_recipe)
        findViews()

        if (savedInstanceState != null) {
            currentServings = savedInstanceState.getInt(STATE_SERVINGS, r.servings)
            servingsTouched = savedInstanceState.getBoolean(STATE_TOUCHED, false)
            savedInstanceState.getIntArray(STATE_GATHERED)?.let { arr -> arr.forEach { gathered += it } }
        } else {
            currentServings = r.servings
        }

        setupChrome()
        setupInsets()
        bind(r)
    }

    override fun onResume() {
        super.onResume()
        if (!::recipeId.isInitialized || isFinishing) return
        val r = TarifStore.get(this, recipeId)
        if (r == null) {
            finish()
            return
        }
        if (r != recipe) bind(r)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_SERVINGS, currentServings)
        outState.putBoolean(STATE_TOUCHED, servingsTouched)
        outState.putIntArray(STATE_GATHERED, gathered.toIntArray())
    }

    override fun onDestroy() {
        activeDialog?.let {
            try {
                if (it.isShowing) it.dismiss()
            } catch (e: Exception) {
                // already gone
            }
        }
        activeDialog = null
        super.onDestroy()
    }

    /* ---------------- Setup ---------------- */

    private fun findViews() {
        root = findViewById(R.id.tarif_detail_root)
        scroll = findViewById(R.id.tarif_detail_scroll)
        content = findViewById(R.id.tarif_detail_content)
        hero = findViewById(R.id.tarif_detail_hero)
        photo = findViewById(R.id.tarif_detail_photo)
        emoji = findViewById(R.id.tarif_detail_emoji)
        heroFade = findViewById(R.id.tarif_detail_hero_fade)
        body = findViewById(R.id.tarif_detail_body)
        topbar = findViewById(R.id.tarif_detail_topbar)
        favButton = findViewById(R.id.tarif_detail_fav)
        title = findViewById(R.id.tarif_detail_title)
        badges = findViewById(R.id.tarif_detail_badges)
        stats = findViewById(R.id.tarif_detail_stats)
        servingsPill = findViewById(R.id.tarif_detail_servings)
        minus = findViewById(R.id.tarif_detail_minus)
        plus = findViewById(R.id.tarif_detail_plus)
        servingsNote = findViewById(R.id.tarif_detail_servings_note)
        servingsNoteText = findViewById(R.id.tarif_detail_servings_note_text)
        ingCard = findViewById(R.id.tarif_detail_ing_card)
        ingCount = findViewById(R.id.tarif_detail_ing_count)
        ingList = findViewById(R.id.tarif_detail_ing_list)
        shopButton = findViewById(R.id.tarif_detail_shop)
        stepsCard = findViewById(R.id.tarif_detail_steps_card)
        stepsCount = findViewById(R.id.tarif_detail_steps_count)
        stepsList = findViewById(R.id.tarif_detail_steps_list)
        notesCard = findViewById(R.id.tarif_detail_notes_card)
        notesText = findViewById(R.id.tarif_detail_notes_text)
        bottomBar = findViewById(R.id.tarif_detail_bottom)
    }

    private fun setupChrome() {
        val accent = tarifColor(R.attr.tarif_accent, Color.BLUE)
        val bg = tarifColor(android.R.attr.colorBackground, Color.WHITE)

        // Round glass buttons over the hero
        val back = findViewById<ImageView>(R.id.tarif_detail_back)
        val edit = findViewById<ImageView>(R.id.tarif_detail_edit)
        val more = findViewById<ImageView>(R.id.tarif_detail_more)
        listOf(back, favButton, edit, more).forEach { b ->
            b.background = TarifGlass.circle(this)
            b.tarifPressSpring(0.9f)
            TarifDialogs.asButton(b)
        }
        back.setOnClickListener { finish() }
        favButton.setOnClickListener { toggleFavorite() }
        edit.setOnClickListener {
            try {
                startActivity(EditRecipeActivity.intent(this, recipeId))
            } catch (e: ActivityNotFoundException) {
                TarifDialogs.toast(this, getString(R.string.tarif_detail_no_app))
            }
        }
        more.setOnClickListener { showMore() }

        // The bar behind the floating buttons fades in once the hero scrolls away.
        val topBg = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(tarifAlpha(bg, 0.96f), tarifAlpha(bg, 0.80f), tarifAlpha(bg, 0f)),
        )
        topBg.alpha = 0
        topbar.background = topBg
        scroll.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, y, _, _ ->
            val start = hero.height - topbar.height * 2
            val p = if (start <= 0) 1f else ((y - start).toFloat() / topbar.height.coerceAtLeast(1)).coerceIn(0f, 1f)
            topBg.alpha = (p * 255).toInt()
        })

        heroFade.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(tarifAlpha(bg, 0f), tarifAlpha(bg, 0.55f), bg),
        )

        // Cards
        listOf(
            R.id.tarif_detail_stats,
            R.id.tarif_detail_servings_card,
            R.id.tarif_detail_ing_card,
            R.id.tarif_detail_steps_card,
            R.id.tarif_detail_notes_card,
        ).forEach { findViewById<View>(it).background = TarifGlass.card(this, 24f) }

        // Servings
        findViewById<View>(R.id.tarif_detail_servings_tile).background = TarifGlass.iconTile(this, accent, 11f)
        findViewById<ImageView>(R.id.tarif_detail_servings_icon).imageTintList = ColorStateList.valueOf(accent)
        servingsPill.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = tarifDpf(999f)
            setColor(tarifAlpha(accent, 0.12f))
            setStroke(tarifDpf(1.5f).toInt().coerceAtLeast(1), accent)
        }
        servingsPill.setTextColor(accent)
        servingsPill.typeface = tarifFont(R.font.inter_semibold)
        TarifDialogs.asButton(servingsPill)
        servingsPill.tarifPressSpring(0.94f)
        servingsPill.setOnClickListener { askServings() }
        listOf(minus, plus).forEach { b ->
            b.background = TarifGlass.circle(this)
            b.tarifPressSpring(0.88f)
            TarifDialogs.asButton(b)
        }
        minus.setOnClickListener { setServings(currentServings - 1) }
        plus.setOnClickListener { setServings(currentServings + 1) }
        val reset = findViewById<TextView>(R.id.tarif_detail_servings_reset)
        TarifDialogs.asButton(reset)
        reset.setOnClickListener { recipe?.let { setServings(it.servings) } }

        // Shopping list
        shopButton.background = TarifGlass.pill(this)
        findViewById<ImageView>(R.id.tarif_detail_shop_icon).imageTintList = ColorStateList.valueOf(accent)
        TarifDialogs.asButton(shopButton)
        shopButton.tarifPressSpring(0.96f)
        shopButton.setOnClickListener {
            val r = recipe ?: return@setOnClickListener
            activeDialog = TarifShoppingSheet.show(this, r, currentServings)
        }

        // Bottom bar: "Start cooking"
        bottomBar.background = GradientDrawable(
            GradientDrawable.Orientation.BOTTOM_TOP,
            intArrayOf(tarifAlpha(bg, 0.97f), tarifAlpha(bg, 0.85f), tarifAlpha(bg, 0f)),
        )
        val cook = findViewById<View>(R.id.tarif_detail_cook)
        cook.background = TarifGlass.accentPill(this)
        cook.elevation = tarifDpf(4f)
        TarifDialogs.asButton(cook)
        cook.tarifPressSpring(0.96f)
        cook.setOnClickListener {
            try {
                startActivity(CookActivity.intent(this, recipeId, currentServings))
            } catch (e: ActivityNotFoundException) {
                TarifDialogs.toast(this, getString(R.string.tarif_detail_no_app))
            }
        }
    }

    private fun setupInsets() {
        val side = tarifDp(20)
        val heroBase = tarifDp(HERO_DP)
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            lastBottomInset = bars.bottom
            topbar.setPadding(bars.left + tarifDp(16), bars.top + tarifDp(8), bars.right + tarifDp(16), tarifDp(10))
            hero.layoutParams = hero.layoutParams.apply { height = heroBase + bars.top }
            emoji.translationY = bars.top / 2f - tarifDpf(10f)
            body.setPadding(bars.left + side, 0, bars.right + side, 0)
            bottomBar.setPadding(bars.left + side, tarifDp(18), bars.right + side, bars.bottom + tarifDp(12))
            content.setPadding(0, 0, 0, bars.bottom + tarifDp(12 + 56 + 18 + 28))
            insets
        }
    }

    /* ---------------- Binding ---------------- */

    private fun bind(r: TarifRecipe) {
        val old = recipe
        recipe = r
        if (!servingsTouched) currentServings = r.servings
        currentServings = currentServings.coerceIn(1, 99)
        if (currentServings == r.servings) servingsTouched = false
        if (old != null && old.ingredients != r.ingredients) gathered.clear()

        bindHero(r)
        title.text = r.title
        bindBadges(r)
        bindStats(r)
        bindFavorite(r, false)
        bindServings(r, false)
        buildIngredients(r)
        buildSteps(r)
        val notes = r.notes.trim()
        notesCard.visibility = if (notes.isEmpty()) View.GONE else View.VISIBLE
        notesText.text = notes
    }

    private fun bindHero(r: TarifRecipe) {
        val a1 = tarifColor(R.attr.tarif_accent, Color.BLUE)
        val a2 = tarifColor(R.attr.tarif_accent2, a1)
        hero.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(tarifAlpha(a1, 0.85f), tarifAlpha(a2, 0.70f)),
        )
        emoji.text = r.categoryEnum.emoji
        photo.contentDescription = getString(R.string.tarif_detail_photo_desc, r.title)

        val name = r.photo
        if (name.isBlank() || !TarifPhotos.exists(this, name)) {
            photoName = null
            photo.setImageDrawable(null)
            photo.visibility = View.GONE
            emoji.visibility = View.VISIBLE
            return
        }
        if (name == photoName) return
        photoName = name
        val app = applicationContext
        Thread {
            val bmp = TarifPhotos.load(app, name, 1400)
            runOnUiThread {
                if (isDestroyed || photoName != name) return@runOnUiThread
                if (bmp != null) {
                    photo.setImageBitmap(bmp)
                    photo.visibility = View.VISIBLE
                    emoji.visibility = View.GONE
                    photo.alpha = 0f
                    photo.animate().alpha(1f).setDuration(260L).start()
                } else {
                    photo.visibility = View.GONE
                    emoji.visibility = View.VISIBLE
                }
            }
        }.start()
    }

    private fun bindBadges(r: TarifRecipe) {
        badges.removeAllViews()
        badges.addView(TarifRecipeRows.labelPill(this, TarifText.categoryWithEmoji(this, r.categoryEnum)))
        if (r.sample) {
            badges.addView(
                TarifRecipeRows.labelPill(
                    this,
                    getString(R.string.tarif_sample_badge),
                    tarifColor(R.attr.tarif_accent, Color.BLUE),
                )
            )
        }
    }

    private fun bindStats(r: TarifRecipe) {
        stats.removeAllViews()
        val accent = tarifColor(R.attr.tarif_accent, Color.BLUE)
        val primary = tarifColor(R.attr.tarif_textPrimary, Color.BLACK)
        val muted = tarifColor(R.attr.tarif_textMuted, Color.GRAY)
        val cols = listOf(
            Triple(R.drawable.tarif_ic_clock, R.string.tarif_prep, r.prepMinutes),
            Triple(R.drawable.tarif_ic_flame, R.string.tarif_cook, r.cookMinutes),
            Triple(R.drawable.tarif_ic_timer, R.string.tarif_total, r.totalMinutes),
        )
        cols.forEachIndexed { i, (icon, label, minutes) ->
            if (i > 0) {
                stats.addView(View(this).apply {
                    setBackgroundColor(tarifAlpha(primary, 0.08f))
                    layoutParams = LinearLayout.LayoutParams(tarifDp(1), tarifDp(44)).apply {
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                })
            }
            val value = TarifText.duration(this, minutes).ifBlank { getString(R.string.tarif_detail_dash) }
            val labelText = getString(label)
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                isFocusable = true
                contentDescription = "$labelText: $value"
            }
            col.addView(ImageView(this).apply {
                setImageResource(icon)
                imageTintList = ColorStateList.valueOf(accent)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(tarifDp(20), tarifDp(20))
            })
            col.addView(TextView(this).apply {
                text = value
                textSize = 17f
                typeface = tarifFont(R.font.inter_semibold)
                includeFontPadding = false
                setTextColor(primary)
                maxLines = 1
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = tarifDp(8) }
            })
            col.addView(TextView(this).apply {
                text = labelText
                textSize = 12.5f
                typeface = tarifFont(R.font.inter_regular)
                includeFontPadding = false
                setTextColor(muted)
                maxLines = 1
                gravity = Gravity.CENTER
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = tarifDp(4) }
            })
            stats.addView(col)
        }
    }

    private fun bindFavorite(r: TarifRecipe, animate: Boolean) {
        val primary = tarifColor(R.attr.tarif_textPrimary, Color.BLACK)
        favButton.setImageResource(if (r.favorite) R.drawable.tarif_ic_heart_fill else R.drawable.tarif_ic_heart)
        favButton.imageTintList = ColorStateList.valueOf(if (r.favorite) TarifDialogs.RED else primary)
        favButton.contentDescription =
            getString(if (r.favorite) R.string.tarif_unfavorite else R.string.tarif_detail_fav_add)
        if (animate) {
            favButton.animate().cancel()
            favButton.scaleX = 0.6f
            favButton.scaleY = 0.6f
            favButton.animate()
                .scaleX(1f).scaleY(1f)
                .setDuration(420L)
                .setInterpolator(OvershootInterpolator(4f))
                .start()
        }
    }

    private fun toggleFavorite() {
        val r = recipe ?: return
        val now = !r.favorite
        TarifStore.setFavorite(this, r.id, now)
        val updated = TarifStore.get(this, r.id) ?: r.copy(favorite = now)
        recipe = updated
        bindFavorite(updated, true)
        TarifDialogs.toast(
            this,
            getString(if (now) R.string.tarif_detail_fav_added else R.string.tarif_detail_fav_removed),
        )
    }

    /* ---------------- Servings ---------------- */

    private fun askServings() {
        if (activeDialog?.isShowing == true) return
        activeDialog = TarifDialogs.numberInput(
            this,
            getString(R.string.tarif_detail_servings_title),
            currentServings,
            1,
            99,
            PRESETS,
            getString(R.string.tarif_detail_servings_suffix),
        ) { setServings(it) }
    }

    private fun setServings(n: Int) {
        val r = recipe ?: return
        val v = n.coerceIn(1, 99)
        if (v == currentServings) return
        currentServings = v
        servingsTouched = v != r.servings
        bindServings(r, true)
        refreshAmounts(true)
    }

    private fun bindServings(r: TarifRecipe, animate: Boolean) {
        val text = TarifText.servings(this, currentServings)
        servingsPill.text = text
        servingsPill.contentDescription = getString(R.string.tarif_detail_servings_desc, text)
        minus.isEnabled = currentServings > 1
        minus.alpha = if (minus.isEnabled) 1f else 0.35f
        plus.isEnabled = currentServings < 99
        plus.alpha = if (plus.isEnabled) 1f else 0.35f
        val changed = currentServings != r.servings
        servingsNoteText.text = getString(R.string.tarif_detail_written_for, TarifText.servings(this, r.servings))
        if (changed && servingsNote.visibility != View.VISIBLE) {
            servingsNote.visibility = View.VISIBLE
            if (animate) {
                servingsNote.alpha = 0f
                servingsNote.animate().alpha(1f).setDuration(220L).start()
            }
        } else if (!changed) {
            servingsNote.visibility = View.GONE
        }
        if (animate) {
            servingsPill.animate().cancel()
            servingsPill.scaleX = 1.1f
            servingsPill.scaleY = 1.1f
            servingsPill.animate()
                .scaleX(1f).scaleY(1f)
                .setDuration(320L)
                .setInterpolator(OvershootInterpolator(2.5f))
                .start()
        }
    }

    /* ---------------- Ingredients ---------------- */

    private fun buildIngredients(r: TarifRecipe) {
        ingList.removeAllViews()
        ingRows.clear()
        tapHint = null
        val ings = TarifIngredients.parseAll(r.ingredients)
        gathered.removeAll { it < 0 || it >= ings.size || ings[it].isHeading }
        val count = ings.count { !it.isHeading }
        ingCard.visibility = if (ings.isEmpty()) View.GONE else View.VISIBLE
        shopButton.visibility = if (count == 0) View.GONE else View.VISIBLE
        ingCount.text = resources.getQuantityString(R.plurals.tarif_ingredient_count, count, count)

        val primary = tarifColor(R.attr.tarif_textPrimary, Color.BLACK)
        val muted = tarifColor(R.attr.tarif_textMuted, Color.GRAY)

        if (count > 0) {
            val hint = TextView(this).apply {
                setText(R.string.tarif_detail_tap_to_check)
                textSize = 12.5f
                typeface = tarifFont(R.font.inter_regular)
                includeFontPadding = false
                setTextColor(muted)
                setPadding(0, tarifDp(2), 0, tarifDp(6))
                visibility = if (gathered.isEmpty()) View.VISIBLE else View.GONE
            }
            tapHint = hint
            ingList.addView(hint)
        }

        var prevWasRow = false
        ings.forEachIndexed { i, ing ->
            if (ing.isHeading) {
                ingList.addView(TextView(this).apply {
                    text = ing.name
                    textSize = 13f
                    typeface = tarifFont(R.font.inter_semibold)
                    includeFontPadding = false
                    setAllCaps(true)
                    letterSpacing = 0.06f
                    setTextColor(muted)
                    setPadding(0, tarifDp(if (i == 0) 6 else 16), 0, tarifDp(4))
                    ViewCompat.setAccessibilityHeading(this, true)
                })
                prevWasRow = false
                return@forEachIndexed
            }
            if (prevWasRow) ingList.addView(TarifRecipeRows.hairline(this, 38))
            prevWasRow = true

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = tarifDp(46)
                setPadding(0, tarifDp(9), 0, tarifDp(9))
                isClickable = true
                isFocusable = true
            }
            val check = TarifRecipeRows.checkCircle(this)
            val amount = TextView(this).apply {
                textSize = 15f
                typeface = tarifFont(R.font.inter_bold)
                includeFontPadding = false
                maxLines = 2
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { marginStart = tarifDp(14) }
            }
            val name = TextView(this).apply {
                text = ing.name
                textSize = 15f
                typeface = tarifFont(R.font.inter_medium)
                includeFontPadding = false
                setLineSpacing(tarifDpf(2f), 1f)
                setTextColor(primary)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = tarifDp(8)
                }
            }
            row.addView(check)
            row.addView(amount)
            row.addView(name)
            val holder = IngRow(i, ing, row, check, amount, name)
            ViewCompat.setAccessibilityDelegate(row, object : AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = android.widget.CheckBox::class.java.name
                    info.isCheckable = true
                    info.isChecked = holder.index in gathered
                }
            })
            row.setOnClickListener {
                if (holder.index in gathered) gathered.remove(holder.index) else gathered.add(holder.index)
                styleIngredient(holder, true)
                tapHint?.visibility = if (gathered.isEmpty()) View.VISIBLE else View.GONE
            }
            ingRows += holder
            ingList.addView(row)
        }
        refreshAmounts(false)
        ingRows.forEach { styleIngredient(it, false) }
    }

    private fun styleIngredient(h: IngRow, animate: Boolean) {
        val on = h.index in gathered
        val accent = tarifColor(R.attr.tarif_accent, Color.BLUE)
        val primary = tarifColor(R.attr.tarif_textPrimary, Color.BLACK)
        val muted = tarifColor(R.attr.tarif_textMuted, Color.GRAY)
        TarifRecipeRows.setChecked(h.check, on, animate)
        TarifRecipeRows.setStruck(h.amount, on)
        TarifRecipeRows.setStruck(h.name, on)
        h.amount.setTextColor(if (on) tarifAlpha(muted, 0.8f) else accent)
        h.name.setTextColor(if (on) tarifAlpha(muted, 0.8f) else primary)
        updateRowDescription(h)
    }

    private fun refreshAmounts(animate: Boolean) {
        val r = recipe ?: return
        val factor = TarifIngredients.factor(r.servings, currentServings)
        val locale = TarifText.locale(this)
        ingRows.forEach { h ->
            val a = TarifIngredients.amountText(h.ing, factor, locale)
            val changed = h.amount.text.toString() != a
            h.amount.text = a
            h.amount.visibility = if (a.isEmpty()) View.GONE else View.VISIBLE
            (h.name.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
                val m = tarifDp(if (a.isEmpty()) 14 else 8)
                if (lp.marginStart != m) {
                    lp.marginStart = m
                    h.name.layoutParams = lp
                }
            }
            if (animate && changed && a.isNotEmpty()) {
                h.amount.animate().cancel()
                h.amount.alpha = 0.2f
                h.amount.scaleX = 1.15f
                h.amount.scaleY = 1.15f
                h.amount.animate()
                    .alpha(1f).scaleX(1f).scaleY(1f)
                    .setDuration(300L)
                    .setInterpolator(DecelerateInterpolator(1.6f))
                    .start()
            }
            updateRowDescription(h)
        }
    }

    private fun updateRowDescription(h: IngRow) {
        val r = recipe ?: return
        val factor = TarifIngredients.factor(r.servings, currentServings)
        val line = TarifIngredients.lineText(h.ing, factor, TarifText.locale(this))
        h.row.contentDescription = if (h.index in gathered) getString(R.string.tarif_detail_gathered, line) else line
    }

    /* ---------------- Steps ---------------- */

    private fun buildSteps(r: TarifRecipe) {
        stepsList.removeAllViews()
        val steps = r.steps.map { it.trim() }.filter { it.isNotEmpty() }
        stepsCard.visibility = if (steps.isEmpty()) View.GONE else View.VISIBLE
        stepsCount.text = resources.getQuantityString(R.plurals.tarif_step_count, steps.size, steps.size)
        val primary = tarifColor(R.attr.tarif_textPrimary, Color.BLACK)

        steps.forEachIndexed { i, step ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.TOP
                setPadding(0, 0, 0, tarifDp(if (i == steps.size - 1) 8 else 18))
            }
            row.addView(TarifRecipeRows.numberDisc(this, i + 1))
            val col = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = tarifDp(14)
                }
            }
            col.addView(TextView(this).apply {
                text = step
                textSize = 15.5f
                typeface = tarifFont(R.font.inter_medium)
                includeFontPadding = false
                setLineSpacing(tarifDpf(5f), 1f)
                setTextColor(primary)
                setPadding(0, tarifDp(6), 0, 0)
                contentDescription = getString(R.string.tarif_detail_step_n, i + 1) + ". " + step
            })
            val minutes = TarifTimes.minutesIn(step)
            if (minutes > 0) {
                val d = TarifText.duration(this, minutes)
                val chip = TarifRecipeRows.iconChip(this, R.drawable.tarif_ic_timer, d)
                (chip.layoutParams as LinearLayout.LayoutParams).topMargin = tarifDp(10)
                chip.contentDescription = getString(R.string.tarif_detail_timer_desc, d)
                col.addView(chip)
            }
            row.addView(col)
            stepsList.addView(row)
        }
    }

    /* ---------------- More ---------------- */

    private fun showMore() {
        val r = recipe ?: return
        if (activeDialog?.isShowing == true) return
        activeDialog = TarifDialogs.actions(
            this,
            r.title,
            listOf(
                TarifAction(getString(R.string.tarif_share), R.drawable.tarif_ic_share) { shareRecipe() },
                TarifAction(getString(R.string.tarif_copy), R.drawable.tarif_ic_copy) { copyRecipe() },
                TarifAction(getString(R.string.tarif_delete), R.drawable.tarif_ic_trash, destructive = true) {
                    confirmDelete()
                },
            ),
        )
    }

    private fun shareRecipe() {
        val r = recipe ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, r.title)
            putExtra(Intent.EXTRA_TEXT, TarifText.shareText(this@RecipeActivity, r))
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.tarif_detail_share_title)))
        } catch (e: ActivityNotFoundException) {
            TarifDialogs.toast(this, getString(R.string.tarif_detail_no_app))
        }
    }

    private fun copyRecipe() {
        val r = recipe ?: return
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText(r.title, TarifText.shareText(this, r)))
        TarifDialogs.toast(this, getString(R.string.tarif_detail_copied))
    }

    private fun confirmDelete() {
        val r = recipe ?: return
        activeDialog = TarifDialogs.confirm(
            this,
            getString(R.string.tarif_detail_delete_title),
            getString(R.string.tarif_detail_delete_message, r.title),
            getString(R.string.tarif_delete),
            true,
        ) {
            TarifStore.delete(this, r.id)
            finish()
        }
    }
}
