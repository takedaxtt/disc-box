package com.takeda.xbox360presence;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

final class GameCoverLoader {

    interface Callback {
        void onComplete(Bitmap bitmap, String imageUrl);
    }

    private static final class CoverResult {
        final Bitmap bitmap;
        final String imageUrl;

        CoverResult(Bitmap bitmap, String imageUrl) {
            this.bitmap = bitmap;
            this.imageUrl = imageUrl;
        }
    }

    private final Context context;
    private final TitleDatabase database;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private final LruCache<String, CoverResult> memoryCache =
            new LruCache<String, CoverResult>(8 * 1024 * 1024) {
                @Override
                protected int sizeOf(String key, CoverResult result) {
                    return Math.max(1, result.bitmap.getByteCount());
                }
            };

    private final Map<String, Pending> pending = new HashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    private final ThreadPoolExecutor executor =
            new ThreadPoolExecutor(
                    1, 1, 0L, TimeUnit.MILLISECONDS,
                    new PriorityBlockingQueue<>()
            );

    GameCoverLoader(Context context, TitleDatabase database) {
        this.context = context.getApplicationContext();
        this.database = database;
    }

    void load(String titleId, int priority, Callback callback) {
        String id = titleId == null ? "" : titleId.trim();

        if (id.regionMatches(true, 0, "0x", 0, 2)) {
            id = id.substring(2);
        }

        id = id.toUpperCase(Locale.ROOT);

        if (!id.matches("[0-9A-F]{8}")) {
            mainHandler.post(() -> callback.onComplete(null, null));
            return;
        }

        CoverResult cached = memoryCache.get(id);

        if (cached != null) {
            if (priority != 0 || cached.imageUrl != null) {
                mainHandler.post(() ->
                        callback.onComplete(cached.bitmap, cached.imageUrl)
                );
                return;
            }

            memoryCache.remove(id);
        }

        synchronized (pending) {
            Pending existing = pending.get(id);

            if (existing != null) {
                existing.callbacks.add(callback);

                if (priority < existing.task.priority) {
                    boolean removed =
                            executor.getQueue().remove(existing.task);

                    if (removed) {
                        existing.task.priority = priority;
                        executor.getQueue().offer(existing.task);
                    }
                }

                return;
            }

            Pending request = new Pending();
            request.callbacks.add(callback);
            request.task = new CoverTask(
                    id, priority, sequence.getAndIncrement()
            );

            pending.put(id, request);
            executor.execute(request.task);
        }
    }

    private Bitmap downloadBitmap(String address) {
        if (address == null || address.isEmpty()) {
            return null;
        }

        HttpURLConnection connection = null;

        try {
            URL url = new URL(address);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestMethod("GET");
            connection.setInstanceFollowRedirects(true);

            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }

            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {

                byte[] buffer = new byte[8192];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }

                byte[] data = output.toByteArray();

                BitmapFactory.Options options =
                        new BitmapFactory.Options();
                options.inJustDecodeBounds = true;

                BitmapFactory.decodeByteArray(
                        data, 0, data.length, options
                );

                if (options.outWidth <= 0 || options.outHeight <= 0) {
                    return null;
                }

                options.inJustDecodeBounds = false;

                return BitmapFactory.decodeByteArray(
                        data, 0, data.length, options
                );
            }

        } catch (Exception e) {
            android.util.Log.w(
                    "DiscBoxCover",
                    "Falha ao baixar imagem: " + address,
                    e
            );
            return null;

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String getAlternativeCoverUrl(String id) {
        HttpURLConnection connection = null;

        try {
            String address =
                    "https://xenia-manager.github.io/x360db/titles/"
                    + id + "/info.json";

            URL url = new URL(address);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestMethod("GET");
            connection.setInstanceFollowRedirects(true);

            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return null;
            }

            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {

                byte[] buffer = new byte[8192];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }

                JSONObject json = new JSONObject(
                        output.toString("UTF-8")
                );

                JSONObject artwork = json.optJSONObject("artwork");

                if (artwork == null) {
                    return null;
                }

                String cover = artwork.optString("boxart", "");

                if (cover.startsWith("https://")
                        || cover.startsWith("http://")) {
                    return cover;
                }
            }

        } catch (Exception e) {
            android.util.Log.w(
                    "DiscBoxCover",
                    "Falha ao consultar capa alternativa " + id,
                    e
            );

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }

        return null;
    }

    private String readText(File file) {
        if (!file.isFile()) {
            return null;
        }

        try (InputStream input = new java.io.FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[2048];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            return output.toString("UTF-8").trim();

        } catch (Exception e) {
            return null;
        }
    }

    private void writeTextAtomically(File file, String value) {
        File temp = new File(file.getParentFile(), file.getName() + ".tmp");

        try (FileOutputStream output = new FileOutputStream(temp)) {
            output.write(value.getBytes(StandardCharsets.UTF_8));
            output.flush();

            if (!temp.renameTo(file)) {
                file.delete();

                if (!temp.renameTo(file)) {
                    temp.delete();
                }
            }

        } catch (Exception e) {
            temp.delete();
            android.util.Log.w(
                    "DiscBoxCover",
                    "Falha ao salvar URL da capa.",
                    e
            );
        }
    }

    private boolean isUsableDiscordUrl(String url) {
        return url != null
                && url.length() >= 8
                && url.length() <= 300
                && (url.startsWith("https://")
                    || url.startsWith("http://"));
    }

    private CoverResult loadFromDiskOrNetwork(String id, int priority) {
        try {
            File folder = new File(context.getCacheDir(), "game_covers");

            if (!folder.exists() && !folder.mkdirs()) {
                return new CoverResult(null, null);
            }

            File cacheFile = new File(folder, id + ".jpg");
            File urlFile = new File(folder, id + ".url");

            if (cacheFile.isFile() && cacheFile.length() > 0) {
                Bitmap cached = BitmapFactory.decodeFile(
                        cacheFile.getAbsolutePath()
                );

                if (cached != null) {
                    String cachedUrl = readText(urlFile);

                    if (cachedUrl != null && !cachedUrl.isEmpty()) {
                        return new CoverResult(
                                cached,
                                isUsableDiscordUrl(cachedUrl)
                                        ? cachedUrl : null
                        );
                    }

                    if (priority != 0) {
                        return new CoverResult(cached, null);
                    }
                } else {
                    cacheFile.delete();
                    urlFile.delete();
                }
            }

            String customUrl = database == null
                    ? null : database.getCoverUrl(id);

            String primaryUrl =
                    "https://xenia-manager.github.io/x360db/titles/"
                    + id + "/artwork/boxart.jpg";

            Bitmap bitmap = null;
            String resolvedUrl = null;

            if (customUrl != null
                    && (customUrl.startsWith("https://")
                        || customUrl.startsWith("http://"))) {

                bitmap = downloadBitmap(customUrl);

                if (bitmap != null) {
                    resolvedUrl = customUrl;
                } else {
                    android.util.Log.i(
                            "DiscBoxCover",
                            "Capa personalizada indisponivel para " + id
                    );
                }
            }

            if (bitmap == null) {
                bitmap = downloadBitmap(primaryUrl);

                if (bitmap != null) {
                    resolvedUrl = primaryUrl;
                }
            }

            if (bitmap == null) {
                android.util.Log.i(
                        "DiscBoxCover",
                        "Tentando fonte alternativa para " + id
                );

                String alternativeUrl = getAlternativeCoverUrl(id);

                if (alternativeUrl != null
                        && !alternativeUrl.equals(primaryUrl)
                        && !alternativeUrl.equals(customUrl)) {

                    bitmap = downloadBitmap(alternativeUrl);

                    if (bitmap != null) {
                        resolvedUrl = alternativeUrl;
                    }
                }
            }

            if (bitmap == null) {
                return new CoverResult(null, null);
            }

            File tempFile = new File(folder, id + ".jpg.tmp");

            try (FileOutputStream output = new FileOutputStream(tempFile)) {
                if (bitmap.compress(
                        Bitmap.CompressFormat.JPEG, 90, output
                )) {
                    output.flush();

                    if (!tempFile.renameTo(cacheFile)) {
                        cacheFile.delete();

                        if (!tempFile.renameTo(cacheFile)) {
                            tempFile.delete();
                        }
                    }
                } else {
                    tempFile.delete();
                }
            }

            if (resolvedUrl != null) {
                writeTextAtomically(urlFile, resolvedUrl);
            }

            return new CoverResult(
                    bitmap,
                    isUsableDiscordUrl(resolvedUrl) ? resolvedUrl : null
            );

        } catch (Exception e) {
            android.util.Log.w(
                    "DiscBoxCover",
                    "Falha ao carregar capa " + id,
                    e
            );

            return new CoverResult(null, null);
        }
    }

    private final class CoverTask
            implements Runnable, Comparable<CoverTask> {

        final String id;
        final long order;
        volatile int priority;

        CoverTask(String id, int priority, long order) {
            this.id = id;
            this.priority = priority;
            this.order = order;
        }

        @Override
        public int compareTo(CoverTask other) {
            int result = Integer.compare(priority, other.priority);

            if (result != 0) {
                return result;
            }

            return Long.compare(order, other.order);
        }

        @Override
        public void run() {
            CoverResult result = loadFromDiskOrNetwork(id, priority);

            if (result.bitmap != null) {
                memoryCache.put(id, result);
            }

            List<Callback> callbacks;

            synchronized (pending) {
                Pending request = pending.remove(id);
                callbacks = request == null
                        ? new ArrayList<>()
                        : new ArrayList<>(request.callbacks);
            }

            mainHandler.post(() -> {
                for (Callback callback : callbacks) {
                    callback.onComplete(
                            result.bitmap,
                            result.imageUrl
                    );
                }
            });
        }
    }

    private static final class Pending {
        CoverTask task;
        final List<Callback> callbacks = new ArrayList<>();
    }

    void shutdown() {
        executor.shutdownNow();

        synchronized (pending) {
            pending.clear();
        }

        memoryCache.evictAll();
    }
}
