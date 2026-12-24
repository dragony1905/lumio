package com.cagri.titresim;

import android.app.Activity;
import android.graphics.Color;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Acil durum geldiğinde kilit ekranının üstünde açılan kırmızı uyarı ekranı. */
public class AlertActivity extends Activity {

    private static final int RED = 0xFFB91C1C;

    private LumioStyle ui;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Lumio modu ve renk teması (pencereler, yazı tipi); uyarı ekranı bilerek kırmızı kalır
        ui = LumioStyle.install(this);
        super.onCreate(savedInstanceState);
        LumioStyle.bars(this, RED, RED, false);
        L.init(this);

        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        String who = getIntent().getStringExtra("who");
        if (who == null || who.trim().isEmpty()) who = L.s("Eşin", "Your partner");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(RED);
        root.setPadding(dp(28), dp(28), dp(28), dp(28));

        root.addView(text("🆘", 72, false));
        root.addView(text(L.s("ACİL DURUM", "EMERGENCY"), 38, true));

        TextView sub = text(who + L.s(" acil yardım istiyor", " needs help now"), 20, false);
        sub.setPadding(0, dp(8), 0, dp(40));
        root.addView(sub);

        Button stop = new Button(this);
        stop.setAllCaps(false);
        stop.setText(L.s("DURDUR", "STOP"));
        stop.setTextSize(24);
        stop.setTypeface(ui.bold());
        stop.setTextColor(RED);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(100)); // hap şeklinde
        stop.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33B91C1C), bg, null));
        stop.setStateListAnimator(null);
        LumioStyle.press(stop);
        stop.setMinHeight(dp(80));
        stop.setOnClickListener(v -> {
            Emergency.stop(this);
            finish();
        });
        root.addView(stop, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private TextView text(String s, float sizeSp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(bold ? ui.bold() : ui.regular());
        return t;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
