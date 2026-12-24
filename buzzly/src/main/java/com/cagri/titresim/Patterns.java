package com.cagri.titresim;

import java.util.ArrayList;
import java.util.List;

/**
 * Titreşim desenleri. Her desen bir "titre / dur" döngüsüdür; döngü hız ayarıyla uzar ya da kısalır,
 * şiddet ayarıyla da titreşimin gücü (genlik) değişir.
 */
final class Patterns {

    static final String[] NAMES = {
            "Klasik",
            "Kısa kısa",
            "Uzun",
            "Çift vuruş",
            "Kalp atışı",
            "Hızlı titreşim",
            "SOS",
            "Dalga",
            "Tık tık"
    };

    private static final String[] NAMES_EN = {
            "Classic",
            "Short bursts",
            "Long",
            "Double tap",
            "Heartbeat",
            "Rapid",
            "SOS",
            "Wave",
            "Tick tick"
    };

    static final int COUNT = NAMES.length;
    static final int SOS = 6;

    private static final String[] SPEEDS_TR = {"Yavaş", "Normal", "Hızlı"};
    private static final String[] SPEEDS_EN = {"Slow", "Normal", "Fast"};

    /** Desenin seçili dildeki adı. */
    static String name(int id) {
        return L.isTr() ? NAMES[safe(id)] : NAMES_EN[safe(id)];
    }

    static String[] names() {
        String[] out = new String[COUNT];
        for (int i = 0; i < COUNT; i++) out[i] = name(i);
        return out;
    }

    static String speedName(int s) {
        int i = Math.max(0, Math.min(2, s));
        return L.isTr() ? SPEEDS_TR[i] : SPEEDS_EN[i];
    }
    private static final float[] SPEED_FACTOR = {1.6f, 1f, 0.6f};

    // Süreler (ms). Çift sıralar titreşim, tek sıralar duraklama (LEVELS verilmemişse).
    private static final long[][] CYCLES = {
            {900, 500},
            {200, 150, 200, 150, 200, 900},
            {2000, 700},
            {400, 150, 400, 900},
            {120, 100, 220, 900},
            {120, 80},
            {150, 150, 150, 150, 150, 400,
                    450, 150, 450, 150, 450, 400,
                    150, 150, 150, 150, 150, 1000},
            {100, 100, 100, 100, 100, 100, 100, 100, 100, 100, 350},
            {40, 160, 40, 700}
    };

    // Adım başına şiddet çarpanı (0 = duraklama). null: titre/dur sırayla.
    private static final float[][] LEVELS = {
            null, null, null, null, null, null, null,
            {0.2f, 0.4f, 0.6f, 0.8f, 1f, 1f, 0.8f, 0.6f, 0.4f, 0.2f, 0f},
            null
    };

    /** Titreşim dalgası: süreler ve her sürenin şiddeti (0-255). */
    static final class Wave {
        final long[] timings;
        final int[] amps;

        Wave(long[] timings, int[] amps) {
            this.timings = timings;
            this.amps = amps;
        }
    }

    private Patterns() {
    }

    static int safe(int id) {
        return id < 0 || id >= COUNT ? 0 : id;
    }

    /** Arama boyunca çalacak uzun desen (en fazla yaklaşık 65 saniye). */
    static Wave ring(Vibe v) {
        return build(v, 65000, 400);
    }

    /** Desenin tek döngüsü (başta 0 bekleme ile); tekrarlı çalmak için. */
    static Wave loop(Vibe v) {
        return build(v, 1, 1000);
    }

    /** Mesaj geldiğinde verilecek kısa desen (yaklaşık 3,5 saniye). */
    static Wave message(Vibe v) {
        return build(v, 3500, 120);
    }

    /** Verilen süre boyunca sürecek desen (kaçan arama, acil durum). */
    static Wave timed(Vibe v, long ms) {
        return build(v, ms, 10000);
    }

    /** Ayar penceresinde denemek için kısa desen. */
    static Wave preview(Vibe v) {
        return build(v, 2500, 80);
    }

    /** Basit açık/kapalı desenden tam şiddetli dalga (test düğmesi için). */
    static Wave simple(long[] timings) {
        int[] a = new int[timings.length];
        for (int i = 1; i < timings.length; i += 2) a[i] = 255;
        return new Wave(timings, a);
    }

    private static Wave build(Vibe v, long maxMs, int maxEntries) {
        long[] cycle = CYCLES[v.pattern];
        float[] lv = LEVELS[v.pattern];
        float f = SPEED_FACTOR[v.speed];
        int top = Math.max(1, Math.min(255, Math.round(255 * v.level / 100f)));

        List<Long> t = new ArrayList<>();
        List<Integer> a = new ArrayList<>();
        t.add(0L); // başlangıçta bekleme yok
        a.add(0);
        long total = 0;
        do {
            for (int i = 0; i < cycle.length; i++) {
                long d = Math.max(20, Math.round(cycle[i] * f));
                float fac = lv != null ? lv[i] : (i % 2 == 0 ? 1f : 0f);
                t.add(d);
                a.add(fac <= 0 ? 0 : Math.max(1, Math.round(top * fac)));
                total += d;
            }
        } while (total < maxMs && t.size() + cycle.length <= maxEntries);

        long[] ta = new long[t.size()];
        int[] aa = new int[a.size()];
        for (int i = 0; i < ta.length; i++) {
            ta[i] = t.get(i);
            aa[i] = a.get(i);
        }
        return new Wave(ta, aa);
    }
}
