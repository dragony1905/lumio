package com.orbit.game;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.content.SharedPreferences;
import android.view.Display;
import android.view.View;
import android.view.WindowManager;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.credentials.ClearCredentialStateRequest;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.ClearCredentialException;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;
import androidx.webkit.WebViewAssetLoader;

import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;

import org.json.JSONObject;

import java.util.concurrent.Executor;

/**
 * ORBİT: oyunun tamamı assets/orbit.html içinde. Bu aktivite onu tam ekran bir WebView'da çalıştırır.
 * Oyun https://appassets.androidplatform.net/assets/orbit.html adresinden yüklenir (güvenli kaynak),
 * böylece sunucuyla (Lovable Cloud) konuşabilir; internet yoksa çevrim dışı oynanır.
 * Google ile giriş: telefonun kendi Google hesabı seçicisi (Credential Manager). Alınan kimlik belirteci
 * oyuna verilir, oyun bununla sunucuda oturum açar.
 */
public class MainActivity extends Activity {
    private static final int BG = Color.rgb(0xF8, 0xF6, 0xF0);   // açık tema: kırık beyaz
    private static final String HOME = "https://appassets.androidplatform.net/assets/orbit.html";
    private WebView web;
    private volatile boolean pageReady = false;   // 3.0.3: oyun menüsü çizildi mi (açılış ekranı o zamana kadar kalır)

    // İstenen kare hızına uyan en yüksek ekran yenileme hızını seçer (aynı çözünürlükte). 30 FPS için 60 Hz kullanılır.
    private void applyFrameRate(int hz) {
        try {
            Display d = getWindowManager().getDefaultDisplay();
            Display.Mode cur = d.getMode(), best = null;
            float want = Math.max(hz, 60) + 1f;
            for (Display.Mode m : d.getSupportedModes()) {
                if (m.getPhysicalWidth() != cur.getPhysicalWidth() || m.getPhysicalHeight() != cur.getPhysicalHeight()) continue;
                if (m.getRefreshRate() <= want && (best == null || m.getRefreshRate() > best.getRefreshRate())) best = m;
            }
            if (best == null) return;
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = best.getModeId();
            lp.preferredRefreshRate = best.getRefreshRate();
            getWindow().setAttributes(lp);
        } catch (Exception ignored) { }
    }

    private void releaseLaunch() {
        if (pageReady) return;
        pageReady = true;
        // 3.2.1: açılış görseli (logo) pencerenin zemininde kalmasın; klavye açılıp kapanırken
        // WebView yeniden boyutlanırken arkada logo/açık renk görünmesin, düz tema rengi görünsün
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(barColor));
        View c = findViewById(android.R.id.content); if (c != null) c.invalidate();
    }
    private long lastBack;
    private CredentialManager credentials;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Executor onMain = main::post;
    private Ads ads;
    private static final int PICK_PHOTO = 7;
    private ValueCallback<Uri[]> photoCallback;
    private static final String APP_HOST = "appassets.androidplatform.net";
    /** Yerel köprü yalnızca oyunun kendi sayfası açıkken çalışır (başka bir sayfa köprüyü çağıramaz). */
    private volatile boolean trustedPage = false;
    private int barColor = BG;
    private boolean barDark = false;

    /** Durum ve gezinme çubuğunu arayüz temasına uydurur (koyu temada açık simgeler). */
    @SuppressWarnings("deprecation")
    private void applyBars(int color, boolean dark) {
        Window w = getWindow();
        w.setStatusBarColor(color);
        w.setNavigationBarColor(color);
        View d = w.getDecorView();
        int f = d.getSystemUiVisibility();
        f = dark ? (f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        if (Build.VERSION.SDK_INT >= 26)
            f = dark ? (f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : (f | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        d.setSystemUiVisibility(f);
        if (web != null) web.setBackgroundColor(color);
        if (pageReady) w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(color));
    }

    private static boolean isAppUrl(Uri u) {
        return u != null && "https".equals(u.getScheme()) && APP_HOST.equals(u.getHost());
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        // Son seçilen arayüz temasının rengi (açılışta açık renk parlaması olmasın)
        SharedPreferences bars = getSharedPreferences("orbit_ui", MODE_PRIVATE);
        barColor = bars.getInt("bar", BG);
        barDark = bars.getBoolean("dark", false);
        applyBars(barColor, barDark);
        credentials = CredentialManager.create(this);
        ads = new Ads(this, this::sendAd);
        ads.init();

        final WebViewAssetLoader assets = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        // Güvenlik: hata ayıklama derlemesi dışında WebView'a bilgisayardan bağlanılamaz
        WebView.setWebContentsDebuggingEnabled(false);
        applyFrameRate(getSharedPreferences("orbit_ui", MODE_PRIVATE).getInt("fps", 120));   // 3.0.1: varsayılan 120 FPS (ekran destekliyorsa)
        web = new WebView(this);
        web.setBackgroundColor(barColor);
        // 3.0.1: oyun kendi içindeki panelleri kaydırır; WebView'ın kendi kaydırma çubuğu ve kenar parlaması görünmesin
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);              // localStorage: profiller, kupalar, rekorlar
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);                // cihaz dosyalarına file:// ile erişim yok
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);   // https sayfada http içerik yüklenmez
        s.setGeolocationEnabled(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setSupportMultipleWindows(false);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);   // bilinen zararlı adreslere karşı Google Güvenli Tarama
        s.setAllowContentAccess(true);              // profil fotoğrafı: seçilen resim content:// adresinden okunur
        s.setUserAgentString(s.getUserAgentString() + " ORBITApp/1.8");   // oyun, uygulama içinde olduğunu bilir
        web.addJavascriptInterface(new NativeBridge(), "OrbitNative");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                return assets.shouldInterceptRequest(req.getUrl());
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                trustedPage = isAppUrl(Uri.parse(url));
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if (isAppUrl(u)) return false;
                // Dış bağlantılar yalnızca https ise ve kullanıcı dokunduysa tarayıcıda açılır; intent:, javascript:, file: vb. engellenir
                if ("https".equals(u.getScheme()) && req.hasGesture()) {
                    try {
                        Intent i = new Intent(Intent.ACTION_VIEW, u);
                        i.addCategory(Intent.CATEGORY_BROWSABLE);
                        startActivity(i);
                    } catch (Exception ignored) { }
                }
                return true;
            }
        });

        // Profil fotoğrafı: oyundaki "Fotoğraf seç" düğmesi Android'in kendi resim seçicisini açar (izin gerekmez)
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (photoCallback != null) photoCallback.onReceiveValue(null);
                photoCallback = callback;
                try {
                    Intent pick = params.createIntent();
                    pick.setType("image/*");               // yalnızca resim seçilebilir
                    startActivityForResult(pick, PICK_PHOTO);
                } catch (Exception e) {
                    photoCallback = null;
                    return false;
                }
                return true;
            }
        });

        FrameLayout root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        // 3.0.3: tek açılış ekranı. Android'in açılış ekranı (simge) oyunun menüsü hazır olana kadar ekranda kalır,
        // ardından doğrudan menü gelir (oyun uygulama içinde kendi açılış logosunu göstermez). En geç 5 sn.
        if (state == null) {
            final View content = findViewById(android.R.id.content);
            content.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override public boolean onPreDraw() {
                    if (!pageReady) return false;
                    content.getViewTreeObserver().removeOnPreDrawListener(this);
                    return true;
                }
            });
            main.postDelayed(this::releaseLaunch, 5000);
        } else pageReady = true;
        shareLumioSession();
        if (state != null) web.restoreState(state);
        else web.loadUrl(HOME);
    }

    /**
     * Lumio: Lumio'da ORBİT hesabıyla giriş yapılmışsa, oyunda oturum yoksa aynı oturum oyuna verilir.
     * Yalnızca oyunun kendi adresinde (appassets) çalışır.
     */
    private void shareLumioSession() {
        try {
            String sess = com.dragony.lumio.core.account.LumioAccount.INSTANCE.sessionJson(this);
            if (sess == null || !androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) return;
            String js = "try{if(!localStorage.getItem('orbit.__sess'))localStorage.setItem('orbit.__sess'," + JSONObject.quote(sess) + ")}catch(e){}";
            java.util.Set<String> origins = new java.util.HashSet<>();
            origins.add("https://" + APP_HOST);
            androidx.webkit.WebViewCompat.addDocumentStartJavaScript(web, js, origins);
        } catch (Throwable ignored) { }
    }

    /** Oyunun çağırabildiği yerel işlevler: window.OrbitNative.googleSignIn(webClientId), googleSignOut() */
    private class NativeBridge {
        @JavascriptInterface
        public void googleSignIn(String webClientId) {
            if (!trustedPage) return;
            main.post(() -> startGoogleSignIn(webClientId));
        }

        // Uygulama içi güncelleme: bildirim okunur, APK indirilip doğrulanır, Android'in kurulum onayı açılır
        // Lumio: ORBİT, Lumio ile birlikte güncellenir; uygulama içi APK güncellemesi yok
        @JavascriptInterface public void updateCheck() {
            if (!trustedPage) return;
            try { JSONObject o = new JSONObject(); o.put("type", "manifest"); o.put("ok", false); o.put("code", 0); sendUpdate(o); } catch (Exception ignored) { }
        }
        @JavascriptInterface public void updateDownload(String url, String sha256, double size, double code) { }
        @JavascriptInterface public void updateInstall() { }

        // Genel arayüz teması: yalnızca #RRGGBB kabul edilir
        @JavascriptInterface public void setSystemBars(String hex, boolean dark) {
            if (!trustedPage || hex == null || !hex.matches("#[0-9A-Fa-f]{6}")) return;
            final int c = Color.parseColor(hex);
            getSharedPreferences("orbit_ui", MODE_PRIVATE).edit().putInt("bar", c).putBoolean("dark", dark).apply();
            main.post(() -> { barColor = c; barDark = dark; applyBars(c, dark); });
        }

        // 3.0.3: oyun menüsünü çizdi: Android'in açılış ekranı kalkar
        @JavascriptInterface public void appReady() { if (trustedPage) main.post(MainActivity.this::releaseLaunch); }

        // 3.0.1: kare hızı (FPS) ayarı. Telefon 90/120 Hz destekliyorsa uygulama o yenileme hızını ister
        // (bazı telefonlar uygulamaları istemedikçe 60 Hz'de tutar). maxFrameRate: ekranın en yüksek yenileme hızı.
        @JavascriptInterface public void setFrameRate(int hz) {
            if (!trustedPage || hz < 1 || hz > 240) return;
            getSharedPreferences("orbit_ui", MODE_PRIVATE).edit().putInt("fps", hz).apply();
            main.post(() -> applyFrameRate(hz));
        }
        @JavascriptInterface public float maxFrameRate() {
            try { float m = 0; for (Display.Mode x : getWindowManager().getDefaultDisplay().getSupportedModes()) m = Math.max(m, x.getRefreshRate()); return m; } catch (Exception e) { return 60f; }
        }

        // Reklamlar (ads.properties). Oyun önce durumu sorar; reklam yoksa normal akışla devam eder.
        @JavascriptInterface public String adsStatus() { return trustedPage ? ads.status() : "{\"mode\":\"off\"}"; }
        @JavascriptInterface public void showInterstitial() { if (trustedPage) ads.showInterstitial(); }
        @JavascriptInterface public void showAdsPrivacy() { if (trustedPage) ads.showPrivacy(); }
        @JavascriptInterface public void showRewarded(String matchId) {
            if (!trustedPage || matchId == null || matchId.length() > 64) return;
            ads.showRewarded(matchId);
        }

        // 3.4: "Sistem" arayüz teması: telefonun koyu tema ayarı (uygulamanın kendi teması hep açık olduğu için WebView bunu bilemez)
        @JavascriptInterface public boolean isSystemDark() {
            return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        }

        // 3.4: skor kartı (PNG, base64) Android'in paylaş menüsüyle paylaşılır. Yalnızca PNG, en çok 6 MB.
        @JavascriptInterface public void shareImage(String b64, String text) {
            if (!trustedPage || b64 == null || b64.length() > 8_000_000) return;
            final byte[] png;
            try { png = android.util.Base64.decode(b64, android.util.Base64.DEFAULT); } catch (IllegalArgumentException e) { return; }
            if (png.length < 8 || (png[0] & 0xff) != 0x89 || png[1] != 'P' || png[2] != 'N' || png[3] != 'G') return;
            final String msg = text == null ? "" : text.length() > 300 ? text.substring(0, 300) : text;
            main.post(() -> shareScoreImage(png, msg));
        }

        @JavascriptInterface
        public void googleSignOut() {
            if (!trustedPage) return;
            main.post(() -> credentials.clearCredentialStateAsync(new ClearCredentialStateRequest(), new CancellationSignal(), onMain,
                    new CredentialManagerCallback<Void, ClearCredentialException>() {
                        @Override public void onResult(Void v) { }
                        @Override public void onError(ClearCredentialException e) { }
                    }));
        }
    }

    private void shareScoreImage(byte[] png, String text) {
        try {
            java.io.File dir = new java.io.File(getCacheDir(), "share");
            if (!dir.isDirectory() && !dir.mkdirs()) return;
            java.io.File f = new java.io.File(dir, "orbit-skor.png");
            try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(png); }
            Uri uri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".photos", f);
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/png");
            send.putExtra(Intent.EXTRA_STREAM, uri);
            if (!text.isEmpty()) send.putExtra(Intent.EXTRA_TEXT, text);
            send.setClipData(android.content.ClipData.newRawUri("", uri));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, null));
        } catch (Exception e) {
            Toast.makeText(this, "Paylaşılamadı", Toast.LENGTH_SHORT).show();
        }
    }

    private void startGoogleSignIn(String webClientId) {
        if (webClientId == null || webClientId.trim().isEmpty()) { sendAuth(null, "config"); return; }
        GetSignInWithGoogleOption google = new GetSignInWithGoogleOption.Builder(webClientId.trim()).build();
        GetCredentialRequest request = new GetCredentialRequest.Builder().addCredentialOption(google).build();
        credentials.getCredentialAsync(this, request, new CancellationSignal(), onMain,
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        Credential c = result.getCredential();
                        if (c instanceof CustomCredential && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) {
                            try {
                                sendAuth(GoogleIdTokenCredential.createFrom(c.getData()).getIdToken(), null);
                            } catch (Exception e) {
                                sendAuth(null, "failed");
                            }
                        } else {
                            sendAuth(null, "failed");
                        }
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        if (e instanceof GetCredentialCancellationException) sendAuth(null, "cancel");
                        else if (e instanceof NoCredentialException) sendAuth(null, "nocred");
                        else sendAuth(null, "failed");
                    }
                });
    }

    /** Güncelleme olaylarını oyuna iletir: window.orbitUpdate({type, ...}) */
    private void sendUpdate(JSONObject o) {
        String js = "window.orbitUpdate && window.orbitUpdate(" + o + ")";
        main.post(() -> { if (web != null && trustedPage) web.evaluateJavascript(js, null); });
    }

    /** Reklam sonucunu oyuna iletir: window.orbitAdResult({type, ok, matchId}) */
    private void sendAd(String type, boolean ok, String matchId) {
        try {
            JSONObject o = new JSONObject();
            o.put("type", type); o.put("ok", ok); if (matchId != null) o.put("matchId", matchId);
            String js = "window.orbitAdResult && window.orbitAdResult(" + o + ")";
            main.post(() -> { if (web != null && trustedPage) web.evaluateJavascript(js, null); });
        } catch (Exception ignored) { }
    }

    /** Sonucu oyuna iletir: window.orbitNativeAuth({token}) ya da {error} */
    private void sendAuth(String token, String error) {
        try {
            JSONObject o = new JSONObject();
            if (token != null) o.put("token", token); else o.put("error", error);
            String js = "window.orbitNativeAuth && window.orbitNativeAuth(" + o + ")";
            // Google kimlik belirteci yalnızca oyunun kendi sayfasına verilir
            main.post(() -> { if (web != null && trustedPage) web.evaluateJavascript(js, null); });
        } catch (Exception ignored) { }
    }

    @Override
    @SuppressWarnings("deprecation")
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == PICK_PHOTO && photoCallback != null) {
            final Uri[] picked = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            final ValueCallback<Uri[]> cb = photoCallback;
            photoCallback = null;
            if (picked == null || picked.length == 0) { cb.onReceiveValue(picked); return; }
            // Telefonun fotoğrafı (HEIC, çok büyük, yan duran) önce uygun bir JPEG'e çevrilir; olmazsa özgün dosya verilir
            new Thread(() -> {
                Uri[] out = new Uri[picked.length];
                for (int i = 0; i < picked.length; i++) { Uri u = PhotoPrep.prepare(getApplicationContext(), picked[i]); out[i] = u != null ? u : picked[i]; }
                main.post(() -> cb.onReceiveValue(out));
            }, "orbit-photo").start();
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    // Uygulama arka plana geçince oyun kendini duraklatır ve müziği kısar (sayfa "gizli" olur).
    @Override
    protected void onPause() {
        web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) { web.removeJavascriptInterface("OrbitNative"); web.destroy(); web = null; }
        super.onDestroy();
    }

    // Geri tuşu: önce oyuna sorar (paneli kapat / duraklat). Oyun ele almazsa iki kez basınca çıkar.
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("(window.orbitBack && window.orbitBack()) ? '1' : '0'", value -> {
            if ("\"1\"".equals(value)) return;
            long now = System.currentTimeMillis();
            if (now - lastBack < 2000) finish();
            else {
                lastBack = now;
                Toast.makeText(this, "Çıkmak için tekrar bas", Toast.LENGTH_SHORT).show();
            }
        });
    }
}
