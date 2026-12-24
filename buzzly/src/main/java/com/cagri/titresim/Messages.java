package com.cagri.titresim;

import android.app.Notification;
import android.app.Person;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** SMS ve mesaj uygulaması bildirimleri için ortak mantık. */
final class Messages {

    static final String KEY_MSG_ON = "msg_on";       // mesajlarda titret (ana anahtar)
    static final String KEY_SMS = "msg_sms";         // SMS dinlensin
    static final String KEY_MSG_ALL = "msg_all";     // listede olmayanlar da titretsin
    static final String KEY_APPS_OFF = "apps_off";   // kapatılan uygulamaların paket adları
    static final String KEY_RECENT = "recent_notifs"; // son bildirimlerin gönderici adları (mesaj metni saklanmaz)

    static final String[] APP_NAMES = {
            "WhatsApp", "WhatsApp Business", "Telegram", "Instagram", "Instagram Lite",
            "Messenger", "Signal"
    };
    static final String[] APP_PKGS = {
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger",
            "com.instagram.android", "com.instagram.lite",
            "com.facebook.orca", "org.thoughtcrime.securesms"
    };

    private static final Locale TR = Locale.forLanguageTag("tr-TR");
    private static final int RECENT_MAX = 15;

    private Messages() {
    }

    static boolean isSupportedApp(String pkg) {
        return appName(pkg) != null;
    }

    static String appName(String pkg) {
        for (int i = 0; i < APP_PKGS.length; i++) {
            if (APP_PKGS[i].equals(pkg)) return APP_NAMES[i];
        }
        return null;
    }

    /**
     * Bildirimden olası gönderici adlarını çıkarır. Uygulamalar adı farklı yerlere koyar:
     * başlık, sohbet başlığı, MessagingStyle göndericileri ya da "ad: mesaj" /
     * "ad sana bir mesaj gönderdi" biçimindeki metin.
     */
    @SuppressWarnings("deprecation")
    static List<String> candidates(Bundle ex, String appName) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String title = str(ex.getCharSequence(Notification.EXTRA_TITLE));
        String conv = str(ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE));
        String text = str(ex.getCharSequence(Notification.EXTRA_TEXT));

        add(out, title);
        add(out, conv);
        add(out, beforeColon(title));

        Parcelable[] msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES);
        if (msgs != null) {
            for (Parcelable p : msgs) {
                if (!(p instanceof Bundle)) continue;
                Bundle b = (Bundle) p;
                add(out, str(b.getCharSequence("sender")));
                if (Build.VERSION.SDK_INT >= 28) {
                    Object person = b.get("sender_person");
                    if (person instanceof Person) add(out, str(((Person) person).getName()));
                }
            }
        }

        add(out, beforeColon(text));
        String low = text.toLowerCase(TR);
        String[] keys = {" sana ", " size ", " seni ", " sent you", " sent a ", " mesaj gönderdi",
                " bir mesaj", " replied", " yanıtladı", " is typing", " yazıyor"};
        for (String k : keys) {
            int i = low.indexOf(k);
            if (i > 0 && i <= 40) add(out, text.substring(0, i));
        }

        // Uygulamanın kendi adı gönderici değildir
        List<String> res = new ArrayList<>();
        for (String s : out) {
            if (appName != null && norm(s).equals(norm(appName))) continue;
            if (norm(s).equals("instagram") || norm(s).equals("whatsapp")) continue;
            res.add(s);
        }
        return res;
    }

    private static String beforeColon(String s) {
        int c = s.indexOf(':');
        return c > 0 && c <= 40 ? s.substring(0, c) : "";
    }

    private static void add(Set<String> out, String s) {
        if (s == null) return;
        String t = s.trim();
        if (!t.isEmpty() && t.length() <= 60) out.add(t);
    }

    private static String str(CharSequence cs) {
        return cs == null ? "" : cs.toString().trim();
    }

    /** Olası adlardan biri listedeki bir kişiyle eşleşiyor mu? */
    static Entry findByCandidates(SharedPreferences sp, List<String> cands) {
        for (String c : cands) {
            Entry e = findByName(sp, c);
            if (e != null) return e;
        }
        return null;
    }

    /** Ada göre listedeki kişiyi bulur. "Ali (3 mesaj)" gibi sayaçlar ve baştaki @ yok sayılır. */
    static Entry findByName(SharedPreferences sp, String title) {
        String t = norm(title);
        if (t.isEmpty()) return null;
        Set<String> set = sp.getStringSet(CallReceiver.KEY_LIST, null);
        if (set == null) return null;
        for (String raw : set) {
            Entry e = Entry.parse(raw);
            if (e.name.trim().isEmpty()) continue;
            if (t.equals(norm(e.name))) return e;
            // Bir kişiye birden fazla ad yazılabilir: "Ali;ali_yilmaz"
            if (e.name.indexOf(';') >= 0) {
                for (String part : e.name.split(";")) {
                    if (!part.trim().isEmpty() && t.equals(norm(part))) return e;
                }
            }
        }
        return null;
    }

    static String norm(String s) {
        if (s == null) return "";
        String x = s.replaceAll("\\s*\\(\\d+[^)]*\\)\\s*$", "").trim();
        if (x.startsWith("@")) x = x.substring(1);
        x = x.replaceAll("\\s+", " ");
        return x.toLowerCase(TR);
    }

    /** Son bildirimlerin uygulama ve gönderici adlarını saklar (mesaj metni saklanmaz). */
    static void logRecent(SharedPreferences sp, String app, List<String> names, Entry match) {
        try {
            JSONArray old = new JSONArray(sp.getString(KEY_RECENT, "[]"));
            JSONArray arr = new JSONArray();
            JSONObject o = new JSONObject();
            o.put("t", System.currentTimeMillis());
            o.put("app", app);
            o.put("names", new JSONArray(names));
            o.put("match", match == null ? "" : match.name.replace(";", " · "));
            arr.put(o);
            for (int i = 0; i < old.length() && arr.length() < RECENT_MAX; i++) arr.put(old.get(i));
            sp.edit().putString(KEY_RECENT, arr.toString()).apply();
        } catch (Exception ignored) {
            // kayıt yardımcıdır, hata önemli değil
        }
    }

    static JSONArray recent(SharedPreferences sp) {
        try {
            return new JSONArray(sp.getString(KEY_RECENT, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    /** Kişiye göre kısa titreşim verir. e boşsa "tüm mesajlar" modu açık olmalıdır. */
    static void fire(Context c, SharedPreferences sp, Entry e) {
        if (!sp.getBoolean(CallReceiver.KEY_ON, true)) return;
        if (!sp.getBoolean(KEY_MSG_ON, true)) return;
        if (e == null && !sp.getBoolean(KEY_MSG_ALL, false)) return;
        if (CallReceiver.isRinging()) return; // arama çalarken araya girme

        if (CallReceiver.soundOn(c) && !sp.getBoolean(CallReceiver.KEY_SOUND_ON, true)) return;

        Vibe v = e != null ? e.msg : Entry.defaults(sp).msg;
        Context app = c.getApplicationContext();
        CallReceiver.vibrate(app, Patterns.message(v));
        // Sistemin bildirim titreşimi bizimkini kesebilir: kısa bir süre sonra tekrar çal
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (!CallReceiver.isRinging()) CallReceiver.vibrate(app, Patterns.message(v));
        }, 700);
    }
}
