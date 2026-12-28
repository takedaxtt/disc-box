package com.takeda.xbox360presence;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.HttpURLConnection;
import java.net.StandardSocketOptions;
import java.net.URL;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

public final class NovaDiscovery {

    private static final int TOTAL_PORTS = 65535;
    private static final int MAX_CONNECTIONS = 768;
    private static final int TCP_TIMEOUT_MS = 300;
    private static final int HTTP_TIMEOUT_MS = 4000;
    private static final int REPORT_INTERVAL = 2048;

    private NovaDiscovery() {}

    public interface ProgressListener {
        void onProgress(int checked, int total, int openPorts);
    }

    public static final class Result {
        public final boolean found;
        public final boolean cancelled;
        public final int port;
        public final int checked;
        public final int openPorts;

        private Result(
                boolean found,
                boolean cancelled,
                int port,
                int checked,
                int openPorts
        ) {
            this.found = found;
            this.cancelled = cancelled;
            this.port = port;
            this.checked = checked;
            this.openPorts = openPorts;
        }
    }

    private static final class Attempt {
        final int port;
        final long deadline;

        Attempt(int port, long deadline) {
            this.port = port;
            this.deadline = deadline;
        }
    }

    public static Result discover(
            String ip,
            String username,
            String password,
            AtomicBoolean cancelled,
            ProgressListener listener
    ) {
        int checked = 0;
        List<Integer> openPorts = new ArrayList<>();

        try (Selector selector = Selector.open()) {
            int nextPort = 1;
            int nextReport = REPORT_INTERVAL;

            while (nextPort <= TOTAL_PORTS || !selector.keys().isEmpty()) {

                if (cancelled != null && cancelled.get()) {
                    return result(false, true, 0, checked, openPorts.size());
                }

                while (nextPort <= TOTAL_PORTS
                        && selector.keys().size() < MAX_CONNECTIONS) {

                    int port = nextPort++;
                    SocketChannel channel = null;

                    try {
                        channel = SocketChannel.open();
                        channel.configureBlocking(false);
                        channel.setOption(StandardSocketOptions.TCP_NODELAY, true);

                        boolean connected = channel.connect(
                                new InetSocketAddress(ip, port)
                        );

                        if (connected) {
                            openPorts.add(port);
                            channel.close();
                            checked++;
                            continue;
                        }

                        channel.register(
                                selector,
                                SelectionKey.OP_CONNECT,
                                new Attempt(
                                        port,
                                        System.nanoTime()
                                                + TCP_TIMEOUT_MS * 1_000_000L
                                )
                        );

                    } catch (Exception error) {
                        if (channel != null) {
                            try {
                                channel.close();
                            } catch (Exception ignored) {}
                        }
                        checked++;
                    }
                }

                selector.select(20);

                Iterator<SelectionKey> iterator =
                        selector.selectedKeys().iterator();

                while (iterator.hasNext()) {
                    SelectionKey key = iterator.next();
                    iterator.remove();

                    SocketChannel channel =
                            (SocketChannel) key.channel();

                    Attempt attempt = (Attempt) key.attachment();

                    try {
                        if (key.isValid() && channel.finishConnect()) {
                            openPorts.add(attempt.port);
                        }
                    } catch (Exception ignored) {
                    } finally {
                        key.cancel();
                        try {
                            channel.close();
                        } catch (Exception ignored) {}
                        checked++;
                    }
                }

                long now = System.nanoTime();

                Iterator<SelectionKey> pending =
                        selector.keys().iterator();

                while (pending.hasNext()) {
                    SelectionKey key = pending.next();

                    // Ignora chaves já canceladas e contabilizadas.
                    if (!key.isValid()) {
                        continue;
                    }

                    Attempt attempt = (Attempt) key.attachment();

                    if (now >= attempt.deadline) {
                        key.cancel();

                        try {
                            key.channel().close();
                        } catch (Exception ignored) {}

                        checked++;
                    }
                }

                if (listener != null
                        && (checked >= nextReport
                        || (nextPort > TOTAL_PORTS
                        && selector.keys().isEmpty()))) {

                    listener.onProgress(
                            Math.min(checked, TOTAL_PORTS),
                            TOTAL_PORTS,
                            openPorts.size()
                    );

                    while (nextReport <= checked) {
                        nextReport += REPORT_INTERVAL;
                    }
                }

                if (checked >= TOTAL_PORTS) {
                    break;
                }
            }

        } catch (Exception error) {
            return result(false, false, 0, checked, openPorts.size());
        }

        if (cancelled != null && cancelled.get()) {
            return result(false, true, 0, checked, openPorts.size());
        }

        for (int port : openPorts) {
            if (cancelled != null && cancelled.get()) {
                return result(false, true, 0, checked, openPorts.size());
            }

            if (validateNova(ip, port, username, password)) {
                return result(true, false, port, checked, openPorts.size());
            }
        }

        return result(false, false, 0, checked, openPorts.size());
    }

    private static Result result(
            boolean found,
            boolean cancelled,
            int port,
            int checked,
            int openPorts
    ) {
        return new Result(
                found,
                cancelled,
                port,
                checked,
                openPorts
        );
    }

    private static boolean validateNova(
            String ip,
            int port,
            String username,
            String password
    ) {
        HttpURLConnection connection = null;

        try {
            URL url = new URL(
                    "http://" + ip + ":" + port + "/plugin"
            );

            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(HTTP_TIMEOUT_MS);
            connection.setReadTimeout(HTTP_TIMEOUT_MS);

            int status = connection.getResponseCode();

            InputStream stream = status >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();

            if (stream == null) return false;

            String body = readLimited(stream, 4096);

            if (!body.contains("<title>Nova</title>")) {
                return false;
            }

        } catch (Exception error) {
            return false;

        } finally {
            if (connection != null) connection.disconnect();
        }

        return authenticate(ip, port, username, password);
    }

    private static boolean authenticate(
            String ip,
            int port,
            String username,
            String password
    ) {
        String boundary = "----DiscBoxDiscoveryBoundary";

        String body =
                "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"username\"\r\n\r\n" +
                username + "\r\n" +
                "--" + boundary + "\r\n" +
                "Content-Disposition: form-data; name=\"password\"\r\n\r\n" +
                password + "\r\n" +
                "--" + boundary + "--\r\n";

        byte[] data = body.getBytes(StandardCharsets.UTF_8);

        for (int attempt = 0; attempt < 3; attempt++) {
            HttpURLConnection connection = null;

            try {
                URL url = new URL(
                        "http://" + ip + ":" + port + "/authenticate"
                );

                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setConnectTimeout(HTTP_TIMEOUT_MS);
                connection.setReadTimeout(HTTP_TIMEOUT_MS);
                connection.setRequestProperty(
                        "Content-Type",
                        "multipart/form-data; boundary=" + boundary
                );
                connection.setRequestProperty(
                        "Content-Length",
                        String.valueOf(data.length)
                );

                try (OutputStream output = connection.getOutputStream()) {
                    output.write(data);
                }

                if (connection.getResponseCode() == 200) {
                    String response = readLimited(
                            connection.getInputStream(),
                            8192
                    );

                    JSONObject json = new JSONObject(response);
                    String token = json.optString("token", "");

                    if (!token.trim().isEmpty()) {
                        return true;
                    }
                }

            } catch (Exception ignored) {

            } finally {
                if (connection != null) connection.disconnect();
            }

            if (attempt < 2) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    return false;
                }
            }
        }

        return false;
    }

    private static String readLimited(
            InputStream stream,
            int maxBytes
    ) throws Exception {
        try (InputStream input = stream;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {

            byte[] buffer = new byte[1024];
            int total = 0;
            int count;

            while (total < maxBytes
                    && (count = input.read(
                            buffer,
                            0,
                            Math.min(buffer.length, maxBytes - total)
                    )) != -1) {

                output.write(buffer, 0, count);
                total += count;
            }

            return output.toString("UTF-8");
        }
    }
}
