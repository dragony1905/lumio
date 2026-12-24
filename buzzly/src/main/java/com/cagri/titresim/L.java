package com.cagri.titresim;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Locale;

/**
 * Basit dil desteği (Türkçe / English). Varsayılan: telefonun dili Türkçeyse Türkçe, değilse İngilizce.
 * Uygulama içinden elle de seçilebilir.
 */
final class L {

    static final String KEY_LANG = "lang"; // "" = otomatik, "tr", "en"

    private static boolean tr = !"en".equals(Locale.getDefault().getLanguage())
            && "tr".equals(Locale.getDefault().getLanguage());

    private L() {
    }

    static void init(Context c) {
        SharedPreferences sp = c.getSharedPreferences(CallReceiver.PREFS, Context.MODE_PRIVATE);
        String l = sp.getString(KEY_LANG, "");
        if (l.isEmpty()) l = Locale.getDefault().getLanguage();
        tr = "tr".equals(l);
    }

    static boolean isTr() {
        return tr;
    }

    static String s(String trText, String enText) {
        return tr ? trText : enText;
    }
}
