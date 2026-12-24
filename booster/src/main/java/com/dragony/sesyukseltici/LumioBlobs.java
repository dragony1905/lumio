package com.dragony.sesyukseltici;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Camın arkasındaki renkli ışık: renk temasının renklerinde dört büyük, yumuşak leke yavaşça süzülür.
 * Android 12+ üzerinde bulanıklaştırılır. Lumio'nun ana ekranındaki ışıklarla aynı.
 */
final class LumioBlobs extends View {

    private static final float[][] SPEC = {
            // x, y, yarıçap, faz, sürüklenme x, sürüklenme y
            {0.10f, 0.08f, 0.58f, 0.00f, 0.12f, 0.06f},
            {0.95f, 0.30f, 0.50f, 0.27f, 0.10f, 0.08f},
            {0.15f, 0.72f, 0.46f, 0.52f, 0.11f, 0.05f},
            {0.88f, 0.96f, 0.44f, 0.78f, 0.09f, 0.07f},
    };

    private final int[] colors;
    private final Shader[] shaders = new Shader[SPEC.length];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final boolean blurred = Build.VERSION.SDK_INT >= 31;
    private float t;
    private ValueAnimator animator;

    LumioBlobs(Context c, int[] colors) {
        super(c);
        this.colors = colors;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);
        if (Build.VERSION.SDK_INT >= 31) setRenderEffect(RenderEffect.createBlurEffect(80f, 80f, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float size = Math.max(w, h);
        float mid = blurred ? 0.55f : 0.45f;
        for (int i = 0; i < SPEC.length && i < colors.length; i++) {
            float radius = Math.max(1f, size * SPEC[i][2]);
            int c = colors[i];
            shaders[i] = new RadialGradient(0f, 0f, radius,
                    new int[]{c, scaleAlpha(c, 0.55f), c & 0x00FFFFFF},
                    new float[]{0f, mid, 1f},
                    Shader.TileMode.CLAMP);
        }
    }

    private static int scaleAlpha(int color, float f) {
        int a = Math.max(0, Math.min(255, (int) ((color >>> 24) * f)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (w <= 0f || h <= 0f) return;
        float size = Math.max(w, h);
        for (int i = 0; i < SPEC.length; i++) {
            Shader s = shaders[i];
            if (s == null) continue;
            float[] b = SPEC[i];
            float a = (float) (2.0 * Math.PI * (t + b[3]));
            float cx = w * (b[0] + b[4] * (float) Math.sin(a));
            float cy = h * (b[1] + b[5] * (float) Math.cos(a + 1.3f));
            float scale = 1f + 0.06f * (float) Math.sin(2f * a);
            paint.setShader(s);
            canvas.save();
            canvas.translate(cx, cy);
            canvas.scale(scale, scale);
            canvas.drawCircle(0f, 0f, size * b[2], paint);
            canvas.restore();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        // "Animasyonları kaldır" açıksa ışıklar durağan kalır
        if (animator != null || !ValueAnimator.areAnimatorsEnabled()) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(22_000L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.RESTART);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(an -> {
            t = (float) an.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        animator = null;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (animator == null) return;
        if (visibility == VISIBLE) {
            if (animator.isPaused()) animator.resume();
        } else if (animator.isRunning()) {
            animator.pause();
        }
    }
}
