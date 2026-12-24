package com.dragony.butcetakibi.ui

import android.graphics.Canvas
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dragony.butcetakibi.Calc
import com.dragony.butcetakibi.LocaleHelper
import com.dragony.butcetakibi.Money
import com.dragony.butcetakibi.R
import com.dragony.butcetakibi.data.Store
import com.dragony.butcetakibi.data.Transaction
import com.dragony.butcetakibi.data.TxType
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlin.math.abs
import kotlin.math.min

/** "Activity" tab: every income and expense of the chosen period, grouped by day. */
class TransactionsFragment : Fragment(), Refreshable {

    companion object {
        private const val KEY_FILTER = "filter"
    }

    /** 0 all, 1 expenses, 2 income */
    private var filter = 0
    private var query = ""
    private lateinit var adapter: TransactionAdapter
    private var firstBind = true
    private val periodListener: () -> Unit = { refresh() }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.butce_fragment_transactions, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        filter = savedInstanceState?.getInt(KEY_FILTER, 0) ?: 0

        val segment = view.findViewById<GlassSegmentedControl>(R.id.tx_segment)
        segment.setSegments(
            listOf(getString(R.string.butce_tx_filter_all), getString(R.string.butce_type_expense), getString(R.string.butce_type_income))
        )
        segment.setSelectedIndex(filter, false)
        segment.setOnSegmentSelectedListener { i ->
            filter = i
            refresh()
        }

        val search = view.findViewById<EditText>(R.id.tx_search)
        val clear = view.findViewById<View>(R.id.tx_search_clear)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim().orEmpty()
                clear.isVisible = query.isNotEmpty()
                refresh()
            }
        })
        search.setOnEditorActionListener { v, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                ctx.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(v.windowToken, 0)
                true
            } else false
        }
        clear.setOnClickListener { search.setText("") }

        adapter = TransactionAdapter(
            onClick = { openEditTx(ctx, it.id) },
            onLongClick = { confirmDelete(it) },
        )
        val list = view.findViewById<RecyclerView>(R.id.tx_list)
        list.layoutManager = LinearLayoutManager(ctx)
        list.adapter = adapter
        list.itemAnimator = null
        padForBottomNav(list)
        attachSwipe(list)

        view.findViewById<MaterialButton>(R.id.tx_empty_add).apply {
            setOnClickListener {
                val p = PeriodState.period(ctx)
                openEditTx(ctx, date = if (p.isCurrent) null else p.start)
            }
            pressable()
        }

        PeriodState.addListener(periodListener)
        firstBind = true
        refresh()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_FILTER, filter)
    }

    override fun onDestroyView() {
        PeriodState.removeListener(periodListener)
        super.onDestroyView()
    }

    override fun refresh() {
        val root = view ?: return
        val ctx = context ?: return
        val period = PeriodState.period(ctx)
        val all = Calc.transactions(ctx, period)
        val loc = LocaleHelper.locale(ctx)
        val q = query.lowercase(loc)
        val shown = all.filter { t ->
            (filter == 0 || (filter == 1 && t.type == TxType.EXPENSE) || (filter == 2 && t.type == TxType.INCOME)) &&
                (q.isEmpty() || t.note.lowercase(loc).contains(q) ||
                    getString(t.category.labelRes).lowercase(loc).contains(q) ||
                    Money.format(ctx, t.amount).lowercase(loc).contains(q) ||
                    Money.plain(ctx, t.amount).contains(q))
        }

        val rows = ArrayList<TxRow>()
        Calc.groupByDay(shown).forEach { (day, txs) ->
            rows.add(TxRow.Day(day, txs.sumOf { it.signed }))
            txs.forEachIndexed { i, t -> rows.add(TxRow.Item(t, i == 0, i == txs.lastIndex)) }
        }
        adapter.submit(rows)

        val spent = shown.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
        val earned = shown.filter { it.type == TxType.INCOME }.sumOf { it.amount }
        root.findViewById<TextView>(R.id.tx_summary).apply {
            isVisible = shown.isNotEmpty()
            text = resources.getQuantityString(R.plurals.butce_tx_summary, shown.size, shown.size, Money.format(ctx, spent), Money.format(ctx, earned))
        }

        val empty = root.findViewById<View>(R.id.tx_empty)
        val list = root.findViewById<View>(R.id.tx_list)
        empty.isVisible = shown.isEmpty()
        list.isVisible = shown.isNotEmpty()
        if (shown.isEmpty()) {
            val filtered = all.isNotEmpty()
            root.findViewById<TextView>(R.id.tx_empty_emoji).text = if (filtered) "🔍" else "🧾"
            root.findViewById<TextView>(R.id.tx_empty_title).setText(if (filtered) R.string.butce_tx_nomatch_title else R.string.butce_tx_empty_title)
            root.findViewById<TextView>(R.id.tx_empty_text).setText(if (filtered) R.string.butce_tx_nomatch_text else R.string.butce_tx_empty_text)
            root.findViewById<View>(R.id.tx_empty_add).isVisible = !filtered
            if (firstBind) empty.revealUp()
        } else if (firstBind) {
            list.revealUp(40)
        }
        firstBind = false
    }

    private fun confirmDelete(tx: Transaction) {
        val ctx = requireContext()
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.butce_tx_delete_title)
            .setMessage(getString(R.string.butce_tx_delete_message, tx.note.ifBlank { getString(tx.category.labelRes) }, Money.format(ctx, tx.amount)))
            .setNegativeButton(R.string.butce_b_cancel, null)
            .setPositiveButton(R.string.butce_b_delete) { _, _ -> deleteWithUndo(tx) }
            .show()
    }

    private fun deleteWithUndo(tx: Transaction) {
        val ctx = context ?: return
        Store.delete(ctx, tx.id)
        (activity as? MainActivity)?.refreshAll() ?: refresh()
        val anchor = activity?.findViewById<View>(R.id.nav_card)
        Snackbar.make(requireView(), R.string.butce_tx_deleted, Snackbar.LENGTH_LONG)
            .setAnchorView(anchor)
            .setAction(R.string.butce_action_undo) {
                Store.restore(ctx, tx)
                (activity as? MainActivity)?.refreshAll() ?: refresh()
            }
            .show()
    }

    private fun attachSwipe(list: RecyclerView) {
        val helper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT) {
            override fun onMove(rv: RecyclerView, vh: RecyclerView.ViewHolder, t: RecyclerView.ViewHolder) = false

            override fun getSwipeDirs(rv: RecyclerView, vh: RecyclerView.ViewHolder): Int =
                if (vh is TransactionAdapter.ItemVH) ItemTouchHelper.LEFT else 0

            override fun onSwiped(vh: RecyclerView.ViewHolder, direction: Int) {
                val row = adapter.rowAt(vh.bindingAdapterPosition) as? TxRow.Item
                if (row == null) {
                    adapter.notifyItemChanged(vh.bindingAdapterPosition)
                    return
                }
                deleteWithUndo(row.tx)
            }

            // Move only the card; the red layer behind it stays put and fades in
            override fun onChildDraw(
                c: Canvas, rv: RecyclerView, vh: RecyclerView.ViewHolder,
                dX: Float, dY: Float, actionState: Int, isActive: Boolean,
            ) {
                if (vh is TransactionAdapter.ItemVH) {
                    vh.card.translationX = dX
                    vh.swipeBg.alpha = min(1f, abs(dX) / (vh.itemView.width * 0.3f).coerceAtLeast(1f))
                } else {
                    super.onChildDraw(c, rv, vh, dX, dY, actionState, isActive)
                }
            }

            override fun clearView(rv: RecyclerView, vh: RecyclerView.ViewHolder) {
                super.clearView(rv, vh)
                if (vh is TransactionAdapter.ItemVH) {
                    vh.card.translationX = 0f
                    vh.swipeBg.alpha = 0f
                }
            }
        })
        helper.attachToRecyclerView(list)
    }
}
