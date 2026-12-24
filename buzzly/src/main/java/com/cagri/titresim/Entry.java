package com.cagri.titresim;

import android.content.SharedPreferences;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Listedeki bir kişi: ad, numara, arama titreşimi ve mesaj titreşimi.
 * Kayıt biçimi: "ad::numara::v2::aDesen::aŞiddet::aHız::mDesen::mŞiddet::mHız".
 * Eski "ad::numara::desen::güçlü" ve "ad::numara" kayıtları da okunur.
 */
final class Entry {

    /** Listede olmayanlar için varsayılan titreşimin kaydı ("Tüm aramalar/mesajlar" modunda). */
    static final String KEY_DEFAULT = "varsayilan_titresim";

    private static final Pattern V2 = Pattern.compile(
            "^(.*)::([^:]*)::v2::(\\d+)::(\\d+)::(\\d+)::(\\d+)::(\\d+)::(\\d+)$");
    private static final Pattern V1 = Pattern.compile("^(.*)::([^:]*)::(\\d+)::([01])$");

    final String name;
    final String number;
    final Vibe call;
    final Vibe msg;

    Entry(String name, String number, Vibe call, Vibe msg) {
        this.name = name == null ? "" : name;
        this.number = number == null ? "" : number;
        this.call = call == null ? Vibe.def() : call;
        this.msg = msg == null ? Vibe.def() : msg;
    }

    static Entry blank(String name, String number) {
        return new Entry(name, number, Vibe.def(), Vibe.def());
    }

    Entry withNameNumber(String n, String num) {
        return new Entry(n, num, call, msg);
    }

    Entry withVibes(Vibe c, Vibe m) {
        return new Entry(name, number, c, m);
    }

    static Entry parse(String raw) {
        if (raw == null) return blank("", "");
        Matcher m = V2.matcher(raw);
        if (m.matches()) {
            return new Entry(m.group(1), m.group(2),
                    new Vibe(i(m.group(3)), i(m.group(4)), i(m.group(5))),
                    new Vibe(i(m.group(6)), i(m.group(7)), i(m.group(8))));
        }
        m = V1.matcher(raw);
        if (m.matches()) {
            // Eski kayıt: tek desen ve "güçlü" seçeneği
            Vibe v = new Vibe(i(m.group(3)), "1".equals(m.group(4)) ? 100 : 70, 1);
            return new Entry(m.group(1), m.group(2), v, v);
        }
        int cut = raw.indexOf("::");
        if (cut < 0) return blank(raw, "");
        return blank(raw.substring(0, cut), raw.substring(cut + 2));
    }

    private static int i(String s) {
        try {
            return Integer.parseInt(s);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    String serialize() {
        return name + "::" + number + "::v2::"
                + call.pattern + "::" + call.level + "::" + call.speed + "::"
                + msg.pattern + "::" + msg.level + "::" + msg.speed;
    }

    /** Listede olmayanlar için kullanılan varsayılan titreşimler. */
    static Entry defaults(SharedPreferences sp) {
        String raw = sp.getString(KEY_DEFAULT, "");
        return raw.isEmpty() ? blank("", "") : parse(raw);
    }
}
