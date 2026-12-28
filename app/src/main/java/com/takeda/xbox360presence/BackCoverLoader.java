package com.takeda.xbox360presence;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class BackCoverLoader {

    interface Callback {
        void onComplete(Bitmap bitmap);
    }

    private final Context context;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final File cacheDirectory;
    private final JSONObject catalog;

    BackCoverLoader(Context context) {
        this.context = context.getApplicationContext();
        this.cacheDirectory = new File(this.context.getCacheDir(), "back_covers");
        this.cacheDirectory.mkdirs();

        JSONObject loaded = new JSONObject();

        try (InputStream input = this.context.getAssets().open("back_covers.json")) {
            byte[] data = new byte[input.available()];
            int offset = 0;
            while (offset < data.length) {
                int count = input.read(data, offset, data.length - offset);
                if (count < 0) break;
                offset += count;
            }
            loaded = new JSONObject(new String(data, "UTF-8"));
        } catch (Exception e) {
            android.util.Log.e("DiscBoxBackCover", "Erro ao ler catálogo.", e);
        }

        try (InputStream input = this.context.getAssets().open("back_covers_r1db.json")) {
            byte[] data = new byte[input.available()];
            int offset = 0;
            while (offset < data.length) {
                int count = input.read(data, offset, data.length - offset);
                if (count < 0) break;
                offset += count;
            }

            JSONObject r1db = new JSONObject(new String(data, "UTF-8"));
            java.util.Iterator<String> keys = r1db.keys();

            while (keys.hasNext()) {
                String key = keys.next();
                if (!loaded.has(key)) {
                    loaded.put(key, r1db.get(key));
                }
            }
        } catch (Exception e) {
            android.util.Log.e("DiscBoxBackCover", "Erro ao ler catálogo R1DB.", e);
        }

        catalog = loaded;
    }

    void load(String titleId, Callback callback) {
        String id = titleId == null ? "" : titleId.trim();

        if (id.regionMatches(true, 0, "0x", 0, 2)) {
            id = id.substring(2);
        }

        id = id.toUpperCase(Locale.ROOT);

        if (!id.matches("[0-9A-F]{8}") || !catalog.has(id)) {
            mainHandler.post(() -> callback.onComplete(null));
            return;
        }

        final String requestedId = id;

        executor.execute(() -> {
            Bitmap bitmap = null;
            File imageFile = new File(cacheDirectory, requestedId + ".jpg");

            try {
                if (!imageFile.isFile() || imageFile.length() == 0) {
                    String imageUrl = catalog.getString(requestedId);
                    HttpURLConnection connection =
                            (HttpURLConnection) new URL(imageUrl).openConnection();

                    connection.setRequestProperty("User-Agent", "Mozilla/5.0 DiscBox");
                    connection.setConnectTimeout(15000);
                    connection.setReadTimeout(20000);
                    connection.setInstanceFollowRedirects(true);

                    try {
                        int status = connection.getResponseCode();
                        if (status != HttpURLConnection.HTTP_OK) {
                            throw new java.io.IOException("HTTP " + status);
                        }

                        File temporary = new File(cacheDirectory, requestedId + ".tmp");

                        try (InputStream input = connection.getInputStream();
                             FileOutputStream output = new FileOutputStream(temporary)) {
                            byte[] buffer = new byte[8192];
                            int count;
                            while ((count = input.read(buffer)) != -1) {
                                output.write(buffer, 0, count);
                            }
                            output.getFD().sync();
                        }

                        if (imageUrl.contains("r1db.com/covers/watermark.php")) {
                            Bitmap panorama = BitmapFactory.decodeFile(
                                    temporary.getAbsolutePath()
                            );

                            if (panorama == null) {
                                temporary.delete();
                                throw new java.io.IOException("Imagem panorâmica inválida.");
                            }

                            int backWidth = Math.round(panorama.getWidth() * 0.473f);
                            backWidth = Math.max(1, Math.min(backWidth, panorama.getWidth()));

                            Bitmap back = Bitmap.createBitmap(
                                    panorama, 0, 0, backWidth, panorama.getHeight()
                            );

                            File cropped = new File(
                                    cacheDirectory, requestedId + ".crop.tmp"
                            );

                            boolean saved;
                            try (FileOutputStream output = new FileOutputStream(cropped)) {
                                saved = back.compress(Bitmap.CompressFormat.JPEG, 94, output);
                                output.getFD().sync();
                            }

                            back.recycle();
                            panorama.recycle();
                            temporary.delete();

                            if (!saved || !cropped.renameTo(imageFile)) {
                                cropped.delete();
                                throw new java.io.IOException("Falha ao salvar recorte R1DB.");
                            }
                        } else if (!temporary.renameTo(imageFile)) {
                            temporary.delete();
                            throw new java.io.IOException("Falha ao salvar contracapa.");
                        }
                    } finally {
                        connection.disconnect();
                    }
                }

                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(imageFile.getAbsolutePath(), bounds);

                int sample = 1;
                while (bounds.outWidth / sample > 600
                        || bounds.outHeight / sample > 850) {
                    sample *= 2;
                }

                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inSampleSize = sample;
                bitmap = BitmapFactory.decodeFile(
                        imageFile.getAbsolutePath(), options
                );

                if (bitmap == null) {
                    imageFile.delete();
                }

            } catch (Exception e) {
                android.util.Log.e(
                        "DiscBoxBackCover",
                        "Falha ao carregar " + requestedId,
                        e
                );
            }

            Bitmap result = bitmap;
            mainHandler.post(() -> callback.onComplete(result));
        });
    }

    void shutdown() {
        executor.shutdownNow();
    }
}
