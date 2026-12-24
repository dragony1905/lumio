package com.dragony.depremcantasi.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.tools.Messages
import com.google.android.material.button.MaterialButton

/** Deprem öncesi, anı ve sonrası için kısa bilgiler ile acil numaralar. */
class GuideFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View =
        inflater.inflate(R.layout.deprem_fragment_guide, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val box = view.findViewById<LinearLayout>(R.id.guide_container)
        val inf = LayoutInflater.from(requireContext())

        fun card(emoji: String, title: Int, items: Int): View {
            val v = inf.inflate(R.layout.deprem_item_guide, box, false)
            v.findViewById<TextView>(R.id.emoji).text = emoji
            v.findViewById<TextView>(R.id.title).setText(title)
            v.findViewById<TextView>(R.id.body).text =
                resources.getStringArray(items).joinToString("\n") { "•  $it" }
            box.addView(v)
            return v
        }

        card("🆘", R.string.deprem_guide_numbers_title, R.array.deprem_guide_numbers).also { v ->
            val inner = v.findViewById<TextView>(R.id.body).parent as LinearLayout
            val btn = MaterialButton(requireContext(), null, com.google.android.material.R.attr.materialButtonStyle)
            btn.setText(R.string.deprem_call_112)
            btn.setIconResource(R.drawable.deprem_ic_phone)
            btn.isAllCaps = false
            btn.cornerRadius = (28 * resources.displayMetrics.density).toInt()
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (54 * resources.displayMetrics.density).toInt())
            lp.topMargin = (14 * resources.displayMetrics.density).toInt()
            inner.addView(btn, lp)
            Press.attach(btn)
            btn.setOnClickListener {
                if (!Messages.dial(requireContext(), "112")) {
                    Toast.makeText(requireContext(), R.string.deprem_no_dialer, Toast.LENGTH_LONG).show()
                }
            }
        }
        card("🏠", R.string.deprem_guide_before_title, R.array.deprem_guide_before)
        card("🧎", R.string.deprem_guide_during_title, R.array.deprem_guide_during)
        card("🚪", R.string.deprem_guide_after_title, R.array.deprem_guide_after)
        card("🎒", R.string.deprem_guide_kit_title, R.array.deprem_guide_kit)
        card("📵", R.string.deprem_guide_phone_title, R.array.deprem_guide_phone)

        val note = TextView(requireContext())
        note.setText(R.string.deprem_guide_source)
        note.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall)
        note.setTextColor(Colors.onSurfaceVariant(box))
        val pad = (6 * resources.displayMetrics.density).toInt()
        note.setPadding(pad, pad, pad, 0)
        box.addView(note)
    }
}
