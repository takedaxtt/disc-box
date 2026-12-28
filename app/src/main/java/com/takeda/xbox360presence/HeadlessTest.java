package com.takeda.xbox360presence;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class HeadlessTest {

    private static final String APP_ID = "1583555029363728489";

    private HeadlessTest() {}

    private static String request(String method, String url,
            String token, JSONObject body) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("Authorization", "Bearer " + token);
        connection.setRequestProperty("Content-Type", "application/json");
        if (body != null) {
            connection.setDoOutput(true);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(body.toString().getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = connection.getResponseCode();
        java.io.InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        StringBuilder response = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream,
                            StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
            }
        }
        return code + "|" + response;
    }

    public static String run(Context context, String gameName, String coverUrl, String details, String state,
                             long startedAt) {
        try {
            JSONObject tokens = new DiscordTokenStore(context).load();
            if (tokens == null) return "sem token salvo";
            String accessToken = tokens.optString("access_token", "");
            if (accessToken.isEmpty()) return "token vazio";

            // converte a URL da capa em asset externo do Discord
            if (coverUrl != null && coverUrl.contains("/titles/")) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("/titles/(?:0[xX])?([0-9a-fA-F]+)/")
                        .matcher(coverUrl);
                if (m.find()) {
                    coverUrl = "https://xenia-manager.github.io/x360db/titles/"
                            + m.group(1).toUpperCase()
                            + "/artwork/boxart.jpg";
                }
            }
            if (coverUrl == null || coverUrl.isEmpty()) {
                coverUrl = "https://cdn.discordapp.com/embed/avatars/0.png";
            }
            JSONObject assetBody = new JSONObject();
            assetBody.put("urls", new JSONArray().put(coverUrl));
            String assetResult = request("POST",
                    "https://discord.com/api/v10/applications/" + APP_ID
                            + "/external-assets",
                    accessToken, assetBody);
            String[] assetParts = assetResult.split("\\|", 2);
            if (!assetParts[0].startsWith("2")) {
                return "asset HTTP " + assetResult;
            }
            JSONArray assets = new JSONArray(assetParts[1]);
            String externalPath = assets.getJSONObject(0)
                    .optString("external_asset_path", "");
            if (externalPath.isEmpty()) {
                return "sem external_asset_path: " + assetParts[1];
            }

            JSONObject activity = new JSONObject();
            activity.put("application_id", APP_ID);
            activity.put("name", gameName);
            activity.put("type", 0);
            activity.put("platform", "xbox");
            activity.put("details", details);
            if (state != null && !state.isEmpty()) {
                activity.put("state", state);
            }
            JSONObject activityAssets = new JSONObject();
            activityAssets.put("large_image", "mp:" + externalPath);
            activityAssets.put("large_text", gameName);
            activity.put("assets", activityAssets);
            JSONObject timestamps = new JSONObject();
            timestamps.put("start", startedAt > 0
                    ? startedAt : System.currentTimeMillis());
            activity.put("timestamps", timestamps);

            JSONObject body = new JSONObject();
            body.put("activities", new JSONArray().put(activity));
            String existingToken = context.getSharedPreferences(
                    "discbox_headless", Context.MODE_PRIVATE)
                    .getString("session_token", "");
            if (!existingToken.isEmpty()) {
                body.put("token", existingToken);
            }

            String result = request("POST",
                    "https://discord.com/api/v10/users/@me/headless-sessions",
                    accessToken, body);
            try {
                String sessionToken = new JSONObject(
                        result.split("\\|", 2)[1]).optString("token", "");
                context.getSharedPreferences("discbox_headless",
                        Context.MODE_PRIVATE).edit()
                        .putString("session_token", sessionToken).apply();
            } catch (Exception ignored) {}
            return "HTTP " + result.replace("|", " ");
        } catch (Exception e) {
            return "erro: " + e.getMessage();
        }
    }

    public static void clear(Context context) {
        try {
            JSONObject tokens = new DiscordTokenStore(context).load();
            if (tokens == null) return;
            String accessToken = tokens.optString("access_token", "");
            String sessionToken = context.getSharedPreferences(
                    "discbox_headless", Context.MODE_PRIVATE)
                    .getString("session_token", "");
            if (accessToken.isEmpty() || sessionToken.isEmpty()) return;
            JSONObject body = new JSONObject();
            body.put("token", sessionToken);
            request("POST",
                    "https://discord.com/api/v10/users/@me/headless-sessions/delete",
                    accessToken, body);
            context.getSharedPreferences("discbox_headless",
                    Context.MODE_PRIVATE).edit().clear().apply();
        } catch (Exception ignored) {}
    }
}
