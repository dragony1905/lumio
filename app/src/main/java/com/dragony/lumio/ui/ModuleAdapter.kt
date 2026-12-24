package com.dragony.lumio.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.dragony.lumio.LumioModule
import com.dragony.lumio.R

/** Glass cards for the home grid, one per [LumioModule]. */
class ModuleAdapter(
    private val modules: List<LumioModule>,
    private val onOpen: (LumioModule) -> Unit,
) : RecyclerView.Adapter<ModuleAdapter.Holder>() {

    /** Cards that already played their entrance animation. */
    private val shown = HashSet<Int>()

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val tile: FrameLayout = view.findViewById(R.id.lumio_card_icon_tile)
        val icon: ImageView = view.findViewById(R.id.lumio_card_icon)
        val title: TextView = view.findViewById(R.id.lumio_card_title)
        val subtitle: TextView = view.findViewById(R.id.lumio_card_subtitle)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.lumio_item_module, parent, false)
        view.background = LumioGlass.card(parent.context, 28f)
        view.pressSpring(0.96f)
        return Holder(view)
    }

    override fun getItemCount(): Int = modules.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val m = modules[position]
        val ctx = holder.itemView.context
        holder.tile.background = LumioGlass.iconTile(ctx, m.gradientStart, m.gradientEnd, 16f)
        holder.tile.elevation = ctx.dpf(4f)
        holder.tile.outlineSpotShadowColorCompat(m.gradientEnd)
        holder.icon.setImageResource(m.icon)
        holder.title.setText(m.title)
        holder.subtitle.setText(m.subtitle)
        holder.itemView.contentDescription =
            ctx.getString(m.title) + ". " + ctx.getString(m.subtitle)
        holder.itemView.setOnClickListener {
            val pos = holder.bindingAdapterPosition
            if (pos != RecyclerView.NO_POSITION) onOpen(modules[pos])
        }

        if (shown.add(position)) {
            val v = holder.itemView
            v.alpha = 0f
            v.translationY = ctx.dpf(22f)
            v.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(90L + 70L * position)
                .setDuration(460L)
                .setInterpolator(DecelerateInterpolator(2f))
                .start()
        } else {
            holder.itemView.alpha = 1f
            holder.itemView.translationY = 0f
        }
    }
}

/** Colored shadow under the icon tile on Android 9+. */
private fun View.outlineSpotShadowColorCompat(color: Int) {
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        outlineSpotShadowColor = color
        outlineAmbientShadowColor = color
    }
}
