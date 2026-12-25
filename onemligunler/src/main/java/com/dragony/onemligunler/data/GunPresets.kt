package com.dragony.onemligunler.data

import androidx.annotation.StringRes
import com.dragony.onemligunler.R
import java.time.DayOfWeek

/** Ready-made special days in Turkey (fixed dates, plus Mother's / Father's Day by weekday). */
object GunPresets {

    class Preset(
        @StringRes val title: Int,
        val kind: GunKind,
        val day: Int,
        val month: Int,
        val rule: GunRule? = null,
    )

    val all = listOf(
        Preset(R.string.gun_p_newyear, GunKind.HOLIDAY, 1, 1),
        Preset(R.string.gun_p_valentine, GunKind.HOLIDAY, 14, 2),
        Preset(R.string.gun_p_women, GunKind.HOLIDAY, 8, 3),
        Preset(R.string.gun_p_apr23, GunKind.HOLIDAY, 23, 4),
        Preset(R.string.gun_p_labour, GunKind.HOLIDAY, 1, 5),
        Preset(R.string.gun_p_mother, GunKind.HOLIDAY, 1, 5, GunRule(2, DayOfWeek.SUNDAY, 5)),
        Preset(R.string.gun_p_may19, GunKind.HOLIDAY, 19, 5),
        Preset(R.string.gun_p_father, GunKind.HOLIDAY, 1, 6, GunRule(3, DayOfWeek.SUNDAY, 6)),
        Preset(R.string.gun_p_jul15, GunKind.MEMORIAL, 15, 7),
        Preset(R.string.gun_p_aug30, GunKind.HOLIDAY, 30, 8),
        Preset(R.string.gun_p_oct29, GunKind.HOLIDAY, 29, 10),
        Preset(R.string.gun_p_nov10, GunKind.MEMORIAL, 10, 11),
        Preset(R.string.gun_p_teacher, GunKind.HOLIDAY, 24, 11),
    )

    /** Mother's Day, Father's Day and Valentine's Day: the ones people buy presents for. */
    val starter = listOf(R.string.gun_p_mother, R.string.gun_p_father, R.string.gun_p_valentine,
        R.string.gun_p_newyear, R.string.gun_p_teacher)
}
