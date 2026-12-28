package com.takeda.xbox360presence;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class GameSynopsisLoader {

    private GameSynopsisLoader() {
    }

    public static String load(Context context, String titleId,
                              String language) throws Exception {

        if (titleId == null || titleId.trim().isEmpty()) {
            throw new IllegalArgumentException("Title ID vazio");
        }

        String id = titleId.trim()
                .replace("0x", "")
                .replace("0X", "")
                .toUpperCase(Locale.ROOT);

        boolean portuguese = !"en".equalsIgnoreCase(language);

        File directory = new File(context.getFilesDir(), "game_synopses");

        if (!directory.exists() && !directory.mkdirs()) {
            throw new java.io.IOException("Não foi possível criar o cache");
        }

        File englishCache = new File(directory, id + "_en.txt");
        File legacyCache = new File(directory, id + ".txt");
        File portugueseCache = new File(directory, id + "_pt-BR.txt");

        File requestedCache = portuguese ? portugueseCache : englishCache;

        String cached = readCache(requestedCache);

        if (!cached.isEmpty()) {
            return cached;
        }

        String english = readCache(englishCache);

        if (english.isEmpty()) {
            english = readCache(legacyCache);
        }

        if (english.isEmpty()) {
            english = downloadEnglishSynopsis(id);
            writeCache(englishCache, english);
        }

        if (!portuguese) {
            return english;
        }

        try {
            String translated = translateToPortuguese(english);

            if (!translated.isEmpty()) {
                writeCache(portugueseCache, translated);
                return translated;
            }

        } catch (Exception e) {
            android.util.Log.w(
                    "DiscBoxSynopsis",
                    "Tradução indisponível para " + id + ". Usando inglês.",
                    e
            );
        }

        return english;
    }

    private static String downloadEnglishSynopsis(String id) throws Exception {

        HttpURLConnection connection = null;

        try {
            URL url = new URL(
                    "https://xenia-manager.github.io/x360db/titles/"
                    + id + "/info.json"
            );

            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Accept", "application/json");

            int code = connection.getResponseCode();

            if (code != HttpURLConnection.HTTP_OK) {
                throw new java.io.IOException("Servidor retornou HTTP " + code);
            }

            String content;

            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {

                byte[] buffer = new byte[8192];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }

                content = new String(output.toByteArray(), StandardCharsets.UTF_8);
            }

            JSONObject root = new JSONObject(content);
            JSONObject description = root.optJSONObject("description");

            if (description == null) {
                throw new java.io.IOException("Descrição não encontrada");
            }

            String synopsis = description.optString("short", "").trim();

            if (synopsis.isEmpty()) {
                synopsis = description.optString("full", "").trim();
            }

            if (synopsis.isEmpty()) {
                throw new java.io.IOException("Sinopse vazia para " + id);
            }

            return synopsis;

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String translateToPortuguese(String text) throws Exception {

        String query = URLEncoder.encode(text, "UTF-8");

        URL url = new URL(
                "https://translate.googleapis.com/translate_a/single"
                + "?client=gtx&sl=en&tl=pt-BR&dt=t&q=" + query
        );

        HttpURLConnection connection = null;

        try {
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("User-Agent", "Mozilla/5.0");

            int code = connection.getResponseCode();

            if (code != HttpURLConnection.HTTP_OK) {
                throw new java.io.IOException("Tradução HTTP " + code);
            }

            String response;

            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {

                byte[] buffer = new byte[4096];
                int count;

                while ((count = input.read(buffer)) != -1) {
                    output.write(buffer, 0, count);
                }

                response = new String(output.toByteArray(), StandardCharsets.UTF_8);
            }

            JSONArray segments = new JSONArray(response).getJSONArray(0);
            StringBuilder result = new StringBuilder();

            for (int i = 0; i < segments.length(); i++) {
                JSONArray segment = segments.optJSONArray(i);

                if (segment != null && !segment.isNull(0)) {
                    result.append(segment.optString(0, ""));
                }
            }

            return result.toString().trim();

        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readCache(File file) {

        if (!file.isFile() || file.length() <= 0) {
            return "";
        }

        try (InputStream input = new FileInputStream(file);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[4096];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            return new String(output.toByteArray(), StandardCharsets.UTF_8).trim();

        } catch (Exception e) {
            return "";
        }
    }

    private static void writeCache(File file, String text) throws Exception {

        try (FileOutputStream output = new FileOutputStream(file)) {
            output.write(text.getBytes(StandardCharsets.UTF_8));
            output.flush();
        }
    }
}
