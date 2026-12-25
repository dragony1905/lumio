package com.dragony.birimcevirici.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.text.format.DateUtils
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import androidx.fragment.app.Fragment
import com.dragony.birimcevirici.Num
import com.dragony.birimcevirici.R
import com.dragony.birimcevirici.data.Currencies
import com.dragony.birimcevirici.data.Rates
import com.dragony.birimcevirici.data.Saved
import com.dragony.birimcevirici.data.Units
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/** Yıldızlanan çiftler (anlık değerleriyle) ve son çeviriler. */
class FavoritesFragment : Fragment(R.layout.birim_fragment_favorites), Refreshable {

    private lateinit var favs: LinearLayout
    private lateinit var recent: LinearLayout
    private lateinit var clear: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        favs = view.findViewById(R.id.fv_favs)
        recent = view.findViewById(R.id.fv_recent)
        clear = view.findViewById(R.id.fv_clear)
        padForBottomNav(view.findViewById<NestedScrollView>(R.id.fv_scroll))
        clear.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.birim_fv_clear_title)
                .setMessage(R.string.birim_fv_clear_message)
                .setNegativeButton(R.string.birim_b_cancel, null)
                .setPositiveButton(R.string.birim_app_clear) { _, _ ->
                    Saved.clearHistory(requireContext())
                    refresh()
                }
                .show()
        }
        clear.pressable(0.94f)
        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun refresh() {
        if (!isAdded || view == null) return
        renderFavs()
        renderRecent()
    }

    private fun titleOf(p: Saved.Pair): String {
        val ctx = requireContext()
        return if (p.kind == Saved.KIND_UNIT) {
            val c = Units.category(p.cat)
            val f = c?.unit(p.from)?.name?.get(ctx) ?: p.from
            val t = c?.unit(p.to)?.name?.get(ctx) ?: p.to
            "$f → $t"
        } else {
            "${Currencies.info(p.from)?.flag ?: ""} ${p.from} → ${Currencies.info(p.to)?.flag ?: ""} ${p.to}".trim()
        }
    }

    private fun symbols(p: Saved.Pair): kotlin.Pair<String, String> {
        if (p.kind != Saved.KIND_UNIT) return p.from to p.to
        val c = Units.category(p.cat)
        return (c?.unit(p.from)?.symbol ?: p.from) to (c?.unit(p.to)?.symbol ?: p.to)
    }

    /** "1 cm = 0,3937 in" ya da "1 USD = 34,12 TRY" */
    private fun preview(p: Saved.Pair): String {
        val ctx = requireContext()
        val (fs, ts) = symbols(p)
        val one = if (p.kind == Saved.KIND_UNIT) Units.convert(p.cat, p.from, p.to, 1.0)
        else Rates.current(ctx).convert(1.0, p.from, p.to)
        return if (one == null) "1 $fs = —" else "1 $fs = ${Num.format(ctx, one)} $ts"
    }

    private fun lead(p: Saved.Pair): View {
        val ctx = requireContext()
        return if (p.kind == Saved.KIND_UNIT) {
            val c = Units.category(p.cat) ?: Units.LENGTH
            ViewKit.iconTile(ctx, c.icon, c.color)
        } else {
            ViewKit.iconTile(ctx, R.drawable.birim_ic_nav_currency, 0xFF30B158.toInt())
        }
    }

    private fun open(p: Saved.Pair, value: Double?) {
        val act = activity as? MainActivity ?: return
        act.openPair(p, value)
    }

    private fun renderFavs() {
        val ctx = requireContext()
        favs.removeAllViews()
        val list = Saved.favorites(ctx)
        if (list.isEmpty()) {
            favs.addView(empty(getString(R.string.birim_fv_no_favorites)))
            return
        }
        list.forEach { p ->
            val row = ViewKit.row(ctx, lead(p), titleOf(p), preview(p), null)
            val remove = ImageView(ctx).apply {
                setImageResource(R.drawable.birim_ic_star_filled)
                imageTintList = ColorStateList.valueOf(0xFFFFB800.toInt())
                setPadding(ctx.dp(8), ctx.dp(8), ctx.dp(8), ctx.dp(8))
                contentDescription = getString(R.string.birim_app_favorite_remove)
                setOnClickListener {
                    ViewKit.tick(it)
                    Saved.removeFavorite(ctx, p)
                    refresh()
                }
                pressable(0.85f)
            }
            row.root.addView(remove, LinearLayout.LayoutParams(ctx.dp(40), ctx.dp(40)))
            row.root.setOnClickListener {
                ViewKit.tick(it)
                open(p, null)
            }
            if (favs.childCount > 0) favs.addView(ViewKit.divider(ctx, 64))
            favs.addView(row.root)
        }
    }

    private fun renderRecent() {
        val ctx = requireContext()
        recent.removeAllViews()
        val list = Saved.history(ctx)
        clear.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        if (list.isEmpty()) {
            recent.addView(empty(getString(R.string.birim_fv_no_recent)))
            return
        }
        list.forEach { e ->
            val (fs, ts) = symbols(e.pair)
            val title = "${Num.format(ctx, e.input)} $fs = ${Num.format(ctx, e.output)} $ts"
            val time = DateUtils.getRelativeTimeSpanString(e.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
            val row = ViewKit.row(ctx, lead(e.pair), title, time, null)
            row.root.setOnClickListener {
                ViewKit.tick(it)
                open(e.pair, e.input)
            }
            row.root.setOnLongClickListener {
                ViewKit.copy(ctx, Num.format(ctx, e.output))
                true
            }
            if (recent.childCount > 0) recent.addView(ViewKit.divider(ctx, 64))
            recent.addView(row.root)
        }
    }

    private fun empty(text: String): TextView {
        val ctx = requireContext()
        return TextView(ctx).apply {
            this.text = text
            gravity = Gravity.CENTER
            setPadding(ctx.dp(20), ctx.dp(22), ctx.dp(20), ctx.dp(22))
            setTextColor(ctx.attrColor(R.attr.birim_textMuted))
            textSize = 14f
            setLineSpacing(ctx.dpf(2f), 1f)
        }
    }
}
