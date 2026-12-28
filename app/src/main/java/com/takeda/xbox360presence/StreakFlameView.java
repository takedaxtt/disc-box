package com.takeda.xbox360presence;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

/**
 * Foguinho do streak baseado na imagem do Arthur: balanca, pulsa,
 * cresce com os dias seguidos e fica cinza/quase apagado sem streak.
 */
public class StreakFlameView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF dest = new RectF();
    private Bitmap flame;
    private ValueAnimator animator;
    private float phase = 0f;
    private int streakDays = 0;

    public StreakFlameView(Context context) {
        super(context);
        init(context);
    }

    public StreakFlameView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    private void init(Context context) {
        flame = BitmapFactory.decodeResource(
                context.getResources(), R.drawable.streak_flame);
    }

    public void setStreakDays(int days) {
        streakDays = Math.max(0, days);
        invalidate();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (animator != null && animator.isRunning()) return;
        animator = ValueAnimator.ofFloat(0f, (float) (Math.PI * 2));
        animator.setDuration(1100);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(a -> {
            phase = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDetachedFromWindow() {
        if (animator != null) animator.cancel();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (flame == null) return;
        float w = getWidth();
        float h = getHeight();

        float growth = streakDays == 0
                ? 0.48f
                : 0.66f + Math.min(streakDays, 14) * 0.024f;
        float speed = streakDays == 0 ? 0.35f : 1f;
        float pulse = 1f;
        float swayDeg = (float) Math.sin(phase * speed)
                * (streakDays == 0 ? 1.2f : 3.5f);

        float size = Math.min(w, h) * growth * pulse;
        float cx = w / 2f;
        float baseY = h * 0.94f;
        dest.set(cx - size / 2f, baseY - size, cx + size / 2f, baseY);

        paint.setAlpha(streakDays == 0 ? 140 : 255);
        if (streakDays == 0) {
            ColorMatrix matrix = new ColorMatrix();
            matrix.setSaturation(0f);
            paint.setColorFilter(new ColorMatrixColorFilter(matrix));
        } else {
            paint.setColorFilter(null);
        }

        canvas.drawBitmap(flame, null, dest, paint);
    }
}
