package com.dragony.faturatakibi.ui

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.core.graphics.ColorUtils
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.faturatakibi.Dates
import com.dragony.faturatakibi.Money
import com.dragony.faturatakibi.R
import com.dragony.faturatakibi.data.Bill
import com.dragony.faturatakibi.data.Kind
import com.dragony.faturatakibi.data.Payment
import com.dragony.faturatakibi.data.Store
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * "Ödemeler" sekmesi: üstte hap biçiminde Aktif / Geçmiş seçici.
 * Aktif: filtre çipleri + fatura listesi. Geçmiş: aylara göre gruplanmış ödemeler.
 */
class BillsFragment : Fragment(R.layout.fatura_fragment_bills), Refreshable {

    private var showHistory = false
    private var filter: Kind? = null

    private lateinit var billAdapter: BillAdapter
    private lateinit var paymentAdapter: PaymentAdapter

    private lateinit var btnActive: MaterialButton
    private lateinit var btnHistory: MaterialButton
    private lateinit var pageActive: View
    private lateinit var pageHistory: View
    private lateinit var listBills: RecyclerView
    private lateinit var listHistory: RecyclerView
    private lateinit var emptyBills: View
    private lateinit var emptyBillsTitle: TextView
    private lateinit var emptyBillsText: TextView
    private lateinit var emptyHistory: View
    private lateinit var historyHint: View
    private lateinit var summary: TextView

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        if (savedInstanceState != null) {
            showHistory = savedInstanceState.getBoolean(KEY_HISTORY, false)
            filter = savedInstanceState.getString(KEY_FILTER)?.let { n -> Kind.values().firstOrNull { it.name == n } }
        }

        btnActive = view.findViewById(R.id.btn_tab_active)
        btnHistory = view.findViewById(R.id.btn_tab_history)
        pageActive = view.findViewById(R.id.page_active)
        pageHistory = view.findViewById(R.id.page_history)
        listBills = view.findViewById(R.id.list_bills)
        listHistory = view.findViewById(R.id.list_history)
        emptyBills = view.findViewById(R.id.empty_bills)
        emptyBillsTitle = view.findViewById(R.id.empty_bills_title)
        emptyBillsText = view.findViewById(R.id.empty_bills_text)
        emptyHistory = view.findViewById(R.id.empty_history)
        historyHint = view.findViewById(R.id.history_hint)
        summary = view.findViewById(R.id.bills_summary)

        // --- Hap seçici ---
        styleSegment(btnActive)
        styleSegment(btnHistory)
        btnActive.setOnClickListener { selectTab(false) }
        btnHistory.setOnClickListener { selectTab(true) }
        btnActive.pressable()
        btnHistory.pressable()

        // --- Filtre çipleri ---
        val chips = view.findViewById<ChipGroup>(R.id.bills_filter)
        chips.check(
            when (filter) {
                Kind.BILL -> R.id.chip_filter_bills
                Kind.SUBSCRIPTION -> R.id.chip_filter_subs
                null -> R.id.chip_filter_all
            }
        )
        for (i in 0 until chips.childCount) chips.getChildAt(i).pressable(0.94f)
        chips.setOnCheckedStateChangeListener { _, ids ->
            filter = when (ids.firstOrNull()) {
                R.id.chip_filter_bills -> Kind.BILL
                R.id.chip_filter_subs -> Kind.SUBSCRIPTION
                else -> null
            }
            refresh()
        }

        // --- Listeler ---
        billAdapter = BillAdapter(
            onClick = { openEditor(it.id) },
            onPay = { pay(it) },
        )
        listBills.layoutManager = LinearLayoutManager(requireContext())
        listBills.adapter = billAdapter

        paymentAdapter = PaymentAdapter { p, pos -> confirmUndo(p, pos) }
        listHistory.layoutManager = LinearLayoutManager(requireContext())
        listHistory.adapter = paymentAdapter
        attachSwipe(listHistory)

        view.findViewById<View>(R.id.btn_empty_add).apply {
            setOnClickListener { openEditor(0L) }
            pressable()
        }

        // Alt gezinme çubuğunun ve sistem çubuğunun arkasında kalmasın
        keepAboveNavBar(listBills)
        keepAboveNavBar(listHistory)

        applyTab()
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_HISTORY, showHistory)
        filter?.let { outState.putString(KEY_FILTER, it.name) }
    }

    override fun refresh() {
        val v = view ?: return
        if (!::billAdapter.isInitialized) return
        val ctx = v.context

        // Aktif faturalar
        val all = Store.activeBills(ctx)
        val shown = filter?.let { k -> all.filter { it.kind == k } } ?: all
        billAdapter.submit(shown)
        val noBills = shown.isEmpty()
        emptyBills.visibility = if (noBills) View.VISIBLE else View.GONE
        listBills.visibility = if (noBills) View.INVISIBLE else View.VISIBLE
        if (all.isEmpty()) {
            emptyBillsTitle.setText(R.string.fatura_b_empty_bills_title)
            emptyBillsText.setText(R.string.fatura_b_empty_bills_text)
        } else {
            emptyBillsTitle.setText(R.string.fatura_b_empty_filter_title)
            emptyBillsText.setText(R.string.fatura_b_empty_filter_text)
        }
        if (noBills) {
            summary.visibility = View.GONE
        } else {
            summary.visibility = View.VISIBLE
            val monthly = shown.sumOf { it.monthlyCost }
            summary.text = resources.getQuantityString(
                R.plurals.fatura_b_bills_summary, shown.size, shown.size, Money.format(ctx, monthly)
            )
        }

        // Geçmiş
        val pays = Store.payments(ctx)
        paymentAdapter.submit(pays)
        val noPays = pays.isEmpty()
        emptyHistory.visibility = if (noPays) View.VISIBLE else View.GONE
        historyHint.visibility = if (noPays) View.GONE else View.VISIBLE
        listHistory.visibility = if (noPays) View.INVISIBLE else View.VISIBLE
    }

    // ---------- Sekmeler ----------

    private fun selectTab(history: Boolean) {
        showHistory = history
        applyTab()
    }

    private fun applyTab() {
        btnActive.isChecked = !showHistory
        btnHistory.isChecked = showHistory
        pageActive.visibility = if (showHistory) View.GONE else View.VISIBLE
        pageHistory.visibility = if (showHistory) View.VISIBLE else View.GONE
    }

    /** Seçili yarım marka renginde dolu, diğeri şeffaf cam. */
    private fun styleSegment(btn: MaterialButton) {
        val ctx = btn.context
        val brand = ctx.attrColor(R.attr.fatura_brandColor)
        val onBrand = ctx.attrColor(R.attr.fatura_onBrand, Color.WHITE)
        val onSurface = MaterialColors.getColor(btn, com.google.android.material.R.attr.colorOnSurface)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        btn.isCheckable = true
        btn.backgroundTintList = ColorStateList(states, intArrayOf(brand, Color.TRANSPARENT))
        val text = ColorStateList(states, intArrayOf(onBrand, onSurface))
        btn.setTextColor(text)
        btn.iconTint = text
        btn.rippleColor = ColorStateList.valueOf(ColorUtils.setAlphaComponent(brand, 0x33))
    }

    // ---------- İşlemler ----------

    private fun openEditor(billId: Long) {
        val i = Intent(requireContext(), EditBillActivity::class.java)
        if (billId > 0) i.putExtra(EditBillActivity.EXTRA_BILL_ID, billId)
        startActivity(i)
    }

    private fun pay(bill: Bill) {
        val act = activity as? MainActivity ?: return
        act.showPayDialog(bill.id)
    }

    private fun confirmUndo(p: Payment, position: Int) {
        val ctx = requireContext()
        var acted = false
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.fatura_b_undo_title)
            .setMessage(
                getString(R.string.fatura_b_undo_message, p.billName, Money.format(ctx, p.amount), Dates.long(ctx, p.paidOn))
            )
            .setPositiveButton(R.string.fatura_b_undo) { _, _ ->
                acted = true
                Store.undoPayment(ctx, p.id)
                Toast.makeText(ctx, R.string.fatura_b_undone, Toast.LENGTH_SHORT).show()
                changed()
            }
            .setNeutralButton(R.string.fatura_b_delete_record) { _, _ ->
                acted = true
                Store.deletePayment(ctx, p.id)
                Toast.makeText(ctx, R.string.fatura_b_record_deleted, Toast.LENGTH_SHORT).show()
                changed()
            }
            .setNegativeButton(R.string.fatura_b_cancel, null)
            .setOnDismissListener {
                // Vazgeçildiyse kaydırılan satırı geri getir
                if (!acted && ::paymentAdapter.isInitialized && position < paymentAdapter.itemCount) {
                    paymentAdapter.notifyItemChanged(position)
                }
            }
            .show()
    }

    private fun changed() {
        val act = activity as? MainActivity
        if (act != null) act.refreshAll() else refresh()
    }

    /** Ödemeyi sağa/sola kaydırınca geri alma sorusu. Sadece kart kayar, ay başlığı yerinde kalır. */
    private fun attachSwipe(list: RecyclerView) {
        val cb = object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT or ItemTouchHelper.RIGHT) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder,
            ): Boolean = false

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) {
                val pos = viewHolder.bindingAdapterPosition
                val p = paymentAdapter.itemAt(pos)
                if (p == null) {
                    if (pos != RecyclerView.NO_POSITION) paymentAdapter.notifyItemChanged(pos)
                    return
                }
                confirmUndo(p, pos)
            }

            override fun onChildDraw(
                c: Canvas,
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                dX: Float,
                dY: Float,
                actionState: Int,
                isCurrentlyActive: Boolean,
            ) {
                val card = (viewHolder as? PaymentAdapter.VH)?.card
                if (card == null) {
                    super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive)
                    return
                }
                ItemTouchHelper.Callback.getDefaultUIUtil().onDraw(c, recyclerView, card, dX, dY, actionState, isCurrentlyActive)
            }

            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                val card = (viewHolder as? PaymentAdapter.VH)?.card
                if (card != null) ItemTouchHelper.Callback.getDefaultUIUtil().clearView(card) else super.clearView(recyclerView, viewHolder)
            }
        }
        ItemTouchHelper(cb).attachToRecyclerView(list)
    }

    private fun keepAboveNavBar(list: RecyclerView) {
        val base = list.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(list) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
            v.updatePadding(bottom = base + nav)
            insets
        }
    }

    companion object {
        private const val KEY_HISTORY = "history"
        private const val KEY_FILTER = "filter"
    }
}
