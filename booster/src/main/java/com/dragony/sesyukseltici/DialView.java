package com.dragony.sesyukseltici;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.SweepGradient;
import android.graphics.Matrix;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

/** Parmakla çevrilen 270 derecelik yükseltme kadranı. */
final class DialView extends View {
    interface Listener { void onValue(int value, boolean finished); }

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private int value;
    private float lastAngle, exact;
    Listener listener;

    // Lumio teması (setPalette ile gelir); varsayılanlar eski koyu görünüm
    private int trackColor = 0xFF232733, startColor = 0xFF4FE3C1, textColor = 0xFFFFFFFF,
            mutedColor = 0xFF9AA1B2, knobStroke = 0;
    private Typeface boldFace, regularFace;

    DialView(Context c) { super(c); setContentDescription("Yükseltme kadranı"); }

    /** İz, başlangıç (renk teması), yazı ve soluk yazı renkleri ile Inter yazı tipleri. */
    void setPalette(int track, int start, int text, int muted, int knobStrokeColor, Typeface bold, Typeface regular) {
        trackColor = track; startColor = start; textColor = text; mutedColor = muted; knobStroke = knobStrokeColor;
        boldFace = bold; regularFace = regular;
        invalidate();
    }

    // Kadranın ilk üçte ikisi %0–200 (ince ayar), son üçte biri %200–2000.
    private static float fraction(int v) {
        return v <= Prefs.HIGH ? v * (2f / 3) / Prefs.HIGH : 2f / 3 + (v - Prefs.HIGH) / 3f / (Prefs.MAX_BOOST - Prefs.HIGH);
    }
    private static int valueAt(float f) {
        if (f <= 2f / 3) return Math.round(f * 1.5f * Prefs.HIGH);
        return Math.round((Prefs.HIGH + (f - 2f / 3) * 3 * (Prefs.MAX_BOOST - Prefs.HIGH)) / 10) * 10;
    }
    void setValue(int v) { value = v; invalidate(); }
    int getValue() { return value; }

    @Override protected void onMeasure(int w, int h) {
        int size = Math.min(MeasureSpec.getSize(w), (int) (300 * getResources().getDisplayMetrics().density));
        setMeasuredDimension(MeasureSpec.getSize(w), size);
    }

    @Override protected void onDraw(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) - 22 * d;
        arc.set(cx - r, cy - r, cx + r, cy + r);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(18 * d);
        p.setShader(null); p.setColor(trackColor);
        c.drawArc(arc, 135, 270, false, p);
        SweepGradient g = new SweepGradient(cx, cy, new int[]{startColor, 0xFFFFC857, 0xFFFF5D73, 0xFFFF5D73},
                new float[]{0f, .3f, .6f, 1f});
        Matrix m = new Matrix(); m.setRotate(125, cx, cy); g.setLocalMatrix(m);
        p.setShader(g);
        float sweep = 270f * fraction(value);
        if (value > 0) c.drawArc(arc, 135, sweep, false, p);
        p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(0xFFFFFFFF);
        double a = Math.toRadians(135 + sweep);
        float kx = cx + (float) Math.cos(a) * r, ky = cy + (float) Math.sin(a) * r;
        c.drawCircle(kx, ky, 13 * d, p);
        if (knobStroke != 0) { // açık zeminde beyaz topuzun kenarı
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(d); p.setColor(knobStroke);
            c.drawCircle(kx, ky, 13 * d, p);
            p.setStyle(Paint.Style.FILL);
        }
        p.setColor(textColor);
        p.setTextAlign(Paint.Align.CENTER); p.setTextSize(r * .46f);
        if (boldFace != null) { p.setTypeface(boldFace); p.setFakeBoldText(false); } else p.setFakeBoldText(true);
        c.drawText("%" + value, cx, cy + r * .1f, p);
        p.setFakeBoldText(false); p.setTextSize(15 * d); p.setColor(mutedColor);
        p.setTypeface(regularFace);
        c.drawText(value == 0 ? "yükseltme yok" : "+" + (Prefs.gainMb(value) / 100) + " dB kazanç", cx, cy + r * .38f, p);
    }

    private float angle(MotionEvent e) {
        return (float) Math.toDegrees(Math.atan2(e.getY() - getHeight() / 2f, e.getX() - getWidth() / 2f));
    }

    // Göreli döndürme: dokununca değer sıçramaz, kulak korunur.
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                float dx = e.getX() - getWidth() / 2f, dy = e.getY() - getHeight() / 2f;
                if (Math.hypot(dx, dy) > Math.min(getWidth(), getHeight()) / 2f) return false;
                getParent().requestDisallowInterceptTouchEvent(true);
                lastAngle = angle(e); exact = fraction(value);
                return true;
            case MotionEvent.ACTION_MOVE:
                float now = angle(e), delta = now - lastAngle;
                if (delta > 180) delta -= 360;
                if (delta < -180) delta += 360;
                lastAngle = now;
                exact = Math.max(0, Math.min(1, exact + delta / 270f));
                int v = valueAt(exact);
                if (v != value) {
                    if (v / 10 != value / 10) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                    value = v; invalidate();
                    if (listener != null) listener.onValue(v, false);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (listener != null) listener.onValue(value, true);
                return true;
            default:
                return true;
        }
    }
}
