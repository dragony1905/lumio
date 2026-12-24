package com.dragony.butcetakibi.ui

import android.content.Context
import com.dragony.butcetakibi.BudgetPeriod
import com.dragony.butcetakibi.Calc

/**
 * The budget period shown on the Overview, Activity and Charts tabs. Shared, so moving to
 * "November" on one tab keeps November on the others. Lives in memory only; app start = this period.
 */
object PeriodState {
    /** 0 = current period, -1 = previous … (future periods are allowed up to +1). */
    var offset: Int = 0
        private set

    private val listeners = LinkedHashSet<() -> Unit>()

    fun period(ctx: Context): BudgetPeriod = Calc.period(ctx, offset)

    fun set(value: Int) {
        val v = value.coerceAtMost(1)
        if (v == offset) return
        offset = v
        listeners.toList().forEach { it() }
    }

    fun shift(delta: Int) = set(offset + delta)

    fun addListener(l: () -> Unit) { listeners.add(l) }
    fun removeListener(l: () -> Unit) { listeners.remove(l) }
}
