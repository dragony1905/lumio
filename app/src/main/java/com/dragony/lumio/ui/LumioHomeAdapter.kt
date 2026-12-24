package com.dragony.lumio.ui

import android.annotation.SuppressLint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.dragony.lumio.LumioModule
import com.dragony.lumio.R

/**
 * The home list under the header: section captions, the "Recently opened" row, wide glass module
 * cards and a glass empty state. The activity builds the [Row]s for the selected tab (or the
 * search results) and hands them over with [submit].
 */
class LumioHomeAdapter(
    private val onOpen: (LumioModule) -> Unit,
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    sealed class Row {
        data class Section(val text: String) : Row()
        data class Recent(val modules: List<LumioModule>) : Row()
        data class Card(val module: LumioModule, val showCategory: Boolean) : Row()
        data class Empty(@DrawableRes val icon: Int, @StringRes val title: Int, @StringRes val text: Int) : Row()
    }

    private var rows: List<Row> = emptyList()

    @SuppressLint("NotifyDataSetChanged")
    fun submit(list: List<Row>) {
        rows = list
        notifyDataSetChanged()
    }

    override fun getItemCount(): Int = rows.size

    override fun getItemViewType(position: Int): Int = when (rows[position]) {
        is Row.Section -> TYPE_SECTION
        is Row.Recent -> TYPE_RECENT
        is Row.Card -> TYPE_CARD
        is Row.Empty -> TYPE_EMPTY
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val ctx = parent.context
        return when (viewType) {
            TYPE_SECTION -> SectionHolder(inflater.inflate(R.layout.lumio_item_section, parent, false))
            TYPE_RECENT -> RecentHolder(inflater.inflate(R.layout.lumio_item_recent_row, parent, false))
            TYPE_CARD -> {
                val view = inflater.inflate(R.layout.lumio_item_module_wide, parent, false)
                view.background = LumioGlass.card(ctx, 26f)
                view.pressSpring(0.97f)
                CardHolder(view).also { it.go.background = LumioGlass.circle(ctx) }
            }
            else -> {
                val view = inflater.inflate(R.layout.lumio_item_empty, parent, false)
                view.background = LumioGlass.card(ctx, 28f)
                EmptyHolder(view).also { it.circle.background = LumioGlass.circle(ctx) }
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = rows[position]) {
            is Row.Section -> (holder as SectionHolder).text.text = row.text
            is Row.Recent -> bindRecent(holder as RecentHolder, row)
            is Row.Card -> bindCard(holder as CardHolder, row)
            is Row.Empty -> bindEmpty(holder as EmptyHolder, row)
        }
    }

    private fun bindCard(h: CardHolder, row: Row.Card) {
        val m = row.module
        val ctx = h.itemView.context
        h.tile.background = LumioGlass.iconTile(ctx, m.gradientStart, m.gradientEnd, 18f)
        h.tile.elevation = ctx.dpf(4f)
        h.tile.coloredShadow(m.gradientEnd)
        h.icon.setImageResource(m.icon)
        h.caption.isVisible = row.showCategory
        if (row.showCategory) h.caption.setText(m.category.title)
        h.title.setText(m.title)
        h.subtitle.setText(m.subtitle)
        val prefix = if (row.showCategory) ctx.getString(m.category.title) + ", " else ""
        h.itemView.contentDescription = prefix + ctx.getString(m.title) + ". " + ctx.getString(m.subtitle)
        h.itemView.setOnClickListener { onOpen(m) }
    }

    private fun bindRecent(h: RecentHolder, row: Row.Recent) {
        val ctx = h.row.context
        val inflater = LayoutInflater.from(ctx)
        h.row.removeAllViews()
        for (i in 0 until RECENT_SLOTS) {
            val m = row.modules.getOrNull(i)
            if (m == null) {
                // An empty slot keeps the other tiles at a quarter of the width
                h.row.addView(
                    View(ctx),
                    LinearLayout.LayoutParams(0, 1, 1f).apply {
                        marginStart = ctx.dp(4)
                        marginEnd = ctx.dp(4)
                    },
                )
                continue
            }
            val tile = inflater.inflate(R.layout.lumio_item_recent_tile, h.row, false)
            tile.background = LumioGlass.card(ctx, 22f)
            tile.pressSpring(0.94f)
            val iconTile = tile.findViewById<FrameLayout>(R.id.lumio_recent_icon_tile)
            iconTile.background = LumioGlass.iconTile(ctx, m.gradientStart, m.gradientEnd, 14f)
            tile.findViewById<ImageView>(R.id.lumio_recent_icon).setImageResource(m.icon)
            tile.findViewById<TextView>(R.id.lumio_recent_title).setText(m.title)
            tile.contentDescription = ctx.getString(m.title)
            tile.setOnClickListener { onOpen(m) }
            h.row.addView(tile)
        }
    }

    private fun bindEmpty(h: EmptyHolder, row: Row.Empty) {
        h.icon.setImageResource(row.icon)
        h.title.setText(row.title)
        h.text.setText(row.text)
    }

    class SectionHolder(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.lumio_section_text)
    }

    class RecentHolder(view: View) : RecyclerView.ViewHolder(view) {
        val row: LinearLayout = view.findViewById(R.id.lumio_recent_row)
    }

    class CardHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tile: FrameLayout = view.findViewById(R.id.lumio_wide_icon_tile)
        val icon: ImageView = view.findViewById(R.id.lumio_wide_icon)
        val caption: TextView = view.findViewById(R.id.lumio_wide_caption)
        val title: TextView = view.findViewById(R.id.lumio_wide_title)
        val subtitle: TextView = view.findViewById(R.id.lumio_wide_subtitle)
        val go: FrameLayout = view.findViewById(R.id.lumio_wide_go)
    }

    class EmptyHolder(view: View) : RecyclerView.ViewHolder(view) {
        val circle: FrameLayout = view.findViewById(R.id.lumio_empty_icon_circle)
        val icon: ImageView = view.findViewById(R.id.lumio_empty_icon)
        val title: TextView = view.findViewById(R.id.lumio_empty_title)
        val text: TextView = view.findViewById(R.id.lumio_empty_text)
    }

    companion object {
        const val RECENT_SLOTS = 4
        private const val TYPE_SECTION = 0
        private const val TYPE_RECENT = 1
        private const val TYPE_CARD = 2
        private const val TYPE_EMPTY = 3
    }
}

/** Colored shadow under an icon tile on Android 9+. */
private fun View.coloredShadow(color: Int) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        outlineSpotShadowColor = color
        outlineAmbientShadowColor = color
    }
}
