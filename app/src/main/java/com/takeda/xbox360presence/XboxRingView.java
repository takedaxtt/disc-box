package com.takeda.xbox360presence;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Ring of Light do Xbox 360: 4 arcos verdes que acendem em sequencia,
 * igual ao anel ao redor do botao guia do controle/console.
 */
public class XboxRingView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    private ValueAnimator animator;
    private float phase = 0f;
    private long celebrateUntil = 0L;

    public XboxRingView(Context context) {
        super(context);
        init();
    }

    public XboxRingView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        startAnimation();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    public void celebrate() {
        celebrateUntil = System.currentTimeMillis() + 3000L;
        startAnimation();
        invalidate();
    }

    private void startAnimation() {
        if (animator != null && animator.isRunning()) return;
        animator = ValueAnimator.ofFloat(0f, 4f);
        animator.setDuration(2400);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float size = Math.min(getWidth(), getHeight());
        float stroke = size * 0.075f;
        paint.setStrokeWidth(stroke);
        float inset = stroke / 2f + size * 0.02f;
        bounds.set(
                (getWidth() - size) / 2f + inset,
                (getHeight() - size) / 2f + inset,
                (getWidth() + size) / 2f - inset,
                (getHeight() + size) / 2f - inset);

        // 4 quadrantes com respiro entre eles, comecando no topo
        for (int i = 0; i < 4; i++) {
            float start = -90f + i * 90f + 7f;
            float sweep = 76f;

            // brilho do quadrante ativo na sequencia
            float distance = Math.abs(phase - i);
            distance = Math.min(distance, 4f - distance);
            float glow = Math.max(0f, 1f - distance);
            if (System.currentTimeMillis() < celebrateUntil) {
                // todos piscando juntos, rapido
                glow = (float) Math.abs(Math.sin(
                        System.currentTimeMillis() / 130.0));
            }

            // base apagada
            paint.setColor(Color.argb(46, 87, 212, 119));
            paint.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            canvas.drawArc(bounds, start, sweep, false, paint);

            if (glow > 0.02f) {
                int alpha = (int) (90 + 165 * glow);
                paint.setColor(Color.argb(alpha, 120, 255, 140));
                paint.setShadowLayer(stroke * 1.6f * glow, 0f, 0f,
                        Color.argb((int) (200 * glow), 60, 255, 90));
                canvas.drawArc(bounds, start, sweep, false, paint);
            }
        }
        paint.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
    }
}
