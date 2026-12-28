package com.takeda.xbox360presence;

import org.json.JSONObject;
import org.json.JSONArray;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class NovaClient {

    private String baseUrl;
    private String username;
    private String password;
    private String token;

    public NovaClient(String ip, String port, String username, String password) {
        this.baseUrl = "http://" + ip + ":" + port;
        this.username = username;
        this.password = password;
    }

    public boolean authenticate() {
        HttpURLConnection connection = null;

        try {
            String boundary = "----Xbox360PresenceBoundary";

            URL url = new URL(baseUrl + "/authenticate");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty(
                "Content-Type",
                "multipart/form-data; boundary=" + boundary
            );

            String body =
                "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"username\"\r\n\r\n" +
                username + "\r\n" +
                "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"password\"\r\n\r\n" +
                password + "\r\n" +
                "--" + boundary + "--\r\n";

            try (OutputStream output = connection.getOutputStream()) {
                output.write(body.getBytes(StandardCharsets.UTF_8));
            }

            int responseCode = connection.getResponseCode();
            Diagnostics.log("nova_auth_http_response=" + responseCode);
            if (responseCode != 200) {
                return false;
            }

            java.io.ByteArrayOutputStream buffer = new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int count;
            while ((count = connection.getInputStream().read(chunk)) != -1) buffer.write(chunk, 0, count);
            byte[] response = buffer.toByteArray();
            JSONObject json = new JSONObject(
                new String(response, StandardCharsets.UTF_8)
            );

            token = json.getString("token");
            return true;

        } catch (Exception e) {
            Diagnostics.log("nova_auth_exception=" +
                e.getClass().getSimpleName() + ": " + e.getMessage());
            e.printStackTrace();
            return false;

        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public String getCurrentTitleId() {
        for (int attempt = 0; attempt < 2; attempt++) {
            HttpURLConnection connection = null;

            try {
                if (token == null && !authenticate()) {
                    return null;
                }

                URL url = new URL(baseUrl + "/title");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setRequestProperty(
                    "Authorization", "Bearer " + token
                );

                int responseCode = connection.getResponseCode();

                if (responseCode == 401) {
                    token = null;
                    if (attempt == 0) continue;
                    return null;
                }

                if (responseCode != 200) {
                    return null;
                }

                java.io.ByteArrayOutputStream buffer =
                    new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int count;

                while ((count = connection.getInputStream().read(chunk)) != -1) {
                    buffer.write(chunk, 0, count);
                }

                JSONObject json = new JSONObject(
                    new String(buffer.toByteArray(), StandardCharsets.UTF_8)
                );

                return json.optString("titleid", null);

            } catch (Exception e) {
                e.printStackTrace();
                return null;

            } finally {
                if (connection != null) connection.disconnect();
            }
        }

        return null;
    }


    public static class ProfileInfo {
        public final String gamertag;
        public final int gamerscore;

        public ProfileInfo(String gamertag, int gamerscore) {
            this.gamertag = gamertag;
            this.gamerscore = gamerscore;
        }
    }

    public static class ConsoleInfo {
        public final String motherboard;
        public final String consoleType;
        public final String dashboardVersion;

        public ConsoleInfo(String motherboard, String consoleType,
                           String dashboardVersion) {
            this.motherboard = motherboard;
            this.consoleType = consoleType;
            this.dashboardVersion = dashboardVersion;
        }
    }

    private String getAuthorizedJson(String path) {
        for (int attempt = 0; attempt < 2; attempt++) {
            HttpURLConnection connection = null;

            try {
                if (token == null && !authenticate()) {
                    return null;
                }

                URL url = new URL(baseUrl + path);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(5000);
                connection.setReadTimeout(5000);
                connection.setRequestProperty(
                    "Authorization", "Bearer " + token
                );

                int responseCode = connection.getResponseCode();

                if (responseCode == 401) {
                    token = null;
                    if (attempt == 0) continue;
                    return null;
                }

                if (responseCode != 200) return null;

                java.io.ByteArrayOutputStream buffer =
                    new java.io.ByteArrayOutputStream();
                byte[] chunk = new byte[4096];
                int count;

                while ((count = connection.getInputStream().read(chunk)) != -1) {
                    buffer.write(chunk, 0, count);
                }

                return new String(
                    buffer.toByteArray(), StandardCharsets.UTF_8
                );

            } catch (Exception e) {
                return null;

            } finally {
                if (connection != null) connection.disconnect();
            }
        }

        return null;
    }

    public ProfileInfo getPrimaryProfile() {
        try {
            String response = getAuthorizedJson("/profile");
            if (response == null) return null;

            JSONArray profiles = new JSONArray(response);
            JSONObject selected = null;

            for (int i = 0; i < profiles.length(); i++) {
                JSONObject profile = profiles.optJSONObject(i);
                if (profile == null || profile.optInt("signedin", 0) != 1) {
                    continue;
                }

                if (profile.optInt("index", -1) == 0) {
                    selected = profile;
                    break;
                }

                if (selected == null) selected = profile;
            }

            if (selected == null) return null;

            String gamertag = selected.optString("gamertag", "");
            if (gamertag.isEmpty()) return null;

            return new ProfileInfo(
                gamertag,
                selected.optInt("gamerscore", 0)
            );

        } catch (Exception e) {
            return null;
        }
    }

    public ConsoleInfo getConsoleInfo() {
        try {
            String response = getAuthorizedJson("/system");
            if (response == null) return null;

            JSONObject system = new JSONObject(response);
            JSONObject console = system.optJSONObject("console");
            JSONObject version = system.optJSONObject("version");

            if (console == null || version == null) return null;

            String motherboard = console.optString("motherboard", "");
            String consoleType = console.optString("type", "");

            String dashboardVersion =
                version.optInt("major", 0) + "." +
                version.optInt("minor", 0) + "." +
                version.optInt("build", 0) + "." +
                version.optInt("qfe", 0);

            return new ConsoleInfo(
                motherboard,
                consoleType,
                dashboardVersion
            );

        } catch (Exception e) {
            return null;
        }
    }

}
