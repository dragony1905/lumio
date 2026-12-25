package com.dragony.qrokuyucu.ui

import android.content.Context
import androidx.annotation.ColorInt
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.dragony.qrokuyucu.R
import com.dragony.qrokuyucu.data.QrKind

/** Her içerik türünün ikonu, iOS tarzı kutu rengi ve adı. */
object Kinds {

    @DrawableRes
    fun icon(k: QrKind): Int = when (k) {
        QrKind.TEXT -> R.drawable.qr_ic_k_text
        QrKind.URL -> R.drawable.qr_ic_k_url
        QrKind.WIFI -> R.drawable.qr_ic_k_wifi
        QrKind.CONTACT -> R.drawable.qr_ic_k_contact
        QrKind.PHONE -> R.drawable.qr_ic_k_phone
        QrKind.EMAIL -> R.drawable.qr_ic_k_email
        QrKind.SMS -> R.drawable.qr_ic_k_sms
        QrKind.GEO -> R.drawable.qr_ic_k_geo
        QrKind.EVENT -> R.drawable.qr_ic_k_event
        QrKind.PRODUCT -> R.drawable.qr_ic_k_product
        QrKind.BARCODE -> R.drawable.qr_ic_k_barcode
    }

    @ColorInt
    fun color(k: QrKind): Int = when (k) {
        QrKind.TEXT -> 0xFF8E8E93.toInt()
        QrKind.URL -> 0xFF0A84FF.toInt()
        QrKind.WIFI -> 0xFF30B0C7.toInt()
        QrKind.CONTACT -> 0xFFFF9500.toInt()
        QrKind.PHONE -> 0xFF30B158.toInt()
        QrKind.EMAIL -> 0xFF5856D6.toInt()
        QrKind.SMS -> 0xFF34C759.toInt()
        QrKind.GEO -> 0xFFFF3B30.toInt()
        QrKind.EVENT -> 0xFFFF2D55.toInt()
        QrKind.PRODUCT -> 0xFFAF52DE.toInt()
        QrKind.BARCODE -> 0xFF636366.toInt()
    }

    @StringRes
    fun label(k: QrKind): Int = when (k) {
        QrKind.TEXT -> R.string.qr_qk_text
        QrKind.URL -> R.string.qr_qk_url
        QrKind.WIFI -> R.string.qr_qk_wifi
        QrKind.CONTACT -> R.string.qr_qk_contact
        QrKind.PHONE -> R.string.qr_qk_phone
        QrKind.EMAIL -> R.string.qr_qk_email
        QrKind.SMS -> R.string.qr_qk_sms
        QrKind.GEO -> R.string.qr_qk_geo
        QrKind.EVENT -> R.string.qr_qk_event
        QrKind.PRODUCT -> R.string.qr_qk_product
        QrKind.BARCODE -> R.string.qr_qk_barcode
    }

    /** Alan anahtarının ekranda görünen adı (QrField.key). */
    fun fieldLabel(ctx: Context, key: String): String = ctx.getString(
        when (key) {
            "url" -> R.string.qr_qf_url
            "ssid" -> R.string.qr_qf_ssid
            "security" -> R.string.qr_qf_security
            "password" -> R.string.qr_qf_password
            "hidden" -> R.string.qr_qf_hidden
            "name" -> R.string.qr_qf_name
            "phone" -> R.string.qr_qf_phone
            "email" -> R.string.qr_qf_email
            "org" -> R.string.qr_qf_org
            "job" -> R.string.qr_qf_job
            "address" -> R.string.qr_qf_address
            "note" -> R.string.qr_qf_note
            "message" -> R.string.qr_qf_message
            "subject" -> R.string.qr_qf_subject
            "lat" -> R.string.qr_qf_lat
            "lng" -> R.string.qr_qf_lng
            "place" -> R.string.qr_qf_place
            "summary" -> R.string.qr_qf_summary
            "start" -> R.string.qr_qf_start
            "end" -> R.string.qr_qf_end
            "code" -> R.string.qr_qf_code
            else -> R.string.qr_qf_text
        }
    )

    /** "QR_CODE" -> "QR Code", "EAN_13" -> "EAN-13" */
    fun formatName(format: String): String = when (format) {
        "QR_CODE" -> "QR"
        "DATA_MATRIX" -> "Data Matrix"
        "AZTEC" -> "Aztec"
        "PDF_417" -> "PDF417"
        "CODE_128" -> "Code 128"
        "CODE_39" -> "Code 39"
        "CODE_93" -> "Code 93"
        "CODABAR" -> "Codabar"
        else -> format.replace('_', '-')
    }
}
