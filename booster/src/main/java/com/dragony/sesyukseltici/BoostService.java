package com.dragony.sesyukseltici;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.media.audiofx.AudioEffect;
import android.os.Build;
import android.os.IBinder;
import android.util.SparseArray;

/** Efektleri arka planda canlı tutar; oturum açtığını bildiren oynatıcılara ayrıca bağlanır. */
public class BoostService extends Service {
    static final String APPLY = "apply", STOP = "stop", UP = "up", DOWN = "down";
    static final String CHANGED = "com.dragony.sesyukseltici.CHANGED";
    static volatile boolean running, supported = true, alternativeActive;

    private final SparseArray<Effects> chains = new SparseArray<>();
    private boolean engineAlt;

    private final BroadcastReceiver sessions = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int id = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, 0);
            if (id <= 0) return;
            if (AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction())) {
                if (chains.get(id) == null && chains.size() < 9) attach(id);
            } else {
                Effects e = chains.get(id);
                if (e != null) { e.release(); chains.remove(id); }
            }
        }
    };

    static void send(Context c, String action) {
        Intent i = new Intent(c, BoostService.class).setAction(action);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    @Override public IBinder onBind(Intent i) { return null; }

    // API 33 altında bayrak yok; yayınlar başka uygulamalardan geldiği için alıcı zaten dışa açık olmalı.
    @android.annotation.SuppressLint("UnspecifiedRegisterReceiverFlag")
    @Override public void onCreate() {
        super.onCreate();
        IntentFilter f = new IntentFilter(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION);
        f.addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(sessions, f, RECEIVER_EXPORTED);
        else registerReceiver(sessions, f);
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("boost", "Ses yükseltme", NotificationManager.IMPORTANCE_LOW));
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? APPLY : intent.getAction();
        // Android, startForegroundService'ten hemen sonra bildirimi şart koşar.
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        else startForeground(1, notification());

        if (STOP.equals(a)) { stopSelf(); return START_NOT_STICKY; }
        // Bildirimden artırma, ekrandaki yüksek seviye onayını atlayamaz.
        if (UP.equals(a)) Prefs.setBoost(this, Math.min(Prefs.step(Prefs.boost(this), 1), Prefs.limit(this)));
        if (DOWN.equals(a)) Prefs.setBoost(this, Prefs.step(Prefs.boost(this), -1));

        boolean alt = Prefs.of(this).getBoolean("alt", false);
        if (chains.size() > 0 && alt != engineAlt) {
            for (int i = 0; i < chains.size(); i++) {
                int id = chains.keyAt(i);
                chains.valueAt(i).release();
                chains.setValueAt(i, new Effects(id, alt));
            }
        }
        engineAlt = alt;
        if (chains.get(0) == null) attach(0);
        for (int i = 0; i < chains.size(); i++) chains.valueAt(i).apply(this);

        Effects global = chains.get(0);
        supported = global.canBoost();
        alternativeActive = global.alternative;
        running = true;
        getSystemService(NotificationManager.class).notify(1, notification());
        announce();
        return START_STICKY;
    }

    private void attach(int id) {
        Effects e = new Effects(id, Prefs.of(this).getBoolean("alt", false));
        e.apply(this);
        chains.put(id, e);
    }

    private Notification notification() {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "boost") : new Notification.Builder(this);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        return b.setSmallIcon(R.drawable.booster_ic_stat)
                .setContentTitle("Ses Yükseltici açık")
                .setContentText("Yükseltme: %" + Prefs.boost(this))
                .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(action("Azalt", DOWN, 1)).addAction(action("Artır", UP, 2)).addAction(action("Kapat", STOP, 3))
                .build();
    }

    private Notification.Action action(String label, String act, int code) {
        PendingIntent pi = PendingIntent.getService(this, code, new Intent(this, BoostService.class).setAction(act), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, label, pi).build();
    }

    private void announce() { sendBroadcast(new Intent(CHANGED).setPackage(getPackageName())); }

    @Override public void onDestroy() {
        unregisterReceiver(sessions);
        for (int i = 0; i < chains.size(); i++) chains.valueAt(i).release();
        chains.clear();
        running = false;
        announce();
        super.onDestroy();
    }
}
