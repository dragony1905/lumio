package com.cagri.titresim;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.telephony.TelephonyManager;

import java.util.Set;

public class CallReceiver extends BroadcastReceiver {

    static final String PREFS = "buzzly_ayar";
    static final String KEY_ON = "enabled";
    static final String KEY_ALL = "all";
    static final String KEY_LIST = "kisiler";
    /** Arama bittikten sonra titreşimin süreceği süre (ms). 0 = kapalı. */
    static final String KEY_AFTER = "after_ms";
    static final int DEFAULT_AFTER_MS = 60000;
    /** Telefon sesliyken (zil açık) de titret. */
    static final String KEY_SOUND_ON = "vibrate_when_sound_on";

    private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());

    // Çalma sırasında bizim başlattığımız titreşimin durumu
    private static boolean active = false;     // titreşim başlatıldı
    private static boolean resolved = false;   // numara biliniyordu, kişiye göre desen seçildi
    private static boolean answered = false;   // arama açıldı
    private static Vibe curVibe = Vibe.def();
    private static long until = 0;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;

        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        SharedPreferences sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);

        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            if (!sp.getBoolean(KEY_ON, true)) return;

            // Numara bazı yayınlarda boş gelir; numaralı yayın gelince kişiye göre desen seçilir
            String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
            boolean hasNumber = number != null && !number.isEmpty();

            boolean live = active && System.currentTimeMillis() < until;
            if (live && (resolved || !hasNumber)) return;

            if (soundOn(context) && !sp.getBoolean(KEY_SOUND_ON, true)) return;

            Entry e = find(sp, number);
            if (e == null && !sp.getBoolean(KEY_ALL, false)) return;

            Vibe v = e != null ? e.call : Entry.defaults(sp).call;
            if (vibrateLoop(context, v)) {
                active = true;
                resolved = hasNumber;
                answered = false;
                curVibe = v;
                long token = System.currentTimeMillis();
                until = token + 70000;

                // Telefon sesliyken sistem kendi zil titreşimini birazdan başlatıp bizimkini bastırır.
                // Tekrarlı titreşim her zaman önceliklidir: birkaç kez yeniden başlatıp geri alıyoruz.
                Context app = context.getApplicationContext();
                PendingResult pr = goAsync();
                for (long d : new long[]{600, 1500, 3000}) {
                    MAIN.postDelayed(() -> {
                        if (active && !answered && until == token + 70000) vibrateLoop(app, v);
                    }, d);
                }
                MAIN.postDelayed(pr::finish, 3500);
                // Güvenlik: arama bitişi kaçırılırsa 70 saniyede dur
                MAIN.postDelayed(() -> {
                    if (until == token + 70000) stop(app);
                }, 70000);
            }

        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            // Arama açıldı: titreşim kesilir
            answered = true;
            cancelVibration(context);

        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            boolean wasActive = active && System.currentTimeMillis() < until + 5000;
            boolean wasAnswered = answered;
            Vibe v = curVibe;
            resetState();

            int after = sp.getInt(KEY_AFTER, DEFAULT_AFTER_MS);
            if (wasActive && !wasAnswered && after > 0) {
                // Arama cevaplanmadan bitti: seçilen süre kadar titremeye devam et
                vibrate(context, Patterns.timed(v, after));
            } else {
                cancelVibration(context);
            }
        }
    }

    /** Şu an bir arama için çalma titreşimi sürüyor mu? */
    static boolean isRinging() {
        return active && System.currentTimeMillis() < until;
    }

    static Entry find(SharedPreferences sp, String incoming) {
        String key = last10(incoming);
        if (key.isEmpty()) return null;
        Set<String> set = sp.getStringSet(KEY_LIST, null);
        if (set == null) return null;
        for (String raw : set) {
            Entry e = Entry.parse(raw);
            if (key.equals(last10(e.number))) return e;
        }
        return null;
    }

    // +90 532 123 45 67, 0532 123 45 67 ve 5321234567 aynı sayılır
    static String last10(String s) {
        if (s == null) return "";
        String d = s.replaceAll("\\D", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    /** Zil sesi açık mı (sessiz ya da titreşim modunda değil)? */
    static boolean soundOn(Context c) {
        try {
            android.media.AudioManager am =
                    (android.media.AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
            return am.getRingerMode() == android.media.AudioManager.RINGER_MODE_NORMAL;
        } catch (Exception e) {
            return false;
        }
    }

    /** Deseni durdurulana kadar tekrarlayarak çalar (arama boyunca). */
    static boolean vibrateLoop(Context context, Vibe vb) {
        Vibrator v = (Vibrator) context.getApplicationContext().getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return false;
        Patterns.Wave w = Patterns.loop(vb);
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        v.vibrate(VibrationEffect.createWaveform(w.timings, w.amps, 1), attrs);
        return true;
    }

    /** Telefon titreşim şiddetini ayarlamayı destekliyor mu? */
    static boolean hasAmplitudeControl(Context context) {
        Vibrator v = (Vibrator) context.getApplicationContext().getSystemService(Context.VIBRATOR_SERVICE);
        return v != null && v.hasAmplitudeControl();
    }

    // Alarm olarak titreştiriyoruz: sessiz modu çoğunlukla aşar
    static boolean vibrate(Context context, Patterns.Wave w) {
        Vibrator v = (Vibrator) context.getApplicationContext().getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return false;
        AudioAttributes attrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        v.vibrate(VibrationEffect.createWaveform(w.timings, w.amps, -1), attrs);
        return true;
    }

    static boolean vibrate(Context context, long[] pattern) {
        return vibrate(context, Patterns.simple(pattern));
    }

    /** Ayar penceresinde seçilen titreşimi kısaca dener. */
    static void preview(Context context, Vibe v) {
        vibrate(context, Patterns.preview(v));
    }

    private static void resetState() {
        active = false;
        resolved = false;
        answered = false;
        until = 0;
    }

    private static void cancelVibration(Context context) {
        Vibrator v = (Vibrator) context.getApplicationContext().getSystemService(Context.VIBRATOR_SERVICE);
        if (v != null) v.cancel();
    }

    /** Devam eden tüm titreşimi durdurur. */
    static void stop(Context context) {
        resetState();
        cancelVibration(context);
    }
}
