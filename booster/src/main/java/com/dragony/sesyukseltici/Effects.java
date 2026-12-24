package com.dragony.sesyukseltici;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.audiofx.AudioEffect;
import android.media.audiofx.BassBoost;
import android.media.audiofx.DynamicsProcessing;
import android.media.audiofx.Equalizer;
import android.media.audiofx.LoudnessEnhancer;
import android.media.audiofx.Virtualizer;
import android.os.Build;

/**
 * Bir ses oturumuna bağlı efekt zinciri. Oturum 0 = telefonun genel çıkışı.
 * Her efekt ayrı try içinde: cihaz birini desteklemese de diğerleri çalışır.
 */
final class Effects {
    private LoudnessEnhancer loudness;
    private DynamicsProcessing dynamics;
    private Equalizer eq;
    private BassBoost bass;
    private Virtualizer virtualizer;
    final boolean alternative;

    Effects(int session, boolean wantAlternative) {
        boolean alt = false;
        if (wantAlternative && Build.VERSION.SDK_INT >= 28) {
            try { dynamics = new DynamicsProcessing(session); alt = true; } catch (Throwable ignored) { }
        }
        if (dynamics == null) {
            try { loudness = new LoudnessEnhancer(session); }
            catch (Throwable e) {
                if (Build.VERSION.SDK_INT >= 28) {
                    try { dynamics = new DynamicsProcessing(session); alt = true; } catch (Throwable ignored) { }
                }
            }
        }
        alternative = alt;
        try { eq = new Equalizer(0, session); } catch (Throwable ignored) { }
        try { bass = new BassBoost(0, session); } catch (Throwable ignored) { }
        try { virtualizer = new Virtualizer(0, session); } catch (Throwable ignored) { }
    }

    boolean canBoost() { return loudness != null || dynamics != null; }

    void apply(Context c) {
        SharedPreferences p = Prefs.of(c);
        int mb = Prefs.gainMb(Prefs.boost(c));
        if (loudness != null) try { loudness.setTargetGain(mb); toggle(loudness, mb > 0); } catch (Throwable ignored) { }
        if (dynamics != null && Build.VERSION.SDK_INT >= 28) try {
            dynamics.setInputGainAllChannelsTo(mb / 100f);
            toggle(dynamics, mb > 0);
        } catch (Throwable ignored) { }
        if (eq != null) try {
            short[] range = eq.getBandLevelRange();
            boolean any = false;
            for (short i = 0; i < eq.getNumberOfBands(); i++) {
                int v = Math.max(range[0], Math.min(range[1], p.getInt("eq" + i, 0)));
                eq.setBandLevel(i, (short) v);
                any |= v != 0;
            }
            toggle(eq, any);
        } catch (Throwable ignored) { }
        if (bass != null) try {
            int v = p.getInt("bass", 0);
            bass.setStrength((short) v); toggle(bass, v > 0);
        } catch (Throwable ignored) { }
        if (virtualizer != null) try {
            int v = p.getInt("virt", 0);
            virtualizer.setStrength((short) v); toggle(virtualizer, v > 0);
        } catch (Throwable ignored) { }
    }

    private static void toggle(AudioEffect e, boolean on) { if (e.getEnabled() != on) e.setEnabled(on); }

    void release() {
        for (AudioEffect e : new AudioEffect[]{loudness, dynamics, eq, bass, virtualizer}) {
            if (e != null) try { e.setEnabled(false); e.release(); } catch (Throwable ignored) { }
        }
    }
}
