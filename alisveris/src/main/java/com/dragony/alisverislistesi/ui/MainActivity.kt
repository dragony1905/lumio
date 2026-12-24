package com.dragony.alisverislistesi.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.alisverislistesi.Palette
import com.dragony.alisverislistesi.R
import com.dragony.alisverislistesi.data.Settings
import com.dragony.alisverislistesi.data.ShopList
import com.dragony.alisverislistesi.data.Store
import com.dragony.alisverislistesi.ui.widget.GlassFab
import com.dragony.alisverislistesi.ui.widget.ProgressRing
import com.dragony.alisverislistesi.ui.widget.haptic
import com.dragony.alisverislistesi.ui.widget.pressable
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.snackbar.Snackbar

/** Listelerim: tüm alışveriş listeleri. */
class MainActivity : BaseActivity() {

    private lateinit var recycler: RecyclerView
    private lateinit var empty: View
    private lateinit var summary: TextView
    private val adapter = ListsAdapter()
    private var lists: MutableList<ShopList> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.alis_activity_main)
        seedIfNeeded()

        val toolbar = findViewById<MaterialToolbar>(R.id.toolbar)
        toolbar.inflateMenu(R.menu.alis_main)
        toolbar.setOnMenuItemClickListener {
            if (it.itemId == R.id.action_settings) {
                startActivity(Intent(this, SettingsActivity::class.java)); true
            } else false
        }
        summary = findViewById(R.id.summary)
        empty = findViewById(R.id.empty)
        recycler = findViewById(R.id.recycler)
        recycler.layoutManager = LinearLayoutManager(this)
        recycler.adapter = adapter
        findViewById<GlassFab>(R.id.fab_add).setOnClickListener { newListSheet() }

        // Basılı tutup sürükleyerek sıralama
        ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0) {
            override fun isLongPressDragEnabled() = false
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, target: RecyclerView.ViewHolder): Boolean {
                val from = vh.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from < 0 || to < 0) return false
                lists.add(to, lists.removeAt(from))
                adapter.notifyItemMoved(from, to)
                Store.move(this@MainActivity, from, to)
                return true
            }
            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) = Unit
        }).also { touch = it }.attachToRecyclerView(recycler)
    }

    private var touch: ItemTouchHelper? = null

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun seedIfNeeded() {
        if (Settings.seeded(this)) return
        if (Store.lists(this).isEmpty()) {
            Store.createList(this, getString(R.string.alis_default_list_market), 0)
        }
        Settings.setSeeded(this)
    }

    private fun refresh() {
        lists = Store.lists(this)
        adapter.notifyDataSetChanged()
        empty.visibility = if (lists.isEmpty()) View.VISIBLE else View.GONE
        val left = lists.sumOf { it.left }
        summary.text = when {
            lists.isEmpty() -> ""
            left == 0 -> getString(R.string.alis_summary_all_done)
            else -> resources.getQuantityString(R.plurals.alis_summary_left, left, left)
        }
        summary.visibility = if (summary.text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    private fun open(list: ShopList) {
        startActivity(Intent(this, ListActivity::class.java).putExtra(ListActivity.EXTRA_ID, list.id))
    }

    // ---------- Yeni liste ----------

    private fun newListSheet() {
        var color = lists.size % Palette.colors.size
        Sheets.textInput(
            this,
            title = getString(R.string.alis_new_list),
            hint = getString(R.string.alis_list_name_hint),
            initial = "",
            button = getString(R.string.alis_create),
            extra = { body ->
                body.addView(templateRow(body) { name ->
                    (body.getChildAt(0) as? android.widget.EditText)?.let { f -> f.setText(name); f.setSelection(name.length) }
                })
                val dots = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
                lp.topMargin = Sheets.dp(this, 14)
                body.addView(dots, lp)
                fun build() {
                    dots.removeAllViews()
                    Palette.colors.forEachIndexed { i, c -> dots.addView(colorDot(c, i == color) { color = i; build() }) }
                }
                build()
            },
        ) { text ->
            val name = text.trim()
            if (name.isEmpty()) return@textInput false
            val l = Store.createList(this, name, color)
            refresh()
            open(l)
            true
        }
    }

    private fun templateRow(parent: ViewGroup, onPick: (String) -> Unit): View {
        val scroll = android.widget.HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        scroll.addView(row)
        listOf(
            R.string.alis_tpl_market, R.string.alis_tpl_bazaar, R.string.alis_tpl_weekly,
            R.string.alis_tpl_pharmacy, R.string.alis_tpl_stationery, R.string.alis_tpl_party,
        ).forEach { res ->
            val chip = LayoutInflater.from(this).inflate(R.layout.alis_chip_suggest, row, false)
            chip.findViewById<View>(R.id.tile).visibility = View.GONE
            chip.setPadding(Sheets.dp(this, 14), 0, Sheets.dp(this, 14), 0)
            val label = chip.findViewById<TextView>(R.id.label)
            label.setText(res)
            (label.layoutParams as LinearLayout.LayoutParams).marginStart = 0
            chip.pressable()
            chip.setOnClickListener { onPick(getString(res)) }
            row.addView(chip)
        }
        scroll.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Sheets.dp(this@MainActivity, 12)
        }
        return scroll
    }

    private fun colorDot(c: Int, selected: Boolean, onClick: () -> Unit): View {
        val v = View(this)
        val fill = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(c) }
        val d = Sheets.dp(this, 1)
        v.background = if (selected) {
            val ring = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(0); setStroke(d * 2, c) }
            LayerDrawable(arrayOf(ring, fill)).apply { setLayerInset(1, d * 6, d * 6, d * 6, d * 6) }
        } else LayerDrawable(arrayOf(fill)).apply { setLayerInset(0, d * 5, d * 5, d * 5, d * 5) }
        v.layoutParams = LinearLayout.LayoutParams(0, Sheets.dp(this, 42), 1f)
        v.contentDescription = getString(R.string.alis_color_n, Palette.colors.indexOf(c) + 1)
        v.pressable(0.85f)
        v.setOnClickListener { onClick() }
        return v
    }

    // ---------- Liste seçenekleri ----------

    private fun listOptions(list: ShopList) {
        val primary = com.google.android.material.color.MaterialColors.getColor(recycler, com.google.android.material.R.attr.colorPrimary)
        Sheets.options(this, list.name, listOf(
            Sheets.Option(R.drawable.alis_ic_edit, getString(R.string.alis_rename), primary) { renameSheet(list) },
            Sheets.Option(R.drawable.alis_ic_copy, getString(R.string.alis_duplicate), 0xFF5856D6.toInt()) {
                Store.duplicate(this, list.id, getString(R.string.alis_copy_name, list.name)); refresh()
            },
            Sheets.Option(R.drawable.alis_ic_sliders, getString(R.string.alis_reorder), 0xFF8E8E93.toInt()) {
                Snackbar.make(recycler, R.string.alis_reorder_hint, Snackbar.LENGTH_LONG).show()
                reorderMode = true
                adapter.notifyDataSetChanged()
            },
            Sheets.Option(R.drawable.alis_ic_trash, getString(R.string.alis_delete_list), 0xFFFF3B30.toInt(), destructive = true) {
                deleteList(list)
            },
        ))
    }

    private var reorderMode = false

    private fun renameSheet(list: ShopList) {
        Sheets.textInput(this, getString(R.string.alis_rename), getString(R.string.alis_list_name_hint), list.name, getString(R.string.alis_save)) { t ->
            val name = t.trim()
            if (name.isEmpty()) return@textInput false
            Store.list(this, list.id)?.let { it.name = name; Store.save(this, it) }
            refresh()
            true
        }
    }

    private fun deleteList(list: ShopList) {
        val index = Store.delete(this, list.id)
        refresh()
        Snackbar.make(recycler, getString(R.string.alis_list_deleted, list.name), Snackbar.LENGTH_LONG)
            .setAction(R.string.alis_undo) { Store.insertAt(this, index, list); refresh() }
            .show()
    }

    // ---------- Adapter ----------

    private inner class ListsAdapter : RecyclerView.Adapter<VH>() {
        override fun getItemCount() = lists.size
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            VH(LayoutInflater.from(parent.context).inflate(R.layout.alis_item_list_card, parent, false))

        override fun onBindViewHolder(h: VH, position: Int) {
            val l = lists[position]
            val color = Palette.of(l.color)
            h.name.text = l.name
            h.tile.backgroundTintList = ColorStateList.valueOf(color)
            h.subtitle.text = when {
                reorderMode -> getString(R.string.alis_reorder_hint_short)
                l.total == 0 -> getString(R.string.alis_list_empty_sub)
                l.left == 0 -> getString(R.string.alis_list_done_sub)
                else -> resources.getQuantityString(R.plurals.alis_items_left, l.left, l.left)
            }
            h.count.text = if (l.total == 0) "0" else "${l.done}/${l.total}"
            h.ring.color = color
            h.ring.setProgress(if (l.total == 0) 0f else l.done.toFloat() / l.total)
            h.itemView.contentDescription = l.name + ", " + h.subtitle.text
            h.itemView.setOnClickListener {
                if (reorderMode) { reorderMode = false; notifyDataSetChanged(); return@setOnClickListener }
                open(l)
            }
            h.itemView.setOnLongClickListener {
                it.haptic()
                if (reorderMode) touch?.startDrag(h) else listOptions(l)
                true
            }
        }
    }

    private class VH(v: View) : RecyclerView.ViewHolder(v) {
        val name: TextView = v.findViewById(R.id.name)
        val subtitle: TextView = v.findViewById(R.id.subtitle)
        val count: TextView = v.findViewById(R.id.count)
        val ring: ProgressRing = v.findViewById(R.id.ring)
        val tile: FrameLayout = v.findViewById(R.id.tile)
        init { v.pressable(0.97f) }
    }
}
