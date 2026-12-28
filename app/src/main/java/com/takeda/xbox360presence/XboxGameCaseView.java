package com.takeda.xbox360presence;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

public class XboxGameCaseView extends View {

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix bitmapMatrix = new Matrix();

    private Bitmap cover;
    private Bitmap box3d;
    private Bitmap backCover;
    private Bitmap spineTexture;
    private Bitmap topTexture;
    private Bitmap bottomTexture;
    private String gameTitle = "XBOX 360";
    private String gameMeta = "";

    private float rotationY = 14f;
    private float rotationX = -8f;
    private float depth = 25f;
    private float scale = 1f;
    private boolean compactMode = false;

    private ValueAnimator animator;

    private final float[] projected = new float[24];

    public XboxGameCaseView(Context context) {
        super(context);
        init();
    }

    public XboxGameCaseView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public XboxGameCaseView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        setClickable(true);
        setFocusable(true);
    }

    public void setBox3D(Bitmap bitmap) {
        box3d = bitmap;
        invalidate();
    }

    public void setCover(Bitmap bitmap) {
        cover = bitmap;
        invalidate();
    }

    public Bitmap getCoverBitmap() {
        return cover;
    }

    public void setCompactMode(boolean compact) {
        compactMode = compact;
        invalidate();
    }

    public void setBackCover(Bitmap bitmap) {
        backCover = bitmap;
        invalidate();
    }

    public void setGameInfo(String title, String meta) {
        gameTitle = title == null ? "XBOX 360" : title;
        gameMeta = meta == null ? "" : meta;
        if (spineTexture != null && !spineTexture.isRecycled()) {
            spineTexture.recycle();
        }
        spineTexture = buildSpineTexture();

        if (topTexture != null && !topTexture.isRecycled()) topTexture.recycle();
        if (bottomTexture != null && !bottomTexture.isRecycled()) bottomTexture.recycle();

        topTexture = buildEdgeTexture(true);
        bottomTexture = buildEdgeTexture(false);
        invalidate();
    }

    private Bitmap buildEdgeTexture(boolean top) {
        final int w = 1024;
        final int h = 160;

        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        if (top) {
            p.setShader(new LinearGradient(
                    0, 0, 0, h,
                    new int[] {
                            Color.rgb(224, 237, 222),
                            Color.rgb(83, 145, 91),
                            Color.rgb(22, 73, 39)
                    },
                    null, Shader.TileMode.CLAMP
            ));
        } else {
            p.setShader(new LinearGradient(
                    0, 0, 0, h,
                    new int[] {
                            Color.rgb(39, 55, 43),
                            Color.rgb(13, 31, 22),
                            Color.rgb(5, 16, 11)
                    },
                    null, Shader.TileMode.CLAMP
            ));
        }

        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        p.setColor(top ? 0xAAFFFFFF : 0x886FC982);
        c.drawRect(8, 8, w - 8, h - 8, p);
        p.setStyle(Paint.Style.FILL);

        p.setColor(top ? 0x55305038 : 0x553FA85B);
        for (int x = 22; x < w; x += 42) {
            c.drawLine(x, 14, x, h - 14, p);
        }

        if (top) {
            p.setColor(Color.rgb(19, 91, 43));
            c.drawCircle(88, 80, 48, p);

            p.setColor(Color.WHITE);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(8);
            c.drawLine(65, 55, 111, 105, p);
            c.drawLine(111, 55, 65, 105, p);
            p.setStyle(Paint.Style.FILL);

            p.setColor(Color.rgb(24, 55, 31));
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            p.setTextSize(66);
            c.drawText("XBOX 360", 165, 103, p);

            p.setColor(Color.rgb(235, 247, 233));
            p.setTextSize(25);
            c.drawText("OFFICIAL GAME CASE STYLE", 570, 96, p);

            p.setColor(0xAAFFFFFF);
            c.drawRect(165, 119, 930, 123, p);
        } else {
            p.setColor(Color.rgb(111, 194, 126));
            p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            p.setTextSize(57);
            c.drawText("DISC BOX", 34, 77, p);

            String id = "";
            int pos = gameMeta == null ? -1
                    : gameMeta.toUpperCase().indexOf("TITLE ID");
            if (pos >= 0) {
                id = gameMeta.substring(pos).replace("\\n", " ").trim();
                if (id.length() > 42) id = id.substring(0, 42);
            }

            p.setColor(Color.rgb(224, 235, 225));
            p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            p.setTextSize(29);
            c.drawText(id.isEmpty() ? "XBOX 360 GAME COLLECTION" : id,
                    350, 72, p);

            p.setColor(0xFF70C982);
            c.drawRect(34, 96, 970, 101, p);

            p.setColor(0xFFB8D8BE);
            for (int i = 0; i < 28; i++) {
                float x = 350 + i * 13;
                float bar = (i % 4 == 0) ? 35 : 20;
                c.drawRect(x, 115, x + 4, 115 + bar, p);
            }

            p.setColor(0xFFB8D8BE);
            p.setTextSize(18);
            c.drawText("360 ENTERTAINMENT SYSTEM  /  DISC BOX",
                    34, 139, p);
        }

        return bitmap;
    }

    private Bitmap buildSpineTexture() {
        final int w = 160;
        final int h = 1024;

        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bitmap);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        // Corpo branco característico do estojo Xbox 360.
        p.setShader(new LinearGradient(
                0, 0, w, 0,
                new int[] {
                        0xFFE0E3DD,
                        0xFFFFFEFA,
                        0xFFF5F6F1,
                        0xFFDDE2DA
                },
                null,
                Shader.TileMode.CLAMP
        ));
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // Filetes verdes discretos nas extremidades.
        p.setColor(Color.rgb(65, 151, 75));
        c.drawRect(0, 0, w, 7, p);
        c.drawRect(0, h - 7, w, h, p);

        // Cabeçalho Xbox 360.
        p.setColor(Color.rgb(16, 112, 48));
        c.drawCircle(w / 2f, 65, 29, p);

        p.setColor(Color.WHITE);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        c.drawLine(68, 47, 92, 83, p);
        c.drawLine(92, 47, 68, 83, p);
        p.setStyle(Paint.Style.FILL);

        p.setColor(Color.rgb(35, 67, 40));
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(23);
        c.drawText("XBOX", 80, 125, p);
        p.setTextSize(19);
        c.drawText("360", 80, 151, p);

        // Separador verde fino.
        p.setColor(Color.rgb(105, 177, 105));
        c.drawRect(13, 184, w - 13, 188, p);

        // Título vertical do jogo.
        String title = gameTitle == null ? "XBOX 360" : gameTitle.trim();
        if (title.isEmpty()) title = "XBOX 360";

        c.save();
        c.translate(w / 2f, 570);
        c.rotate(-90);

        p.setColor(Color.rgb(35, 65, 39));
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);

        float textSize = 54f;
        p.setTextSize(textSize);
        while (p.measureText(title) > 650 && textSize > 22f) {
            textSize -= 2f;
            p.setTextSize(textSize);
        }
        c.drawText(title, 0, textSize * 0.34f, p);
        c.restore();

        // Identificação inferior.
        p.setColor(Color.rgb(91, 164, 94));
        c.drawRect(18, 925, w - 18, 929, p);

        p.setColor(Color.rgb(37, 91, 44));
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(20);
        c.drawText("DISC BOX", 80, 965, p);

        String id = "";
        int pos = gameMeta == null ? -1
                : gameMeta.toUpperCase().indexOf("TITLE ID");
        if (pos >= 0) {
            id = gameMeta.substring(pos);
            int end = id.indexOf("\\n");
            if (end >= 0) id = id.substring(0, end);
            if (id.length() > 30) id = id.substring(0, 30);
        }

        p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        p.setTextSize(11);
        c.drawText(id.isEmpty() ? "XBOX 360" : id, 80, 990, p);

        return bitmap;
    }

    public void resetCase() {
        if (animator != null) animator.cancel();
        rotationY = 14f;
        rotationX = -8f;
        scale = 1f;
        invalidate();
    }

    public void flip() {
        if (animator != null && animator.isRunning()) return;

        float target = rotationY < 90f ? 198f : 18f;

        animator = ValueAnimator.ofFloat(rotationY, target);
        animator.setDuration(1050);
        animator.setInterpolator(new DecelerateInterpolator(1.35f));

        animator.addUpdateListener(a -> {
            rotationY = (float) a.getAnimatedValue();

            float progress = Math.abs(rotationY - target);
            scale = 1f + 0.035f * (1f - Math.min(1f, progress / 180f));

            rotationX = -8f + (float) Math.sin(Math.toRadians(rotationY)) * 7f;
            invalidate();
        });

        animator.start();
    }

    private float[] project(float x, float y, float z, float cx, float cy,
                             float cosY, float sinY, float cosX, float sinX,
                             float focal) {

        float rx = x * cosY + z * sinY;
        float rz = -x * sinY + z * cosY;

        float ry = y * cosX - rz * sinX;
        float finalZ = y * sinX + rz * cosX;

        float perspective = focal / Math.max(1f, focal - finalZ);

        return new float[] {
                cx + rx * perspective,
                cy + ry * perspective,
                finalZ
        };
    }

    private void polygon(Canvas canvas, float[][] points, int color) {
        Path path = new Path();
        path.moveTo(points[0][0], points[0][1]);

        for (int i = 1; i < points.length; i++) {
            path.lineTo(points[i][0], points[i][1]);
        }

        path.close();

        paint.setColor(color);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawPath(path, paint);
    }

    private void outlineFace(
            Canvas canvas, float[][] points, int color, float strokeWidth) {
        Path path = new Path();
        path.moveTo(points[0][0], points[0][1]);

        for (int i = 1; i < points.length; i++) {
            path.lineTo(points[i][0], points[i][1]);
        }

        path.close();
        paint.setColor(color);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(strokeWidth);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private float[][] face(float[][] vertices, int... indices) {
        float[][] result = new float[indices.length][2];

        for (int i = 0; i < indices.length; i++) {
            result[i][0] = vertices[indices[i]][0];
            result[i][1] = vertices[indices[i]][1];
        }

        return result;
    }


    private Path roundedFacePath(float[][] points, float radius) {
        int count = points.length;
        float[][] before = new float[count][2];
        float[][] after = new float[count][2];
        Path path = new Path();

        for (int i = 0; i < count; i++) {
            float[] current = points[i];
            float[] previous = points[(i + count - 1) % count];
            float[] next = points[(i + 1) % count];

            float prevLength = (float) Math.hypot(
                    previous[0] - current[0], previous[1] - current[1]);
            float nextLength = (float) Math.hypot(
                    next[0] - current[0], next[1] - current[1]);

            float r = Math.min(radius, Math.min(prevLength, nextLength) * 0.2f);
            float pt = prevLength > 0 ? r / prevLength : 0;
            float nt = nextLength > 0 ? r / nextLength : 0;

            before[i][0] = current[0] + (previous[0] - current[0]) * pt;
            before[i][1] = current[1] + (previous[1] - current[1]) * pt;
            after[i][0] = current[0] + (next[0] - current[0]) * nt;
            after[i][1] = current[1] + (next[1] - current[1]) * nt;
        }

        path.moveTo(before[0][0], before[0][1]);
        for (int i = 0; i < count; i++) {
            path.quadTo(points[i][0], points[i][1],
                    after[i][0], after[i][1]);
            int next = (i + 1) % count;
            path.lineTo(before[next][0], before[next][1]);
        }
        path.close();
        return path;
    }

    private void drawTexturedFace(Canvas canvas, float[][] points) {
        float density = getResources().getDisplayMetrics().density;
        Path rounded = roundedFacePath(points, 6f * density);

        canvas.save();
        canvas.clipPath(rounded);

        if (cover == null || cover.isRecycled()) {
            paint.setColor(Color.rgb(20, 65, 32));
            paint.setStyle(Paint.Style.FILL);
            canvas.drawPath(rounded, paint);
        } else {
            float[] source = {
                    0, 0,
                    cover.getWidth(), 0,
                    cover.getWidth(), cover.getHeight(),
                    0, cover.getHeight()
            };

            float[] destination = {
                    points[0][0], points[0][1],
                    points[1][0], points[1][1],
                    points[2][0], points[2][1],
                    points[3][0], points[3][1]
            };

            bitmapMatrix.reset();
            if (bitmapMatrix.setPolyToPoly(source, 0, destination, 0, 4)) {
                paint.setColor(Color.WHITE);
                paint.setStyle(Paint.Style.FILL);
                canvas.drawBitmap(cover, bitmapMatrix, paint);
            }
        }

        canvas.restore();

        // Moldura externa verde do estojo plástico.
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(3f * density);
        paint.setColor(0xAA6FA879);
        canvas.drawPath(rounded, paint);

        // Reflexo fino na borda transparente.
        paint.setStrokeWidth(0.9f * density);
        paint.setColor(0xCCFFFFFF);
        canvas.drawPath(rounded, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawBitmapFace(Canvas canvas, float[][] points, Bitmap bitmap) {
        if (bitmap == null || bitmap.isRecycled()) return;

        float[] source = {
                0, 0,
                bitmap.getWidth(), 0,
                bitmap.getWidth(), bitmap.getHeight(),
                0, bitmap.getHeight()
        };

        float[] destination = {
                points[0][0], points[0][1],
                points[1][0], points[1][1],
                points[2][0], points[2][1],
                points[3][0], points[3][1]
        };

        bitmapMatrix.reset();

        if (bitmapMatrix.setPolyToPoly(source, 0, destination, 0, 4)) {
            paint.setColor(Color.WHITE);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawBitmap(bitmap, bitmapMatrix, paint);
        }
    }

    private void drawBack(Canvas canvas, float[][] points) {
        if (backCover != null && !backCover.isRecycled()) {
            drawBitmapFace(canvas, points, backCover);
            return;
        }

        polygon(canvas, points, Color.rgb(23, 29, 34));

        float left = points[0][0];
        float top = points[0][1];
        float right = points[1][0];
        float bottom = points[3][1];

        paint.setColor(Color.rgb(120, 200, 120));
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(11f);
        canvas.drawText("XBOX 360", left + 12, top + 23, paint);

        paint.setColor(Color.WHITE);
        paint.setTextSize(15f);
        canvas.drawText(gameTitle, left + 12, top + 48, paint);

        paint.setColor(Color.rgb(205, 211, 207));
        paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        paint.setTextSize(9f);

        String[] lines = gameMeta.split("\n");

        float y = top + 70;
        for (String line : lines) {
            if (y > bottom - 15) break;

            String text = line;
            while (paint.measureText(text) > right - left - 24 && text.length() > 4) {
                text = text.substring(0, text.length() - 1);
            }

            canvas.drawText(text, left + 12, y, paint);
            y += 14;
        }

        paint.setColor(Color.rgb(120, 200, 120));
        paint.setTextSize(9f);
        canvas.drawText("DISC BOX", left + 12, bottom - 12, paint);
    }


    private void drawSideGlow(Canvas canvas, float[][] points) {
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;

        for (float[] point : points) {
            minY = Math.min(minY, point[1]);
            maxY = Math.max(maxY, point[1]);
            minX = Math.min(minX, point[0]);
            maxX = Math.max(maxX, point[0]);
        }

        float height = Math.max(1f, maxY - minY);
        Path side = new Path();
        side.moveTo(points[0][0], points[0][1]);
        for (int i = 1; i < points.length; i++) {
            side.lineTo(points[i][0], points[i][1]);
        }
        side.close();

        canvas.save();
        canvas.clipPath(side);

        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(
                0, maxY - height * 0.24f,
                0, maxY,
                new int[] { 0x00F4FFF5, 0x16F4FFF5, 0x48E8F8E9 },
                new float[] { 0f, 0.58f, 1f },
                Shader.TileMode.CLAMP
        ));

        canvas.drawRect(
                minX - 2f, maxY - height * 0.24f,
                maxX + 2f, maxY + 2f, paint
        );

        paint.setShader(null);
        canvas.restore();
    }


    private void drawEdgeFinish(Canvas canvas, float[][] points,
                                boolean top, float density) {
        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;

        Path facePath = new Path();
        facePath.moveTo(points[0][0], points[0][1]);

        for (int i = 0; i < points.length; i++) {
            float[] point = points[i];
            minX = Math.min(minX, point[0]);
            maxX = Math.max(maxX, point[0]);
            minY = Math.min(minY, point[1]);
            maxY = Math.max(maxY, point[1]);

            if (i > 0) facePath.lineTo(point[0], point[1]);
        }
        facePath.close();

        float height = Math.max(1f, maxY - minY);

        canvas.save();
        canvas.clipPath(facePath);

        if (top) {
            paint.setShader(new LinearGradient(
                    0, minY,
                    0, maxY,
                    new int[] {
                            0xA8F4FFF5,
                            0x388FE8A5,
                            0x0870C888
                    },
                    null,
                    Shader.TileMode.CLAMP
            ));
        } else {
            paint.setShader(new LinearGradient(
                    0, minY,
                    0, maxY,
                    new int[] {
                            0x183C8B50,
                            0x28508058,
                            0xA800170B
                    },
                    null,
                    Shader.TileMode.CLAMP
            ));
        }

        paint.setStyle(Paint.Style.FILL);
        canvas.drawRect(minX - 2f, minY - 2f,
                maxX + 2f, maxY + 2f, paint);

        paint.setShader(null);
        canvas.restore();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        if (box3d != null && !box3d.isRecycled()) {
            paint.setAlpha(255);
            paint.setColorFilter(null);
            paint.setShader(null);
            float scale = Math.min(
                    (float) getWidth() / box3d.getWidth(),
                    (float) getHeight() / box3d.getHeight());
            float w = box3d.getWidth() * scale;
            float h = box3d.getHeight() * scale;
            canvas.drawBitmap(box3d, null,
                    new RectF((getWidth() - w) / 2f, (getHeight() - h) / 2f,
                            (getWidth() + w) / 2f, (getHeight() + h) / 2f),
                    paint);
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        float horizontalMargin = compactMode ? 10f : 34f;
        float verticalMargin = compactMode ? 10f : 28f;

        float height = Math.min(
                getHeight() - verticalMargin * density,
                260f * density);

        float availableWidth = Math.min(
                getWidth() - horizontalMargin * density,
                190f * density);

        float width = compactMode
                ? Math.min(availableWidth, height * 0.70f)
                : availableWidth;

        if (width <= 0 || height <= 0) return;

        canvas.save();

        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        canvas.translate(-cx, -cy);


        float halfW = width / 2f;
        float halfH = height / 2f;
        float d = depth * density * (compactMode ? 0.62f : 1f);

        float angle = (float) Math.toRadians(rotationY);
        float tilt = (float) Math.toRadians(rotationX);

        float cosY = (float) Math.cos(angle);
        float sinY = (float) Math.sin(angle);
        float cosX = (float) Math.cos(tilt);
        float sinX = (float) Math.sin(tilt);

        float focal = width * 3.2f;

        float[][] raw = {
                {-halfW, -halfH, d / 2f},
                { halfW, -halfH, d / 2f},
                { halfW,  halfH, d / 2f},
                {-halfW,  halfH, d / 2f},
                {-halfW, -halfH, -d / 2f},
                { halfW, -halfH, -d / 2f},
                { halfW,  halfH, -d / 2f},
                {-halfW,  halfH, -d / 2f}
        };

        float[][] vertices = new float[8][3];

        for (int i = 0; i < 8; i++) {
            vertices[i] = project(
                    raw[i][0], raw[i][1], raw[i][2],
                    cx, cy, cosY, sinY, cosX, sinX, focal);
        }

        float[][] rightFace = face(vertices, 1, 5, 6, 2);
        float[][] leftFace = face(vertices, 4, 0, 3, 7);
        float[][] topFace = face(vertices, 4, 5, 1, 0);
        float[][] bottomFace = face(vertices, 3, 2, 6, 7);

        if (rotationY < 90f) {
            polygon(canvas, rightFace, Color.rgb(13, 72, 34));
            polygon(canvas, leftFace, Color.rgb(29, 112, 55));
        } else {
            polygon(canvas, leftFace, Color.rgb(13, 72, 34));
            polygon(canvas, rightFace, Color.rgb(29, 112, 55));
        }

        if (spineTexture != null && !spineTexture.isRecycled()) {
            if (sinY >= 0f) {
                drawBitmapFace(canvas, leftFace, spineTexture);
            } else {
                drawBitmapFace(canvas, rightFace, spineTexture);
            }
        }

        drawSideGlow(canvas, rightFace);
        drawSideGlow(canvas, leftFace);

        polygon(canvas, topFace, Color.rgb(132, 190, 132));
        polygon(canvas, bottomFace, Color.rgb(11, 55, 27));

        drawEdgeFinish(canvas, topFace, true, density);
        drawEdgeFinish(canvas, bottomFace, false, density);

        if (topTexture != null && !topTexture.isRecycled()) {
            drawBitmapFace(canvas, topFace, topTexture);
        }
        if (bottomTexture != null && !bottomTexture.isRecycled()) {
            drawBitmapFace(canvas, bottomFace, bottomTexture);
        }

        // Acabamento das bordas do plástico e da lombada física.
        outlineFace(canvas, rightFace, 0xB8BDE2C2, 1.25f * density);
        outlineFace(canvas, leftFace, 0xB8BDE2C2, 1.25f * density);
        outlineFace(canvas, topFace, 0x88D8F0D8, 1.0f * density);
        outlineFace(canvas, bottomFace, 0x88508058, 1.0f * density);

        float[][] visibleFace = rotationY < 90f
                ? face(vertices, 0, 1, 2, 3)
                : face(vertices, 5, 4, 7, 6);

        if (rotationY < 90f) {
            drawTexturedFace(canvas, visibleFace);
        } else {
            drawBack(canvas, visibleFace);
        }

        paint.setColor(0x66FFFFFF);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * density);
        Path outline = roundedFacePath(visibleFace, 6f * density);
        canvas.drawPath(outline, paint);
        paint.setStyle(Paint.Style.FILL);

        canvas.restore();
    }
}
