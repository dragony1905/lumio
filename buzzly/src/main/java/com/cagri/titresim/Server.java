package com.cagri.titresim;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Lovable sunucusundaki (Supabase edge functions) acil durum API'si için istemci. */
final class Server {

    static final String KEY_DEV_ID = "dev_id";
    static final String KEY_DEV_SECRET = "dev_secret";
    static final String KEY_MY_NAME = "my_name";
    static final String KEY_FCM = "fcm_token";
    static final String KEY_PAIRED = "paired";
    static final String KEY_PARTNER = "partner_name";

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    interface Callback {
        /** Her zaman ana iş parçacığında çağrılır. res hiçbir zaman boş değildir. */
        void done(JSONObject res);
    }

    private Server() {
    }

    static boolean configured() {
        return !BuildConfig.SERVER_URL.isEmpty();
    }

    /** İlk açılışta bu telefona ait kimliği (uuid + gizli anahtar) üretir. */
    static void ensureIdentity(SharedPreferences sp) {
        if (sp.getString(KEY_DEV_ID, "").isEmpty() || sp.getString(KEY_DEV_SECRET, "").length() != 64) {
            byte[] b = new byte[32];
            new SecureRandom().nextBytes(b);
            StringBuilder hex = new StringBuilder();
            for (byte x : b) hex.append(String.format("%02x", x));
            sp.edit()
                    .putString(KEY_DEV_ID, UUID.randomUUID().toString())
                    .putString(KEY_DEV_SECRET, hex.toString())
                    .apply();
        }
    }

    static JSONObject auth(SharedPreferences sp) {
        JSONObject o = new JSONObject();
        try {
            o.put("device_id", sp.getString(KEY_DEV_ID, ""));
            o.put("secret", sp.getString(KEY_DEV_SECRET, ""));
        } catch (JSONException ignored) {
            // olmaz
        }
        return o;
    }

    static JSONObject registerBody(SharedPreferences sp) {
        JSONObject o = auth(sp);
        try {
            o.put("name", sp.getString(KEY_MY_NAME, ""));
            o.put("fcm_token", sp.getString(KEY_FCM, ""));
        } catch (JSONException ignored) {
            // olmaz
        }
        return o;
    }

    static JSONObject with(JSONObject o, String key, Object value) {
        try {
            o.put(key, value);
        } catch (JSONException ignored) {
            // olmaz
        }
        return o;
    }

    /** Arka planda çağırır, sonucu ana iş parçacığına verir. */
    static void call(String fn, JSONObject body, Callback cb) {
        EXEC.execute(() -> {
            JSONObject r = callSync(fn, body);
            if (cb != null) MAIN.post(() -> cb.done(r));
        });
    }

    /** Ağ isteğini bu iş parçacığında yapar (ana iş parçacığında çağırma). */
    static JSONObject callSync(String fn, JSONObject body) {
        if (!configured()) return error("not_configured");
        HttpURLConnection con = null;
        try {
            URL url = new URL(BuildConfig.SERVER_URL.replaceAll("/+$", "") + "/" + fn);
            con = (HttpURLConnection) url.openConnection();
            con.setConnectTimeout(10000);
            con.setReadTimeout(15000);
            con.setRequestMethod("POST");
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] out = body.toString().getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = con.getOutputStream()) {
                os.write(out);
            }
            int code = con.getResponseCode();
            InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
            String text = read(in);
            try {
                JSONObject r = new JSONObject(text);
                if (!r.has("ok")) r.put("ok", code < 400);
                return r;
            } catch (JSONException e) {
                return error(code >= 400 ? "http_" + code : "bad_response");
            }
        } catch (Exception e) {
            return error("network");
        } finally {
            if (con != null) con.disconnect();
        }
    }

    private static String read(InputStream in) throws java.io.IOException {
        if (in == null) return "";
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    static JSONObject error(String code) {
        JSONObject o = new JSONObject();
        try {
            o.put("ok", false);
            o.put("error", code);
        } catch (JSONException ignored) {
            // olmaz
        }
        return o;
    }

    /** Sunucu hata kodunu kullanıcıya gösterilecek Türkçe metne çevirir. */
    static String errorText(JSONObject r) {
        String e = r.optString("error", "");
        switch (e) {
            case "network":
                return L.s("İnternet bağlantısı yok. Gerekirse eşini ara ya da 112'yi ara.",
                        "No internet connection. Call your partner or emergency services if needed.");
            case "not_configured":
                return L.s("Sunucu adresi ayarlanmamış.", "Server address is not set.");
            case "no_partner":
                return L.s("Eşleşme yok. Önce eşinle eşleş.", "Not paired. Pair with your partner first.");
            case "too_fast":
                return L.s("Çok hızlı! 10 saniye bekleyip tekrar dene.", "Too fast! Wait 10 seconds and try again.");
            case "partner_offline":
                return L.s("Eşinin telefonuna ulaşılamadı (uygulama silinmiş ya da hiç açılmamış olabilir). Eşini ara!",
                        "Couldn't reach your partner's phone (the app may be removed or never opened). Call them!");
            case "fcm_not_configured":
                return L.s("Sunucuda Firebase anahtarı eksik.", "Firebase key is missing on the server.");
            case "fcm_error":
                return L.s("Bildirim gönderilemedi. Tekrar dene ya da eşini ara.",
                        "Couldn't send the alert. Try again or call your partner.");
            case "invalid_code":
                return L.s("Kod geçersiz ya da süresi dolmuş.", "The code is invalid or expired.");
            case "own_code":
                return L.s("Bu senin kendi kodun. Kodu eşin girmeli.", "That's your own code. Your partner must enter it.");
            case "unauthorized":
                return L.s("Cihaz kaydı geçersiz. Uygulamayı kapatıp açmayı dene.",
                        "Device registration is invalid. Try restarting the app.");
            case "bad_request":
                return L.s("Geçersiz istek.", "Invalid request.");
            default:
                return L.s("Sunucu hatası (", "Server error (") + (e.isEmpty() ? "?" : e) + ").";
        }
    }
}
