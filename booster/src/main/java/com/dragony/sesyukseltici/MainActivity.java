package com.dragony.sesyukseltici;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.audiofx.Equalizer;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    // Lumio teması: renkler onCreate'te LumioStyle'dan (mod + renk teması) gelir
    private static final int PILL = 100; // yarıçap yüksekliğin yarısıyla sınırlanır: hap şekli
    private LumioStyle ui;
    private int ACCENT, MUTED, TEXT;

    private DialView dial;
    private Button power;
    private TextView status;
    private SeekBar volume;
    private AudioManager audio;
    private final List<SeekBar> bands = new ArrayList<>();
    private int[] frequencies = new int[0];
    private int bandMin = -1500, bandMax = 1500;
    private boolean askingLoud;

    private final BroadcastReceiver changed = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { refresh(); }
    };

    @Override protected void onCreate(Bundle b) {
        ui = LumioStyle.install(this);
        super.onCreate(b);
        ui.styleWindow(this);
        ACCENT = ui.accentText; MUTED = ui.muted; TEXT = ui.text;
        audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        readBands();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(16), dp(16), dp(24));

        TextView title = text("Ses Yükseltici", 24, TEXT);
        title.setTypeface(ui.bold());
        root.addView(title);
        status = text("", 14, MUTED);
        root.addView(status);

        dial = new DialView(this);
        dial.setPalette(ui.track, ui.accent, TEXT, MUTED, ui.dark ? 0 : 0x26000000, ui.bold(), ui.regular());
        dial.listener = this::onDial;
        root.addView(dial, new LinearLayout.LayoutParams(-1, -2));

        power = button("", v -> { if (BoostService.running) turnOff(); else turnOn(); });
        power.setTextSize(18);
        power.setTypeface(ui.semibold());
        root.addView(power, new LinearLayout.LayoutParams(-1, dp(56)));

        LinearLayout presets = new LinearLayout(this);
        for (int p : new int[]{0, 60, 200, 500, 1000, 2000}) {
            Button chip = button("%" + p, v -> choose(p));
            chip.setTextSize(13);
            chip.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            presets.addView(chip, lp);
        }
        root.addView(presets, spaced());

        LinearLayout vol = card(root, "Medya sesi");
        volume = slider(vol, "Telefonun kendi ses seviyesi", audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC),
                audio.getStreamVolume(AudioManager.STREAM_MUSIC), v -> audio.setStreamVolume(AudioManager.STREAM_MUSIC, v, 0));

        buildEqualizer(root);

        LinearLayout fx = card(root, "Efektler");
        SharedPreferences p = Prefs.of(this);
        slider(fx, "Bas güçlendirme", 1000, p.getInt("bass", 0), v -> save("bass", v));
        slider(fx, "Surround (kulaklıkta)", 1000, p.getInt("virt", 0), v -> save("virt", v));

        LinearLayout adv = card(root, "Ses duymuyorsan");
        Switch alt = new Switch(this);
        ui.styleSwitch(alt);
        alt.setText("Alternatif yükseltme motoru (Android 9+)");
        alt.setTextColor(TEXT);
        alt.setChecked(p.getBoolean("alt", false));
        alt.setEnabled(Build.VERSION.SDK_INT >= 28);
        alt.setOnCheckedChangeListener((v, on) -> { p.edit().putBoolean("alt", on).apply(); push(); });
        adv.addView(alt);
        adv.addView(text("Fark duymuyorsan bunu aç, sonra müziği durdurup yeniden başlat. Bazı telefonlar ve uygulamalar dışarıdan efekte izin vermez.", 13, MUTED));

        TextView warn = text("⚠️ Yüksek ses işitmeye kalıcı zarar verebilir ve hoparlörü bozabilir. Kulaklıkta düşükten başla.", 13, ui.warn);
        root.addView(warn, spaced());

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        scroll.setFitsSystemWindows(true);
        setContentView(ui.wrap(scroll));

        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    /** Cihazın EQ bant sayısı ve frekansları değişken, bir kez sorulur. */
    private void readBands() {
        Equalizer eq = null;
        try {
            eq = new Equalizer(0, audio.generateAudioSessionId());
            short[] range = eq.getBandLevelRange();
            bandMin = range[0]; bandMax = range[1];
            frequencies = new int[eq.getNumberOfBands()];
            for (short i = 0; i < frequencies.length; i++) frequencies[i] = eq.getCenterFreq(i) / 1000;
        } catch (Throwable ignored) {
        } finally {
            if (eq != null) eq.release();
        }
    }

    private void buildEqualizer(LinearLayout root) {
        LinearLayout card = card(root, "Ekolayzır");
        if (frequencies.length == 0) {
            card.addView(text("Bu cihaz ekolayzırı desteklemiyor.", 14, MUTED));
            return;
        }
        String[] names = {"Düz", "Bas", "Vokal", "Tiz"};
        float[][] curves = {{0, 0, 0, 0, 0}, {.6f, .4f, 0, 0, 0}, {-.2f, 0, .45f, .35f, 0}, {0, 0, 0, .35f, .6f}};
        LinearLayout row = new LinearLayout(this);
        for (int n = 0; n < names.length; n++) {
            float[] curve = curves[n];
            Button chip = button(names[n], v -> {
                for (int i = 0; i < bands.size(); i++) {
                    int at = Math.round(i * 4f / Math.max(1, bands.size() - 1));
                    int level = Math.round(curve[at] * bandMax);
                    bands.get(i).setProgress(level - bandMin);
                    Prefs.of(this).edit().putInt("eq" + i, level).apply();
                }
                push();
            });
            chip.setTextSize(13);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1);
            lp.setMargins(dp(2), 0, dp(2), 0);
            row.addView(chip, lp);
        }
        card.addView(row);
        for (int i = 0; i < frequencies.length; i++) {
            int band = i, hz = frequencies[i];
            String label = hz >= 1000 ? (hz / 1000f) + " kHz" : hz + " Hz";
            int saved = Prefs.of(this).getInt("eq" + i, 0);
            bands.add(slider(card, label, bandMax - bandMin, saved - bandMin, v -> save("eq" + band, v + bandMin)));
        }
    }

    private void save(String key, int v) { Prefs.of(this).edit().putInt(key, v).apply(); push(); }

    /** Açıksa yeni ayarları servise uygula. */
    private void push() { if (BoostService.running) BoostService.send(this, BoostService.APPLY); }

    private void onDial(int v, boolean finished) {
        Prefs.of(this).edit().putInt("boost", Math.min(v, limit())).apply();
        if (v > limit()) {
            dial.setValue(limit());
            confirmLoud(v);
        }
        push();
        if (finished && !BoostService.running && v > 0) turnOn();
    }

    private void choose(int v) {
        if (v > limit()) { confirmLoud(v); return; }
        Prefs.setBoost(this, v);
        dial.setValue(v);
        if (!BoostService.running && v > 0) turnOn(); else push();
    }

    private int limit() { return Prefs.limit(this); }

    private void confirmLoud(int target) {
        if (askingLoud) return;
        askingLoud = true;
        boolean extreme = target > Prefs.HIGH;
        new AlertDialog.Builder(this)
                .setTitle(extreme ? "Aşırı seviye" : "Yüksek seviye")
                .setMessage(extreme
                        ? "%" + Prefs.HIGH + " üstünde ses ciddi şekilde bozulur; hoparlör veya kulaklık yanabilir, işitmen kalıcı zarar görebilir. Yine de açılsın mı?"
                        : "%" + Prefs.SAFE + " üstü işitmene ve hoparlöre zarar verebilir, ses de bozulabilir. Yine de açılsın mı?")
                .setPositiveButton("Anladım, aç", (d, w) -> {
                    Prefs.of(this).edit().putBoolean("loudOk", true).putBoolean("extremeOk", extreme || limit() > Prefs.HIGH).apply();
                    choose(target);
                })
                .setNegativeButton("Vazgeç", null)
                .setOnDismissListener(d -> askingLoud = false)
                .show();
    }

    private void turnOn() { BoostService.send(this, BoostService.APPLY); }

    private void turnOff() { stopService(new Intent(this, BoostService.class)); }

    private void refresh() {
        boolean on = BoostService.running;
        dial.setValue(Prefs.boost(this));
        power.setText(on ? "KAPAT" : "AÇ");
        power.setTextColor(on ? 0xFFFFFFFF : ACCENT);
        power.setBackground(ui.ripple(on ? ui.accentFill(PILL) : ui.card(PILL)));
        status.setText(!on ? "Kapalı" : !BoostService.supported ? "Bu cihaz genel ses yükseltmeye izin vermiyor"
                : BoostService.alternativeActive ? "Açık · alternatif motor" : "Açık");
        status.setTextColor(on && !BoostService.supported ? ui.danger : on ? ACCENT : MUTED);
    }

    // API 33 altında bayrak yok; yayın yalnızca ekranı tazeler, sahtesi zararsız.
    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter(BoostService.CHANGED);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(changed, f, RECEIVER_NOT_EXPORTED);
        else registerReceiver(changed, f);
        // Yeni oturumda yüksek seviye onayı korunur, ayarlar ekrana yansır.
        volume.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        // Tema Lumio ayarlarında ya da başka bir modülde değiştiyse yeniden çiz
        if (ui.changed(this)) recreate();
    }

    @Override protected void onStop() { unregisterReceiver(changed); super.onStop(); }

    @Override public boolean onKeyUp(int code, KeyEvent e) {
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            volume.setProgress(audio.getStreamVolume(AudioManager.STREAM_MUSIC));
        }
        return super.onKeyUp(code, e);
    }

    // --- küçük arayüz yardımcıları ---
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setTypeface(ui.regular());
        return t;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color); g.setCornerRadius(dp(radius));
        return g;
    }

    private Button button(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextColor(TEXT);
        b.setTypeface(ui.medium());
        b.setBackground(ui.ripple(ui.control(PILL)));
        b.setMinWidth(0); b.setMinimumWidth(0); b.setStateListAnimator(null);
        b.setOnClickListener(l);
        LumioStyle.press(b);
        return b;
    }

    private LinearLayout.LayoutParams spaced() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        return lp;
    }

    private LinearLayout card(LinearLayout root, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(16));
        c.setBackground(ui.card(26));
        TextView t = text(title, 17, TEXT);
        t.setTypeface(ui.semibold());
        t.setPadding(0, 0, 0, dp(8));
        c.addView(t);
        root.addView(c, spaced());
        return c;
    }

    private SeekBar slider(LinearLayout parent, String label, int max, int value, IntConsumer onUser) {
        TextView t = text(label, 13, MUTED);
        t.setPadding(0, dp(8), 0, 0);
        parent.addView(t);
        SeekBar s = new SeekBar(this);
        ui.styleSeekBar(s);
        s.setMax(max); s.setProgress(value); s.setContentDescription(label);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar bar, int v, boolean user) { if (user) onUser.accept(v); }
            @Override public void onStartTrackingTouch(SeekBar bar) { }
            @Override public void onStopTrackingTouch(SeekBar bar) { }
        });
        parent.addView(s, new LinearLayout.LayoutParams(-1, dp(40)));
        return s;
    }
}
