package com.dragony.depremcantasi.ui

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.ColorStateList
import android.location.Location
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.data.Contact
import com.dragony.depremcantasi.data.Store
import com.dragony.depremcantasi.tools.LocationHelper
import com.dragony.depremcantasi.tools.Messages
import com.dragony.depremcantasi.tools.Torch
import com.dragony.depremcantasi.tools.Whistle
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class SosFragment : Fragment(), Refreshable {

    private enum class Via { SMS, SHARE }

    private var pending: Pair<Messages.Kind, Via>? = null
    private var cancelLocate: (() -> Unit)? = null
    private var pulse: ValueAnimator? = null
    private var torch: Torch? = null

    private lateinit var status: TextView
    private lateinit var progress: CircularProgressIndicator
    private lateinit var sosIcon: ImageView
    private lateinit var contactsList: LinearLayout
    private lateinit var contactsEmpty: TextView
    private lateinit var tileTorch: View
    private lateinit var tileWhistle: View

    private val locationPermission =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            val p = pending ?: return@registerForActivityResult
            if (result.values.any { it }) {
                continueSend(p.first, p.second)
            } else {
                // İzin verilmedi: konumsuz mesajla devam etmeyi öner
                askWithoutLocation(p.first, p.second, R.string.deprem_loc_denied)
            }
        }

    private val pickContact =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode != Activity.RESULT_OK) return@registerForActivityResult
            val uri = res.data?.data ?: return@registerForActivityResult
            val ctx = context ?: return@registerForActivityResult
            try {
                ctx.contentResolver.query(
                    uri,
                    arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    ),
                    null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) {
                        val name = c.getString(0) ?: ""
                        val number = c.getString(1) ?: ""
                        if (number.isNotBlank()) Store.addContact(ctx, name, number)
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(ctx, R.string.deprem_pick_failed, Toast.LENGTH_LONG).show()
            }
            renderContacts()
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, s: Bundle?): View =
        inflater.inflate(R.layout.deprem_fragment_sos, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        status = view.findViewById(R.id.sos_status)
        progress = view.findViewById(R.id.sos_progress)
        sosIcon = view.findViewById(R.id.sos_icon)
        contactsList = view.findViewById(R.id.contacts_list)
        contactsEmpty = view.findViewById(R.id.contacts_empty)

        val sos = view.findViewById<View>(R.id.btn_sos)
        Press.attach(sos)
        sos.setOnClickListener { send(Messages.Kind.SOS, Via.SMS) }

        val safe = view.findViewById<MaterialButton>(R.id.btn_safe)
        val share = view.findViewById<MaterialButton>(R.id.btn_share)
        Press.attach(safe, share)
        safe.setOnClickListener { chooseVia(Messages.Kind.SAFE) }
        share.setOnClickListener { send(Messages.Kind.SOS, Via.SHARE) }

        val tileCall = view.findViewById<View>(R.id.tile_call)
        tileTorch = view.findViewById(R.id.tile_torch)
        tileWhistle = view.findViewById(R.id.tile_whistle)
        setupTile(tileCall, R.drawable.deprem_ic_phone, R.string.deprem_tool_call)
        setupTile(tileTorch, R.drawable.deprem_ic_torch, R.string.deprem_tool_torch)
        setupTile(tileWhistle, R.drawable.deprem_ic_whistle, R.string.deprem_tool_whistle)
        tileCall.findViewById<ImageView>(R.id.tile_icon).imageTintList =
            ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.deprem_sos_red))
        Press.attach(tileCall, tileTorch, tileWhistle)

        tileCall.setOnClickListener {
            if (!Messages.dial(requireContext(), "112")) {
                Toast.makeText(requireContext(), R.string.deprem_no_dialer, Toast.LENGTH_LONG).show()
            }
        }

        torch = Torch(requireContext()) { on -> setTileActive(tileTorch, on) }
        tileTorch.setOnClickListener {
            val t = torch ?: return@setOnClickListener
            if (!t.available || !t.set(!t.isOn)) {
                Toast.makeText(requireContext(), R.string.deprem_torch_unavailable, Toast.LENGTH_LONG).show()
            }
        }
        tileWhistle.setOnClickListener {
            if (Whistle.isPlaying) {
                Whistle.stop()
            } else if (!Whistle.start()) {
                Toast.makeText(requireContext(), R.string.deprem_whistle_failed, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(requireContext(), R.string.deprem_whistle_on, Toast.LENGTH_SHORT).show()
            }
            setTileActive(tileWhistle, Whistle.isPlaying)
        }
        setTileActive(tileWhistle, Whistle.isPlaying)

        view.findViewById<MaterialButton>(R.id.btn_pick).apply {
            Press.attach(this)
            setOnClickListener {
                try {
                    pickContact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                } catch (e: ActivityNotFoundException) {
                    addContactManually()
                }
            }
        }
        view.findViewById<MaterialButton>(R.id.btn_add_contact).apply {
            Press.attach(this)
            setOnClickListener { addContactManually() }
        }

        pulse = ObjectAnimator.ofPropertyValuesHolder(
            view.findViewById<View>(R.id.pulse),
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.92f, 1.08f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.92f, 1.08f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 1f, 0.35f)
        ).apply {
            duration = 1400
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.REVERSE
        }
        refresh()
    }

    override fun onStart() {
        super.onStart()
        torch?.start()
        if (ValueAnimator.areAnimatorsEnabled()) pulse?.start()
    }

    override fun onStop() {
        torch?.stop()
        pulse?.cancel()
        super.onStop()
    }

    override fun onDestroyView() {
        cancelLocate?.invoke()
        cancelLocate = null
        super.onDestroyView()
    }

    override fun refresh() {
        if (view == null) return
        renderContacts()
        val ctx = requireContext()
        val last = LocationHelper.lastKnown(ctx)
        status.text = when {
            last != null -> getString(R.string.deprem_loc_last, fmtTime(last), last.accuracy.toInt())
            !LocationHelper.hasPermission(ctx) -> getString(R.string.deprem_loc_hint_permission)
            else -> getString(R.string.deprem_loc_hint)
        }
    }

    private fun fmtTime(l: Location): String =
        Instant.ofEpochMilli(l.time).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm"))

    private fun setupTile(tile: View, icon: Int, label: Int) {
        tile.findViewById<ImageView>(R.id.tile_icon).setImageResource(icon)
        tile.findViewById<TextView>(R.id.tile_label).setText(label)
    }

    private fun setTileActive(tile: View, active: Boolean) {
        val ctx = context ?: return
        val bg = tile.findViewById<View>(R.id.tile_icon_bg)
        val icon = tile.findViewById<ImageView>(R.id.tile_icon)
        if (active) {
            bg.setBackgroundResource(R.drawable.deprem_bg_check_on)
            icon.imageTintList = ColorStateList.valueOf(0xFFFFFFFF.toInt())
        } else {
            bg.setBackgroundResource(R.drawable.deprem_bg_glass_circle)
            icon.imageTintList = ColorStateList.valueOf(Colors.primary(icon))
        }
        tile.contentDescription = tile.findViewById<TextView>(R.id.tile_label).text.toString() +
            if (active) " · " + ctx.getString(R.string.deprem_state_on) else ""
    }

    private fun renderContacts() {
        val ctx = context ?: return
        val list = Store.contacts(ctx)
        contactsList.removeAllViews()
        contactsEmpty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE
        val inf = LayoutInflater.from(ctx)
        val palette = intArrayOf(0xFFEA580C.toInt(), 0xFF2563EB.toInt(), 0xFF16A34A.toInt(), 0xFF7C3AED.toInt(), 0xFFE11D48.toInt())
        list.forEachIndexed { i, c ->
            val row = inf.inflate(R.layout.deprem_row_contact, contactsList, false)
            row.findViewById<TextView>(R.id.avatar).apply {
                text = c.name.trim().take(1).uppercase()
                backgroundTintList = ColorStateList.valueOf(palette[i % palette.size])
            }
            row.findViewById<TextView>(R.id.name).text = c.name
            row.findViewById<TextView>(R.id.phone).text = c.phone
            row.findViewById<View>(R.id.remove).setOnClickListener { confirmRemove(c) }
            contactsList.addView(row)
        }
    }

    private fun confirmRemove(c: Contact) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(getString(R.string.deprem_remove_contact_q, c.name))
            .setNegativeButton(R.string.deprem_cancel, null)
            .setPositiveButton(R.string.deprem_delete) { _, _ ->
                Store.removeContact(requireContext(), c.id)
                renderContacts()
            }
            .show()
    }

    private fun addContactManually() {
        val ctx = requireContext()
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }
        fun field(hint: Int, type: Int): TextInputEditText {
            val layout = TextInputLayout(ctx)
            layout.hint = getString(hint)
            val edit = TextInputEditText(layout.context)
            edit.inputType = type
            edit.maxLines = 1
            layout.addView(edit)
            box.addView(layout, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = (10 * resources.displayMetrics.density).toInt()
            })
            return edit
        }
        val name = field(R.string.deprem_field_contact_name, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        val phone = field(R.string.deprem_field_phone, InputType.TYPE_CLASS_PHONE)
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.deprem_btn_add_contact)
            .setView(box)
            .setNegativeButton(R.string.deprem_cancel, null)
            .setPositiveButton(R.string.deprem_save) { _, _ ->
                val number = phone.text?.toString().orEmpty()
                if (Store.normalize(number).length < 3) {
                    Toast.makeText(ctx, R.string.deprem_phone_invalid, Toast.LENGTH_LONG).show()
                } else {
                    Store.addContact(ctx, name.text?.toString().orEmpty(), number)
                    renderContacts()
                }
            }
            .show()
    }

    private fun chooseVia(kind: Messages.Kind) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.deprem_safe_title)
            .setItems(arrayOf<CharSequence>(getString(R.string.deprem_via_sms), getString(R.string.deprem_via_share))) { _, which ->
                send(kind, if (which == 0) Via.SMS else Via.SHARE)
            }
            .show()
    }

    private fun send(kind: Messages.Kind, via: Via) {
        val ctx = requireContext()
        if (via == Via.SMS && Store.contacts(ctx).isEmpty()) {
            MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.deprem_no_contacts_title)
                .setMessage(R.string.deprem_no_contacts_text)
                .setNegativeButton(R.string.deprem_btn_add_contact) { _, _ -> addContactManually() }
                .setPositiveButton(R.string.deprem_via_share) { _, _ -> send(kind, Via.SHARE) }
                .show()
            return
        }
        pending = kind to via
        if (!LocationHelper.hasPermission(ctx)) {
            locationPermission.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
            return
        }
        continueSend(kind, via)
    }

    private fun continueSend(kind: Messages.Kind, via: Via) {
        val ctx = context ?: return
        if (!LocationHelper.isEnabled(ctx)) {
            MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.deprem_loc_off_title)
                .setMessage(R.string.deprem_loc_off_text)
                .setNegativeButton(R.string.deprem_send_without_location) { _, _ -> deliver(kind, via, LocationHelper.lastKnown(ctx)) }
                .setPositiveButton(R.string.deprem_open_settings) { _, _ ->
                    try {
                        startActivity(Intent(AndroidSettings.ACTION_LOCATION_SOURCE_SETTINGS))
                    } catch (e: ActivityNotFoundException) { }
                }
                .show()
            return
        }
        setLocating(true)
        cancelLocate?.invoke()
        cancelLocate = LocationHelper.get(ctx) { loc ->
            cancelLocate = null
            if (!isAdded) return@get
            setLocating(false)
            if (loc == null) {
                askWithoutLocation(kind, via, R.string.deprem_loc_not_found)
            } else {
                deliver(kind, via, loc)
            }
        }
    }

    private fun askWithoutLocation(kind: Messages.Kind, via: Via, reason: Int) {
        val ctx = context ?: return
        MaterialAlertDialogBuilder(ctx)
            .setTitle(R.string.deprem_loc_problem_title)
            .setMessage(reason)
            .setNegativeButton(R.string.deprem_cancel, null)
            .setPositiveButton(R.string.deprem_send_without_location) { _, _ -> deliver(kind, via, null) }
            .show()
    }

    private fun deliver(kind: Messages.Kind, via: Via, loc: Location?) {
        val ctx = context ?: return
        pending = null
        val text = Messages.build(ctx, kind, loc)
        if (via == Via.SMS) {
            if (!Messages.openSms(ctx, Store.contacts(ctx), text)) Messages.share(ctx, text)
        } else {
            Messages.share(ctx, text)
        }
        refresh()
    }

    private fun setLocating(on: Boolean) {
        progress.visibility = if (on) View.VISIBLE else View.GONE
        sosIcon.visibility = if (on) View.GONE else View.VISIBLE
        if (on) status.setText(R.string.deprem_loc_searching)
    }
}
