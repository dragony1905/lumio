package com.cagri.titresim;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.ContactsContract;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class MainActivity extends Activity {

    private static final int REQ_PICK = 100;
    private static final int REQ_PERM = 101;
    private static final int REQ_EMG = 102;
    private static final int REQ_SOUND = 103;

    // Lumio teması: renkler onCreate'te LumioStyle'dan (mod + renk teması) gelir
    private LumioStyle ui;
    private int COL_TEXT;
    private int COL_MUTED;
    private int COL_ACCENT_TEXT;
    private int COL_OK;
    private int COL_WARN;
    private static final int[] AVATAR_COLORS = {
            0xFF7C5CFF, 0xFF22D3EE, 0xFFF472B6, 0xFFFBBF24, 0xFF34D399, 0xFFFB923C
    };

    private static final int[] AFTER_MS = {0, 10000, 30000, 60000, 300000};

    private SharedPreferences sp;
    private LinearLayout listBox;
    private TextView permPill;
    private Button afterBtn;
    private TextView notifStatus;
    private TextView emgStatus;
    private Button emgSend;
    private Button btnCreate;
    private Button btnJoin;
    private Button btnUnpair;
    private Button alarmSoundBtn; // açık "Alarm ayarları" penceresindeki ses düğmesi

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ui = LumioStyle.install(this);
        super.onCreate(savedInstanceState);
        ui.styleWindow(this);
        COL_TEXT = ui.text;
        COL_MUTED = ui.muted;
        COL_ACCENT_TEXT = ui.accentText;
        COL_OK = ui.ok;
        COL_WARN = ui.warn;
        sp = getSharedPreferences(CallReceiver.PREFS, MODE_PRIVATE);
        L.init(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(32), dp(20), dp(32));
        scroll.addView(root);

        // Başlık
        root.addView(tv("📳", 40, COL_TEXT, false));
        root.addView(tv("Buzzly", 30, COL_TEXT, true));

        TextView sub = tv(L.s("Kimin aradığını ya da yazdığını, telefona bakmadan titreşimden anla.",
                "Know who's calling or texting from the vibration alone."), 14, COL_MUTED, false);
        sub.setPadding(0, dp(4), 0, dp(16));
        root.addView(sub);

        // İzin durumu etiketi
        permPill = tv("", 13, COL_TEXT, true);
        permPill.setPadding(dp(14), dp(8), dp(14), dp(8));
        permPill.setOnClickListener(v -> {
            if (!hasPermissions()) askPermissions();
        });
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pillLp.bottomMargin = dp(16);
        root.addView(permPill, pillLp);

        // ---- Ayarlar kartı ----
        LinearLayout cardSettings = card(root);
        cardSettings.addView(sectionTitle(L.s("Ayarlar", "Settings")));
        addSwitch(cardSettings, L.s("Uygulama açık", "App enabled"),
                L.s("Kapatırsan hiçbir arama ve mesajda titreşim vermez.",
                        "When off, no call or message vibrates."),
                CallReceiver.KEY_ON, true);
        addSwitch(cardSettings, L.s("Tüm aramalarda titret", "Vibrate for all calls"),
                L.s("Açıksa listede olmayanlar da varsayılan titreşimle titretir.",
                        "When on, people not on your list also vibrate with the default vibration."),
                CallReceiver.KEY_ALL, false);
        addSwitch(cardSettings, L.s("Ses açıkken de titret", "Vibrate when sound is on too"),
                L.s("Telefon sesliyken de zil sesiyle birlikte kişinin kendi titreşimi çalar.",
                        "When your phone isn't silent, the person's vibration plays along with the ringtone."),
                CallReceiver.KEY_SOUND_ON, true);

        afterBtn = ghostButton("", v -> showAfterDialog());
        cardSettings.addView(afterBtn, buttonLp());
        TextView afterDesc = tv(L.s("Arama cevaplanmadan biterse (kaçan arama) titreşim bu süre boyunca sürer. "
                        + "Aramayı açarsan hemen durur.",
                "If a call ends unanswered (missed call), vibration continues for this long. "
                        + "It stops right away if you answer."),
                13, COL_MUTED, false);
        afterDesc.setPadding(dp(2), dp(8), 0, 0);
        cardSettings.addView(afterDesc);
        updateAfterButton();

        cardSettings.addView(ghostButton(L.s("Varsayılan titreşim (listede olmayanlar)",
                "Default vibration (people not on the list)"), v -> showDefaultDialog()), buttonLp());
        cardSettings.addView(ghostButton(L.s("Dil / Language: ", "Language / Dil: ") + langLabel(),
                v -> showLanguageDialog()), buttonLp());

        // ---- Kişiler kartı ----
        LinearLayout cardPeople = card(root);
        cardPeople.addView(sectionTitle(L.s("Titreşim verilecek kişiler", "Your people")));
        TextView hint = tv(L.s("Kişiye dokunarak arama ve mesaj titreşimini ayrı ayrı ayarla: desen, şiddet, hız.",
                        "Tap a person to set call and message vibration separately: pattern, strength, speed."),
                12, COL_MUTED, false);
        hint.setPadding(0, 0, 0, dp(8));
        cardPeople.addView(hint);

        listBox = new LinearLayout(this);
        listBox.setOrientation(LinearLayout.VERTICAL);
        cardPeople.addView(listBox);

        Button add = primaryButton(L.s("＋  Kişi ekle", "＋  Add person"), v -> {
            Intent pick = new Intent(Intent.ACTION_PICK,
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI);
            startActivityForResult(pick, REQ_PICK);
        });
        LinearLayout.LayoutParams addLp = buttonLp();
        addLp.topMargin = dp(14);
        cardPeople.addView(add, addLp);
        cardPeople.addView(ghostButton(L.s("Ad / numara yazarak ekle", "Add by name / number"),
                v -> showPersonDialog(null)), buttonLp());

        // ---- Acil durum kartı ----
        LinearLayout cardEmg = card(root);
        cardEmg.addView(sectionTitle(L.s("Acil durum eşi", "Emergency partner")));
        TextView emgHint = tv(L.s("İki kişi uygulamayı kurup bir kodla eşleşir. Kırmızı düğmeye basınca eşinin "
                        + "telefonu, sessizde bile, hem çalar hem titrer ve kilit ekranında uyarı açılır. "
                        + "İki telefonda da internet gerekir. Gerçek acil durumlarda 112'yi ara.",
                "Two people install the app and pair with a code. Pressing the red button makes your partner's "
                        + "phone ring and vibrate, even on silent, and shows an alert on the lock screen. "
                        + "Both phones need internet. In a real emergency, call your local emergency number."),
                12, COL_MUTED, false);
        emgHint.setPadding(0, 0, 0, dp(10));
        cardEmg.addView(emgHint);

        emgStatus = tv("", 14, COL_TEXT, true);
        emgStatus.setPadding(0, 0, 0, dp(6));
        cardEmg.addView(emgStatus);

        emgSend = dangerButton(L.s("🆘  ACİL DURUM", "🆘  EMERGENCY"), v -> confirmEmergency());
        cardEmg.addView(emgSend, buttonLp());
        btnCreate = primaryButton(L.s("Eşleşme kodu oluştur", "Create pairing code"), v -> createCode());
        cardEmg.addView(btnCreate, buttonLp());
        btnJoin = ghostButton(L.s("Eşinin kodunu gir", "Enter partner's code"), v -> joinCode());
        cardEmg.addView(btnJoin, buttonLp());
        cardEmg.addView(ghostButton(L.s("🔔  Alarm ayarları (ses, titreşim, süre)",
                "🔔  Alarm settings (sound, vibration, length)"), v -> showAlarmSettings()), buttonLp());
        cardEmg.addView(ghostButton(L.s("Adımı değiştir", "Change my name"), v -> showNameDialog(null)), buttonLp());
        cardEmg.addView(ghostButton(L.s("Bildirim iznini ver", "Allow notifications"),
                v -> askEmergencyPermissions()), buttonLp());
        cardEmg.addView(ghostButton(L.s("Sunucu üzerinden kendime test gönder", "Send a test to myself via server"),
                v -> registered(() -> sendAlert(true))), buttonLp());
        cardEmg.addView(ghostButton(L.s("Alarmı burada dene (internetsiz)", "Try the alarm here (offline)"), v -> {
            Emergency.alert(this, "Test");
            startActivity(new Intent(this, AlertActivity.class).putExtra("who", "Test"));
        }), buttonLp());
        btnUnpair = ghostButton(L.s("Eşleşmeyi kaldır", "Unpair"), v -> confirmUnpair());
        cardEmg.addView(btnUnpair, buttonLp());

        // ---- Mesajlar kartı (yalnızca tam sürüm) ----
        if (BuildConfig.FULL) {
            LinearLayout cardMsg = card(root);
            cardMsg.addView(sectionTitle(L.s("Mesajlar", "Messages")));
            addSwitch(cardMsg, L.s("Mesajlarda titret", "Vibrate for messages"),
                    L.s("Listedeki kişiler yazınca kendi mesaj titreşimleriyle titrer.",
                            "When people on your list text you, their message vibration plays."),
                    Messages.KEY_MSG_ON, true);
            addSwitch(cardMsg, "SMS",
                    L.s("Kısa mesajları dinler. Gönderen numara listedeki kişiyle eşleşmeli.",
                            "Listens to SMS. The sender's number must match someone on your list."),
                    Messages.KEY_SMS, true);
            addSwitch(cardMsg, L.s("Tüm mesajlarda titret", "Vibrate for all messages"),
                    L.s("Açıksa listede olmayanlar da varsayılan titreşimle titretir.",
                            "When on, everyone else vibrates with the default vibration."),
                    Messages.KEY_MSG_ALL, false);

            TextView appsTitle = sectionTitle(L.s("Mesaj uygulamaları", "Messaging apps"));
            appsTitle.setPadding(0, dp(8), 0, dp(4));
            cardMsg.addView(appsTitle);
            for (int i = 0; i < Messages.APP_NAMES.length; i++) {
                addAppSwitch(cardMsg, Messages.APP_NAMES[i], Messages.APP_PKGS[i]);
            }

            notifStatus = tv("", 13, COL_MUTED, true);
            notifStatus.setPadding(0, dp(12), 0, 0);
            cardMsg.addView(notifStatus);
            cardMsg.addView(ghostButton(L.s("Bildirim erişimini aç", "Open notification access"), v -> {
                try {
                    startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                } catch (Exception ex) {
                    toast(L.s("Ayarlar açılamadı", "Couldn't open settings"));
                }
            }), buttonLp());
            cardMsg.addView(ghostButton(L.s("Ayar gri mi? Uygulama bilgisini aç", "Setting greyed out? Open app info"),
                    v -> openAppInfo()), buttonLp());
            cardMsg.addView(primaryButton(L.s("Son mesaj bildirimlerini gör", "See recent message notifications"),
                    v -> showRecentDialog()), buttonLp());
            TextView msgNote = tv(L.s("Uygulama mesajları bildirimden okunur, bu yüzden bildirim erişimi gerekir. "
                            + "Android 13 ve üstünde seçenek gri olabilir: Uygulama bilgisi → sağ üstte ⋮ → "
                            + "\"Kısıtlanmış ayarlara izin ver\", sonra tekrar dene. Grup mesajları eşleşmez.",
                    "App messages are read from notifications, so notification access is needed. "
                            + "On Android 13+ the option may be greyed out: App info → ⋮ (top right) → "
                            + "\"Allow restricted settings\", then try again. Group messages don't match."),
                    12, COL_MUTED, false);
            msgNote.setPadding(dp(2), dp(10), 0, 0);
            cardMsg.addView(msgNote);
        }

        // ---- Araçlar kartı ----
        LinearLayout cardTools = card(root);
        cardTools.addView(sectionTitle(L.s("Araçlar", "Tools")));
        cardTools.addView(ghostButton(L.s("Test titreşimi", "Test vibration"), v -> {
            if (!CallReceiver.vibrate(this, new long[]{0, 700, 300, 700})) {
                toast(L.s("Bu cihazda titreşim motoru yok", "This device has no vibration motor"));
            }
        }), buttonLp());
        cardTools.addView(ghostButton(L.s("Titreşimi durdur", "Stop vibration"), v -> {
            CallReceiver.stop(this);
            toast(L.s("Titreşim durduruldu", "Vibration stopped"));
        }), buttonLp());
        cardTools.addView(ghostButton(L.s("Pil kısıtlamasını kaldır", "Disable battery restrictions"), v ->
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))), buttonLp());

        // Alt not
        TextView note = tv(L.s("Titreşim alarm olarak verilir, bu yüzden sessiz modda da çalışması beklenir. "
                        + "Bazı telefonlarda (Xiaomi, Huawei, Samsung vb.) uygulamayı pil kısıtlamasından muaf "
                        + "tutman ve otomatik başlatmaya izin vermen gerekebilir.",
                "Vibration is played as an alarm, so it should work on silent too. On some phones "
                        + "(Xiaomi, Huawei, Samsung, etc.) you may need to disable battery restrictions "
                        + "and allow auto-start."),
                12, COL_MUTED, false);
        note.setPadding(dp(4), dp(4), dp(4), 0);
        root.addView(note);

        setContentView(ui.wrap(scroll));
        refreshList();

        // Bu telefonu sunucuya kaydet (push anahtarıyla), sonra eşleşme durumunu al
        Server.ensureIdentity(sp);
        updateEmgStatus();
        PushService.registerDevice(this, r -> refreshPairStatus());
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Tema Lumio ayarlarında ya da başka bir modülde değiştiyse yeniden çiz
        if (ui.changed(this)) {
            recreate();
            return;
        }
        updatePermInfo();
        updateNotifStatus();
        updateEmgStatus();
        refreshPairStatus();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updatePermInfo();
        updateEmgStatus();
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null) return;

        if (requestCode == REQ_SOUND) {
            Uri u = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            sp.edit().putString(Emergency.KEY_SOUND, u == null ? "" : u.toString()).apply();
            if (alarmSoundBtn != null) alarmSoundBtn.setText(soundButtonText());
            return;
        }

        if (requestCode != REQ_PICK || data.getData() == null) return;
        String[] cols = {
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
        };
        try (Cursor c = getContentResolver().query(data.getData(), cols, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                String num = c.getString(0);
                String name = c.getString(1);
                if (num == null || num.trim().isEmpty()) return;

                Set<String> copy = new HashSet<>();
                Set<String> saved = sp.getStringSet(CallReceiver.KEY_LIST, null);
                if (saved != null) copy.addAll(saved);

                // Aynı numara zaten varsa onu düzenle
                String key = CallReceiver.last10(num);
                String existingRaw = null;
                for (String raw : copy) {
                    if (CallReceiver.last10(Entry.parse(raw).number).equals(key)) {
                        existingRaw = raw;
                        break;
                    }
                }

                String rawToEdit;
                if (existingRaw == null) {
                    rawToEdit = Entry.blank(name == null ? "" : name.trim(), num.trim()).serialize();
                    copy.add(rawToEdit);
                    sp.edit().putStringSet(CallReceiver.KEY_LIST, copy).apply();
                } else {
                    rawToEdit = existingRaw;
                }
                refreshList();
                showPersonDialog(rawToEdit);
            }
        }
    }

    // ---- Liste ----

    private void refreshList() {
        listBox.removeAllViews();

        Set<String> saved = sp.getStringSet(CallReceiver.KEY_LIST, null);
        List<String> items = new ArrayList<>();
        if (saved != null) items.addAll(saved);
        Collections.sort(items);

        if (items.isEmpty()) {
            TextView empty = tv(L.s("Henüz kişi eklenmedi.\nAşağıdan rehberden seçebilirsin.",
                    "No one added yet.\nPick someone from your contacts below."), 14, COL_MUTED, false);
            empty.setPadding(0, dp(4), 0, dp(4));
            listBox.addView(empty);
            return;
        }

        for (String raw : items) {
            Entry e = Entry.parse(raw);
            String shown = e.name.trim().isEmpty() ? e.number : e.name.trim().replace(";", " · ");

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(6), 0, dp(6));
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(ui.ripple),
                    null, round(0xFFFFFFFF, 16)));
            row.setOnClickListener(v -> showPersonDialog(raw));

            // Avatar
            String initial = shown.isEmpty() ? "#"
                    : shown.substring(0, 1).toUpperCase(Locale.forLanguageTag("tr-TR"));
            int color = AVATAR_COLORS[(shown.hashCode() & 0x7fffffff) % AVATAR_COLORS.length];
            TextView avatar = tv(initial, 18, Color.WHITE, true);
            avatar.setGravity(Gravity.CENTER);
            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(color);
            avatar.setBackground(circle);
            row.addView(avatar, new LinearLayout.LayoutParams(dp(44), dp(44)));

            // Ad, numara ve titreşimler
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setPadding(dp(12), 0, dp(8), 0);
            col.addView(tv(shown, 16, COL_TEXT, true));
            if (!e.name.trim().isEmpty() && !e.number.isEmpty()) {
                col.addView(tv(e.number, 13, COL_MUTED, false));
            }
            col.addView(tv("📞 " + e.call.label(), 12, COL_ACCENT_TEXT, false));
            if (BuildConfig.FULL) col.addView(tv("💬 " + e.msg.label(), 12, COL_OK, false));
            row.addView(col, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            // Sil
            TextView del = tv("✕", 18, COL_MUTED, false);
            del.setPadding(dp(12), dp(8), dp(4), dp(8));
            del.setOnClickListener(v -> {
                Set<String> copy = new HashSet<>(items);
                copy.remove(raw);
                sp.edit().putStringSet(CallReceiver.KEY_LIST, copy).apply();
                refreshList();
            });
            row.addView(del);

            listBox.addView(row);
        }
    }

    // ---- Titreşim düzenleyici (desen, şiddet, hız) ----

    /**
     * Pencereye bir titreşim ayarı bölümü ekler. h[0] her değişiklikte güncellenir,
     * onChange (boş olabilir) çağrılır ve titreşim kısaca denenir.
     */
    private void vibeSection(LinearLayout box, String title, Vibe[] h, Runnable onChange) {
        TextView t = tv(title, 16, COL_TEXT, true);
        t.setPadding(0, dp(16), 0, dp(6));
        box.addView(t);

        // Desen
        box.addView(tv(L.s("Desen", "Pattern"), 12, COL_MUTED, false));
        Spinner spin = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, Patterns.names()) {
            @Override
            public View getView(int position, View convertView, ViewGroup parent) {
                return interText(super.getView(position, convertView, parent));
            }

            @Override
            public View getDropDownView(int position, View convertView, ViewGroup parent) {
                return interText(super.getDropDownView(position, convertView, parent));
            }
        };
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spin.setAdapter(ad);
        spin.setSelection(h[0].pattern, false);
        spin.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (pos == h[0].pattern) return; // açılırken tetiklenmesin
                h[0] = h[0].withPattern(pos);
                changed(onChange, h[0]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        box.addView(spin);

        // Şiddet
        TextView lvl = tv(levelText(h[0].level), 12, COL_MUTED, false);
        lvl.setPadding(0, dp(10), 0, 0);
        box.addView(lvl);
        SeekBar sb = new SeekBar(this);
        ui.styleSeekBar(sb);
        sb.setMin(10);
        sb.setMax(100);
        sb.setProgress(h[0].level);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                lvl.setText(levelText(p));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                h[0] = h[0].withLevel(s.getProgress());
                changed(onChange, h[0]);
            }
        });
        box.addView(sb);

        // Hız
        TextView spd = tv(L.s("Hız", "Speed"), 12, COL_MUTED, false);
        spd.setPadding(0, dp(10), 0, 0);
        box.addView(spd);
        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < 3; i++) {
            RadioButton rb = new RadioButton(this);
            ui.styleRadio(rb);
            rb.setId(2000 + i);
            rb.setText(Patterns.speedName(i));
            rb.setPadding(0, 0, dp(14), 0);
            rg.addView(rb);
        }
        rg.check(2000 + h[0].speed);
        rg.setOnCheckedChangeListener((g, id) -> {
            h[0] = h[0].withSpeed(id - 2000);
            changed(onChange, h[0]);
        });
        box.addView(rg);

        box.addView(ghostButton(L.s("▶  Dene", "▶  Try it"), v -> CallReceiver.preview(this, h[0])), buttonLp());
    }

    private void changed(Runnable onChange, Vibe v) {
        if (onChange != null) onChange.run();
        CallReceiver.preview(this, v);
    }

    private String levelText(int level) {
        return L.s("Şiddet: %" + level, "Strength: " + level + "%");
    }

    private void addAmplitudeNote(LinearLayout box) {
        if (CallReceiver.hasAmplitudeControl(this)) return;
        TextView n = tv(L.s("Not: Bu telefon titreşim şiddetini ayarlamayı desteklemiyor; desen ve hız yine çalışır.",
                        "Note: This phone doesn't support vibration strength; pattern and speed still work."),
                12, COL_WARN, false);
        n.setPadding(0, dp(10), 0, 0);
        box.addView(n);
    }

    private LinearLayout dialogBox() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), dp(8));
        return box;
    }

    private ScrollView scrollOf(LinearLayout box) {
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        return sv;
    }

    // ---- Kişi penceresi ----

    private void showPersonDialog(String raw) {
        Entry e = raw == null ? Entry.blank("", "") : Entry.parse(raw);
        Vibe[] callH = {e.call};
        Vibe[] msgH = {e.msg};

        LinearLayout box = dialogBox();

        // Kayıtlı ad "WhatsApp adı;Instagram adı" biçiminde tutulur
        String[] nameParts = e.name.split(";", 2);
        EditText nameEt = styledField(L.s("WhatsApp / rehber adı", "WhatsApp / contact name"),
                nameParts[0].trim(), InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        box.addView(nameEt);
        EditText instaEt = null;
        if (BuildConfig.FULL) {
            instaEt = styledField(L.s("Instagram adı (varsa)", "Instagram name (optional)"),
                    nameParts.length > 1 ? nameParts[1].trim() : "", InputType.TYPE_CLASS_TEXT);
            box.addView(instaEt);
        }
        EditText numEt = styledField(L.s("Numara (arama ve SMS için)", "Phone number (for calls and SMS)"),
                e.number, InputType.TYPE_CLASS_PHONE);
        box.addView(numEt);

        if (BuildConfig.FULL) {
            TextView nameHint = tv(L.s("Mesajlarda kişi, bildirimdeki adla eşleşir. WhatsApp'ta rehberdeki adı, "
                            + "Instagram'da mesajda görünen adı ya da kullanıcı adını yaz.",
                    "In messages, people are matched by the name in the notification. Use the contact name "
                            + "for WhatsApp and the display name or username for Instagram."),
                    12, COL_MUTED, false);
            nameHint.setPadding(0, dp(6), 0, 0);
            box.addView(nameHint);
        }

        vibeSection(box, L.s("📞  Arama titreşimi", "📞  Call vibration"), callH, null);
        if (BuildConfig.FULL) {
            vibeSection(box, L.s("💬  Mesaj titreşimi", "💬  Message vibration"), msgH, null);
        }
        addAmplitudeNote(box);

        final EditText instaF = instaEt;
        String who = e.name.trim().isEmpty() ? e.number : e.name.trim().replace(";", " · ");
        new AlertDialog.Builder(this)
                .setTitle(raw == null ? L.s("Yeni kişi", "New person") : who)
                .setView(scrollOf(box))
                .setPositiveButton(L.s("Kaydet", "Save"), (d, w) -> {
                    String n1 = clean(nameEt.getText().toString());
                    String n2 = instaF == null
                            ? (nameParts.length > 1 ? clean(nameParts[1]) : "")
                            : clean(instaF.getText().toString());
                    String number = numEt.getText().toString().replace("::", ":").trim();
                    String name = n1.isEmpty() ? n2 : (n2.isEmpty() ? n1 : n1 + ";" + n2);
                    if (name.isEmpty() && number.isEmpty()) {
                        toast(L.s("Ad ya da numara yazmalısın", "Enter a name or a number"));
                        return;
                    }
                    Set<String> copy = new HashSet<>();
                    Set<String> saved = sp.getStringSet(CallReceiver.KEY_LIST, null);
                    if (saved != null) copy.addAll(saved);
                    if (raw != null) copy.remove(raw);
                    copy.add(new Entry(name, number, callH[0], msgH[0]).serialize());
                    sp.edit().putStringSet(CallReceiver.KEY_LIST, copy).apply();
                    refreshList();
                })
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .setOnDismissListener(dlg -> CallReceiver.stop(this))
                .show();
    }

    private static String clean(String s) {
        return s.replace("::", ":").replace(";", " ").trim();
    }

    // ---- Varsayılan titreşim (listede olmayanlar) ----

    private void showDefaultDialog() {
        Entry def = Entry.defaults(sp);
        Vibe[] callH = {def.call};
        Vibe[] msgH = {def.msg};
        LinearLayout box = dialogBox();
        TextView info = tv(L.s("\"Tüm aramalarda titret\" ya da \"Tüm mesajlarda titret\" açıkken listende "
                        + "olmayanlar bu titreşimi kullanır.",
                "When \"Vibrate for all calls\" or \"Vibrate for all messages\" is on, people not on your "
                        + "list use this vibration."), 13, COL_MUTED, false);
        box.addView(info);
        vibeSection(box, L.s("📞  Arama titreşimi", "📞  Call vibration"), callH, null);
        if (BuildConfig.FULL) {
            vibeSection(box, L.s("💬  Mesaj titreşimi", "💬  Message vibration"), msgH, null);
        }
        addAmplitudeNote(box);
        new AlertDialog.Builder(this)
                .setTitle(L.s("Varsayılan titreşim", "Default vibration"))
                .setView(scrollOf(box))
                .setPositiveButton(L.s("Kaydet", "Save"), (d, w) ->
                        sp.edit().putString(Entry.KEY_DEFAULT,
                                Entry.blank("", "").withVibes(callH[0], msgH[0]).serialize()).apply())
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .setOnDismissListener(dlg -> CallReceiver.stop(this))
                .show();
    }

    // ---- Dil ----

    private String langLabel() {
        String l = sp.getString(L.KEY_LANG, "");
        if ("tr".equals(l)) return "Türkçe";
        if ("en".equals(l)) return "English";
        return L.s("Otomatik", "Automatic");
    }

    private void showLanguageDialog() {
        String[] codes = {"", "tr", "en"};
        String[] labels = {L.s("Otomatik (telefonun dili)", "Automatic (phone language)"), "Türkçe", "English"};
        String cur = sp.getString(L.KEY_LANG, "");
        int idx = 0;
        for (int i = 0; i < codes.length; i++) {
            if (codes[i].equals(cur)) idx = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(L.s("Dil", "Language"))
                .setSingleChoiceItems(labels, idx, (d, which) -> {
                    sp.edit().putString(L.KEY_LANG, codes[which]).apply();
                    d.dismiss();
                    L.init(this);
                    recreate();
                })
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    // ---- Alarm ayarları (acil durum) ----

    private String soundButtonText() {
        return "🔔  " + Emergency.soundTitle(this, sp.getString(Emergency.KEY_SOUND, ""));
    }

    private void showAlarmSettings() {
        LinearLayout box = dialogBox();

        TextView info = tv(L.s("Eşin acil durum gönderdiğinde bu telefonda çalacak alarm.",
                "The alarm this phone plays when your partner sends an emergency."), 13, COL_MUTED, false);
        box.addView(info);

        // Ses
        TextView st = tv(L.s("Alarm sesi", "Alarm sound"), 16, COL_TEXT, true);
        st.setPadding(0, dp(14), 0, dp(4));
        box.addView(st);
        alarmSoundBtn = ghostButton(soundButtonText(), v -> pickSound());
        box.addView(alarmSoundBtn, buttonLp());

        // Ses seviyesi
        TextView vol = tv(volumeText(Emergency.volume(sp)), 12, COL_MUTED, false);
        vol.setPadding(0, dp(10), 0, 0);
        box.addView(vol);
        SeekBar vb = new SeekBar(this);
        ui.styleSeekBar(vb);
        vb.setMin(10);
        vb.setMax(100);
        vb.setProgress(Emergency.volume(sp));
        vb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                vol.setText(volumeText(p));
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                sp.edit().putInt(Emergency.KEY_VOLUME, s.getProgress()).apply();
            }
        });
        box.addView(vb);
        box.addView(ghostButton(L.s("▶  Sesi dene (4 sn)", "▶  Test sound (4 s)"), v -> testSound()), buttonLp());

        // Titreşim
        Vibe[] h = {Emergency.vibe(sp)};
        vibeSection(box, L.s("Alarm titreşimi", "Alarm vibration"), h,
                () -> sp.edit().putString(Emergency.KEY_VIBE, h[0].pack()).apply());
        addAmplitudeNote(box);

        // Süre
        TextView dt = tv(L.s("Alarm süresi (DURDUR'a basılmazsa)", "Alarm length (if STOP isn't pressed)"),
                16, COL_TEXT, true);
        dt.setPadding(0, dp(16), 0, dp(4));
        box.addView(dt);
        RadioGroup rg = new RadioGroup(this);
        rg.setOrientation(RadioGroup.HORIZONTAL);
        for (int i = 0; i < Emergency.MINUTES.length; i++) {
            RadioButton rb = new RadioButton(this);
            ui.styleRadio(rb);
            rb.setId(3000 + i);
            rb.setText(Emergency.MINUTES[i] + L.s(" dk", " min"));
            rb.setPadding(0, 0, dp(12), 0);
            rg.addView(rb);
            if (Emergency.MINUTES[i] == Emergency.minutes(sp)) rg.check(3000 + i);
        }
        rg.setOnCheckedChangeListener((g, id) ->
                sp.edit().putInt(Emergency.KEY_MINUTES, Emergency.MINUTES[id - 3000]).apply());
        box.addView(rg);

        new AlertDialog.Builder(this)
                .setTitle(L.s("Alarm ayarları", "Alarm settings"))
                .setView(scrollOf(box))
                .setPositiveButton(L.s("Tamam", "Done"), null)
                .setOnDismissListener(dlg -> {
                    alarmSoundBtn = null;
                    CallReceiver.stop(this);
                })
                .show();
    }

    private String volumeText(int v) {
        return L.s("Ses seviyesi: %" + v, "Volume: " + v + "%");
    }

    @SuppressWarnings("deprecation")
    private void pickSound() {
        Intent i = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM | RingtoneManager.TYPE_RINGTONE);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, L.s("Alarm sesi", "Alarm sound"));
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        i.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                Emergency.soundUri(sp.getString(Emergency.KEY_SOUND, "")));
        try {
            startActivityForResult(i, REQ_SOUND);
        } catch (Exception e) {
            toast(L.s("Ses seçici açılamadı", "Couldn't open the sound picker"));
        }
    }

    private void testSound() {
        Ringtone r = RingtoneManager.getRingtone(this, Emergency.soundUri(sp.getString(Emergency.KEY_SOUND, "")));
        if (r == null) {
            toast(L.s("Ses çalınamadı", "Couldn't play the sound"));
            return;
        }
        int old = Emergency.applyVolume(this, Emergency.volume(sp));
        r.setAudioAttributes(Emergency.alarmAttrs());
        r.play();
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            r.stop();
            Emergency.restoreVolume(this, old);
        }, 4000);
    }

    // ---- Arama bitince titreşim süresi ----

    private String[] afterLabels() {
        return new String[]{
                L.s("Kapalı", "Off"), L.s("10 saniye", "10 seconds"), L.s("30 saniye", "30 seconds"),
                L.s("1 dakika", "1 minute"), L.s("5 dakika", "5 minutes")
        };
    }

    private void updateAfterButton() {
        int cur = sp.getInt(CallReceiver.KEY_AFTER, CallReceiver.DEFAULT_AFTER_MS);
        String[] labels = afterLabels();
        String label = labels[0];
        for (int i = 0; i < AFTER_MS.length; i++) {
            if (AFTER_MS[i] == cur) label = labels[i];
        }
        afterBtn.setText(L.s("Arama bitince de titret: ", "Keep vibrating after a call: ") + label);
    }

    private void showAfterDialog() {
        int cur = sp.getInt(CallReceiver.KEY_AFTER, CallReceiver.DEFAULT_AFTER_MS);
        int idx = 0;
        for (int i = 0; i < AFTER_MS.length; i++) {
            if (AFTER_MS[i] == cur) idx = i;
        }
        new AlertDialog.Builder(this)
                .setTitle(L.s("Arama bitince titreşim", "Vibration after a call"))
                .setSingleChoiceItems(afterLabels(), idx, (d, which) -> {
                    sp.edit().putInt(CallReceiver.KEY_AFTER, AFTER_MS[which]).apply();
                    updateAfterButton();
                    d.dismiss();
                })
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    // ---- Acil durum eşi (Lovable sunucusu + Firebase push) ----

    private boolean isPaired() {
        return sp.getBoolean(Server.KEY_PAIRED, false);
    }

    private String partnerLabel() {
        String n = sp.getString(Server.KEY_PARTNER, "").trim();
        return n.isEmpty() ? L.s("Eşin", "Your partner") : n;
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }

    private boolean hasEmergencyPerms() {
        if (Build.VERSION.SDK_INT >= 33) {
            return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private void askEmergencyPermissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_EMG);
        } else {
            toast(L.s("Bu Android sürümünde ek izin gerekmiyor.", "No extra permission needed on this Android version."));
        }
    }

    private void updateEmgStatus() {
        if (emgStatus == null) return;
        boolean paired = isPaired();
        String s;
        int color;
        if (!Server.configured()) {
            s = L.s("!  Sunucu adresi ayarlanmamış", "!  Server address is not set");
            color = COL_WARN;
        } else if (paired) {
            s = L.s("●  Eşleşti: ", "●  Paired with: ") + partnerLabel();
            color = COL_OK;
        } else {
            s = L.s("Eşleşme yok. Kod oluştur ya da eşinin kodunu gir.",
                    "Not paired. Create a code or enter your partner's code.");
            color = COL_MUTED;
        }
        if (!PushService.firebaseReady(this)) {
            s += L.s("\n!  Bildirim servisi (Firebase) henüz ayarlı değil", "\n!  Push service (Firebase) is not set up yet");
            color = COL_WARN;
        }
        if (!hasEmergencyPerms()) {
            s += L.s("\n!  Bildirim izni eksik, \"Bildirim iznini ver\"e dokun",
                    "\n!  Notification permission missing, tap \"Allow notifications\"");
            color = COL_WARN;
        }
        String me = sp.getString(Server.KEY_MY_NAME, "").trim();
        s += L.s("\nAdın: ", "\nYour name: ") + (me.isEmpty() ? L.s("(henüz yok)", "(not set)") : me);
        emgStatus.setText(s);
        emgStatus.setTextColor(color);

        emgSend.setVisibility(paired ? View.VISIBLE : View.GONE);
        btnUnpair.setVisibility(paired ? View.VISIBLE : View.GONE);
        btnCreate.setVisibility(paired ? View.GONE : View.VISIBLE);
        btnJoin.setVisibility(paired ? View.GONE : View.VISIBLE);
    }

    /** Eşleşme durumunu sunucudan alır (eşin eşleşmeyi kaldırmış olabilir). */
    private void refreshPairStatus() {
        if (!Server.configured()) return;
        Server.call("status", Server.auth(sp), r -> {
            if (!r.optBoolean("ok")) return;
            boolean paired = r.optBoolean("paired", false);
            String pn = r.isNull("partner_name") ? "" : r.optString("partner_name", "");
            sp.edit().putBoolean(Server.KEY_PAIRED, paired).putString(Server.KEY_PARTNER, pn).apply();
            updateEmgStatus();
        });
    }

    /** Ad yoksa önce sorar; sonra cihazı sunucuya kaydedip işi yapar. */
    private void withName(Runnable action) {
        if (sp.getString(Server.KEY_MY_NAME, "").trim().isEmpty()) {
            showNameDialog(action);
        } else {
            registered(action);
        }
    }

    /** Cihazı (push anahtarıyla) sunucuya kaydeder, başarılıysa işi yapar. */
    private void registered(Runnable action) {
        PushService.registerDevice(this, r -> {
            if (r.optBoolean("ok")) {
                action.run();
            } else {
                toast(Server.errorText(r));
            }
        });
    }

    private void showNameDialog(Runnable after) {
        LinearLayout box = dialogBox();
        EditText et = styledField(L.s("Adın (eşin bunu görecek)", "Your name (your partner will see it)"),
                sp.getString(Server.KEY_MY_NAME, ""),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(L.s("Adın", "Your name"))
                .setView(box)
                .setPositiveButton(L.s("Kaydet", "Save"), (d, w) -> {
                    String n = et.getText().toString().trim();
                    if (n.length() > 40) n = n.substring(0, 40);
                    if (n.isEmpty()) {
                        toast(L.s("Bir ad yazmalısın", "Please enter a name"));
                        return;
                    }
                    sp.edit().putString(Server.KEY_MY_NAME, n).apply();
                    updateEmgStatus();
                    registered(after != null ? after : () -> toast(L.s("Adın kaydedildi", "Name saved")));
                })
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    private void createCode() {
        withName(() -> Server.call("pair-create", Server.auth(sp), r -> {
            if (!r.optBoolean("ok")) {
                toast(Server.errorText(r));
                return;
            }
            showCodeDialog(r.optString("code", ""));
        }));
    }

    private void showCodeDialog(String code) {
        LinearLayout box = dialogBox();
        TextView big = tv(code, 44, COL_TEXT, true);
        big.setGravity(Gravity.CENTER);
        big.setLetterSpacing(0.15f);
        big.setPadding(0, dp(8), 0, dp(8));
        box.addView(big);
        TextView info = tv(L.s("Bu kodu eşine söyle. O, kendi telefonunda \"Eşinin kodunu gir\"e dokunup "
                        + "bu kodu yazsın. Kod 10 dakika geçerli. Eşin girince bu pencere kendiliğinden kapanır.",
                "Tell this code to your partner. On their phone they tap \"Enter partner's code\" and type it. "
                        + "It's valid for 10 minutes. This window closes by itself once they join."),
                13, COL_MUTED, false);
        info.setPadding(0, 0, 0, dp(8));
        box.addView(info);

        AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(L.s("Eşleşme kodun", "Your pairing code"))
                .setView(box)
                .setNegativeButton(L.s("Kapat", "Close"), null)
                .create();

        // Eşin kodu girince otomatik anla (3 saniyede bir sor)
        Handler h = new Handler(Looper.getMainLooper());
        long end = System.currentTimeMillis() + 10 * 60 * 1000;
        Runnable[] poll = new Runnable[1];
        poll[0] = () -> {
            if (!dlg.isShowing() || System.currentTimeMillis() > end) return;
            Server.call("status", Server.auth(sp), r -> {
                if (r.optBoolean("ok") && r.optBoolean("paired")) {
                    String pn = r.isNull("partner_name") ? "" : r.optString("partner_name", "");
                    sp.edit().putBoolean(Server.KEY_PAIRED, true).putString(Server.KEY_PARTNER, pn).apply();
                    updateEmgStatus();
                    if (dlg.isShowing()) dlg.dismiss();
                    toast(L.s("Eşleşti: ", "Paired with: ") + partnerLabel());
                } else {
                    h.postDelayed(poll[0], 3000);
                }
            });
        };
        dlg.setOnShowListener(d -> h.postDelayed(poll[0], 3000));
        dlg.show();
    }

    private void joinCode() {
        LinearLayout box = dialogBox();
        EditText et = styledField(L.s("6 haneli kod", "6-digit code"), "", InputType.TYPE_CLASS_NUMBER);
        box.addView(et);
        new AlertDialog.Builder(this)
                .setTitle(L.s("Eşinin kodunu gir", "Enter partner's code"))
                .setView(box)
                .setPositiveButton(L.s("Eşleş", "Pair"), (d, w) -> {
                    String code = et.getText().toString().trim();
                    if (!code.matches("\\d{6}")) {
                        toast(L.s("Kod 6 haneli olmalı", "The code must be 6 digits"));
                        return;
                    }
                    withName(() -> Server.call("pair-join", Server.with(Server.auth(sp), "code", code), r -> {
                        if (!r.optBoolean("ok")) {
                            toast(Server.errorText(r));
                            return;
                        }
                        sp.edit()
                                .putBoolean(Server.KEY_PAIRED, true)
                                .putString(Server.KEY_PARTNER, r.optString("partner_name", ""))
                                .apply();
                        updateEmgStatus();
                        toast(L.s("Eşleşti: ", "Paired with: ") + partnerLabel());
                    }));
                })
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    private void confirmUnpair() {
        new AlertDialog.Builder(this)
                .setTitle(L.s("Eşleşme kaldırılsın mı?", "Unpair?"))
                .setMessage(L.s(partnerLabel() + " ile eşleşmen iki tarafta da kaldırılacak.",
                        "Your pairing with " + partnerLabel() + " will be removed on both phones."))
                .setPositiveButton(L.s("Kaldır", "Unpair"), (d, w) -> Server.call("unpair", Server.auth(sp), r -> {
                    if (!r.optBoolean("ok")) {
                        toast(Server.errorText(r));
                        return;
                    }
                    sp.edit().putBoolean(Server.KEY_PAIRED, false).remove(Server.KEY_PARTNER).apply();
                    updateEmgStatus();
                    toast(L.s("Eşleşme kaldırıldı", "Unpaired"));
                }))
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    private void confirmEmergency() {
        new AlertDialog.Builder(this)
                .setTitle(L.s("Acil durum gönderilsin mi?", "Send emergency alert?"))
                .setMessage(L.s(partnerLabel() + " kişisinin telefonu çalacak ve titreyecek.",
                        partnerLabel() + "'s phone will ring and vibrate."))
                .setPositiveButton(L.s("Gönder", "Send"), (d, w) -> sendAlert(false))
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    private void sendAlert(boolean test) {
        Toast.makeText(this, test ? L.s("Test gönderiliyor...", "Sending test...")
                : L.s("Gönderiliyor...", "Sending..."), Toast.LENGTH_SHORT).show();
        JSONObject body = Server.auth(sp);
        if (test) Server.with(body, "test", true);
        Server.call("alert", body, r -> {
            if (r.optBoolean("ok")) {
                toast(test ? L.s("Test gönderildi. Birkaç saniye içinde bu telefon çalmalı.",
                        "Test sent. This phone should ring in a few seconds.")
                        : L.s("Acil durum gönderildi", "Emergency alert sent"));
            } else {
                toast(Server.errorText(r));
            }
        });
    }

    // ---- Son mesaj bildirimleri (hangi adla geldiğini görmek için) ----

    private void showRecentDialog() {
        JSONArray arr = Messages.recent(sp);
        if (arr.length() == 0) {
            toast(L.s("Henüz mesaj bildirimi yok. Bildirim erişimini aç, sonra birine sana mesaj attır "
                            + "ve buraya tekrar bak.",
                    "No message notifications yet. Turn on notification access, have someone text you, "
                            + "then check here again."));
            return;
        }
        SimpleDateFormat fmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
        String[] labels = new String[arr.length()];
        for (int i = 0; i < arr.length(); i++) {
            JSONObject o = arr.optJSONObject(i);
            if (o == null) {
                labels[i] = "?";
                continue;
            }
            JSONArray names = o.optJSONArray("names");
            StringBuilder ns = new StringBuilder();
            for (int j = 0; names != null && j < names.length(); j++) {
                if (j > 0) ns.append("  /  ");
                ns.append(names.optString(j));
            }
            String match = o.optString("match", "");
            labels[i] = o.optString("app") + " · " + fmt.format(new Date(o.optLong("t")))
                    + "\n" + ns + "\n"
                    + (match.isEmpty() ? L.s("✗ Eşleşmedi, dokun ve kişiye ekle", "✗ No match, tap to add to a person")
                    : L.s("✓ Eşleşti: ", "✓ Matched: ") + match);
        }
        new AlertDialog.Builder(this)
                .setTitle(L.s("Son mesaj bildirimleri", "Recent message notifications"))
                .setItems(labels, (d, w) -> {
                    JSONObject o = arr.optJSONObject(w);
                    if (o != null) pickRecentName(o.optJSONArray("names"));
                })
                .setNegativeButton(L.s("Kapat", "Close"), null)
                .show();
    }

    private void pickRecentName(JSONArray names) {
        if (names == null || names.length() == 0) return;
        if (names.length() == 1) {
            assignMessageName(names.optString(0));
            return;
        }
        String[] items = new String[names.length()];
        for (int i = 0; i < items.length; i++) items[i] = names.optString(i);
        new AlertDialog.Builder(this)
                .setTitle(L.s("Hangisi gönderenin adı?", "Which one is the sender's name?"))
                .setItems(items, (d, w) -> assignMessageName(items[w]))
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    /** Bildirimdeki adı listedeki bir kişinin Instagram/mesaj adı olarak kaydeder. */
    private void assignMessageName(String name) {
        Set<String> saved = sp.getStringSet(CallReceiver.KEY_LIST, null);
        List<String> raws = new ArrayList<>();
        if (saved != null) raws.addAll(saved);
        Collections.sort(raws);
        if (raws.isEmpty()) {
            toast(L.s("Önce kişi ekle, sonra bu adı ona bağla.", "Add a person first, then link this name to them."));
            return;
        }
        String[] labels = new String[raws.size()];
        for (int i = 0; i < labels.length; i++) {
            Entry e = Entry.parse(raws.get(i));
            labels[i] = e.name.trim().isEmpty() ? e.number : e.name.replace(";", " · ");
        }
        String cleanName = clean(name);
        new AlertDialog.Builder(this)
                .setTitle(L.s("\"" + cleanName + "\" kime ait?", "Who is \"" + cleanName + "\"?"))
                .setItems(labels, (d, w) -> {
                    String raw = raws.get(w);
                    Entry e = Entry.parse(raw);
                    String first = e.name.split(";", 2)[0].trim();
                    String newName = first.isEmpty() ? cleanName : first + ";" + cleanName;
                    Set<String> copy = new HashSet<>(raws);
                    copy.remove(raw);
                    copy.add(e.withNameNumber(newName, e.number).serialize());
                    sp.edit().putStringSet(CallReceiver.KEY_LIST, copy).apply();
                    refreshList();
                    toast(L.s("\"" + cleanName + "\" adı eklendi. Bu addan gelen mesajlar artık titretecek.",
                            "\"" + cleanName + "\" added. Messages from this name will now vibrate."));
                })
                .setNegativeButton(L.s("İptal", "Cancel"), null)
                .show();
    }

    // ---- Mesaj uygulamaları ----

    private void addAppSwitch(LinearLayout parent, String name, String pkg) {
        Set<String> off = sp.getStringSet(Messages.KEY_APPS_OFF, null);
        Switch s = new Switch(this);
        ui.styleSwitch(s);
        s.setText(name);
        s.setTextColor(COL_TEXT);
        s.setTextSize(15);
        s.setChecked(off == null || !off.contains(pkg));
        s.setOnCheckedChangeListener((btn, checked) -> {
            Set<String> copy = new HashSet<>();
            Set<String> savedOff = sp.getStringSet(Messages.KEY_APPS_OFF, null);
            if (savedOff != null) copy.addAll(savedOff);
            if (checked) copy.remove(pkg);
            else copy.add(pkg);
            sp.edit().putStringSet(Messages.KEY_APPS_OFF, copy).apply();
        });
        s.setPadding(0, dp(8), 0, dp(8));
        parent.addView(s, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    private boolean notifAccessEnabled() {
        String enabled = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.contains(getPackageName());
    }

    private void updateNotifStatus() {
        if (notifStatus == null) return; // hafif sürümde mesaj kartı yok
        if (notifAccessEnabled()) {
            notifStatus.setText(L.s("●  Bildirim erişimi açık", "●  Notification access is on"));
            notifStatus.setTextColor(COL_OK);
        } else {
            notifStatus.setText(L.s("!  Bildirim erişimi kapalı (uygulama mesajları için gerekli)",
                    "!  Notification access is off (needed for app messages)"));
            notifStatus.setTextColor(COL_WARN);
        }
    }

    private void openAppInfo() {
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        i.setData(Uri.parse("package:" + getPackageName()));
        startActivity(i);
    }

    // ---- İzinler ----

    private boolean hasPermissions() {
        boolean ok = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED;
        if (BuildConfig.FULL) {
            ok = ok && checkSelfPermission(Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED;
        }
        return ok;
    }

    private void askPermissions() {
        List<String> perms = new ArrayList<>();
        perms.add(Manifest.permission.READ_PHONE_STATE);
        perms.add(Manifest.permission.READ_CALL_LOG);
        if (BuildConfig.FULL) perms.add(Manifest.permission.RECEIVE_SMS);
        if (Build.VERSION.SDK_INT >= 33) perms.add(Manifest.permission.POST_NOTIFICATIONS);
        requestPermissions(perms.toArray(new String[0]), REQ_PERM);
    }

    private void updatePermInfo() {
        if (hasPermissions()) {
            permPill.setText(L.s("●  İzinler tamam", "●  Permissions OK"));
            permPill.setTextColor(COL_OK);
            permPill.setBackground(round(LumioStyle.withAlpha(COL_OK, 0x26), 20));
        } else {
            permPill.setText(L.s("!  İzin gerekli, dokun", "!  Permission needed, tap here"));
            permPill.setTextColor(COL_WARN);
            permPill.setBackground(round(LumioStyle.withAlpha(COL_WARN, 0x26), 20));
        }
    }

    // ---- Görünüm yardımcıları ----

    private LinearLayout card(LinearLayout parent) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(18), dp(16), dp(18), dp(18));
        c.setBackground(ui.card(26));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(14);
        parent.addView(c, lp);
        return c;
    }

    private TextView sectionTitle(String text) {
        TextView t = tv(text, 13, COL_MUTED, true);
        t.setPadding(0, 0, 0, dp(10));
        return t;
    }

    private void addSwitch(LinearLayout parent, String title, String desc, String key, boolean def) {
        Switch s = new Switch(this);
        ui.styleSwitch(s);
        s.setText(title);
        s.setTextColor(COL_TEXT);
        s.setTextSize(16);
        s.setChecked(sp.getBoolean(key, def));
        s.setOnCheckedChangeListener((btn, checked) ->
                sp.edit().putBoolean(key, checked).apply());
        s.setPadding(0, dp(6), 0, 0);
        parent.addView(s, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        TextView d = tv(desc, 13, COL_MUTED, false);
        d.setPadding(0, dp(2), 0, dp(10));
        parent.addView(d);
    }

    private EditText styledField(String hint, String value, int inputType) {
        EditText et = new EditText(this);
        et.setHint(hint);
        et.setText(value);
        et.setSingleLine(true);
        et.setInputType(inputType);
        ui.styleField(et);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        et.setLayoutParams(lp);
        return et;
    }

    // Düğmeler hap şeklinde (yarıçap yüksekliğin yarısıyla sınırlanır)
    private static final int PILL = 100;

    private Button primaryButton(String text, View.OnClickListener l) {
        return styledButton(text, ui.accentFill(PILL), Color.WHITE, l);
    }

    private Button ghostButton(String text, View.OnClickListener l) {
        return styledButton(text, ui.control(PILL), COL_TEXT, l);
    }

    private Button dangerButton(String text, View.OnClickListener l) {
        Button b = styledButton(text, ui.solid(ui.danger, PILL), Color.WHITE, l);
        b.setTextSize(18);
        b.setMinHeight(dp(64));
        return b;
    }

    private Button styledButton(String text, GradientDrawable bg, int textColor, View.OnClickListener l) {
        Button b = new Button(this);
        b.setAllCaps(false);
        b.setText(text);
        b.setTextColor(textColor);
        b.setTextSize(16);
        b.setTypeface(ui.semibold());
        b.setMinHeight(dp(52));
        b.setPadding(dp(18), dp(10), dp(18), dp(10));
        b.setStateListAnimator(null);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(ui.ripple), bg, null));
        b.setOnClickListener(l);
        LumioStyle.press(b);
        return b;
    }

    private LinearLayout.LayoutParams buttonLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        return lp;
    }

    private TextView tv(String text, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        t.setTypeface(bold ? (sizeSp >= 24 ? ui.bold() : ui.semibold()) : ui.regular());
        return t;
    }

    /** Liste / açılır menü satırlarını Inter yapar. */
    private View interText(View v) {
        if (v instanceof TextView) {
            ((TextView) v).setTypeface(ui.regular());
            ((TextView) v).setTextColor(COL_TEXT);
        }
        return v;
    }

    private GradientDrawable round(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
