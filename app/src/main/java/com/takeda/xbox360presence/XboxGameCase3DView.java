package com.takeda.xbox360presence;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.util.Log;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.TextureView;

import com.google.android.filament.Engine;
import com.google.android.filament.EntityManager;
import com.google.android.filament.Renderer;
import com.google.android.filament.View;
import com.google.android.filament.IndirectLight;
import com.google.android.filament.LightManager;
import com.google.android.filament.Renderer;
import com.google.android.filament.View;
import com.google.android.filament.TransformManager;
import com.google.android.filament.Material;
import com.google.android.filament.MaterialInstance;
import com.google.android.filament.RenderableManager;
import com.google.android.filament.Texture;
import com.google.android.filament.TextureSampler;
import com.google.android.filament.utils.Manipulator;
import com.google.android.filament.utils.ModelViewer;
import com.google.android.filament.android.UiHelper;
import com.google.android.filament.utils.Utils;
import com.google.android.filament.utils.Float3;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

public class XboxGameCase3DView extends TextureView
        implements Choreographer.FrameCallback {

    private static final String TAG = "XboxGameCase3D";
    private static final String MODEL_PATH = "models/xbox_360_game_box.glb";
    private static final String LABEL_MATERIAL = "label";
    private static final int ATLAS_SIZE = 1024;

    private static boolean filamentInitialized = false;

    private Engine engine;
    private ModelViewer viewer;
    private Texture dynamicTexture;
    private TextureSampler textureSampler;

    private Bitmap originalAtlas;
    private Bitmap frontCover;
    private Bitmap backCover;

    private boolean rendering = false;
    private boolean released = false;
    private boolean textureDirty = false;
    private int frameCount = 0;

    private String gameTitle = "XBOX 360";
    private String gameMeta = "";

    private final Object textureLock = new Object();

    private void diagnostic(String message) {
        Log.i(TAG, message);
        Diagnostics.log("3d_" + message);
    }

    public XboxGameCase3DView(Context context) {
        super(context);
        setOpaque(false);
    }

    public XboxGameCase3DView(Context context, AttributeSet attrs) {
        super(context, attrs);
        setOpaque(false);
    }

    public XboxGameCase3DView(
            Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setOpaque(false);
    }

    private static synchronized void initializeFilament() {
        if (!filamentInitialized) {
            Utils.init();
            filamentInitialized = true;
        }
    }

    public void setCover(Bitmap bitmap) {
        synchronized (textureLock) {
            frontCover = bitmap;
            textureDirty = true;
        }
        invalidate();
    }

    public void setBackCover(Bitmap bitmap) {
        synchronized (textureLock) {
            backCover = bitmap;
            textureDirty = true;
        }
        invalidate();
    }

    public void setGameInfo(String title, String meta) {
        synchronized (textureLock) {
            gameTitle = title == null || title.trim().isEmpty()
                    ? "XBOX 360" : title;
            gameMeta = meta == null ? "" : meta;
            textureDirty = true;
        }
        invalidate();
    }

    public void setCompactMode(boolean compact) {
        invalidate();
    }

    public void resetCase() {
        invalidate();
    }

    private long spinStartMs = 0L;
    private boolean interactive = true;
    private long lastTouchMs = 0L;
    private int renderedFrames = 0;

    public void setInteractive(boolean value) {
        interactive = value;
    }

    public void spinIntro() {
        spinStartMs = System.currentTimeMillis();
    }

    public void flip() {
        diagnostic("flip_requested");
    }

    public Bitmap getCoverBitmap() {
        synchronized (textureLock) {
            return frontCover;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!interactive) return false;
        lastTouchMs = System.currentTimeMillis();
        if (viewer != null) {
            viewer.onTouchEvent(event);
        }
        return true;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        released = false;
        diagnostic("attached");

        try {
            initializeFilament();

            engine = Engine.create();

            UiHelper uiHelper = new UiHelper(
                    UiHelper.ContextErrorPolicy.DONT_CHECK);
            uiHelper.setOpaque(false);

            Manipulator manipulator = new Manipulator.Builder()
                    .targetPosition(0.0f, 0.0f, 0.0f)
                    .orbitHomePosition(-1.05f, 0.2f, 2.9f)
                    .build(Manipulator.Mode.ORBIT);

            viewer = new ModelViewer(this, engine, uiHelper, manipulator);
            viewer.getView().setBlendMode(View.BlendMode.TRANSLUCENT);
            View.DynamicResolutionOptions dyn =
                    viewer.getView().getDynamicResolutionOptions();
            dyn.enabled = false;
            viewer.getView().setDynamicResolutionOptions(dyn);
            Renderer.ClearOptions clearOptions =
                    viewer.getRenderer().getClearOptions();
            clearOptions.clearColor = new float[] {0f, 0f, 0f, 0f};
            clearOptions.clear = true;
            viewer.getRenderer().setClearOptions(clearOptions);

            loadOriginalAtlas();
            loadModel();
            setupVisibilityTest();

            rendering = true;
            Choreographer.getInstance().postFrameCallback(this);
            diagnostic("render_loop_started");

        } catch (Throwable e) {
            diagnostic("init_failed_" + e.getClass().getSimpleName()
                    + "_" + String.valueOf(e.getMessage()));
            Log.e(TAG, "Erro ao iniciar modelo 3D.", e);
            releaseViewer();
        }
    }

    private void setupVisibilityTest() {

        int light = EntityManager.get().create();
        new LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 1.0f, 1.0f)
                .intensity(70000.0f)
                .direction(0.0f, -0.5f, -1.0f)
                .build(engine, light);
        viewer.getScene().addEntity(light);

        int backLight = EntityManager.get().create();
        new LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 1.0f, 1.0f)
                .intensity(50000.0f)
                .direction(0.0f, -0.5f, 1.0f)
                .build(engine, backLight);
        viewer.getScene().addEntity(backLight);

        int topLight = EntityManager.get().create();
        new LightManager.Builder(LightManager.Type.DIRECTIONAL)
                .color(1.0f, 1.0f, 1.0f)
                .intensity(50000.0f)
                .direction(0.0f, -1.0f, 0.0f)
                .build(engine, topLight);
        viewer.getScene().addEntity(topLight);

        float[] irradiance = new float[] {
                0.9f, 0.9f, 0.9f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f
        };
        IndirectLight ambient = new IndirectLight.Builder()
                .irradiance(3, irradiance)
                .intensity(45000.0f)
                .build(engine);
        viewer.getScene().setIndirectLight(ambient);

        addPointLight(0.0f, 1.5f, 3.0f);
        addPointLight(0.0f, 1.5f, -3.0f);
        addPointLight(3.0f, 0.5f, 0.0f);
        addPointLight(-3.0f, 0.5f, 0.0f);

        diagnostic("visibility_test_applied");
    }

    private void addPointLight(float x, float y, float z) {
        int light = EntityManager.get().create();
        new LightManager.Builder(LightManager.Type.POINT)
                .color(1.0f, 1.0f, 1.0f)
                .intensity(25000.0f)
                .falloff(12.0f)
                .build(engine, light);

        TransformManager tm = engine.getTransformManager();
        int instance = tm.getInstance(light);
        float[] matrix = new float[16];
        android.opengl.Matrix.setIdentityM(matrix, 0);
        android.opengl.Matrix.translateM(matrix, 0, x, y, z);
        tm.setTransform(instance, matrix);

        viewer.getScene().addEntity(light);
    }

    private void loadOriginalAtlas() throws Exception {
        try (InputStream input = getContext().getAssets()
                .open("models/label_original.jpg");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            byte[] bytes = output.toByteArray();
            originalAtlas = BitmapFactoryCompat.decode(bytes);

            if (originalAtlas == null) {
                throw new IllegalStateException(
                        "Não foi possível decodificar label_original.jpg");
            }

            diagnostic("original_atlas_loaded_"
                    + originalAtlas.getWidth() + "x"
                    + originalAtlas.getHeight());
        }
    }

    private void loadModel() throws Exception {
        byte[] modelBytes;

        try (InputStream input = getContext().getAssets()
                .open(MODEL_PATH);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            modelBytes = output.toByteArray();
        }

        ByteBuffer modelBuffer = ByteBuffer
                .allocateDirect(modelBytes.length)
                .order(ByteOrder.nativeOrder());

        modelBuffer.put(modelBytes);
        modelBuffer.flip();

        viewer.loadModelGlb(modelBuffer);

        if (viewer.getAsset() == null ||
                viewer.getAsset().getInstance() == null) {
            throw new IllegalStateException(
                    "Asset GLB não disponibilizou instância.");
        }

        MaterialInstance[] materials =
                viewer.getAsset().getInstance().getMaterialInstances();

        boolean labelFound = false;

        for (MaterialInstance material : materials) {
            material.setCullingMode(Material.CullingMode.NONE);
            String name = material.getName();

            diagnostic("loaded_material_" + name);

            if (LABEL_MATERIAL.equals(name)) {
                if (!material.getMaterial().hasParameter("baseColorMap")) {
                    throw new IllegalStateException(
                            "Material label sem baseColorMap.");
                }
                labelFound = true;
            }
        }

        if (!labelFound) {
            throw new IllegalStateException(
                    "Material label não encontrado.");
        }

        // O papel da capa fica 0.0005 abaixo do plastico do estojo;
        // escalar a malha label na espessura expoe frente e verso.
        RenderableManager rm = engine.getRenderableManager();
        TransformManager tm = engine.getTransformManager();
        for (int entity : viewer.getAsset().getEntities()) {
            int ri = rm.getInstance(entity);
            if (ri == 0) continue;
            MaterialInstance mi = rm.getMaterialInstanceAt(ri, 0);
            if (mi != null && LABEL_MATERIAL.equals(mi.getName())) {
                int ti = tm.getInstance(entity);
                float[] current = new float[16];
                tm.getTransform(ti, current);
                float[] scale = new float[16];
                android.opengl.Matrix.setIdentityM(scale, 0);
                android.opengl.Matrix.scaleM(scale, 0, 1.0f, 1.08f, 1.0f);
                float[] result = new float[16];
                android.opengl.Matrix.multiplyMM(result, 0, current, 0, scale, 0);
                tm.setTransform(ti, result);
                diagnostic("label_mesh_pushed_out");
            }
        }

        viewer.transformToUnitCube(new Float3(0f, 0f, 0f));

        textureDirty = true;
        updateDynamicTexture();

        diagnostic("glb_and_label_ready");
    }

    private Bitmap buildAtlas() {
        Bitmap atlas = Bitmap.createBitmap(
                ATLAS_SIZE, ATLAS_SIZE, Bitmap.Config.ARGB_8888);

        Canvas canvas = new Canvas(atlas);

        if (originalAtlas != null) {
            canvas.drawBitmap(
                    originalAtlas,
                    null,
                    new RectF(0, 0, ATLAS_SIZE, ATLAS_SIZE),
                    null);
        }

        // Lombada: apagar a arte original e escrever o nome do jogo
        Paint spinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        spinePaint.setColor(0xFF0B0F0C);
        canvas.drawRect(ATLAS_SIZE * 0.47171f, 0,
                ATLAS_SIZE * 0.52829f, ATLAS_SIZE, spinePaint);

        Paint spineText = new Paint(Paint.ANTI_ALIAS_FLAG);
        spineText.setColor(0xFFFFFFFF);
        spineText.setTextSize(44f);
        spineText.setTypeface(Typeface.create(
                Typeface.SANS_SERIF, Typeface.BOLD));
        spineText.setTextAlign(Paint.Align.CENTER);
        canvas.save();
        canvas.rotate(90f, ATLAS_SIZE * 0.5f, ATLAS_SIZE * 0.5f);
        canvas.drawText(gameTitle, ATLAS_SIZE * 0.5f,
                ATLAS_SIZE * 0.5f + 15f, spineText);
        canvas.restore();

        Bitmap front;
        Bitmap back;

        synchronized (textureLock) {
            front = frontCover;
            back = backCover;
        }

        /*
         * As duas faces ocupam as regiões externas do atlas.
         * A faixa central é preservada integralmente para a lombada.
         * A orientação será validada visualmente na próxima etapa.
         */
        if (front != null && !front.isRecycled()) {
            canvas.save();
            canvas.scale(1f, -1f,
                    (ATLAS_SIZE * 0.52829f + ATLAS_SIZE) / 2f,
                    ATLAS_SIZE / 2f);
            canvas.drawBitmap(
                    front,
                    null,
                    new RectF(ATLAS_SIZE * 0.52829f, 0,
                            ATLAS_SIZE, ATLAS_SIZE),
                    null);
            canvas.restore();
        }

        if (back == null) {
            Paint backPaint = new Paint();
            backPaint.setColor(0xFF10251A);
            canvas.drawRect(0, 0, ATLAS_SIZE * 0.47171f,
                    ATLAS_SIZE, backPaint);
        }

        if (back != null && !back.isRecycled()) {
            canvas.save();
            canvas.scale(1f, -1f, ATLAS_SIZE * 0.47171f / 2f,
                    ATLAS_SIZE / 2f);
            canvas.drawBitmap(
                    back,
                    null,
                    new RectF(0, 0, ATLAS_SIZE * 0.47171f,
                            ATLAS_SIZE),
                    null);
            canvas.restore();
        }

        return atlas;
    }

    private void updateDynamicTexture() {
        if (engine == null || viewer == null ||
                viewer.getAsset() == null) {
            return;
        }

        Bitmap atlas = null;

        try {
            atlas = buildAtlas();

            int width = atlas.getWidth();
            int height = atlas.getHeight();

            ByteBuffer pixels = ByteBuffer.allocateDirect(
                    width * height * 4);

            int[] row = new int[width];

            for (int y = 0; y < height; y++) {
                atlas.getPixels(row, 0, width, 0, y, width, 1);

                for (int color : row) {
                    pixels.put((byte) ((color >> 16) & 0xFF));
                    pixels.put((byte) ((color >> 8) & 0xFF));
                    pixels.put((byte) (color & 0xFF));
                    pixels.put((byte) ((color >>> 24) & 0xFF));
                }
            }

            pixels.flip();

            Texture newTexture = new Texture.Builder()
                    .width(width)
                    .height(height)
                    .levels(1)
                    .sampler(Texture.Sampler.SAMPLER_2D)
                    .format(Texture.InternalFormat.SRGB8_A8)
                    .usage(Texture.Usage.DEFAULT)
                    .build(engine);

            newTexture.setImage(
                    engine,
                    0,
                    new Texture.PixelBufferDescriptor(
                            pixels,
                            Texture.Format.RGBA,
                            Texture.Type.UBYTE));

            TextureSampler sampler = new TextureSampler(
                    TextureSampler.MinFilter.LINEAR,
                    TextureSampler.MagFilter.LINEAR,
                    TextureSampler.WrapMode.CLAMP_TO_EDGE);

            MaterialInstance[] materials =
                    viewer.getAsset().getInstance().getMaterialInstances();

            for (MaterialInstance material : materials) {
                if (LABEL_MATERIAL.equals(material.getName())) {
                    material.setParameter(
                            "baseColorMap", newTexture, sampler);
                    break;
                }
            }

            Texture previous = dynamicTexture;
            dynamicTexture = newTexture;
            textureSampler = sampler;

            if (previous != null) {
                engine.destroyTexture(previous);
            }

            diagnostic("dynamic_label_texture_applied");

        } catch (Throwable e) {
            diagnostic("dynamic_texture_failed_"
                    + e.getClass().getSimpleName()
                    + "_" + String.valueOf(e.getMessage()));
            Log.e(TAG, "Erro ao atualizar textura do estojo.", e);
        } finally {
            if (atlas != null && !atlas.isRecycled()) {
                atlas.recycle();
            }
        }
    }

    @Override
    public void doFrame(long frameTimeNanos) {
        if (!rendering || viewer == null) {
            return;
        }

        try {
            boolean changed = false;
            if (textureDirty) {
                textureDirty = false;
                updateDynamicTexture();
                changed = true;
            }

            boolean spinning = spinStartMs > 0L;
            boolean touching = System.currentTimeMillis() - lastTouchMs < 1200L;

            if (changed || spinning || touching || renderedFrames < 30) {
                if (spinning) {
                    float t = (System.currentTimeMillis() - spinStartMs) / 680f;
                    if (t >= 1f) {
                        t = 1f;
                        spinStartMs = 0L;
                    }
                    float eased = 1f - (1f - t) * (1f - t);
                    setRotationY(-360f * (1f - eased));
                }
                viewer.render(frameTimeNanos);
                renderedFrames++;
            }

        } catch (Throwable e) {
            diagnostic("render_failed_" + e.getClass().getSimpleName()
                    + "_" + String.valueOf(e.getMessage()));
            Log.e(TAG, "Erro durante renderização.", e);
            rendering = false;
            return;
        }

        Choreographer.getInstance().postFrameCallback(this);
    }

    public void shutdown() {
        releaseViewer();
    }

    private void releaseViewer() {
        if (released) return;

        released = true;
        rendering = false;
        Choreographer.getInstance().removeFrameCallback(this);
        diagnostic("release_start");

        // Nao destruir viewer/engine: o destroy derruba o app.
        // Apenas parar o loop; a view e temporaria na previa.
        diagnostic("release_finished");
        return;
    }

    @Override
    protected void onDetachedFromWindow() {
        diagnostic("detached_from_window");
        releaseViewer();
        super.onDetachedFromWindow();
    }

    private static final class BitmapFactoryCompat {
        static Bitmap decode(byte[] bytes) {
            return android.graphics.BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.length);
        }
    }
}
