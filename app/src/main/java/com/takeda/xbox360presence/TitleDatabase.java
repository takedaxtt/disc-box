package com.takeda.xbox360presence;

import android.content.Context;
import org.json.JSONObject;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

public class TitleDatabase {

    private final Map<String, String> titles = new HashMap<>();
    private final Map<String, String> covers = new HashMap<>();

    public TitleDatabase(Context context) {
        loadCatalog(context, "titles.json", titles);
        loadCatalog(context, "covers.json", covers);

        titles.put("43430821", "Ultimate Marvel vs. Capcom 3");
    }

    private void loadCatalog(
            Context context,
            String fileName,
            Map<String, String> destination
    ) {
        try (InputStream input = context.getAssets().open(fileName)) {
            ByteArrayOutputStreamHelper helper =
                    new ByteArrayOutputStreamHelper(input);

            JSONObject json = new JSONObject(helper.read());

            Iterator<String> keys = json.keys();

            while (keys.hasNext()) {
                String rawId = keys.next();
                String id = normalizeId(rawId);
                String value = json.optString(rawId, "");

                if (!id.isEmpty() && !value.isEmpty()) {
                    destination.put(id, value);
                }
            }

        } catch (Exception e) {
            android.util.Log.w(
                    "DiscBoxDatabase",
                    "Falha ao carregar " + fileName,
                    e
            );
        }
    }

    private String normalizeId(String id) {
        if (id == null) return "";
        String normalized = id.trim();

        if (normalized.regionMatches(true, 0, "0x", 0, 2)) {
            normalized = normalized.substring(2);
        }

        normalized = normalized.toUpperCase(Locale.ROOT);
        return normalized.matches("[0-9A-F]{8}") ? normalized : "";
    }

    public String getTitle(String titleId) {
        String id = normalizeId(titleId);
        if (id.isEmpty()) return "Jogo desconhecido";

        return titles.getOrDefault(
                id,
                "Jogo desconhecido (" + id + ")"
        );
    }

    public String getCoverUrl(String titleId) {
        return covers.get(normalizeId(titleId));
    }

    public int size() {
        return titles.size();
    }

    private static final class ByteArrayOutputStreamHelper {
        private final InputStream input;

        ByteArrayOutputStreamHelper(InputStream input) {
            this.input = input;
        }

        String read() throws Exception {
            java.io.ByteArrayOutputStream output =
                    new java.io.ByteArrayOutputStream();

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            return output.toString("UTF-8");
        }
    }
}
