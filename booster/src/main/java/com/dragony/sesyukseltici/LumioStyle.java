package com.dragony.sesyukseltici;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsetsController;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.dragony.lumio.core.LumioPrefs;

/**
 * Lumio'nun ortak görünümü (mod, renk teması, Inter yazı tipi, Liquid Glass yüzeyler) Ses Yükseltici ekranı için.
 * Mod ve renk LumioPrefs'ten okunur; "system" modunda telefonun gece ayarı izlenir.
 * Düz siyah / düz beyaz modlarda yüzeyler opaktır ve arkadaki renkli ışıklar çizilmez.
 */
final class LumioStyle {

    /** LumioPrefs.accents ile aynı sıra: ocean, teal, lavender, rose, sunset */
    private static final String[] ACCENT_IDS = {"ocean", "teal", "lavender", "rose", "sunset"};
    /** Her renk teması: ana renk, ikinci renk, iki ışık rengi daha (Lumio ile aynı) */
    private static final int[][] ACCENTS = {
            {0xFF2563EB, 0xFF06B6D4, 0xFF818CF8, 0xFF38BDF8},
            {0xFF0D9488, 0xFF34D399, 0xFF22D3EE, 0xFFA3E635},
            {0xFF7C3AED, 0xFFEC4899, 0xFF6366F1, 0xFFC084FC},
            {0xFFE11D48, 0xFFF472B6, 0xFFFB923C, 0xFFA855F7},
            {0xFFEA580C, 0xFFF59E0B, 0xFFEF4444, 0xFFF472B6},
    };
    private static final int[] ACCENT_STYLES = {
            R.style.Booster_Accent_Ocean, R.style.Booster_Accent_Teal, R.style.Booster_Accent_Lavender,
            R.style.Booster_Accent_Rose, R.style.Booster_Accent_Sunset,
    };

    private static final Typeface[] FONTS = new Typeface[4];

    /** light, dark, black, white */
    final String mode;
    final boolean dark;
    /** Düz siyah / düz beyaz: opak yüzeyler, ışık yok */
    final boolean plain;
    /** Ekran açıldığındaki tema damgası; değişince ekran yeniden çizilir */
    final String stamp;

    final int accent, accent2, accentText;
    final int bgTop, bgBottom;
    final int cardFill, cardStroke, cardSheen;
    final int controlFill, controlStroke;
    final int text, muted, track, ripple;
    final int ok, warn, danger;
    final int[] blobs;

    private final Context ctx;
    private final int accentIndex;

    private LumioStyle(Context c) {
        ctx = c;
        mode = resolveMode(c);
        dark = "dark".equals(mode) || "black".equals(mode);
        plain = "black".equals(mode) || "white".equals(mode);
        stamp = currentStamp(c);

        accentIndex = accentIndex(c);
        int[] a = ACCENTS[accentIndex];
        accent = a[0];
        accent2 = a[1];
        accentText = dark ? blend(a[0], 0xFFFFFFFF, 0.35f) : a[0];
        int blobAlpha = dark ? 0x66 : 0x59;
        blobs = new int[]{withAlpha(a[0], blobAlpha), withAlpha(a[1], blobAlpha),
                withAlpha(a[2], blobAlpha), withAlpha(a[3], blobAlpha)};

        danger = 0xFFE11D48;
        switch (mode) {
            case "black":
                bgTop = 0xFF000000;
                bgBottom = 0xFF000000;
                cardFill = 0xFF111113;
                cardStroke = 0xFF232327;
                cardSheen = 0x00000000;
                controlFill = 0xFF1C1C1E;
                controlStroke = 0xFF2C2C2E;
                text = 0xFFF5F5F7;
                muted = 0xFF8E8E93;
                track = 0xFF39393D;
                ripple = 0x33FFFFFF;
                ok = 0xFF34D399;
                warn = 0xFFFBBF24;
                break;
            case "white":
                bgTop = 0xFFFFFFFF;
                bgBottom = 0xFFFFFFFF;
                cardFill = 0xFFF2F2F7;
                cardStroke = 0xFFE5E5EA;
                cardSheen = 0x00000000;
                controlFill = 0xFFFFFFFF;
                controlStroke = 0xFFE5E5EA;
                text = 0xFF111114;
                muted = 0xFF6C6C70;
                track = 0xFFD1D1D6;
                ripple = 0x1F000000;
                ok = 0xFF059669;
                warn = 0xFFB45309;
                break;
            case "dark":
                bgTop = 0xFF0C0E16;
                bgBottom = 0xFF05060A;
                cardFill = 0x1FFFFFFF;
                cardStroke = 0x2EFFFFFF;
                cardSheen = 0x26FFFFFF;
                controlFill = 0x14FFFFFF;
                controlStroke = 0x29FFFFFF;
                text = 0xFFF5F6FA;
                muted = 0xFF9EA2B0;
                track = 0xFF39393D;
                ripple = 0x33FFFFFF;
                ok = 0xFF34D399;
                warn = 0xFFFBBF24;
                break;
            default: // light
                bgTop = 0xFFF5F7FC;
                bgBottom = 0xFFE8ECF5;
                cardFill = 0x8CFFFFFF;
                cardStroke = 0xB3FFFFFF;
                cardSheen = 0x73FFFFFF;
                controlFill = 0x80FFFFFF;
                controlStroke = 0x1F0B0C12;
                text = 0xFF0B0C12;
                muted = 0xFF676C7B;
                track = 0xFFDDE0E8;
                ripple = 0x1F000000;
                ok = 0xFF059669;
                warn = 0xFFB45309;
                break;
        }
    }

    /* ---------------- Tema ---------------- */

    /** super.onCreate'ten ÖNCE çağır: mod temasını ve renk temasını etkinliğe uygular. */
    static LumioStyle install(Activity a) {
        LumioStyle s = new LumioStyle(a);
        a.setTheme(s.modeStyle());
        a.getTheme().applyStyle(ACCENT_STYLES[s.accentIndex], true);
        return s;
    }

    /** Ortak ayarlardan bugünkü damga (mod + renk). */
    static String currentStamp(Context c) {
        return LumioPrefs.INSTANCE.stamp(c);
    }

    /** Ekran açıldığından beri tema başka yerde değiştiyse true. */
    boolean changed(Context c) {
        return !stamp.equals(currentStamp(c));
    }

    private int modeStyle() {
        switch (mode) {
            case "dark":
                return R.style.Booster_Mode_Dark;
            case "black":
                return R.style.Booster_Mode_Black;
            case "white":
                return R.style.Booster_Mode_White;
            default:
                return R.style.Booster_Mode_Light;
        }
    }

    private static String resolveMode(Context c) {
        String m = LumioPrefs.INSTANCE.themeMode(c);
        if ("light".equals(m) || "dark".equals(m) || "black".equals(m) || "white".equals(m)) return m;
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES ? "dark" : "light";
    }

    private static int accentIndex(Context c) {
        String id = LumioPrefs.INSTANCE.accent(c);
        for (int i = 0; i < ACCENT_IDS.length; i++) {
            if (ACCENT_IDS[i].equals(id)) return i;
        }
        return 0; // bilinmeyen renk: ocean
    }

    /** Durum ve gezinme çubuklarını arka plana uydurur. */
    void styleWindow(Activity a) {
        bars(a, bgTop, bgBottom, !dark);
    }

    @SuppressWarnings("deprecation")
    static void bars(Activity a, int statusColor, int navColor, boolean lightIcons) {
        Window w = a.getWindow();
        // Pencerenin kök görünümünü önce oluştur: setContentView'dan önce çağrılınca
        // getInsetsController() Android 11+ üzerinde çöküyordu
        w.getDecorView();
        w.setStatusBarColor(statusColor);
        w.setNavigationBarColor(navColor);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = w.getInsetsController();
            if (c != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                c.setSystemBarsAppearance(lightIcons ? mask : 0, mask);
            }
        } else {
            View d = w.getDecorView();
            int f = d.getSystemUiVisibility();
            f = lightIcons ? (f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            if (Build.VERSION.SDK_INT >= 27) {
                f = lightIcons ? (f | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
                        : (f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
            }
            d.setSystemUiVisibility(f);
        }
    }

    /** İçeriği arka plan rengiyle ve (düz modlar hariç) süzülen renkli ışıklarla sarar. */
    FrameLayout wrap(View content) {
        FrameLayout f = new FrameLayout(ctx);
        f.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{bgTop, bgBottom}));
        if (!plain) {
            f.addView(new LumioBlobs(ctx, blobs), new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        f.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return f;
    }

    /* ---------------- Yazı tipi (Inter) ---------------- */

    Typeface regular() {
        return font(0, R.font.inter_regular, Typeface.DEFAULT);
    }

    Typeface medium() {
        return font(1, R.font.inter_medium, Typeface.DEFAULT);
    }

    Typeface semibold() {
        return font(2, R.font.inter_semibold, Typeface.DEFAULT_BOLD);
    }

    Typeface bold() {
        return font(3, R.font.inter_bold, Typeface.DEFAULT_BOLD);
    }

    private Typeface font(int slot, int res, Typeface fallback) {
        if (FONTS[slot] == null) {
            Typeface t = null;
            try {
                t = ctx.getResources().getFont(res);
            } catch (Exception ignored) {
            }
            FONTS[slot] = t != null ? t : fallback;
        }
        return FONTS[slot];
    }

    /* ---------------- Liquid Glass yüzeyler ---------------- */

    /** Cam kart: yarı saydam dolgu, 1dp açık kenar ve üstten sönen parlaklık. */
    Drawable card(int radiusDp) {
        float r = dp(radiusDp);
        GradientDrawable base = new GradientDrawable();
        base.setShape(GradientDrawable.RECTANGLE);
        base.setCornerRadius(r);
        base.setColor(cardFill);
        base.setStroke(dp(1), cardStroke);
        if (plain) return base;
        GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{cardSheen, cardSheen & 0x00FFFFFF, cardSheen & 0x00FFFFFF});
        sheen.setShape(GradientDrawable.RECTANGLE);
        sheen.setCornerRadius(r);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{base, sheen});
        int inset = dp(1);
        ld.setLayerInset(1, inset, inset, inset, inset);
        return ld;
    }

    /** Kart içindeki ikincil düğme / alan zemini: hafif cam dolgu ve ince kenar. */
    GradientDrawable control(int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(dp(radiusDp));
        g.setColor(controlFill);
        g.setStroke(dp(1), controlStroke);
        return g;
    }

    /** Ana düğme zemini: renk temasının iki renginden geçiş. */
    GradientDrawable accentFill(int radiusDp) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{accent, accent2});
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    GradientDrawable solid(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    /** Dokununca dalga efekti veren zemin. */
    RippleDrawable ripple(Drawable content) {
        return new RippleDrawable(ColorStateList.valueOf(ripple), content, null);
    }

    /** Basınca hafifçe küçülüp yaylanarak geri gelir; tıklamayı engellemez. */
    @SuppressLint("ClickableViewAccessibility")
    static void press(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.97f).scaleY(0.97f).setDuration(110)
                            .setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(380)
                            .setInterpolator(new OvershootInterpolator(2.4f)).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /* ---------------- Kontroller ---------------- */

    /** iOS tarzı yuvarlak anahtar: renk temasıyla dolan hap şeklinde iz, beyaz yuvarlak topuz. */
    void styleSwitch(Switch s) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(0xFFFFFFFF);
        if (!dark) dot.setStroke(Math.max(1, dp(1) / 2), 0x1F000000);
        dot.setSize(dp(26), dp(26));
        LayerDrawable thumb = new LayerDrawable(new Drawable[]{dot});
        int in = dp(3);
        thumb.setLayerInset(0, in, in, in, in);

        StateListDrawable trackSl = new StateListDrawable();
        trackSl.addState(new int[]{-android.R.attr.state_enabled}, pill(withAlpha(track, 0x80)));
        trackSl.addState(new int[]{android.R.attr.state_checked}, pill(accent));
        trackSl.addState(new int[]{}, pill(track));

        s.setThumbDrawable(thumb);
        s.setTrackDrawable(trackSl);
        s.setThumbTintList(null);
        s.setTrackTintList(null);
        s.setTypeface(regular());
    }

    private GradientDrawable pill(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(color);
        g.setCornerRadius(dp(16));
        g.setSize(dp(52), dp(32));
        return g;
    }

    /** Kaydırıcıyı renk temasıyla boyar. */
    void styleSeekBar(SeekBar sb) {
        sb.setProgressTintList(ColorStateList.valueOf(accent));
        sb.setThumbTintList(ColorStateList.valueOf(accent));
        sb.setProgressBackgroundTintList(ColorStateList.valueOf(dark ? 0xFF8E8E93 : 0xFF9AA0AE));
    }

    /** Seçim düğmesini renk temasıyla boyar. */
    void styleRadio(CompoundButton b) {
        b.setButtonTintList(new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {}},
                new int[]{accent, muted}));
        b.setTextColor(text);
        b.setTypeface(regular());
    }

    /** Metin alanı: yuvarlak cam zemin, Inter. */
    void styleField(TextView et) {
        et.setBackground(control(14));
        et.setPadding(dp(14), dp(12), dp(14), dp(12));
        et.setTypeface(regular());
        et.setTextColor(text);
        et.setHintTextColor(muted);
    }

    /* ---------------- Yardımcılar ---------------- */

    int dp(int v) {
        return Math.round(v * ctx.getResources().getDisplayMetrics().density);
    }

    static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0x00FFFFFF);
    }

    static int blend(int from, int to, float f) {
        int r = Math.round(((from >> 16) & 0xFF) * (1 - f) + ((to >> 16) & 0xFF) * f);
        int g = Math.round(((from >> 8) & 0xFF) * (1 - f) + ((to >> 8) & 0xFF) * f);
        int b = Math.round((from & 0xFF) * (1 - f) + (to & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }
}
