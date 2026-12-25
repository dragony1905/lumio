package com.dragony.lumio

import android.content.Context
import android.content.Intent
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.dragony.depremcantasi.ui.MainActivity as DepremMainActivity
import com.dragony.faturatakibi.ui.MainActivity as FaturaMainActivity
import com.dragony.ilachatirlatici.ui.MainActivity as IlacMainActivity
import com.cagri.titresim.MainActivity as BuzzlyMainActivity
import com.dragony.sesyukseltici.MainActivity as BoosterMainActivity
import com.orbit.game.MainActivity as OrbitMainActivity

/**
 * The home screen's bottom tabs, in this order. A module appears under the tab of its
 * [LumioModule.category]; a new module only needs a category to show up in the right tab.
 */
enum class LumioCategory(@StringRes val title: Int, @DrawableRes val icon: Int) {
    HEALTH(R.string.lumio_cat_health, R.drawable.lumio_ic_tab_health),
    SAFETY(R.string.lumio_cat_safety, R.drawable.lumio_ic_tab_safety),
    MONEY(R.string.lumio_cat_money, R.drawable.lumio_ic_tab_money),
    TOOLS(R.string.lumio_cat_tools, R.drawable.lumio_ic_tab_tools),
    FUN(R.string.lumio_cat_fun, R.drawable.lumio_ic_tab_fun),
}

/** One mini app shown as a card on the home screen. */
data class LumioModule(
    val id: String,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    @DrawableRes val icon: Int,
    val category: LumioCategory,
    @ColorInt val gradientStart: Int,
    @ColorInt val gradientEnd: Int,
    val open: (Context) -> Intent,
)

/** Every module Lumio hosts. Each home tab lists its category's modules from [all], in this order. */
object Modules {

    val all: List<LumioModule> = listOf(
        LumioModule(
            id = "orbit",
            title = R.string.lumio_mod_orbit_title,
            subtitle = R.string.lumio_mod_orbit_subtitle,
            icon = R.drawable.lumio_ic_orbit,
            category = LumioCategory.FUN,
            gradientStart = 0xFFF97316.toInt(),
            gradientEnd = 0xFF06B6D4.toInt(),
            open = { ctx -> Intent(ctx, OrbitMainActivity::class.java) },
        ),
        LumioModule(
            id = "ilac",
            title = R.string.lumio_mod_ilac_title,
            subtitle = R.string.lumio_mod_ilac_subtitle,
            icon = R.drawable.lumio_ic_pill,
            category = LumioCategory.HEALTH,
            gradientStart = 0xFF10B981.toInt(),
            gradientEnd = 0xFF0EA5E9.toInt(),
            open = { ctx -> Intent(ctx, IlacMainActivity::class.java) },
        ),
        LumioModule(
            id = "su",
            title = R.string.lumio_mod_su_title,
            subtitle = R.string.lumio_mod_su_subtitle,
            icon = R.drawable.lumio_ic_drop,
            gradientStart = 0xFF38BDF8.toInt(),
            gradientEnd = 0xFF2563EB.toInt(),
            category = LumioCategory.HEALTH,
            open = { ctx -> Intent(ctx, com.dragony.sutakibi.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "uyku",
            title = R.string.lumio_mod_uyku_title,
            subtitle = R.string.lumio_mod_uyku_subtitle,
            icon = R.drawable.lumio_ic_moon,
            gradientStart = 0xFF6366F1.toInt(),
            gradientEnd = 0xFF1E3A8A.toInt(),
            category = LumioCategory.HEALTH,
            open = { ctx -> Intent(ctx, com.dragony.uykualarm.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "gunluk",
            title = R.string.lumio_mod_gunluk_title,
            subtitle = R.string.lumio_mod_gunluk_subtitle,
            icon = R.drawable.lumio_ic_book,
            gradientStart = 0xFF8B5CF6.toInt(),
            gradientEnd = 0xFFEC4899.toInt(),
            category = LumioCategory.HEALTH,
            open = { ctx -> Intent(ctx, com.dragony.gunluk.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "habit",
            title = R.string.lumio_mod_habit_title,
            subtitle = R.string.lumio_mod_habit_subtitle,
            icon = R.drawable.lumio_ic_check,
            gradientStart = 0xFF10B981.toInt(),
            gradientEnd = 0xFF84CC16.toInt(),
            category = LumioCategory.HEALTH,
            open = { ctx -> Intent(ctx, com.dragony.aliskanliktakibi.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "deprem",
            title = R.string.lumio_mod_deprem_title,
            subtitle = R.string.lumio_mod_deprem_subtitle,
            icon = R.drawable.lumio_ic_bag,
            category = LumioCategory.SAFETY,
            gradientStart = 0xFFF97316.toInt(),
            gradientEnd = 0xFFEF4444.toInt(),
            open = { ctx -> Intent(ctx, DepremMainActivity::class.java) },
        ),
        LumioModule(
            id = "fatura",
            title = R.string.lumio_mod_fatura_title,
            subtitle = R.string.lumio_mod_fatura_subtitle,
            icon = R.drawable.lumio_ic_receipt,
            category = LumioCategory.MONEY,
            gradientStart = 0xFF6366F1.toInt(),
            gradientEnd = 0xFFA855F7.toInt(),
            open = { ctx -> Intent(ctx, FaturaMainActivity::class.java) },
        ),
        LumioModule(
            id = "buzzly",
            title = R.string.lumio_mod_buzzly_title,
            subtitle = R.string.lumio_mod_buzzly_subtitle,
            icon = R.drawable.lumio_ic_vibrate,
            category = LumioCategory.SAFETY,
            gradientStart = 0xFFF59E0B.toInt(),
            gradientEnd = 0xFFEC4899.toInt(),
            open = { ctx -> Intent(ctx, BuzzlyMainActivity::class.java) },
        ),
        LumioModule(
            id = "alisveris",
            title = R.string.lumio_mod_alisveris_title,
            subtitle = R.string.lumio_mod_alisveris_subtitle,
            icon = R.drawable.lumio_ic_cart,
            gradientStart = 0xFF22C55E.toInt(),
            gradientEnd = 0xFF0D9488.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.alisverislistesi.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "tarif",
            title = R.string.lumio_mod_tarif_title,
            subtitle = R.string.lumio_mod_tarif_subtitle,
            icon = R.drawable.lumio_ic_chef,
            gradientStart = 0xFFF97316.toInt(),
            gradientEnd = 0xFFEF4444.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.tarifdefteri.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "bitki",
            title = R.string.lumio_mod_bitki_title,
            subtitle = R.string.lumio_mod_bitki_subtitle,
            icon = R.drawable.lumio_ic_leaf,
            gradientStart = 0xFF22C55E.toInt(),
            gradientEnd = 0xFF0D9488.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.bitkibakimi.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "butce",
            title = R.string.lumio_mod_butce_title,
            subtitle = R.string.lumio_mod_butce_subtitle,
            icon = R.drawable.lumio_ic_chart,
            gradientStart = 0xFF10B981.toInt(),
            gradientEnd = 0xFF6366F1.toInt(),
            category = LumioCategory.MONEY,
            open = { ctx -> Intent(ctx, com.dragony.butcetakibi.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "arac",
            title = R.string.lumio_mod_arac_title,
            subtitle = R.string.lumio_mod_arac_subtitle,
            icon = R.drawable.lumio_ic_car,
            gradientStart = 0xFF0EA5E9.toInt(),
            gradientEnd = 0xFF1E3A8A.toInt(),
            category = LumioCategory.MONEY,
            open = { ctx -> Intent(ctx, com.dragony.aracbakim.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "odak",
            title = R.string.lumio_mod_odak_title,
            subtitle = R.string.lumio_mod_odak_subtitle,
            icon = R.drawable.lumio_ic_timer,
            gradientStart = 0xFFF43F5E.toInt(),
            gradientEnd = 0xFFF97316.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.odakzamanlayici.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "notlar",
            title = R.string.lumio_mod_notlar_title,
            subtitle = R.string.lumio_mod_notlar_subtitle,
            icon = R.drawable.lumio_ic_note,
            gradientStart = 0xFFFACC15.toInt(),
            gradientEnd = 0xFFF97316.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.notlar.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "gunler",
            title = R.string.lumio_mod_gunler_title,
            subtitle = R.string.lumio_mod_gunler_subtitle,
            icon = R.drawable.lumio_ic_gift,
            gradientStart = 0xFFEC4899.toInt(),
            gradientEnd = 0xFFA855F7.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.onemligunler.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "birim",
            title = R.string.lumio_mod_birim_title,
            subtitle = R.string.lumio_mod_birim_subtitle,
            icon = R.drawable.lumio_ic_convert,
            gradientStart = 0xFF14B8A6.toInt(),
            gradientEnd = 0xFF3B82F6.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.birimcevirici.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "qr",
            title = R.string.lumio_mod_qr_title,
            subtitle = R.string.lumio_mod_qr_subtitle,
            icon = R.drawable.lumio_ic_qr,
            gradientStart = 0xFF334155.toInt(),
            gradientEnd = 0xFF6366F1.toInt(),
            category = LumioCategory.TOOLS,
            open = { ctx -> Intent(ctx, com.dragony.qrokuyucu.ui.MainActivity::class.java) },
        ),
        LumioModule(
            id = "booster",
            title = R.string.lumio_mod_booster_title,
            subtitle = R.string.lumio_mod_booster_subtitle,
            icon = R.drawable.lumio_ic_volume,
            category = LumioCategory.TOOLS,
            gradientStart = 0xFF06B6D4.toInt(),
            gradientEnd = 0xFF3B82F6.toInt(),
            open = { ctx -> Intent(ctx, BoosterMainActivity::class.java) },
        ),

        // ---- Add more modules here ----
        // 1. include the module in settings.gradle and add `implementation project(':orbit')` to app/build.gradle
        // 2. add lumio_mod_orbit_title / _subtitle strings (values + values-tr) and a lumio_ic_* line icon
        // 3. append an entry, for example the ORBİT game:
        // LumioModule(
        //     id = "orbit",
        //     title = R.string.lumio_mod_orbit_title,
        //     subtitle = R.string.lumio_mod_orbit_subtitle,
        //     icon = R.drawable.lumio_ic_orbit,
        //     category = LumioCategory.FUN, // the home tab it appears under
        //     gradientStart = 0xFF0EA5E9.toInt(),
        //     gradientEnd = 0xFFD946EF.toInt(),
        //     open = { ctx -> Intent(ctx, com.dragony.orbit.ui.GameActivity::class.java) },
        // ),
        // 4. call its init (if any) from LumioApp.onCreate inside initSafely { }.
    )

    /** The modules of one home tab, in [all]'s order. */
    fun inCategory(category: LumioCategory): List<LumioModule> = all.filter { it.category == category }
}
