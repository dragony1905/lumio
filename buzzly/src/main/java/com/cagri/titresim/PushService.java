package com.cagri.titresim;

import android.content.Context;
import android.content.SharedPreferences;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/** Sunucudan gelen Firebase push mesajlarını işler. */
public class PushService extends FirebaseMessagingService {

    @Override
    public void onMessageReceived(RemoteMessage message) {
        Map<String, String> data = message.getData();
        String type = data.get("type");
        if (type == null) return;

        SharedPreferences sp = getSharedPreferences(CallReceiver.PREFS, MODE_PRIVATE);
        switch (type) {
            case "alert":
                Emergency.alert(this, data.get("from_name"));
                break;
            case "paired":
                sp.edit()
                        .putBoolean(Server.KEY_PAIRED, true)
                        .putString(Server.KEY_PARTNER, nz(data.get("partner_name")))
                        .apply();
                break;
            case "unpaired":
                sp.edit()
                        .putBoolean(Server.KEY_PAIRED, false)
                        .remove(Server.KEY_PARTNER)
                        .apply();
                break;
            default:
                break;
        }
    }

    @Override
    public void onNewToken(String token) {
        SharedPreferences sp = getSharedPreferences(CallReceiver.PREFS, MODE_PRIVATE);
        sp.edit().putString(Server.KEY_FCM, token).apply();
        Server.ensureIdentity(sp);
        Server.callSync("register", Server.registerBody(sp)); // zaten arka plandayız
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    /** Firebase hazır mı? (google-services.json olmadan derlenmişse hazır değildir) */
    static boolean firebaseReady(Context c) {
        try {
            return !com.google.firebase.FirebaseApp.getApps(c).isEmpty();
        } catch (Throwable t) {
            return false;
        }
    }

    /** Push anahtarını alır, sunucuya kaydeder, sonra done'ı çağırır (ana iş parçacığında). */
    static void registerDevice(Context c, Server.Callback done) {
        SharedPreferences sp = c.getSharedPreferences(CallReceiver.PREFS, MODE_PRIVATE);
        Server.ensureIdentity(sp);
        if (!firebaseReady(c)) {
            Server.call("register", Server.registerBody(sp), done);
            return;
        }
        try {
            FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task -> {
                if (task.isSuccessful() && task.getResult() != null) {
                    sp.edit().putString(Server.KEY_FCM, task.getResult()).apply();
                }
                Server.call("register", Server.registerBody(sp), done);
            });
        } catch (Throwable t) {
            Server.call("register", Server.registerBody(sp), done);
        }
    }
}
