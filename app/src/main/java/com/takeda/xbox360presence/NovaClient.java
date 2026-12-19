package com.takeda.xbox360presence;

import org.json.JSONObject;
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

            if (connection.getResponseCode() != 200) {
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
}
