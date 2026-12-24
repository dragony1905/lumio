package com.orbit.game;

import android.app.Activity;

/**
 * Reklamsız sürüm (ads.properties: mode=off). Reklam SDK'sı uygulamada yoktur.
 * Oyun "reklam yok" bilgisini alır ve normal akışla devam eder.
 */
public class Ads {
    public interface Result { void send(String type, boolean ok, String matchId); }

    public Ads(Activity activity, Result result) { this.result = result; }
    private final Result result;

    public void init() { }
    public String status() { return "{\"mode\":\"off\",\"interstitial\":false,\"rewarded\":false}"; }
    public void showInterstitial() { result.send("interstitial", false, null); }
    public void showRewarded(String matchId) { result.send("rewarded", false, matchId); }
    public boolean privacyRequired() { return false; }
    public void showPrivacy() { }
}
