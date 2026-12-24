package com.cagri.titresim;

/** Bir titreşim ayarı: desen, şiddet (yüzde 10-100) ve hız (0 yavaş, 1 normal, 2 hızlı). */
final class Vibe {

    final int pattern;
    final int level;
    final int speed;

    Vibe(int pattern, int level, int speed) {
        this.pattern = Patterns.safe(pattern);
        this.level = Math.max(10, Math.min(100, level));
        this.speed = Math.max(0, Math.min(2, speed));
    }

    static Vibe def() {
        return new Vibe(0, 70, 1);
    }

    Vibe withPattern(int p) {
        return new Vibe(p, level, speed);
    }

    Vibe withLevel(int l) {
        return new Vibe(pattern, l, speed);
    }

    Vibe withSpeed(int s) {
        return new Vibe(pattern, level, s);
    }

    /** Listede gösterilecek kısa açıklama: "Kalp atışı · %80 · hızlı" */
    String label() {
        String s = Patterns.name(pattern) + L.s(" · %" + level, " · " + level + "%");
        if (speed != 1) s += " · " + Patterns.speedName(speed).toLowerCase(java.util.Locale.ROOT);
        return s;
    }

    /** "desen,şiddet,hız" biçiminde kayıt (alarm ayarları için). */
    String pack() {
        return pattern + "," + level + "," + speed;
    }

    static Vibe unpack(String s, Vibe def) {
        try {
            String[] p = s.split(",");
            return new Vibe(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
        } catch (Exception e) {
            return def;
        }
    }
}
