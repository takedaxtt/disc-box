package com.takeda.xbox360presence;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.AccelerateDecelerateInterpolator;

public class IntroAnimationView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Bitmap emblem;
    private float progress = 0f;

    public IntroAnimationView(Context context) {
        super(context);
        init();
    }

    public IntroAnimationView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public IntroAnimationView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inScaled = false;

        emblem = BitmapFactory.decodeResource(
                getResources(),
                R.drawable.discbox_emblema_intro,
                options
        );

        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(4500);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());

        animator.addUpdateListener(animation -> {
            progress = (float) animation.getAnimatedValue();
            invalidate();
        });

        animator.start();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        float w = getWidth();
        float h = getHeight();

        canvas.drawColor(Color.BLACK);

        drawLightBeams(canvas, w, h);

        float logoStart = 0.25f;
        float logoProgress = Math.max(0f,
                Math.min(1f, (progress - logoStart) / 0.45f));

        logoProgress = 1f - (float) Math.pow(1f - logoProgress, 3);

        if (emblem != null && logoProgress > 0f) {
            drawEmblem(canvas, w, h, logoProgress);
        }

        drawTitle(canvas, w, h);
        drawSignature(canvas, w, h);
    }

    private void drawLightBeams(Canvas canvas, float w, float h) {
        float beamProgress = Math.max(0f,
                Math.min(1f, progress / 0.72f));

        float fade = (float) Math.sin(Math.PI * beamProgress);
        int alpha = (int) (105 * fade);

        if (alpha <= 0) return;

        float cx = w / 2f;
        float cy = h * 0.40f;

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);

        paint.setColor(Color.argb(alpha, 40, 255, 105));
        paint.setStrokeWidth(dp(2.2f));
        canvas.drawLine(-w * 0.1f, h * 0.18f, cx, cy, paint);
        canvas.drawLine(w * 1.1f, h * 0.18f, cx, cy, paint);
        canvas.drawLine(-w * 0.1f, h * 0.65f, cx, cy, paint);
        canvas.drawLine(w * 1.1f, h * 0.65f, cx, cy, paint);

        paint.setColor(Color.argb(alpha / 2, 100, 255, 145));
        paint.setStrokeWidth(dp(1f));
        canvas.drawLine(cx, -h * 0.05f, cx, cy, paint);

        paint.setStyle(Paint.Style.FILL);
    }

    private void drawEmblem(Canvas canvas, float w, float h, float amount) {
        float maxWidth = w * 0.66f;
        float maxHeight = h * 0.34f;

        float imageRatio = (float) emblem.getWidth() / emblem.getHeight();

        float drawWidth = maxWidth;
        float drawHeight = drawWidth / imageRatio;

        if (drawHeight > maxHeight) {
            drawHeight = maxHeight;
            drawWidth = drawHeight * imageRatio;
        }

        float scale = 0.88f + (0.12f * amount);
        drawWidth *= scale;
        drawHeight *= scale;

        float centerX = w / 2f;
        float centerY = h * 0.405f;

        RectF destination = new RectF(
                centerX - drawWidth / 2f,
                centerY - drawHeight / 2f,
                centerX + drawWidth / 2f,
                centerY + drawHeight / 2f
        );

        paint.setAlpha((int) (255 * amount));
        paint.setFilterBitmap(true);
        canvas.drawBitmap(emblem, null, destination, paint);
        paint.setAlpha(255);
    }

    private void drawTitle(Canvas canvas, float w, float h) {
        float amount = Math.max(0f,
                Math.min(1f, (progress - 0.58f) / 0.25f));

        if (amount <= 0f) return;

        paint.setAlpha((int) (255 * amount));
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextSize(dp(32f));

        canvas.drawText("DISC BOX", w / 2f, h * 0.68f, paint);

        paint.setAlpha(255);
    }

    private void drawSignature(Canvas canvas, float w, float h) {
        float amount = Math.max(0f,
                Math.min(1f, (progress - 0.78f) / 0.18f));

        if (amount <= 0f) return;

        paint.setAlpha((int) (150 * amount));
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.RIGHT);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(dp(11f));

        canvas.drawText("by Takedaxtt", w - dp(20f), h - dp(24f), paint);

        paint.setAlpha(255);
    }
}
