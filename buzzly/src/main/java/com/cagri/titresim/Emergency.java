package com.cagri.titresim;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;

/**
 * Acil durum alarmı. Eşten gelen push mesajı (PushService) bu telefonda alarm sesi,
 * titreşim ve kilit ekranında tam ekran uyarı başlatır. Ses, ses seviyesi, titreşim
 * ve süre "Alarm ayarları"ndan değiştirilebilir.
 */
final class Emergency {

    static final String KEY_SOUND = "alarm_sound";     // "" = varsayılan alarm sesi
    static final String KEY_VOLUME = "alarm_volume";   // 10-100 (%)
    static final String KEY_VIBE = "alarm_vibe";       // Vibe.pack()
    static final String KEY_MINUTES = "alarm_minutes"; // 1, 2, 5, 10

    static final int[] MINUTES = {1, 2, 5, 10};

    private static final String CHANNEL_PREFIX = "acil_";
    private static final int NOTIF_ID = 4242;

    private Emergency() {
    }

    static Vibe vibe(SharedPreferences sp) {
        return Vibe.unpack(sp.getString(KEY_VIBE, ""), new Vibe(Patterns.SOS, 100, 1));
    }

    static int volume(SharedPreferences sp) {
        return Math.max(10, Math.min(100, sp.getInt(KEY_VOLUME, 100)));
    }

    static int minutes(SharedPreferences sp) {
        return sp.getInt(KEY_MINUTES, 2);
    }

    static Uri soundUri(String saved) {
        if (saved != null && !saved.isEmpty()) return Uri.parse(saved);
        Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
        return u != null ? u : RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
    }

    static String soundTitle(Context c, String saved) {
        if (saved == null || saved.isEmpty()) return L.s("Varsayılan alarm sesi", "Default alarm sound");
        try {
            Ringtone r = RingtoneManager.getRingtone(c, Uri.parse(saved));
            if (r != null) return r.getTitle(c);
        } catch (Exception ignored) {
            // ad okunamadı
        }
        return L.s("Seçilen ses", "Selected sound");
    }

    static AudioAttributes alarmAttrs() {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
    }

    /** Alarm ses seviyesini ayarlanan yüzdeye çeker. Eski seviyeyi döndürür (-1: ayarlanamadı). */
    static int applyVolume(Context c, int percent) {
        try {
            AudioManager am = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
            int old = am.getStreamVolume(AudioManager.STREAM_ALARM);
            int max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
            am.setStreamVolume(AudioManager.STREAM_ALARM, Math.max(1, Math.round(max * percent / 100f)), 0);
            return old;
        } catch (Exception e) {
            return -1; // Rahatsız Etme izinleri ses ayarını engelleyebilir
        }
    }

    static void restoreVolume(Context c, int old) {
        if (old < 0) return;
        try {
            AudioManager am = (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
            am.setStreamVolume(AudioManager.STREAM_ALARM, old, 0);
        } catch (Exception ignored) {
            // önemli değil
        }
    }

    /** Bu telefonda alarm sesi, titreşim ve tam ekran uyarı başlatır. */
    static void alert(Context c, String who) {
        Context ctx = c.getApplicationContext();
        L.init(ctx);
        SharedPreferences sp = ctx.getSharedPreferences(CallReceiver.PREFS, Context.MODE_PRIVATE);
        String label = who == null || who.trim().isEmpty() ? L.s("Eşin", "Your partner") : who.trim();
        int minutes = minutes(sp);

        applyVolume(ctx, volume(sp));

        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);

        // Bildirim kanalının sesi sonradan değiştirilemez: her ses için ayrı kanal, eskileri silinir
        String saved = sp.getString(KEY_SOUND, "");
        String channelId = CHANNEL_PREFIX + Integer.toHexString(saved.hashCode());
        for (NotificationChannel old : nm.getNotificationChannels()) {
            if (old.getId().startsWith(CHANNEL_PREFIX) && !old.getId().equals(channelId)) {
                nm.deleteNotificationChannel(old.getId());
            }
        }
        NotificationChannel ch = new NotificationChannel(channelId, L.s("Acil durum", "Emergency"),
                NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription(L.s("Eşinden gelen acil durum bildirimi", "Emergency alert from your partner"));
        ch.setSound(soundUri(saved), alarmAttrs());
        ch.enableVibration(true);
        ch.setVibrationPattern(new long[]{0, 800, 400, 800, 400, 800});
        ch.setBypassDnd(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        nm.createNotificationChannel(ch);

        Intent alertIntent = new Intent(ctx, AlertActivity.class)
                .putExtra("who", label)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent open = PendingIntent.getActivity(ctx, 1, alertIntent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent stopPi = PendingIntent.getBroadcast(ctx, 2,
                new Intent(ctx, StopReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);

        Notification.Action stopAction = new Notification.Action.Builder(
                Icon.createWithResource(ctx, android.R.drawable.ic_menu_close_clear_cancel),
                L.s("DURDUR", "STOP"), stopPi).build();

        Notification n = new Notification.Builder(ctx, channelId)
                .setSmallIcon(android.R.drawable.stat_sys_warning)
                .setContentTitle(L.s("ACİL DURUM", "EMERGENCY"))
                .setContentText(label + L.s(" acil yardım istiyor", " needs help now"))
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(open)
                .setFullScreenIntent(open, true)
                .setAutoCancel(true)
                .setTimeoutAfter(minutes * 60_000L)
                .addAction(stopAction)
                .build();
        n.flags |= Notification.FLAG_INSISTENT; // ses, bildirim kapatılana kadar tekrarlanır

        try {
            nm.notify(NOTIF_ID, n);
        } catch (Exception ignored) {
            // Bildirim izni verilmediyse yalnızca titreşim çalışır
        }

        CallReceiver.vibrate(ctx, Patterns.timed(vibe(sp), minutes * 60_000L));
    }

    /** Alarmı ve titreşimi durdurur. */
    static void stop(Context c) {
        Context ctx = c.getApplicationContext();
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.cancel(NOTIF_ID);
        CallReceiver.stop(ctx);
    }
}
