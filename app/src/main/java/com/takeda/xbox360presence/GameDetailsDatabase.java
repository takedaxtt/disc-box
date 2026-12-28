package com.takeda.xbox360presence;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class GameDetailsDatabase {

    private final Map<String, GameInfo> games = new HashMap<>();

    public static class GameInfo {
        public final String titleId;
        public final String title;
        public final String boxart;
        public final String genres;
        public final String rating;
        public final String developer;
        public final String publisher;
        public final String releaseDate;

        GameInfo(JSONObject json) {
            titleId = json.optString("id", "").trim().toUpperCase(Locale.ROOT);
            title = json.optString("title", "").trim();
            boxart = json.optString("boxart", "").trim();
            rating = json.optString("user_rating", "").trim();
            developer = json.optString("developer", "").trim();
            publisher = json.optString("publisher", "").trim();
            releaseDate = json.optString("release_date", "").trim();

            JSONArray genreArray = json.optJSONArray("genre");
            StringBuilder result = new StringBuilder();

            if (genreArray != null) {
                for (int i = 0; i < genreArray.length(); i++) {
                    String genre = genreArray.optString(i, "").trim();

                    if (!genre.isEmpty()) {
                        if (result.length() > 0) {
                            result.append(" • ");
                        }
                        result.append(genre);
                    }
                }
            }

            genres = result.toString();
        }
    }

    public GameDetailsDatabase(Context context) throws Exception {
        try (InputStream input =
                     context.getAssets().open("games_catalog.json");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            String content = new String(
                    output.toByteArray(),
                    StandardCharsets.UTF_8
            );

            JSONArray array = new JSONArray(content);

            for (int i = 0; i < array.length(); i++) {
                JSONObject json = array.optJSONObject(i);

                if (json == null) continue;

                GameInfo info = new GameInfo(json);

                if (!info.titleId.isEmpty()) {
                    games.put(info.titleId, info);
                }
            }
        }
    }

    private String normalizeId(String titleId) {
        if (titleId == null) return "";

        return titleId.trim()
                .replace("0x", "")
                .replace("0X", "")
                .toUpperCase(Locale.ROOT);
    }

    public GameInfo getGame(String titleId) {
        return games.get(normalizeId(titleId));
    }

    public int size() {
        return games.size();
    }
}
