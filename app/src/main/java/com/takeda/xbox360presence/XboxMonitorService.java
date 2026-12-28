package com.takeda.xbox360presence;

import android.app.Service;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class XboxMonitorService extends Service {

    public static final String ACTION_STOP =
            "com.takeda.xbox360presence.STOP_MONITOR";

    private static final String TAG = "DiscBox";
    private static final String CHANNEL_ID = "discbox_monitor";
    private static final int NOTIFICATION_ID = 360;
    private static final long PRESENCE_REFRESH_INTERVAL_MS = 60L * 1000L;

    private static volatile boolean serviceActive = false;
    private static volatile boolean serviceStopping = false;

    public static boolean isRunning() {
        return serviceActive;
    }

    public static boolean isStopping() {
        return serviceStopping;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());

    private volatile boolean running = false;
    private volatile boolean drainingCallbacks = false;
    private boolean presenceClearRequested = false;
    private ExecutorService worker;
    private NovaClient nova;
    private TitleDatabase database;
    private volatile String lastGame = "";
    private volatile String lastObservedTitleId = null;
    private volatile long lastPresenceUpdateAt = 0L;
    private volatile long lastStatsCheckpointAt = 0L;

    private final Runnable callbackLoop = new Runnable() {
        @Override
        public void run() {
            if (!running && !drainingCallbacks) return;

            try {
                DiscordBridge.runDiscordCallbacks();
            } catch (Exception e) {
                Log.e(TAG, "Erro nos callbacks Discord", e);
            }

            if (running || drainingCallbacks) {
                handler.postDelayed(this, 100);
            }
        }
    };

    private final Runnable finalizeStopRunnable = new Runnable() {
        @Override
        public void run() {
            if (!drainingCallbacks) return;

            Diagnostics.log("callback_drain_finished");
            drainingCallbacks = false;
            serviceStopping = false;
            handler.removeCallbacks(callbackLoop);

            stopForeground(true);
            stopSelf();
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        database = new TitleDatabase(getApplicationContext());
        Diagnostics.startSession(this);
        DiscordBridge.configureDiagnostics(Diagnostics.getDirectory());
        Diagnostics.log("service_created");
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Diagnostics.log("stop_action_received");
            stopMonitoring();
            return START_NOT_STICKY;
        }

        if (drainingCallbacks) {
            Diagnostics.log("monitor_start_ignored_callbacks_draining");
            return START_NOT_STICKY;
        }

        if (running) return START_NOT_STICKY;

        Diagnostics.log("monitor_start_requested");
        Notification notification =
                buildNotification(getString(R.string.service_connecting));

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            );
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        running = true;
        serviceActive = true;
        lastGame = "";
        lastPresenceUpdateAt = 0L;

        worker = Executors.newSingleThreadExecutor();

        handler.removeCallbacks(callbackLoop);
        handler.post(callbackLoop);

        worker.execute(this::connectAndMonitor);

        return START_NOT_STICKY;
    }

    private void connectAndMonitor() {
        try {
            ConnectionStore store =
                    new ConnectionStore(getApplicationContext());

            String ip = first(store.getValues("ips", false));
            String port = first(store.getValues("ports", false));
            String user = first(store.getValues("users", false));
            String pass = first(store.getValues("passwords", true));

            if (ip == null || port == null ||
                    user == null || pass == null) {
                Diagnostics.log("nova_configuration_missing");
                postStop(getString(R.string.service_no_connection));
                return;
            }

            if (!running) return;

            NovaClient client = new NovaClient(ip, port, user, pass);

            Diagnostics.log("nova_auth_started");
            if (!client.authenticate()) {
                Diagnostics.log("nova_auth_failed");
                postStop(getString(R.string.service_connection_failed));
                return;
            }

            if (!running) return;

            Diagnostics.log("nova_auth_success");
            nova = client;

            // Buscar metadados uma única vez por conexão.
            NovaClient.ProfileInfo profileInfo = null;
            NovaClient.ConsoleInfo consoleInfo = null;

            try {
                profileInfo = client.getPrimaryProfile();
                consoleInfo = client.getConsoleInfo();
                Diagnostics.log(
                    "metadata_loaded profile=" + (profileInfo != null)
                    + " console=" + (consoleInfo != null)
                );
            } catch (Exception e) {
                Diagnostics.log("metadata_read_exception "
                    + e.getClass().getSimpleName());
            }

            final String[] presenceGamertagBox = {
                profileInfo != null ? profileInfo.gamertag : ""};
            final int[] presenceGamerscoreBox = {
                profileInfo != null ? profileInfo.gamerscore : 0};

            if (profileInfo != null && !presenceGamertagBox[0].isEmpty()) {
                getSharedPreferences("discbox_profile_state", MODE_PRIVATE)
                    .edit()
                    .putString("gamertag", presenceGamertagBox[0])
                    .putInt("gamerscore", presenceGamerscoreBox[0])
                    .putBoolean("available", true)
                    .putBoolean("connected", true)
                    .apply();
            }

            final String presenceMotherboard =
                consoleInfo != null ? consoleInfo.motherboard : "";
            final String presenceDashboard =
                consoleInfo != null ? consoleInfo.dashboardVersion : "";

            handler.post(() -> {
                if (running) {
                    updateNotification(getString(R.string.service_connected));
                }
            });

            int consecutiveFailures = 0;
            long lastProfileReadAt = System.currentTimeMillis();

            while (running) {
                try {
                    if (System.currentTimeMillis() - lastProfileReadAt
                            >= 60000L) {
                        lastProfileReadAt = System.currentTimeMillis();
                        try {
                            NovaClient.ProfileInfo fresh =
                                    nova.getPrimaryProfile();
                            if (fresh != null
                                    && fresh.gamertag != null
                                    && !fresh.gamertag.isEmpty()) {
                                presenceGamertagBox[0] = fresh.gamertag;
                                presenceGamerscoreBox[0] = fresh.gamerscore;
                                getSharedPreferences("discbox_profile_state", MODE_PRIVATE)
                                        .edit()
                                        .putString("gamertag", fresh.gamertag)
                                        .putInt("gamerscore", fresh.gamerscore)
                                        .putBoolean("available", true)
                                        .putBoolean("connected", true)
                                        .apply();
                                lastPresenceUpdateAt = 0L;
                            }
                        } catch (Exception ignored) {}
                    }
                    String titleId = nova.getCurrentTitleId();

                    if (titleId != null
                            && !titleId.equals(lastObservedTitleId)) {
                        lastObservedTitleId = titleId;
                        Diagnostics.log("nova_title_id_changed value="
                                + (titleId.isEmpty() ? "<empty>" : titleId));
                        Log.i(TAG, "NOVA Title ID alterado: "
                                + (titleId.isEmpty() ? "<empty>" : titleId));
                    }

                    if (titleId == null) {
                        Diagnostics.log("nova_query_failed");
                        consecutiveFailures++;
                        Log.w(TAG, "Falha na consulta NOVA: "
                                + consecutiveFailures + "/3");

                        if (consecutiveFailures >= 3) {
                            postStop(getString(R.string.service_connection_failed));
                            break;
                        }
                    } else {
                        consecutiveFailures = 0;
                        Diagnostics.log("nova_query_success");

                        if (titleId.isEmpty()
                                || titleId.trim().equalsIgnoreCase("00000000")
                                || titleId.trim().equalsIgnoreCase("FFFE07D1")) {
                            boolean savedGame = !getSharedPreferences(
                                    "discbox_game_state", MODE_PRIVATE)
                                    .getString("game", "").isEmpty();

                            if (!lastGame.isEmpty() || savedGame) {
                                Diagnostics.log("xbox_no_game");
                                lastGame = "";

                                handler.post(() -> {
                                    if (!running) return;

                                    try {
                                        Diagnostics.log("clear_requested_xbox_no_game");
                                        DiscordBridge.clearRichPresence();
                                        new Thread(() -> HeadlessTest.clear(
                                                getApplicationContext())).start();
                                        Diagnostics.log("clear_returned_xbox_no_game");
                                        Log.i(TAG, "Rich Presence limpa: Xbox sem jogo.");
                                    } catch (Exception e) {
                                        Log.e(TAG, "Erro ao limpar presença", e);
                                    }

                                    PlayStatsStore.onGameStopped(
                                            getApplicationContext(),
                                            System.currentTimeMillis());

                                    getSharedPreferences(
                                            "discbox_game_state", MODE_PRIVATE)
                                            .edit().clear().apply();
                                    lastPresenceUpdateAt = 0L;

                                    updateNotification(
                                            getString(R.string.service_connected));
                                });
                            }
                        } else {
                            String game = database.getTitle(titleId);
                            boolean homebrew =
                                    titleId.trim().equalsIgnoreCase("FFFF011D")
                                    || titleId.trim().equalsIgnoreCase("05AB81F0");

                            if (game != null && !game.equals(lastGame)) {
                                Diagnostics.log("game_detected titleId=" + titleId + " game=" + game);
                                if (!running) break;

                                handler.post(() -> {
                                    if (!running || game.equals(lastGame)) return;

                                    lastGame = game;

                                    long startedAt = System.currentTimeMillis();

                                    String previewDetails = "Xbox 360";
                                    if (!presenceMotherboard.isEmpty()) {
                                        previewDetails += " (" + presenceMotherboard + ")";
                                    }

                                    StringBuilder previewState = new StringBuilder();

                                    if (!presenceGamertagBox[0].isEmpty()) {
                                        previewState.append("Profile: ").append(presenceGamertagBox[0]);
                                    }
                                    if (presenceGamerscoreBox[0] > 0) {
                                        if (previewState.length() > 0) previewState.append(" | ");
                                        previewState.append("GS: ").append(presenceGamerscoreBox[0]);
                                    }

                                    getSharedPreferences(
                                            "discbox_game_state", MODE_PRIVATE)
                                            .edit()
                                            .putString("game", game)
                                            .putString("titleId", titleId)
                                            .putLong("startedAt", startedAt)
                                            .putString("presenceDetails", previewDetails)
                                            .putString("presenceState", previewState.toString())
                                            .putBoolean("isHomebrew", homebrew)
                                            .apply();

                                    if (homebrew) {
                                        PlayStatsStore.onGameStopped(
                                                getApplicationContext(), startedAt);
                                    } else {
                                        PlayStatsStore.onGameStarted(
                                                getApplicationContext(),
                                                titleId, game, startedAt);
                                    }
                                    lastStatsCheckpointAt = startedAt;

                                    try {
                                        Diagnostics.log("presence_update_requested titleId=" + titleId);
                                        DiscordBridge.clearRichPresence();
                                        new Thread(() -> HeadlessTest.run(
                                                getApplicationContext(), game,
                                                "https://xenia-manager.github.io/x360db/titles/"
                                                        + titleId + "/artwork/boxart.jpg",
                                                "Xbox 360 (" + presenceMotherboard + ")",
                                                presenceGamertagBox[0] + " • GS "
                                                        + presenceGamerscoreBox[0], startedAt)).start();
                                        Diagnostics.log("presence_update_call_returned");
                                        lastPresenceUpdateAt = System.currentTimeMillis();
                                        Log.i(TAG, "Jogo detectado: " + game);

                                        boolean gameNotifications =
                                                getSharedPreferences(
                                                        "discbox_settings", MODE_PRIVATE)
                                                        .getBoolean("game_notifications", true);

                                        if (gameNotifications) {
                                            updateNotification(
                                                    getString(R.string.playing_game, game));
                                        }
                                    } catch (Exception e) {
                                        Log.e(TAG, "Erro ao atualizar Discord", e);
                                    }
                                });
                            } else if (game != null && game.equals(lastGame)) {
                                long now = System.currentTimeMillis();
                                if (!homebrew
                                        && now - lastStatsCheckpointAt >= 60000L) {
                                    lastStatsCheckpointAt = now;
                                    PlayStatsStore.checkpoint(
                                            getApplicationContext(), now);
                                }

                                if (now - lastPresenceUpdateAt
                                        >= PRESENCE_REFRESH_INTERVAL_MS) {

                                    lastPresenceUpdateAt = System.currentTimeMillis();

                                    android.content.SharedPreferences state =
                                            getSharedPreferences("discbox_game_state", MODE_PRIVATE);

                                    final long refreshStartedAt =
                                            state.getLong("startedAt", 0L);
                                    final String refreshTitleId =
                                            state.getString("titleId", titleId);

                                    handler.post(() -> {
                                        if (!running || !game.equals(lastGame)
                                                || refreshStartedAt <= 0L) return;

                                        try {
                                            Diagnostics.log(
                                                    "presence_refresh_requested titleId="
                                                            + refreshTitleId);

                                            new Thread(() -> HeadlessTest.run(
                                                    getApplicationContext(), game,
                                                    "https://xenia-manager.github.io/x360db/titles/"
                                                            + refreshTitleId + "/artwork/boxart.jpg",
                                                    "Xbox 360 (" + presenceMotherboard + ")",
                                                    presenceGamertagBox[0] + " • GS "
                                                            + presenceGamerscoreBox[0], refreshStartedAt)).start();

                                            Diagnostics.log("presence_refresh_call_returned");
                                            Log.i(TAG, "Rich Presence renovada: " + game);
                                        } catch (Exception e) {
                                            Diagnostics.log(
                                                    "presence_refresh_exception "
                                                            + e.getClass().getSimpleName());
                                            Log.e(TAG, "Erro ao renovar Rich Presence", e);
                                        }
                                    });
                                }
                            }
                        }
                    }
                } catch (Exception e) {
                    consecutiveFailures++;
                    Diagnostics.log("nova_query_exception " + e.getClass().getSimpleName() + ": " + e.getMessage());
                    Log.e(TAG, "Erro ao consultar Xbox", e);

                    if (consecutiveFailures >= 3) {
                        postStop(getString(R.string.service_connection_failed));
                        break;
                    }
                }

                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

        } catch (Exception e) {
            Diagnostics.log("monitor_exception " + e.getClass().getSimpleName() + ": " + e.getMessage());
            Log.e(TAG, "Erro no monitoramento", e);
            postStop(getString(R.string.service_error));
        }
    }

    private void postStop(String message) {
        handler.post(() -> {
            if (!running) return;
            updateNotification(message);
            stopMonitoring();
        });
    }

    private String first(List<String> values) {
        return values == null || values.isEmpty()
                ? null : values.get(0);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel),
                    NotificationManager.IMPORTANCE_LOW
            );

            channel.setDescription(
                    getString(R.string.notification_channel_desc)
            );

            NotificationManager manager =
                    getSystemService(NotificationManager.class);

            manager.createNotificationChannel(channel);
        }
    }

    private Notification buildNotification(String message) {
        Intent stopIntent = new Intent(this, XboxMonitorService.class);
        stopIntent.setAction(ACTION_STOP);

        PendingIntent stopPendingIntent = PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT |
                        PendingIntent.FLAG_IMMUTABLE
        );

        Notification.Builder builder =
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                        ? new Notification.Builder(this, CHANNEL_ID)
                        : new Notification.Builder(this);

        return builder
                .setSmallIcon(R.drawable.ic_stat_discbox)
                .setContentTitle("Disc Box")
                .setContentText(message)
                .setOngoing(true)
                .addAction(
                        android.R.drawable.ic_media_pause,
                        "Parar",
                        stopPendingIntent
                )
                .build();
    }

    private void updateNotification(String message) {
        NotificationManager manager =
                (NotificationManager) getSystemService(
                        Context.NOTIFICATION_SERVICE
                );

        manager.notify(NOTIFICATION_ID, buildNotification(message));
    }

    private void stopMonitoring() {
        Diagnostics.log("stop_monitoring_called running=" + running);

        if (drainingCallbacks) {
            Diagnostics.log("stop_ignored_callbacks_already_draining");
            return;
        }

        // Interrompe imediatamente o monitoramento do Xbox.
        running = false;
        serviceActive = false;
        getSharedPreferences("discbox_profile_state", MODE_PRIVATE)
                .edit().putBoolean("connected", false).apply();
        serviceStopping = true;
        drainingCallbacks = true;

        try {
            Diagnostics.log("clear_requested_stop_monitoring");
            DiscordBridge.clearRichPresence();
            new Thread(() -> HeadlessTest.clear(
                    getApplicationContext())).start();
                                        new Thread(() -> HeadlessTest.clear(
                                                getApplicationContext())).start();
            presenceClearRequested = true;
            Diagnostics.log("clear_returned_stop_monitoring");
            Log.i(TAG, "Solicitação de limpeza da Rich Presence enviada.");
        } catch (Exception e) {
            Log.e(TAG, "Erro ao limpar Rich Presence", e);
            Diagnostics.log("clear_failed_stop_monitoring: " + e);
        }

        // Mantém somente os callbacks do Discord durante a janela de limpeza.
        handler.removeCallbacks(callbackLoop);
        handler.removeCallbacks(finalizeStopRunnable);
        handler.post(callbackLoop);
        handler.postDelayed(finalizeStopRunnable, 1500);

        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }

        nova = null;
        lastGame = "";

        PlayStatsStore.onGameStopped(
                getApplicationContext(), System.currentTimeMillis());

        getSharedPreferences("discbox_game_state", MODE_PRIVATE)
                .edit().clear().apply();

        Diagnostics.log("callback_drain_started duration_ms=1500");
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        new Thread(() -> HeadlessTest.clear(getApplicationContext())).start();
        stopSelf();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public void onDestroy() {
        Diagnostics.log("service_destroy_started");

        // Evita solicitar a limpeza novamente após o encerramento controlado.
        if (!presenceClearRequested) {
            try {
                Diagnostics.log("clear_requested_on_destroy");
                DiscordBridge.clearRichPresence();
                                        new Thread(() -> HeadlessTest.clear(
                                                getApplicationContext())).start();
                presenceClearRequested = true;
                Diagnostics.log("clear_returned_on_destroy");
                Log.i(TAG, "Rich Presence limpa durante onDestroy.");
            } catch (Exception e) {
                Log.e(TAG, "Erro ao limpar Rich Presence no onDestroy", e);
            }
        }

        PlayStatsStore.onGameStopped(
                getApplicationContext(), System.currentTimeMillis());

        running = false;
        serviceActive = false;
        getSharedPreferences("discbox_profile_state", MODE_PRIVATE)
                .edit().putBoolean("connected", false).apply();
        drainingCallbacks = false;
        serviceStopping = false;

        handler.removeCallbacks(callbackLoop);
        handler.removeCallbacks(finalizeStopRunnable);

        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }

        Diagnostics.log("service_destroyed");
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
