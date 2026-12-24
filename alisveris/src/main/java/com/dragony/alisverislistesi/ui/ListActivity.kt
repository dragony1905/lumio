package com.dragony.alisverislistesi.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Paint
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dragony.alisverislistesi.Categories
import com.dragony.alisverislistesi.Palette
import com.dragony.alisverislistesi.R
import com.dragony.alisverislistesi.ShareText
import com.dragony.alisverislistesi.data.Item
import com.dragony.alisverislistesi.data.ItemParser
import com.dragony.alisverislistesi.data.Settings
import com.dragony.alisverislistesi.data.ShopList
import com.dragony.alisverislistesi.data.Store
import com.dragony.alisverislistesi.ui.widget.CheckCircle
import com.dragony.alisverislistesi.ui.widget.haptic
import com.dragony.alisverislistesi.ui.widget.pressable
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.snackbar.Snackbar

/** Tek bir alışveriş listesi: reyonlara göre gruplu ürünler, hızlı ekleme, öneriler. */
class ListActivity : BaseActivity() {

    companion object {
        const val EXTRA_ID = "list_id"
        private const val POS_SINGLE = 0
        private const val POS_TOP = 1
        private const val POS_MID = 2
        private const val POS_BOTTOM = 3
    }

    private sealed class Row(val key: String) {
        class Section(val cat: String, val count: Int) : Row("s:$cat")
        class Bought(val count: Int) : Row("b")
        class Product(val item: Item, val pos: Int, val showDot: Boolean) : Row("p:${item.id}")
    }

    private lateinit var list: ShopList
    private lateinit var toolbar: MaterialToolbar
    private lateinit var recycler: RecyclerView
    private lateinit var input: EditText
    private lateinit var catButton: FrameLayout
    private lateinit var catIcon: ImageView
    private lateinit var suggestRow: LinearLayout
    private lateinit var suggestScroll: View
    private lateinit var bottomArea: View
    private lateinit var empty: View
    private val adapter = RowsAdapter()
    private val handler = Handler(Looper.getMainLooper())

    /** Kullanıcının elle seçtiği reyon; ürün eklenince sıfırlanır. */
    private var manualCat: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val l = Store.list(this, id)
        if (l == null) { finish(); return }
        list = l
        setContentView(R.layout.alis_activity_list)

        toolbar = findViewById(R.id.toolbar)
        toolbar.setNavigationOnClickListener { finish() }
        toolbar.inflateMenu(R.menu.alis_list)
        toolbar.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_share -> { share(); true }
                R.id.action_more -> { moreOptions(); true }
                else -> false
            }
        }

        recycler = findViewById(R.id.recycler)
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter
        recycler.itemAnimator?.changeDuration = 120
        empty = findViewById(R.id.empty)
        bottomArea = findViewById(R.id.bottom_area)
        suggestRow = findViewById(R.id.suggest_row)
        suggestScroll = findViewById(R.id.suggest_scroll)
        input = findViewById(R.id.add_input)
        catButton = findViewById(R.id.add_cat)
        catIcon = findViewById(R.id.add_cat_icon)

        val send = findViewById<View>(R.id.add_send)
        send.pressable(0.88f)
        send.setOnClickListener { addFromInput() }
        input.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_DONE ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) { addFromInput(); true } else false
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { updateCatPreview() }
        })
        catButton.pressable(0.88f)
        catButton.setOnClickListener { pickCategoryForInput() }
        updateCatPreview()

        // Sola kaydırınca sil
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int =
                if (vh is ProductVH) super.getSwipeDirs(rv, vh) else 0
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder) = false
            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {
                val row = adapter.currentList.getOrNull(vh.bindingAdapterPosition) as? Row.Product ?: return
                deleteItem(row.item.id)
            }
        }).attachToRecyclerView(recycler)

        if (Settings.keepScreenOn(this)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        if (!::list.isInitialized) return
        Store.list(this, list.id)?.let { list = it } ?: run { finish(); return }
        render()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun save() = Store.save(this, list)

    // ---------- Çizim ----------

    private fun render() {
        toolbar.title = list.name
        toolbar.subtitle = when {
            list.total == 0 -> getString(R.string.alis_list_empty_sub)
            list.left == 0 -> getString(R.string.alis_list_done_sub)
            else -> getString(R.string.alis_progress_n, list.done, list.total)
        }
        adapter.submitList(buildRows())
        val isEmpty = list.items.isEmpty()
        empty.visibility = if (isEmpty) View.VISIBLE else View.GONE
        if (isEmpty) {
            findViewById<TextView>(R.id.empty_title).setText(R.string.alis_empty_title)
            findViewById<TextView>(R.id.empty_body).setText(R.string.alis_empty_body)
            findViewById<View>(R.id.empty_tile).backgroundTintList = ColorStateList.valueOf(Palette.of(list.color))
        }
        renderSuggestions()
    }

    private fun buildRows(): List<Row> {
        val rows = mutableListOf<Row>()
        val group = Settings.groupByCategory(this)
        val bottom = Settings.boughtToBottom(this)
        val active = if (bottom) list.items.filter { !it.checked } else list.items
        val bought = if (bottom) list.items.filter { it.checked }.sortedByDescending { it.checkedAt } else emptyList()

        fun addGroup(items: List<Item>, showDot: Boolean) {
            items.forEachIndexed { i, it ->
                val pos = when {
                    items.size == 1 -> POS_SINGLE
                    i == 0 -> POS_TOP
                    i == items.lastIndex -> POS_BOTTOM
                    else -> POS_MID
                }
                rows += Row.Product(it.copy(), pos, showDot)
            }
        }

        if (group) {
            active.groupBy { it.category }
                .toSortedMap(compareBy { Categories.rank(it) })
                .forEach { (cat, its) ->
                    rows += Row.Section(cat, its.count { !it.checked })
                    addGroup(its.sortedWith(compareBy<Item> { if (bottom) 0 else if (it.checked) 1 else 0 }.thenBy { it.addedAt }), false)
                }
        } else if (active.isNotEmpty()) {
            addGroup(active.sortedBy { it.addedAt }, true)
        }
        if (bought.isNotEmpty()) {
            rows += Row.Bought(bought.size)
            addGroup(bought, true)
        }
        return rows
    }

    // ---------- Ekleme ----------

    private fun guessCategory(name: String): String =
        Store.knownCategory(this, name)
            ?: if (Settings.autoCategory(this)) ItemParser.guessCategory(name) else "other"

    private fun updateCatPreview() {
        val text = input.text?.toString().orEmpty()
        val cat = manualCat ?: if (text.isBlank()) null else guessCategory(ItemParser.parse(text).name)
        val key = cat ?: "other"
        catIcon.setImageResource(Categories.icon(key))
        catButton.backgroundTintList = ColorStateList.valueOf(
            if (cat == null) 0xFF8E8E93.toInt() else Categories.color(key)
        )
        catButton.contentDescription = getString(R.string.alis_pick_category) + ": " + getString(Categories.label(key))
    }

    private fun pickCategoryForInput() {
        val current = manualCat ?: guessCategory(ItemParser.parse(input.text.toString()).name)
        Sheets.open(this, getString(R.string.alis_field_category)) { dialog, body ->
            val scroll = android.widget.HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            scroll.addView(row)
            body.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = Sheets.dp(this@ListActivity, 14)
            })
            Sheets.categoryChips(this, row, current) { key ->
                manualCat = key
                updateCatPreview()
                handler.postDelayed({ dialog.dismiss() }, 150)
            }
        }
    }

    private fun addFromInput() {
        val text = input.text?.toString().orEmpty().trim()
        if (text.isEmpty()) return
        val p = ItemParser.parse(text)
        addItem(p.name, p.qty, manualCat)
        input.setText("")
        manualCat = null
        updateCatPreview()
    }

    /** Yeni ürün ekler; aynı ürün varsa çoğaltmaz, günceller. */
    private fun addItem(name: String, qty: String, category: String?, note: String = "", checked: Boolean = false, quiet: Boolean = false): Boolean {
        val clean = name.trim().take(80)
        if (clean.isEmpty()) return false
        val key = ItemParser.normalize(clean)
        val existing = list.items.firstOrNull { ItemParser.normalize(it.name) == key }
        val cat = category ?: guessCategory(clean)
        if (existing != null) {
            when {
                existing.checked && !checked -> {
                    existing.checked = false
                    existing.checkedAt = 0L
                    if (qty.isNotBlank()) existing.qty = qty
                    if (!quiet) toast(getString(R.string.alis_toast_restored, existing.name))
                }
                qty.isNotBlank() && qty != existing.qty -> {
                    existing.qty = qty
                    if (!quiet) toast(getString(R.string.alis_toast_updated, existing.name))
                }
                else -> {
                    if (!quiet) toast(getString(R.string.alis_toast_exists, existing.name))
                    return false
                }
            }
            if (category != null) existing.category = category
        } else {
            list.items += Item(
                id = Store.newId(this), name = clean, qty = qty.take(40), category = cat,
                note = note, checked = checked,
                checkedAt = if (checked) System.currentTimeMillis() else 0L,
            )
        }
        Store.recordUse(this, clean, existing?.category ?: cat)
        if (!quiet) {
            save()
            render()
            scrollToItem(key)
        }
        return true
    }

    private fun scrollToItem(normalized: String) {
        recycler.post {
            val i = adapter.currentList.indexOfFirst { it is Row.Product && ItemParser.normalize(it.item.name) == normalized }
            if (i >= 0) recycler.smoothScrollToPosition(i)
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    // ---------- Öneriler ----------

    private fun renderSuggestions() {
        suggestRow.removeAllViews()
        if (!Settings.showSuggestions(this)) { suggestScroll.visibility = View.GONE; return }
        val inList = list.items.filter { !it.checked }.map { ItemParser.normalize(it.name) }.toSet()
        val sugg = Store.suggestions(this, inList)
        suggestScroll.visibility = if (sugg.isEmpty()) View.GONE else View.VISIBLE
        sugg.forEach { f ->
            val chip = LayoutInflater.from(this).inflate(R.layout.alis_chip_suggest, suggestRow, false)
            chip.findViewById<View>(R.id.tile).backgroundTintList = ColorStateList.valueOf(Categories.color(f.category))
            chip.findViewById<ImageView>(R.id.icon).setImageResource(Categories.icon(f.category))
            chip.findViewById<TextView>(R.id.label).text = f.name
            chip.contentDescription = getString(R.string.alis_cd_add_suggestion, f.name)
            chip.pressable()
            chip.setOnClickListener {
                chip.haptic()
                addItem(f.name, "", f.category)
            }
            chip.setOnLongClickListener {
                it.haptic()
                Sheets.options(this, f.name, listOf(
                    Sheets.Option(R.drawable.alis_ic_trash, getString(R.string.alis_forget_suggestion), 0xFFFF3B30.toInt(), destructive = true) {
                        Store.forgetFrequent(this, f.key); renderSuggestions()
                    }
                ))
                true
            }
            suggestRow.addView(chip)
        }
    }

    // ---------- Ürün işlemleri ----------

    private fun toggle(itemId: Long) {
        val it = list.items.firstOrNull { it.id == itemId } ?: return
        it.checked = !it.checked
        it.checkedAt = if (it.checked) System.currentTimeMillis() else 0L
        save()
        // Tik animasyonu görünsün diye satır biraz sonra yer değiştirir
        handler.removeCallbacksAndMessages("render")
        handler.postAtTime({ render() }, "render", android.os.SystemClock.uptimeMillis() + 350)
        if (list.total > 0 && list.left == 0 && it.checked) {
            recycler.performHapticFeedback(android.view.HapticFeedbackConstants.CONFIRM)
            Snackbar.make(recycler, R.string.alis_all_done_toast, Snackbar.LENGTH_SHORT).setAnchorView(bottomArea).show()
        }
    }

    private fun deleteItem(itemId: Long) {
        val index = list.items.indexOfFirst { it.id == itemId }
        if (index < 0) return
        val removed = list.items.removeAt(index)
        save()
        render()
        Snackbar.make(recycler, getString(R.string.alis_toast_deleted, removed.name), Snackbar.LENGTH_LONG)
            .setAnchorView(bottomArea)
            .setAction(R.string.alis_undo) {
                list.items.add(index.coerceAtMost(list.items.size), removed)
                save(); render()
            }.show()
    }

    private fun editItem(itemId: Long) {
        val item = list.items.firstOrNull { it.id == itemId } ?: return
        var cat = item.category
        Sheets.open(this, getString(R.string.alis_edit_item)) { dialog, body ->
            val v = LayoutInflater.from(this).inflate(R.layout.alis_sheet_item, body, false)
            body.addView(v)
            val name = v.findViewById<EditText>(R.id.f_name)
            val qty = v.findViewById<EditText>(R.id.f_qty)
            val note = v.findViewById<EditText>(R.id.f_note)
            name.setText(item.name)
            qty.setText(item.qty)
            note.setText(item.note)
            Sheets.categoryChips(this, v.findViewById(R.id.f_cats), cat) { cat = it }
            val del = v.findViewById<MaterialButton>(R.id.b_delete)
            val ok = v.findViewById<MaterialButton>(R.id.b_save)
            Sheets.primaryPill(this, del)
            Sheets.primaryPill(this, ok)
            del.setOnClickListener { dialog.dismiss(); deleteItem(item.id) }
            ok.setOnClickListener {
                val n = name.text.toString().trim()
                if (n.isEmpty()) { name.error = getString(R.string.alis_error_name); return@setOnClickListener }
                val target = list.items.firstOrNull { it.id == item.id } ?: run { dialog.dismiss(); return@setOnClickListener }
                if (target.category != cat) Store.rememberCategory(this, n, cat)
                target.name = n.take(80)
                target.qty = qty.text.toString().trim().take(40)
                target.note = note.text.toString().trim().take(120)
                target.category = cat
                save(); render()
                dialog.dismiss()
            }
        }
    }

    // ---------- Menü ----------

    private fun share() {
        val anyChecked = list.items.any { it.checked }
        if (!anyChecked) { sendShare(false); return }
        Sheets.options(this, getString(R.string.alis_share), listOf(
            Sheets.Option(R.drawable.alis_ic_list, getString(R.string.alis_share_remaining), primary()) { sendShare(true) },
            Sheets.Option(R.drawable.alis_ic_check, getString(R.string.alis_share_all), 0xFF34C759.toInt()) { sendShare(false) },
        ))
    }

    private fun sendShare(onlyRemaining: Boolean) {
        val text = ShareText.build(this, list, onlyRemaining, Settings.groupByCategory(this))
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, list.name)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, getString(R.string.alis_share)))
    }

    private fun primary() = MaterialColors.getColor(recycler, com.google.android.material.R.attr.colorPrimary)

    private fun moreOptions() {
        val opts = mutableListOf(
            Sheets.Option(R.drawable.alis_ic_import, getString(R.string.alis_import_text), primary()) { importSheet() },
        )
        if (list.items.any { it.checked }) {
            opts += Sheets.Option(R.drawable.alis_ic_uncheck, getString(R.string.alis_uncheck_all), 0xFF5856D6.toInt()) {
                list.items.forEach { it.checked = false; it.checkedAt = 0L }; save(); render()
            }
            opts += Sheets.Option(R.drawable.alis_ic_clear, getString(R.string.alis_clear_bought), 0xFFFF9500.toInt()) { clearBought() }
        }
        opts += Sheets.Option(R.drawable.alis_ic_edit, getString(R.string.alis_rename), 0xFF8E8E93.toInt()) {
            Sheets.textInput(this, getString(R.string.alis_rename), getString(R.string.alis_list_name_hint), list.name, getString(R.string.alis_save)) { t ->
                val n = t.trim()
                if (n.isEmpty()) return@textInput false
                list.name = n; save(); render(); true
            }
        }
        opts += Sheets.Option(R.drawable.alis_ic_trash, getString(R.string.alis_delete_list), 0xFFFF3B30.toInt(), destructive = true) {
            val snapshot = list
            val index = Store.delete(this, list.id)
            Toast.makeText(this, getString(R.string.alis_list_deleted, snapshot.name), Toast.LENGTH_SHORT).show()
            if (index >= 0) finish()
        }
        Sheets.options(this, list.name, opts)
    }

    private fun clearBought() {
        val before = list.items.toList()
        list.items.removeAll { it.checked }
        save(); render()
        Snackbar.make(recycler, R.string.alis_toast_cleared, Snackbar.LENGTH_LONG)
            .setAnchorView(bottomArea)
            .setAction(R.string.alis_undo) {
                list.items.clear(); list.items.addAll(before); save(); render()
            }.show()
    }

    private fun importSheet() {
        val clip = (getSystemService(CLIPBOARD_SERVICE) as? android.content.ClipboardManager)
            ?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(this)?.toString().orEmpty()
        Sheets.textInput(
            this, getString(R.string.alis_import_text), getString(R.string.alis_import_hint),
            initial = if (clip.lines().count { it.isNotBlank() } >= 2) clip.take(4000) else "",
            button = getString(R.string.alis_import_button), multiLine = true,
            extra = { body ->
                body.addView(TextView(this).apply {
                    setText(R.string.alis_import_help)
                    setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
                    setTextColor(MaterialColors.getColor(body, com.google.android.material.R.attr.colorOnSurfaceVariant))
                    setPadding(Sheets.dp(this@ListActivity, 4), Sheets.dp(this@ListActivity, 10), 0, 0)
                })
            },
        ) { text ->
            val parsed = ShareText.parse(this, text)
            if (parsed.isEmpty()) { toast(getString(R.string.alis_import_none)); return@textInput false }
            var added = 0
            parsed.forEach { p -> if (addItem(p.name, p.qty, p.category, p.note, p.checked, quiet = true)) added++ }
            save(); render()
            toast(resources.getQuantityString(R.plurals.alis_imported_n, added, added))
            true
        }
    }

    // ---------- Adapter ----------

    private inner class RowsAdapter : ListAdapter<Row, RecyclerView.ViewHolder>(object : DiffUtil.ItemCallback<Row>() {
        override fun areItemsTheSame(a: Row, b: Row) = a.key == b.key
        override fun areContentsTheSame(a: Row, b: Row): Boolean = when {
            a is Row.Product && b is Row.Product -> a.item == b.item && a.pos == b.pos && a.showDot == b.showDot
            a is Row.Section && b is Row.Section -> a.cat == b.cat && a.count == b.count
            a is Row.Bought && b is Row.Bought -> a.count == b.count
            else -> false
        }
    }) {
        override fun getItemViewType(position: Int) = when (getItem(position)) {
            is Row.Section -> 0
            is Row.Bought -> 1
            is Row.Product -> 2
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inf = LayoutInflater.from(parent.context)
            return if (viewType == 2) ProductVH(inf.inflate(R.layout.alis_item_product, parent, false))
            else SectionVH(inf.inflate(R.layout.alis_item_section, parent, false))
        }

        override fun onBindViewHolder(h: RecyclerView.ViewHolder, position: Int) {
            when (val r = getItem(position)) {
                is Row.Section -> (h as SectionVH).bindSection(r)
                is Row.Bought -> (h as SectionVH).bindBought(r)
                is Row.Product -> (h as ProductVH).bind(r)
            }
        }
    }

    private inner class SectionVH(v: View) : RecyclerView.ViewHolder(v) {
        val tile: FrameLayout = v.findViewById(R.id.tile)
        val icon: ImageView = v.findViewById(R.id.icon)
        val title: TextView = v.findViewById(R.id.title)
        val action: TextView = v.findViewById(R.id.action)

        fun bindSection(r: Row.Section) {
            tile.visibility = View.VISIBLE
            tile.backgroundTintList = ColorStateList.valueOf(Categories.color(r.cat))
            icon.setImageResource(Categories.icon(r.cat))
            title.text = getString(Categories.label(r.cat))
            action.visibility = View.GONE
        }

        fun bindBought(r: Row.Bought) {
            tile.visibility = View.VISIBLE
            tile.backgroundTintList = ColorStateList.valueOf(0xFF34C759.toInt())
            icon.setImageResource(R.drawable.alis_ic_check)
            title.text = getString(R.string.alis_bought_n, r.count)
            action.visibility = View.VISIBLE
            action.setText(R.string.alis_clear_short)
            action.pressable()
            action.setOnClickListener { clearBought() }
        }
    }

    private inner class ProductVH(v: View) : RecyclerView.ViewHolder(v) {
        val group: View = v.findViewById(R.id.group)
        val divider: View = v.findViewById(R.id.divider)
        val row: View = v.findViewById(R.id.row)
        val check: CheckCircle = v.findViewById(R.id.check)
        val name: TextView = v.findViewById(R.id.name)
        val note: TextView = v.findViewById(R.id.note)
        val qty: TextView = v.findViewById(R.id.qty)
        val dot: View = v.findViewById(R.id.cat_dot)

        init { group.clipToOutline = true }

        fun bind(r: Row.Product) {
            val it = r.item
            group.setBackgroundResource(
                when (r.pos) {
                    POS_TOP -> R.drawable.alis_bg_group_top
                    POS_MID -> R.drawable.alis_bg_group_mid
                    POS_BOTTOM -> R.drawable.alis_bg_group_bottom
                    else -> R.drawable.alis_bg_group_single
                }
            )
            divider.visibility = if (r.pos == POS_MID || r.pos == POS_BOTTOM) View.VISIBLE else View.GONE
            val color = Categories.color(it.category)
            check.color = color
            check.setChecked(it.checked, false)
            name.text = it.name
            name.paintFlags = if (it.checked) name.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            else name.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            val alpha = if (it.checked) 0.5f else 1f
            name.alpha = alpha; qty.alpha = alpha; note.alpha = alpha
            qty.visibility = if (it.qty.isBlank()) View.GONE else View.VISIBLE
            qty.text = it.qty
            note.visibility = if (it.note.isBlank()) View.GONE else View.VISIBLE
            note.text = it.note
            dot.visibility = if (r.showDot) View.VISIBLE else View.GONE
            dot.backgroundTintList = ColorStateList.valueOf(color)
            row.contentDescription = getString(
                if (it.checked) R.string.alis_cd_item_checked else R.string.alis_cd_item_unchecked,
                listOf(it.name, it.qty).filter { s -> s.isNotBlank() }.joinToString(", ")
            )
            row.setOnClickListener { _ ->
                row.haptic()
                check.setChecked(!check.isChecked, true)
                toggle(it.id)
            }
            row.setOnLongClickListener { _ -> row.haptic(); editItem(it.id); true }
        }
    }
}
