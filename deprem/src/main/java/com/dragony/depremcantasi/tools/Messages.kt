package com.dragony.depremcantasi.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.location.Location
import android.net.Uri
import android.os.Build
import com.dragony.depremcantasi.LocaleHelper
import com.dragony.depremcantasi.R
import com.dragony.depremcantasi.data.Contact
import com.dragony.depremcantasi.data.Settings
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Hazır mesajları oluşturur ve telefonun kendi SMS / paylaşım ekranını açar.
 * Uygulama kendisi SMS göndermez, arama yapmaz: son adımı her zaman kullanıcı atar.
 */
object Messages {
    enum class Kind { SOS, SAFE }

    fun mapsLink(loc: Location): String =
        "https://maps.google.com/?q=" +
            String.format(Locale.ROOT, "%.6f,%.6f", loc.latitude, loc.longitude)

    fun build(context: Context, kind: Kind, loc: Location?): String {
        val ctx = LocaleHelper.wrap(context)
        val sb = StringBuilder()
        sb.append(ctx.getString(if (kind == Kind.SOS) R.string.deprem_msg_sos else R.string.deprem_msg_safe))
        if (loc != null) {
            val time = Instant.ofEpochMilli(loc.time).atZone(ZoneId.systemDefault())
                .format(DateTimeFormatter.ofPattern("HH:mm"))
            sb.append("\n").append(ctx.getString(R.string.deprem_msg_location, mapsLink(loc)))
            sb.append("\n").append(ctx.getString(R.string.deprem_msg_accuracy, loc.accuracy.toInt(), time))
        } else {
            sb.append("\n").append(ctx.getString(R.string.deprem_msg_no_location))
        }
        val note = Settings.note(ctx)
        if (note.isNotBlank()) sb.append("\n").append(ctx.getString(R.string.deprem_msg_note, note))
        val name = Settings.myName(ctx)
        if (name.isNotBlank()) sb.append("\n— ").append(name)
        return sb.toString()
    }

    /** Kayıtlı yakınlara hazır SMS ekranını açar. */
    fun openSms(ctx: Context, contacts: List<Contact>, text: String): Boolean {
        // Samsung'un mesaj uygulaması numaraları virgülle ayırır, diğerleri noktalı virgülle
        val sep = if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) "," else ";"
        val numbers = contacts.joinToString(sep) { it.phone.filter { c -> c.isDigit() || c == '+' } }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$numbers"))
            .putExtra("sms_body", text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            ctx.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            false
        }
    }

    /** WhatsApp, Telegram vb. için paylaşım menüsü. */
    fun share(ctx: Context, text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        ctx.startActivity(
            Intent.createChooser(send, ctx.getString(R.string.deprem_share_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Çeviriciyi numara yazılı olarak açar; aramayı kullanıcı başlatır. */
    fun dial(ctx: Context, number: String): Boolean = try {
        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}
