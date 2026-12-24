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

/** One mini app shown as a card on the home screen. */
data class LumioModule(
    val id: String,
    @StringRes val title: Int,
    @StringRes val subtitle: Int,
    @DrawableRes val icon: Int,
    @ColorInt val gradientStart: Int,
    @ColorInt val gradientEnd: Int,
    val open: (Context) -> Intent,
)

/** Every module Lumio hosts. The home grid is built from [all], in this order. */
object Modules {

    val all: List<LumioModule> = listOf(
        LumioModule(
            id = "orbit",
            title = R.string.lumio_mod_orbit_title,
            subtitle = R.string.lumio_mod_orbit_subtitle,
            icon = R.drawable.lumio_ic_orbit,
            gradientStart = 0xFFF97316.toInt(),
            gradientEnd = 0xFF06B6D4.toInt(),
            open = { ctx -> Intent(ctx, OrbitMainActivity::class.java) },
        ),
        LumioModule(
            id = "ilac",
            title = R.string.lumio_mod_ilac_title,
            subtitle = R.string.lumio_mod_ilac_subtitle,
            icon = R.drawable.lumio_ic_pill,
            gradientStart = 0xFF10B981.toInt(),
            gradientEnd = 0xFF0EA5E9.toInt(),
            open = { ctx -> Intent(ctx, IlacMainActivity::class.java) },
        ),
        LumioModule(
            id = "deprem",
            title = R.string.lumio_mod_deprem_title,
            subtitle = R.string.lumio_mod_deprem_subtitle,
            icon = R.drawable.lumio_ic_bag,
            gradientStart = 0xFFF97316.toInt(),
            gradientEnd = 0xFFEF4444.toInt(),
            open = { ctx -> Intent(ctx, DepremMainActivity::class.java) },
        ),
        LumioModule(
            id = "fatura",
            title = R.string.lumio_mod_fatura_title,
            subtitle = R.string.lumio_mod_fatura_subtitle,
            icon = R.drawable.lumio_ic_receipt,
            gradientStart = 0xFF6366F1.toInt(),
            gradientEnd = 0xFFA855F7.toInt(),
            open = { ctx -> Intent(ctx, FaturaMainActivity::class.java) },
        ),
        LumioModule(
            id = "buzzly",
            title = R.string.lumio_mod_buzzly_title,
            subtitle = R.string.lumio_mod_buzzly_subtitle,
            icon = R.drawable.lumio_ic_vibrate,
            gradientStart = 0xFFF59E0B.toInt(),
            gradientEnd = 0xFFEC4899.toInt(),
            open = { ctx -> Intent(ctx, BuzzlyMainActivity::class.java) },
        ),
        LumioModule(
            id = "booster",
            title = R.string.lumio_mod_booster_title,
            subtitle = R.string.lumio_mod_booster_subtitle,
            icon = R.drawable.lumio_ic_volume,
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
        //     gradientStart = 0xFF0EA5E9.toInt(),
        //     gradientEnd = 0xFFD946EF.toInt(),
        //     open = { ctx -> Intent(ctx, com.dragony.orbit.ui.GameActivity::class.java) },
        // ),
        // 4. call its init (if any) from LumioApp.onCreate inside initSafely { }.
    )
}
