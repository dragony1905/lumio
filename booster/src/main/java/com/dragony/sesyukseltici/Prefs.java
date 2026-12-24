package com.dragony.sesyukseltici;

import android.content.Context;
import android.content.SharedPreferences;

/** Tüm ayarlar tek yerde. Boost 0..2000 (%), efekt güçleri 0..1000, EQ bantları milibel. */
final class Prefs {
    static final int MAX_BOOST = 2000;
    static final int HIGH = 200;
    /** %200'e kadar her %10 = +1 dB; üstü yavaşlar, %2000 = +30 dB. */
    static int gainMb(int v) { return v <= HIGH ? v * 10 : 2000 + (v - HIGH) * 1000 / (MAX_BOOST - HIGH); }
    static int step(int v, int dir) { return v + dir * ((dir > 0 ? v >= HIGH : v > HIGH) ? 100 : 10); }

    static SharedPreferences of(Context c) { return c.getSharedPreferences("booster_ayarlar", Context.MODE_PRIVATE); }
    static final int SAFE = 60;
    static int limit(Context c) { return of(c).getBoolean("extremeOk", false) ? MAX_BOOST : of(c).getBoolean("loudOk", false) ? HIGH : SAFE; }
    static int boost(Context c) { return of(c).getInt("boost", 30); }
    static void setBoost(Context c, int v) { of(c).edit().putInt("boost", Math.max(0, Math.min(MAX_BOOST, v))).apply(); }
}
