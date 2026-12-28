package com.takeda.xbox360presence;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class IntroAnimationView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float progress = 0f;
    private Bitmap logo;

    public IntroAnimationView(Context context, AttributeSet attrs) {
        super(context, attrs);
        try {
            logo = BitmapFactory.decodeResource(getResources(),
                    R.drawable.discbox_logo_branco);
        } catch (Exception ignored) {}
    }

    public void start(Runnable onDone) {
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(1500);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (onDone != null) onDone.run();
            }
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        float cx = w / 2f, cy = h / 2f;
        canvas.drawColor(0xFF000000);
        if (logo == null) return;

        float alpha;
        if (progress < 0.35f) alpha = progress / 0.35f;
        else if (progress > 0.8f) alpha = (1f - progress) / 0.2f;
        else alpha = 1f;

        float pulse = 1f;
        float size = 420f * (0.92f + 0.08f * Math.min(1f, progress / 0.35f)) * pulse;


        paint.setAlpha((int) (255 * alpha));
        canvas.drawBitmap(logo, null,
                new RectF(cx - size / 2, cy - size / 2,
                        cx + size / 2, cy + size / 2), paint);
        paint.setAlpha(255);
    }
}
