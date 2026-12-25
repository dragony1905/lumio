package com.dragony.tarifdefteri.ui

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.LruCache
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import android.view.animation.OvershootInterpolator
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.dragony.tarifdefteri.R
import com.dragony.tarifdefteri.data.TarifCategory
import com.dragony.tarifdefteri.data.TarifPhotos
import com.dragony.tarifdefteri.data.TarifPrefs
import com.dragony.tarifdefteri.data.TarifRecipe
import com.dragony.tarifdefteri.data.TarifStore
import java.io.File
import java.text.Collator
import java.util.Locale
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * The recipe book: header with counts, search, filter chips, "recently cooked" row, sort pill,
 * a 2-column grid of glass recipe cards, empty states and a floating + button.
 */
class MainActivity : TarifBaseActivity() {

    private lateinit var content: LinearLayout
    private lateinit var summary: TextView
    private lateinit var searchBox: View
    private lateinit var search: EditText
    private lateinit var searchClear: ImageView
    private lateinit var filterScroll: View
    private lateinit var chipRow: LinearLayout
    private lateinit var recentBox: View
    private lateinit var recentRow: LinearLayout
    private lateinit var listHeader: View
    private lateinit var listTitle: TextView
    private lateinit var sortPill: View
    private lateinit var sortLabel: TextView
    private lateinit var grid: LinearLayout
    private lateinit var noMatch: View
    private lateinit var empty: View
    private lateinit var fab: View

    private val chips = mutableListOf<Pair<String, TextView>>()
    private var chipKeys: List<String> = emptyList()
    private var filterKey = FILTER_ALL
    private var query = ""

    /** Set when a heart was tapped in place, so the store's change call does not rebuild the grid. */
    private var skipNextFullRender = false
    private var destroyed = false

    private val main = Handler(Looper.getMainLooper())
    private val loader: ExecutorService = Executors.newSingleThreadExecutor()
    private val thumbs = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val collator: Collator by lazy {
        Collator.getInstance(Locale.forLanguageTag("tr")).apply { strength = Collator.SECONDARY }
    }

    private val storeListener = TarifStore.Listener { onStoreChanged() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tarif_activity_main)
        filterKey = savedInstanceState?.getString(K_FILTER) ?: FILTER_ALL

        content = findViewById(R.id.tarif_main_content)
        summary = findViewById(R.id.tarif_main_summary)
        searchBox = findViewById(R.id.tarif_search_box)
        search = findViewById(R.id.tarif_search)
        searchClear = findViewById(R.id.tarif_search_clear)
        filterScroll = findViewById(R.id.tarif_main_filter)
        chipRow = findViewById(R.id.tarif_main_chips)
        recentBox = findViewById(R.id.tarif_main_recent_box)
        recentRow = findViewById(R.id.tarif_main_recent_row)
        listHeader = findViewById(R.id.tarif_main_list_header)
        listTitle = findViewById(R.id.tarif_main_list_title)
        sortPill = findViewById(R.id.tarif_main_sort)
        sortLabel = findViewById(R.id.tarif_main_sort_label)
        grid = findViewById(R.id.tarif_main_grid)
        noMatch = findViewById(R.id.tarif_main_no_match)
        empty = findViewById(R.id.tarif_main_empty)
        fab = findViewById(R.id.tarif_fab_add)

        val side = tarifDp(20)
        val fabMargin = tarifDp(22)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.tarif_main_root)) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            content.setPadding(bars.left + side, bars.top, bars.right + side, maxOf(bars.bottom, ime.bottom) + tarifDp(120))
            fab.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                bottomMargin = bars.bottom + tarifDp(24)
                marginEnd = bars.right + fabMargin
            }
            insets
        }

        // Header
        val settings = findViewById<ImageView>(R.id.tarif_main_settings)
        settings.background = TarifGlass.circle(this)
        settings.tarifPressSpring(0.9f)
        settings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }

        // Search
        searchBox.background = TarifGlass.pill(this)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim() ?: ""
                searchClear.visibility = if (s.isNullOrEmpty()) View.GONE else View.VISIBLE
                if (q == query) return
                query = q
                renderList(TarifStore.all(this@MainActivity))
            }
        })
        search.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(v)
                true
            } else false
        }
        searchClear.tarifPressSpring(0.88f)
        searchClear.setOnClickListener {
            search.setText("")
            hideKeyboard(search)
        }

        // Sort
        sortPill.background = TarifGlass.pill(this)
        sortPill.tarifPressSpring(0.94f)
        sortPill.setOnClickListener { showSortSheet() }

        // Empty state
        empty.background = TarifGlass.card(this, 28f)
        findViewById<TextView>(R.id.tarif_empty_add).apply {
            background = TarifGlass.accentPill(this@MainActivity)
            tarifPressSpring()
            setOnClickListener { startActivity(EditRecipeActivity.intent(this@MainActivity)) }
        }
        findViewById<TextView>(R.id.tarif_empty_restore).apply {
            background = TarifGlass.pill(this@MainActivity)
            tarifPressSpring()
            setOnClickListener { restoreSamples() }
        }

        // Floating + button
        fab.background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(tarifColor(R.attr.tarif_accent, Color.BLUE), tarifColor(R.attr.tarif_accent2, Color.BLUE)),
        ).apply {
            shape = GradientDrawable.OVAL
            setStroke(tarifDp(1), 0x40FFFFFF)
        }
        fab.tarifPressSpring(0.88f)
        fab.setOnClickListener { startActivity(EditRecipeActivity.intent(this)) }

        TarifStore.addListener(storeListener)
        cleanOldUndoFiles()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(K_FILTER, filterKey)
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroy() {
        destroyed = true
        TarifStore.removeListener(storeListener)
        loader.shutdownNow()
        super.onDestroy()
    }

    private fun onStoreChanged() {
        if (destroyed) return
        if (skipNextFullRender) {
            skipNextFullRender = false
            renderSummary(TarifStore.all(this))
            return
        }
        render()
    }

    private fun hideKeyboard(v: View) {
        v.clearFocus()
        getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
    }

    private fun showDialog(d: Dialog) {
        if (!d.isShowing && !isFinishing) d.show()
    }

    /* ---------------- Rendering ---------------- */

    private fun render() {
        val all = TarifStore.all(this)
        val hasAny = all.isNotEmpty()
        renderSummary(all)
        empty.visibility = if (hasAny) View.GONE else View.VISIBLE
        searchBox.visibility = if (hasAny) View.VISIBLE else View.GONE
        filterScroll.visibility = if (hasAny) View.VISIBLE else View.GONE
        listHeader.visibility = if (hasAny) View.VISIBLE else View.GONE
        buildChips(all)
        renderList(all)
    }

    private fun renderSummary(all: List<TarifRecipe>) {
        if (all.isEmpty()) {
            summary.visibility = View.GONE
            return
        }
        val favs = all.count { it.favorite }
        val sb = StringBuilder(resources.getQuantityString(R.plurals.tarif_recipe_count, all.size, all.size))
        if (favs > 0) sb.append(" · ").append(resources.getQuantityString(R.plurals.tarif_main_fav_count, favs, favs))
        summary.text = sb.toString()
        summary.visibility = View.VISIBLE
    }

    private fun buildChips(all: List<TarifRecipe>) {
        val present = all.map { it.categoryEnum }.toSet()
        val keys = listOf(FILTER_ALL, FILTER_FAV) + TarifCategory.values().filter { it in present }.map { it.key }
        if (filterKey !in keys) filterKey = FILTER_ALL
        if (keys != chipKeys) {
            chipKeys = keys
            chips.clear()
            chipRow.removeAllViews()
            keys.forEachIndexed { i, key ->
                val label = when (key) {
                    FILTER_ALL -> getString(R.string.tarif_cat_all)
                    FILTER_FAV -> "♥  " + getString(R.string.tarif_favorites)
                    else -> TarifText.categoryWithEmoji(this, TarifCategory.of(key))
                }
                val chip = TarifChips.make(this, label, 38)
                chip.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, tarifDp(38)).apply {
                    if (i > 0) marginStart = tarifDp(8)
                }
                chip.setOnClickListener {
                    if (filterKey == key) return@setOnClickListener
                    filterKey = key
                    styleChips()
                    renderList(TarifStore.all(this))
                }
                chips += key to chip
                chipRow.addView(chip)
            }
        }
        styleChips()
    }

    private fun styleChips() = chips.forEach { (key, chip) -> TarifChips.style(chip, key == filterKey) }

    private fun sorted(list: List<TarifRecipe>): List<TarifRecipe> = when (TarifPrefs.sort(this)) {
        TarifPrefs.SORT_NAME -> list.sortedWith(Comparator { a: TarifRecipe, b: TarifRecipe -> collator.compare(a.title, b.title) })
        TarifPrefs.SORT_TIME -> list.sortedWith(Comparator { a: TarifRecipe, b: TarifRecipe ->
            val ta = if (a.totalMinutes <= 0) Int.MAX_VALUE else a.totalMinutes
            val tb = if (b.totalMinutes <= 0) Int.MAX_VALUE else b.totalMinutes
            if (ta != tb) ta.compareTo(tb) else collator.compare(a.title, b.title)
        })
        else -> list.sortedByDescending { it.updatedAt }
    }

    private fun matchesFilter(r: TarifRecipe): Boolean = when (filterKey) {
        FILTER_ALL -> true
        FILTER_FAV -> r.favorite
        else -> r.category == filterKey
    }

    private fun renderList(all: List<TarifRecipe>) {
        val hasAny = all.isNotEmpty()
        val plain = query.isEmpty() && filterKey == FILTER_ALL
        val filtered = all.filter { matchesFilter(it) }
        val shown = sorted(
            if (query.isEmpty()) filtered
            else TarifStore.search(filtered, query) { TarifText.category(this, it.categoryEnum) }
        )

        // Recently cooked
        val recent = if (plain) all.filter { it.lastCookedAt > 0L }.sortedByDescending { it.lastCookedAt }.take(6) else emptyList()
        recentRow.removeAllViews()
        recentBox.visibility = if (recent.isEmpty()) View.GONE else View.VISIBLE
        recent.forEachIndexed { i, r -> recentRow.addView(recentCard(r, i)) }

        // Heading + sort
        listTitle.text = if (plain) getString(R.string.tarif_main_all)
        else resources.getQuantityString(R.plurals.tarif_recipe_count, shown.size, shown.size)
        val sortName = getString(sortLabelRes(TarifPrefs.sort(this)))
        sortLabel.text = sortName
        sortPill.contentDescription = getString(R.string.tarif_main_sort_desc, sortName)

        // Grid
        grid.removeAllViews()
        var row: LinearLayout? = null
        shown.forEachIndexed { i, r ->
            if (i % 2 == 0) {
                row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    isBaselineAligned = false
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = tarifDp(12)
                    }
                }
                grid.addView(row)
            }
            val parent = row ?: return@forEachIndexed
            parent.addView(recipeCard(r, parent, i % 2 == 1))
        }
        if (shown.size % 2 == 1) {
            row?.addView(Space(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, tarifDp(1), 1f).apply { marginStart = tarifDp(12) }
            })
        }
        noMatch.visibility = if (hasAny && shown.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun sortLabelRes(sort: String): Int = when (sort) {
        TarifPrefs.SORT_NAME -> R.string.tarif_main_sort_name
        TarifPrefs.SORT_TIME -> R.string.tarif_main_sort_time
        else -> R.string.tarif_main_sort_recent
    }

    /* ---------------- Cards ---------------- */

    private fun placeholderTile(): GradientDrawable {
        val a1 = tarifColor(R.attr.tarif_accent, Color.BLUE)
        val a2 = tarifColor(R.attr.tarif_accent2, a1)
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(tarifAlpha(a1, 0.30f), tarifAlpha(a2, 0.16f)),
        )
    }

    /** Clips a view to rounded top corners only (the bottom of the outline lies below the view). */
    private fun roundTop(v: View, radiusDp: Float) {
        val r = tarifDpf(radiusDp)
        v.outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height + r.toInt() + 1, r)
            }
        }
        v.clipToOutline = true
    }

    private fun recipeCard(r: TarifRecipe, parent: ViewGroup, second: Boolean): View {
        val card = layoutInflater.inflate(R.layout.tarif_main_item_card, parent, false)
        card.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
            if (second) marginStart = tarifDp(12)
        }
        card.background = TarifGlass.card(this, CARD_RADIUS)
        card.clipToOutline = true

        val imageBox = card.findViewById<View>(R.id.tarif_card_image_box)
        imageBox.background = placeholderTile()
        roundTop(imageBox, CARD_RADIUS)
        val emoji = card.findViewById<TextView>(R.id.tarif_card_emoji)
        emoji.text = r.categoryEnum.emoji
        bindPhoto(card.findViewById(R.id.tarif_card_image), emoji, r.photo, 600)

        val fav = card.findViewById<ImageView>(R.id.tarif_card_fav)
        fav.background = TarifGlass.circle(this)
        styleHeart(fav, r.favorite)
        fav.setOnClickListener { toggleFavorite(r.id, fav) }

        card.findViewById<TextView>(R.id.tarif_card_title).text = r.title
        val time = TarifText.duration(this, r.totalMinutes)
        card.findViewById<View>(R.id.tarif_card_clock).visibility = if (time.isEmpty()) View.GONE else View.VISIBLE
        card.findViewById<TextView>(R.id.tarif_card_meta).text =
            listOf(time, TarifText.servings(this, r.servings)).filter { it.isNotBlank() }.joinToString(" · ")

        card.contentDescription = getString(
            if (r.favorite) R.string.tarif_main_card_desc_fav else R.string.tarif_main_card_desc,
            r.title, TarifText.meta(this, r),
        )
        card.tarifPressSpring(0.97f)
        card.setOnClickListener { startActivity(RecipeActivity.intent(this, r.id)) }
        card.setOnLongClickListener {
            showActions(r.id)
            true
        }
        return card
    }

    private fun recentCard(r: TarifRecipe, index: Int): View {
        val card = layoutInflater.inflate(R.layout.tarif_main_item_recent, recentRow, false)
        (card.layoutParams as? LinearLayout.LayoutParams)?.let { lp ->
            if (index > 0) lp.marginStart = tarifDp(10)
            card.layoutParams = lp
        }
        card.background = TarifGlass.card(this, RECENT_RADIUS)
        card.clipToOutline = true
        val imageBox = card.findViewById<View>(R.id.tarif_recent_image_box)
        imageBox.background = placeholderTile()
        roundTop(imageBox, RECENT_RADIUS)
        val emoji = card.findViewById<TextView>(R.id.tarif_recent_emoji)
        emoji.text = r.categoryEnum.emoji
        bindPhoto(card.findViewById(R.id.tarif_recent_image), emoji, r.photo, 320)
        card.findViewById<TextView>(R.id.tarif_recent_title).text = r.title
        card.contentDescription = getString(R.string.tarif_main_card_desc, r.title, TarifText.meta(this, r))
        card.tarifPressSpring(0.96f)
        card.setOnClickListener { startActivity(RecipeActivity.intent(this, r.id)) }
        card.setOnLongClickListener {
            showActions(r.id)
            true
        }
        return card
    }

    /** Shows the photo when there is one (decoded on a background thread), else the emoji tile. */
    private fun bindPhoto(image: ImageView, emoji: TextView, photo: String, maxPx: Int) {
        if (photo.isBlank()) {
            image.tag = null
            image.setImageDrawable(null)
            image.visibility = View.GONE
            emoji.visibility = View.VISIBLE
            return
        }
        val key = "$photo@$maxPx"
        image.tag = key
        val cached = thumbs.get(key)
        if (cached != null) {
            image.setImageBitmap(cached)
            image.visibility = View.VISIBLE
            emoji.visibility = View.GONE
            return
        }
        image.visibility = View.GONE
        emoji.visibility = View.VISIBLE
        val app = applicationContext
        try {
            loader.execute {
                val bmp = TarifPhotos.load(app, photo, maxPx)
                main.post {
                    if (destroyed || bmp == null) return@post
                    thumbs.put(key, bmp)
                    if (image.tag == key) {
                        image.setImageBitmap(bmp)
                        image.alpha = 0f
                        image.visibility = View.VISIBLE
                        image.animate().alpha(1f).setDuration(180L).withEndAction { emoji.visibility = View.GONE }.start()
                    }
                }
            }
        } catch (e: RejectedExecutionException) {
            // Screen is closing.
        }
    }

    private fun styleHeart(v: ImageView, on: Boolean) {
        v.setImageResource(if (on) R.drawable.tarif_ic_heart_fill else R.drawable.tarif_ic_heart)
        v.imageTintList = ColorStateList.valueOf(
            if (on) tarifColor(R.attr.tarif_accent, Color.RED) else tarifColor(R.attr.tarif_textPrimary, Color.BLACK)
        )
        v.contentDescription = getString(if (on) R.string.tarif_unfavorite else R.string.tarif_main_fav_add)
    }

    private fun toggleFavorite(id: String, heart: ImageView) {
        val r = TarifStore.get(this, id) ?: return
        val on = !r.favorite
        // With the favorites filter on, the card has to leave the grid, so let it rebuild.
        skipNextFullRender = filterKey != FILTER_FAV
        TarifStore.setFavorite(this, id, on)
        styleHeart(heart, on)
        heart.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        heart.animate().cancel()
        heart.scaleX = 0.6f
        heart.scaleY = 0.6f
        heart.animate().scaleX(1f).scaleY(1f).setDuration(460L).setInterpolator(OvershootInterpolator(4f)).start()
    }

    /* ---------------- Actions ---------------- */

    private fun showActions(id: String) {
        val r = TarifStore.get(this, id) ?: return
        val items = listOf(
            TarifAction(
                getString(if (r.favorite) R.string.tarif_unfavorite else R.string.tarif_main_fav_add),
                if (r.favorite) R.drawable.tarif_ic_heart_fill else R.drawable.tarif_ic_heart,
            ) { TarifStore.setFavorite(this, id, !r.favorite) },
            TarifAction(getString(R.string.tarif_edit), R.drawable.tarif_ic_pencil) {
                startActivity(EditRecipeActivity.intent(this, id))
            },
            TarifAction(getString(R.string.tarif_share), R.drawable.tarif_ic_share) { share(id) },
            TarifAction(getString(R.string.tarif_delete), R.drawable.tarif_ic_trash, true) { deleteWithUndo(id) },
        )
        showDialog(TarifDialogs.actions(this, r.title, items))
    }

    private fun showSortSheet() {
        val current = TarifPrefs.sort(this)
        fun item(sort: String, icon: Int): TarifAction = TarifAction(
            getString(sortLabelRes(sort)) + (if (sort == current) "  ✓" else ""),
            icon,
        ) {
            if (TarifPrefs.sort(this) != sort) {
                TarifPrefs.setSort(this, sort)
                renderList(TarifStore.all(this))
            }
        }
        showDialog(
            TarifDialogs.actions(
                this,
                getString(R.string.tarif_main_sort),
                listOf(
                    item(TarifPrefs.SORT_RECENT, R.drawable.tarif_ic_clock),
                    item(TarifPrefs.SORT_NAME, R.drawable.tarif_ic_list),
                    item(TarifPrefs.SORT_TIME, R.drawable.tarif_ic_timer),
                ),
            )
        )
    }

    private fun share(id: String) {
        val r = TarifStore.get(this, id) ?: return
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, r.title)
            putExtra(Intent.EXTRA_TEXT, TarifText.shareText(this@MainActivity, r))
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.tarif_share)))
        } catch (e: ActivityNotFoundException) {
            TarifDialogs.toast(this, getString(R.string.tarif_main_share_failed))
        }
    }

    /** Deletes at once; "Undo" puts the recipe (and a copy of its photo) back. */
    private fun deleteWithUndo(id: String) {
        val r = TarifStore.get(this, id) ?: return
        val app = applicationContext
        var backup: File? = null
        if (r.photo.isNotBlank() && TarifPhotos.exists(app, r.photo)) {
            backup = try {
                val tmp = File(cacheDir, UNDO_PREFIX + r.photo)
                TarifPhotos.file(app, r.photo).copyTo(tmp, overwrite = true)
                tmp
            } catch (e: Exception) {
                null
            }
        }
        TarifStore.delete(app, id)
        val saved = backup
        TarifDialogs.toast(this, getString(R.string.tarif_deleted), getString(R.string.tarif_undo)) {
            var photo = r.photo
            if (photo.isNotBlank()) {
                val ok = saved != null && try {
                    saved.copyTo(TarifPhotos.file(app, photo), overwrite = true)
                    true
                } catch (e: Exception) {
                    false
                }
                if (!ok) photo = ""
            }
            if (TarifStore.get(app, r.id) == null) TarifStore.save(app, r.copy(photo = photo))
            saved?.delete()
        }
    }

    /** Photo copies kept for "Undo" are only needed for a few seconds. */
    private fun cleanOldUndoFiles() {
        val dir = cacheDir
        try {
            loader.execute {
                val cutoff = System.currentTimeMillis() - 10 * 60 * 1000L
                dir.listFiles()?.forEach { f ->
                    if (f.name.startsWith(UNDO_PREFIX) && f.lastModified() < cutoff) f.delete()
                }
            }
        } catch (e: RejectedExecutionException) {
            // ignore
        }
    }

    private fun restoreSamples() {
        val n = TarifStore.restoreSamples(this)
        TarifDialogs.toast(
            this,
            if (n > 0) resources.getQuantityString(R.plurals.tarif_main_restored, n, n)
            else getString(R.string.tarif_main_restored_none),
        )
        render()
    }

    private companion object {
        const val K_FILTER = "filter"
        const val FILTER_ALL = "__all"
        const val FILTER_FAV = "__fav"
        const val CARD_RADIUS = 24f
        const val RECENT_RADIUS = 20f
        const val UNDO_PREFIX = "tarif_undo_"
    }
}
