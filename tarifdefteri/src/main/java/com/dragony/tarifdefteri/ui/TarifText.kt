package com.dragony.tarifdefteri.ui

import android.content.Context
import com.dragony.tarifdefteri.R
import com.dragony.tarifdefteri.data.TarifCategory
import com.dragony.tarifdefteri.data.TarifRecipe
import java.util.Locale

/** Shared words for recipes in the app's language. */
object TarifText {

    fun locale(ctx: Context): Locale = ctx.resources.configuration.locales[0] ?: Locale.getDefault()

    /** "45 min", "1 h", "1 h 20 min" (tr: "45 dk", "1 sa 20 dk"). "" for 0. */
    fun duration(ctx: Context, minutes: Int): String = when {
        minutes <= 0 -> ""
        minutes < 60 -> ctx.getString(R.string.tarif_minutes_short, minutes)
        minutes % 60 == 0 -> ctx.getString(R.string.tarif_hours_short, minutes / 60)
        else -> ctx.getString(R.string.tarif_hours_minutes_short, minutes / 60, minutes % 60)
    }

    /** "4 servings" / "4 kişilik". */
    fun servings(ctx: Context, n: Int): String = ctx.resources.getQuantityString(R.plurals.tarif_servings, n, n)

    fun category(ctx: Context, c: TarifCategory): String = ctx.getString(c.label)

    /** "🥣 Soups". */
    fun categoryWithEmoji(ctx: Context, c: TarifCategory): String = c.emoji + "  " + ctx.getString(c.label)

    /** The meta line under a title: "Soups · 40 min · 4 servings". */
    fun meta(ctx: Context, r: TarifRecipe): String = listOf(
        category(ctx, r.categoryEnum),
        duration(ctx, r.totalMinutes),
        servings(ctx, r.servings),
    ).filter { it.isNotBlank() }.joinToString(" · ")

    /** The whole recipe as text for sharing. */
    fun shareText(ctx: Context, r: TarifRecipe): String {
        val sb = StringBuilder()
        sb.append("🍽️ ").append(r.title).append('\n')
        sb.append(meta(ctx, r)).append("\n\n")
        if (r.ingredients.isNotEmpty()) {
            sb.append(ctx.getString(R.string.tarif_ingredients)).append('\n')
            r.ingredients.forEach { line ->
                if (line.trim().endsWith(":")) sb.append('\n').append(line.trim()).append('\n')
                else sb.append("• ").append(line.trim()).append('\n')
            }
            sb.append('\n')
        }
        if (r.steps.isNotEmpty()) {
            sb.append(ctx.getString(R.string.tarif_steps)).append('\n')
            r.steps.forEachIndexed { i, s -> sb.append(i + 1).append(". ").append(s.trim()).append('\n') }
        }
        if (r.notes.isNotBlank()) sb.append('\n').append(ctx.getString(R.string.tarif_notes)).append('\n').append(r.notes.trim()).append('\n')
        sb.append('\n').append(ctx.getString(R.string.tarif_app_name))
        return sb.toString().trim()
    }
}
