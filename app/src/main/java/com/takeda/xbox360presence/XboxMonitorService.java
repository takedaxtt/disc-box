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

    private static volatile boolean serviceActive = false;

    public static boolean isRunning() {
        return serviceActive;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());

    private volatile boolean running = false;
    private ExecutorService worker;
    private NovaClient nova;
    private TitleDatabase database;
    private volatile String lastGame = "";

    private final Runnable callbackLoop = new Runnable() {
        @Override
        public void run() {
            if (!running) return;

            try {
                DiscordBridge.runDiscordCallbacks();
            } catch (Exception e) {
                Log.e(TAG, "Erro nos callbacks Discord", e);
            }

            if (running) {
                handler.postDelayed(this, 100);
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        database = new TitleDatabase(getApplicationContext());
        createNotificationChannel();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {

        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopMonitoring();
            return START_NOT_STICKY;
        }

        if (running) return START_NOT_STICKY;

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
                postStop(getString(R.string.service_no_connection));
                return;
            }

            if (!running) return;

            NovaClient client = new NovaClient(ip, port, user, pass);

            if (!client.authenticate()) {
                postStop(getString(R.string.service_connection_failed));
                return;
            }

            if (!running) return;

            nova = client;

            handler.post(() -> {
                if (running) {
                    updateNotification(getString(R.string.service_connected));
                }
            });

            while (running) {
                try {
                    String titleId = nova.getCurrentTitleId();

                    if (titleId != null && !titleId.isEmpty()) {
                        String game = database.getTitle(titleId);

                        if (game != null && !game.equals(lastGame)) {
                            if (!running) break;

                            handler.post(() -> {
                                if (!running || game.equals(lastGame)) return;

                                lastGame = game;

                                getSharedPreferences("discbox_game_state", MODE_PRIVATE).edit().putString("game", game).putString("titleId", titleId).putLong("startedAt", System.currentTimeMillis()).apply();

                                try {
                                    DiscordBridge.startPresence(game, titleId);
                                    Log.i(TAG, "Jogo detectado: " + game);
                                    boolean gameNotifications =
                                            getSharedPreferences("discbox_settings", MODE_PRIVATE)
                                                    .getBoolean("game_notifications", true);

                                    if (gameNotifications) {
                                        updateNotification(getString(R.string.playing_game, game));
                                    }
                                } catch (Exception e) {
                                    Log.e(TAG, "Erro ao atualizar Discord", e);
                                }
                            });
                        }
                    }
                } catch (Exception e) {
                    Log.e(TAG, "Erro ao consultar Xbox", e);
                }

                try {
                    Thread.sleep(1000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }

        } catch (Exception e) {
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
                .setSmallIcon(android.R.drawable.stat_notify_sync)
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
        if (!running) {
            serviceActive = false;
            stopForeground(true);
            stopSelf();
            return;
        }

        try {
            DiscordBridge.clearRichPresence();
            Log.i(TAG, "Solicitação de limpeza da Rich Presence enviada.");
        } catch (Exception e) {
            Log.e(TAG, "Erro ao limpar Rich Presence", e);
        }

        running = false;
        serviceActive = false;

        handler.removeCallbacks(callbackLoop);

        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }

        nova = null;
        lastGame = "";

        getSharedPreferences("discbox_game_state", MODE_PRIVATE)
                .edit().clear().apply();

        stopForeground(true);
        stopSelf();
    }

    @Override
    public void onDestroy() {
        running = false;
        serviceActive = false;

        handler.removeCallbacks(callbackLoop);

        if (worker != null) {
            worker.shutdownNow();
            worker = null;
        }

        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
