package com.takeda.xbox360presence;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;


public class MainActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        android.content.SharedPreferences prefs =
                newBase.getSharedPreferences("discbox_settings", MODE_PRIVATE);

        boolean darkTheme = prefs.getBoolean("dark_theme", true);
        String language = prefs.getString("language", "pt-BR");

        Configuration config = new Configuration(
                newBase.getResources().getConfiguration()
        );

        config.setLocale(java.util.Locale.forLanguageTag(language));

        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (darkTheme
                ? Configuration.UI_MODE_NIGHT_YES
                : Configuration.UI_MODE_NIGHT_NO);

        super.attachBaseContext(newBase.createConfigurationContext(config));
    }

    static {
        System.loadLibrary("xbox360presence");
    }

    public native String stringFromJNI();
    public native String getSdkVersion();
    public native String startPresence(String gameName, String titleId);
    public native void runDiscordCallbacks();

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private EditText ipField, portField, userField, passField;
    private TextView statusText, gameText, gameTimerText;
    private ImageView gameCover;
    private TextView coverDebugText;
    private ImageView discordPreviewCover;
    private TextView discordPreviewGame;
    private TextView connectionBadge;
    private TextView gameLiveLabel;
    private String lastCoverTitleId = "";
    private final ExecutorService coverExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService discoveryExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean discoveryCancelled = new AtomicBoolean(false);
    private Button connectButton, discoveryButton, stopButton;
    private ProgressBar discoveryProgress;
    private TextView discoveryStatus;
    private boolean discoveryRunning = false;
    private TitleDatabase database;
    private ConnectionStore connectionStore;
    private NovaClient nova;
    private String lastGame = "";
    private boolean connected = false;
    private static final int REQUEST_EXPORT_DIAGNOSTICS = 7421;
    private static final String STATE_PENDING_DIAGNOSTICS_EXPORT = "pending_diagnostics_export";
    private File pendingDiagnosticsExport;


    private final Runnable callbackLoop = new Runnable() {
        @Override
        public void run() {
            runDiscordCallbacks();
            handler.postDelayed(this, 100);
        }
    };

    private final Runnable gameStateLoop = new Runnable() {
        @Override
        public void run() {
            if (!XboxMonitorService.isRunning()) {
                boolean stopping = XboxMonitorService.isStopping();

                if (connectionBadge != null)
                    connectionBadge.setText(getString(R.string.disconnected));
                if (gameLiveLabel != null)
                    gameLiveLabel.setText(getString(R.string.waiting_status));
                if (discordPreviewGame != null)
                    discordPreviewGame.setText(getString(R.string.waiting_game));
                if (gameText != null)
                    gameText.setText(getString(R.string.waiting_game));
                if (gameTimerText != null)
                    gameTimerText.setText("00:00:00");

                lastCoverTitleId = "";
                if (gameCover != null)
                    gameCover.setVisibility(View.GONE);
                if (discordPreviewCover != null)
                    discordPreviewCover.setImageDrawable(null);

                if (stopButton != null)
                    stopButton.setEnabled(false);
                if (connectButton != null) {
                    connectButton.setText(getString(R.string.connect_xbox));
                    connectButton.setEnabled(!stopping);
                }
                if (statusText != null) {
                    statusText.setText(getString(
                            stopping ? R.string.stopping_monitoring : R.string.disconnected
                    ));
                }

                if (stopping) handler.postDelayed(this, 250);
                return;
            }

            if (stopButton != null) stopButton.setEnabled(true);

            android.content.SharedPreferences prefs =
                    getSharedPreferences("discbox_game_state", MODE_PRIVATE);

            String game = prefs.getString("game", "");
            String titleId = prefs.getString("titleId", "");
            long startedAt = prefs.getLong("startedAt", 0L);

            updateGameCover(titleId);

            boolean hasGame = !game.isEmpty() && !titleId.isEmpty();

            if (discordPreviewGame != null) {
                discordPreviewGame.setText(hasGame ? game : getString(R.string.waiting_game));
            }

            if (connectionBadge != null) {
                connectionBadge.setText(getString(R.string.monitoring));
            }

            if (gameLiveLabel != null) {
                gameLiveLabel.setText(hasGame ? getString(R.string.live) : getString(R.string.waiting_status));
            }

            if (gameText != null) {
                if (!game.isEmpty() && !titleId.isEmpty()) {
                    gameText.setText(getString(R.string.playing_game, game));
                } else {
                    gameText.setText(getString(R.string.waiting_game));
                }
            }

            if (gameTimerText != null) {
                if (hasGame && startedAt > 0L) {
                    long elapsedMillis = Math.max(0L, System.currentTimeMillis() - startedAt);
                    long totalSeconds = elapsedMillis / 1000L;
                    long hours = totalSeconds / 3600L;
                    long minutes = (totalSeconds % 3600L) / 60L;
                    long seconds = totalSeconds % 60L;

                    String elapsedText = String.format(
                            java.util.Locale.US,
                            "%02d:%02d:%02d",
                            hours, minutes, seconds
                    );

                    gameTimerText.setText(elapsedText);
                } else {
                    gameTimerText.setText("00:00:00");
                }
            }

            handler.postDelayed(this, 1000);
        }
    };

    private final Runnable showMainScreenRunnable = this::showMainScreen;


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (savedInstanceState != null) {
            String pendingPath = savedInstanceState.getString(STATE_PENDING_DIAGNOSTICS_EXPORT);
            if (pendingPath != null && !pendingPath.isEmpty()) {
                File restoredExport = new File(pendingPath);
                if (restoredExport.isFile() && restoredExport.length() > 0L) {
                    pendingDiagnosticsExport = restoredExport;
                }
            }
        }

        com.discord.socialsdk.DiscordSocialSdkInit.setEngineActivity(this);

        if (savedInstanceState == null) {
            setContentView(R.layout.splash_screen);
            handler.postDelayed(showMainScreenRunnable, 4700);
        } else {
            showMainScreen();
        }
    }

    private void showMainScreen() {
        Diagnostics.startSession(this);
        database = new TitleDatabase(this);

        setContentView(R.layout.activity_main);

        ipField = findViewById(R.id.ipField);
        portField = findViewById(R.id.portField);
        userField = findViewById(R.id.userField);
        passField = findViewById(R.id.passField);

        connectionStore = new ConnectionStore(this);
        setupHistorySuggestions();

        connectButton = findViewById(R.id.connectButton);
        discoveryButton = findViewById(R.id.discoveryButton);
        stopButton = findViewById(R.id.stopMonitoringButton);
        discoveryProgress = findViewById(R.id.discoveryProgress);
        discoveryStatus = findViewById(R.id.discoveryStatus);
        statusText = findViewById(R.id.statusText);
        gameText = findViewById(R.id.gameText);
        gameTimerText = findViewById(R.id.gameTimerText);
        gameCover = findViewById(R.id.gameCover);
        coverDebugText = findViewById(R.id.coverDebugText);
        discordPreviewCover = findViewById(R.id.discordPreviewCover);
        discordPreviewGame = findViewById(R.id.discordPreviewGame);
        connectionBadge = findViewById(R.id.connectionBadge);
        gameLiveLabel = findViewById(R.id.gameLiveLabel);

        TextView databaseInfo = findViewById(R.id.databaseInfo);
        databaseInfo.setText(getString(R.string.database_info, database.size()));

        boolean monitoring = XboxMonitorService.isRunning();
        boolean stopping = XboxMonitorService.isStopping();
        connectionBadge.setText(monitoring ? getString(R.string.monitoring) : getString(R.string.disconnected));
        gameLiveLabel.setText(getString(R.string.waiting_status));
        stopButton.setEnabled(monitoring);
        connectButton.setEnabled(!stopping);


        setupNavigation();
        setupLanguageSelector();
        setupSettingsControls();

        if (!XboxMonitorService.isRunning() && !XboxMonitorService.isStopping()) {
            handler.post(callbackLoop);
        } else {
            statusText.setText(getString(
                    stopping ? R.string.stopping_monitoring : R.string.background_monitoring
            ));
            if (monitoring)
                connectButton.setText(getString(R.string.monitoring_button));
            handler.removeCallbacks(gameStateLoop);
            handler.post(gameStateLoop);
        }

        if (android.os.Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{"android.permission.POST_NOTIFICATIONS"},
                    360
            );
        }

        connectButton.setOnClickListener(v -> {
            Diagnostics.log("connect_button_clicked");
            connectToXbox();
        });
        discoveryButton.setOnClickListener(v -> startNovaDiscovery());
        stopButton.setOnClickListener(v -> requestStopMonitoring());
        autoConnectSaved();

    }

    private void requestStopMonitoring() {
        if (!XboxMonitorService.isRunning() || XboxMonitorService.isStopping()) return;

        Diagnostics.log("stop_button_clicked");
        stopButton.setEnabled(false);
        connectButton.setEnabled(false);
        statusText.setText(R.string.stopping_monitoring);

        Intent stopIntent = new Intent(this, XboxMonitorService.class);
        stopIntent.setAction(XboxMonitorService.ACTION_STOP);
        startService(stopIntent);

        handler.removeCallbacks(gameStateLoop);
        handler.post(gameStateLoop);
    }

    private void setupLanguageSelector() {
        TextView languageButton = findViewById(R.id.languageButton);
        if (languageButton == null) return;

        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_settings", MODE_PRIVATE);

        String currentLanguage = prefs.getString("language", "pt-BR");
        languageButton.setText(currentLanguage.equals("en") ? "EN  ▾" : "PT-BR  ▾");

        languageButton.setOnClickListener(v -> {
            String[] languages = {
                    getString(R.string.language_portuguese),
                    getString(R.string.language_english)
            };

            new android.app.AlertDialog.Builder(this)
                    .setTitle(R.string.language)
                    .setItems(languages, (dialog, which) -> {
                        String selectedLanguage = which == 1 ? "en" : "pt-BR";

                        prefs.edit()
                                .putString("language", selectedLanguage)
                                .apply();

                        recreate();
                    })
                    .show();
        });
    }

    private void setupSettingsControls() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_settings", MODE_PRIVATE);

        Switch autoMonitorSwitch = findViewById(R.id.autoMonitorSwitch);
        Switch gameNotificationsSwitch = findViewById(R.id.gameNotificationsSwitch);

        TextView themeDarkButton = findViewById(R.id.themeDarkButton);
        TextView themeLightButton = findViewById(R.id.themeLightButton);

        boolean darkTheme = prefs.getBoolean("dark_theme", true);

        updateThemeButtons(themeDarkButton, themeLightButton, darkTheme);

        if (themeDarkButton != null) {
            themeDarkButton.setOnClickListener(v -> changeAppTheme(true));
        }

        if (themeLightButton != null) {
            themeLightButton.setOnClickListener(v -> changeAppTheme(false));
        }

        View githubRow = findViewById(R.id.githubRow);
        if (githubRow != null) {
            githubRow.setOnClickListener(v -> {
                Intent intent = new Intent(
                        Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://github.com/Takedaxtt/disc-box")
                );
                startActivity(intent);
            });
        }

        View diagnosticsExportRow = findViewById(R.id.diagnosticsExportRow);
        if (diagnosticsExportRow != null) {
            diagnosticsExportRow.setOnClickListener(v -> exportDiagnostics());
        }

        if (autoMonitorSwitch != null) {
            autoMonitorSwitch.setChecked(
                    prefs.getBoolean("auto_monitor", false)
            );

            autoMonitorSwitch.setOnCheckedChangeListener((button, checked) ->
                    prefs.edit().putBoolean("auto_monitor", checked).apply()
            );
        }

        if (gameNotificationsSwitch != null) {
            gameNotificationsSwitch.setChecked(
                    prefs.getBoolean("game_notifications", true)
            );

            gameNotificationsSwitch.setOnCheckedChangeListener((button, checked) ->
                    prefs.edit().putBoolean("game_notifications", checked).apply()
            );
        }
    }


    private void changeAppTheme(boolean darkTheme) {
        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_settings", MODE_PRIVATE);

        if (prefs.getBoolean("dark_theme", true) == darkTheme) return;

        prefs.edit().putBoolean("dark_theme", darkTheme).apply();
        recreate();
    }

    private void updateThemeButtons(
            TextView darkButton,
            TextView lightButton,
            boolean darkTheme
    ) {
        if (darkButton != null) {
            darkButton.setBackgroundResource(
                    darkTheme ? R.drawable.bg_primary_button : 0
            );
            darkButton.setTextColor(getColor(
                    darkTheme ? R.color.text_primary : R.color.text_secondary
            ));
            darkButton.setTypeface(null,
                    darkTheme ? android.graphics.Typeface.BOLD
                            : android.graphics.Typeface.NORMAL);
        }

        if (lightButton != null) {
            lightButton.setBackgroundResource(
                    darkTheme ? 0 : R.drawable.bg_primary_button
            );
            lightButton.setTextColor(getColor(
                    darkTheme ? R.color.text_secondary : R.color.text_primary
            ));
            lightButton.setTypeface(null,
                    darkTheme ? android.graphics.Typeface.NORMAL
                            : android.graphics.Typeface.BOLD);
        }
    }

    private void autoConnectSaved() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_settings", MODE_PRIVATE);

        if (!prefs.getBoolean("auto_monitor", false)) return;
        if (XboxMonitorService.isRunning()) return;

        List<String> ips = connectionStore.getValues("ips", false);
        List<String> ports = connectionStore.getValues("ports", false);
        List<String> users = connectionStore.getValues("users", false);
        List<String> passwords = connectionStore.getValues("passwords", true);

        if (ips.isEmpty() || ports.isEmpty() ||
                users.isEmpty() || passwords.isEmpty()) {
            statusText.setText(getString(R.string.auto_monitor_none));
            return;
        }

        ipField.setText(ips.get(0));
        portField.setText(ports.get(0));
        userField.setText(users.get(0));
        passField.setText(passwords.get(0));

        statusText.setText(getString(R.string.restoring_connection));
        connectToXbox();
    }

    private void setupNavigation() {
        findViewById(R.id.navHome).setOnClickListener(v -> showPage(0));
        findViewById(R.id.navDiscord).setOnClickListener(v -> showPage(1));
        findViewById(R.id.navConnections).setOnClickListener(v -> showPage(2));
        findViewById(R.id.navSettings).setOnClickListener(v -> showPage(3));

        showPage(0);
    }

    private void showPage(int page) {
        int[] pages = {
            R.id.pageHome,
            R.id.pageDiscord,
            R.id.pageConnections,
            R.id.pageSettings
        };

        int[] navigation = {
            R.id.navHome,
            R.id.navDiscord,
            R.id.navConnections,
            R.id.navSettings
        };

        for (int i = 0; i < pages.length; i++) {
            findViewById(pages[i]).setVisibility(
                i == page ? View.VISIBLE : View.GONE
            );

            TextView item = findViewById(navigation[i]);
            item.setSelected(i == page);
        }
    }

    private void setupHistorySuggestions() {
        setupPlainSuggestions((AutoCompleteTextView) ipField, "ips");
        setupPlainSuggestions((AutoCompleteTextView) portField, "ports");
        setupPlainSuggestions((AutoCompleteTextView) userField, "users");

        AutoCompleteTextView passwordField =
                (AutoCompleteTextView) passField;

        List<String> passwords =
                connectionStore.getValues("passwords", true);

        List<String> labels = new ArrayList<>();

        for (int i = 0; i < passwords.size(); i++) {
            labels.add("Senha salva " + (i + 1));
        }

        ArrayAdapter<String> passwordAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                labels
        );

        passwordField.setAdapter(passwordAdapter);

        passwordField.setOnItemClickListener((parent, view, position, id) -> {
            if (position < passwords.size()) {
                passwordField.setText(passwords.get(position));
                passwordField.setSelection(passwordField.length());
            }
        });

        passwordField.setOnTouchListener((v, event) -> {
            if (event.getAction() == android.view.MotionEvent.ACTION_UP
                    && !labels.isEmpty()) {
                passwordField.post(() -> passwordField.showDropDown());
            }
            return false;
        });
    }

    private void setupPlainSuggestions(
            AutoCompleteTextView field, String category) {

        List<String> values =
                connectionStore.getValues(category, false);

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                values
        );

        field.setAdapter(adapter);

        field.setOnClickListener(v -> {
            if (!values.isEmpty()) {
                field.showDropDown();
            }
        });
    }

    private void startNovaDiscovery() {
        if (XboxMonitorService.isStopping()) {
            statusText.setText(R.string.stopping_monitoring);
            return;
        }

        if (discoveryRunning) {
            discoveryCancelled.set(true);
            discoveryButton.setEnabled(false);
            discoveryStatus.setText(R.string.discovery_cancelling);
            return;
        }

        if (XboxMonitorService.isRunning()) {
            statusText.setText(R.string.already_monitoring);
            return;
        }

        String ip = ipField.getText().toString().trim();
        String user = userField.getText().toString().trim();
        String pass = passField.getText().toString();

        if (ip.isEmpty() || user.isEmpty() || pass.isEmpty()) {
            statusText.setText(R.string.discovery_fill_fields);
            return;
        }

        discoveryRunning = true;
        discoveryCancelled.set(false);
        discoveryButton.setText(R.string.discovery_cancel);
        connectButton.setEnabled(false);
        discoveryProgress.setMax(65535);
        discoveryProgress.setProgress(0);
        discoveryProgress.setVisibility(View.VISIBLE);
        discoveryStatus.setVisibility(View.VISIBLE);
        discoveryStatus.setText(R.string.discovery_starting);
        statusText.setText(R.string.discovery_starting);

        discoveryExecutor.execute(() -> {
            NovaDiscovery.Result result = NovaDiscovery.discover(
                    ip, user, pass, discoveryCancelled,
                    (checked, total, openPorts) -> runOnUiThread(() -> {
                        if (discoveryRunning && !discoveryCancelled.get()) {
                            discoveryProgress.setProgress(checked);
                            discoveryStatus.setText(getString(
                                    R.string.discovery_scanning_progress,
                                    checked, total
                            ));
                        }
                    })
            );

            runOnUiThread(() -> {
                discoveryRunning = false;
                discoveryButton.setEnabled(true);
                discoveryButton.setText(R.string.discovery_button);
                connectButton.setEnabled(true);
                discoveryProgress.setVisibility(View.GONE);

                if (result.cancelled) {
                    discoveryStatus.setText(R.string.discovery_cancelled);
                    statusText.setText(R.string.discovery_cancelled);
                } else if (result.found) {
                    portField.setText(String.valueOf(result.port));
                    discoveryStatus.setText(getString(
                            R.string.discovery_found, result.port
                    ));
                    statusText.setText(R.string.discovery_found_connecting);
                    connectToXbox();
                } else {
                    discoveryStatus.setText(R.string.discovery_not_found);
                    statusText.setText(R.string.discovery_not_found);
                }
            });
        });
    }

    private void connectToXbox() {
        Diagnostics.log("connect_to_xbox_entered");
        if (XboxMonitorService.isStopping()) {
            statusText.setText(R.string.stopping_monitoring);
            return;
        }
        if (XboxMonitorService.isRunning()) {
            statusText.setText(getString(R.string.already_monitoring));
            return;
        }

        String ip = ipField.getText().toString().trim();
        String port = portField.getText().toString().trim();
        String user = userField.getText().toString().trim();
        String pass = passField.getText().toString();

        if (ip.isEmpty() || port.isEmpty() ||
            user.isEmpty() || pass.isEmpty()) {
            statusText.setText(getString(R.string.fill_all_fields));
            return;
        }

        connectButton.setEnabled(false);
        Diagnostics.log("connect_validation_passed");
        statusText.setText(getString(R.string.connecting_xbox));

        executor.execute(() -> {
            Diagnostics.log("nova_auth_started");
            NovaClient client = new NovaClient(ip, port, user, pass);
            boolean success = client.authenticate();
            Diagnostics.log("nova_auth_finished success=" + success);

            runOnUiThread(() -> {
                connectButton.setEnabled(true);

                if (success) {
                    connectionStore.save("ips", ip, false);
                    connectionStore.save("ports", port, false);
                    connectionStore.save("users", user, false);
                    connectionStore.save("passwords", pass, true);

                    setupHistorySuggestions();

                    nova = null;
                    connected = false;

                    handler.removeCallbacks(pollLoop);
                    handler.removeCallbacks(callbackLoop);

                    statusText.setText(getString(R.string.xbox_connected));
                    connectButton.setText(getString(R.string.monitoring_button));

                    Intent serviceIntent =
                            new Intent(MainActivity.this, XboxMonitorService.class);

                    if (android.os.Build.VERSION.SDK_INT >= 26) {
                        startForegroundService(serviceIntent);
                    } else {
                        startService(serviceIntent);
                    }

                    handler.removeCallbacks(gameStateLoop);
                    handler.postDelayed(gameStateLoop, 1000);
                } else {
                    statusText.setText(getString(R.string.connection_failed));
                }
            });
        });
    }

    private final Runnable pollLoop = new Runnable() {
        @Override
        public void run() {
            if (!connected || nova == null) return;

            executor.execute(() -> {
                String titleId = nova.getCurrentTitleId();

                if (titleId != null && !titleId.isEmpty()) {
                    String game = database.getTitle(titleId);

                    runOnUiThread(() -> {
                        gameText.setText(getString(R.string.playing_game, game));

                        if (!game.equals(lastGame)) {
                            lastGame = game;
                            startPresence(game, titleId);
                            statusText.setText(getString(R.string.discord_updated));
                        }
                    });
                }

                handler.postDelayed(this, 5000);
            });
        }
    };


    private void setCoverDebug(String message) {
        runOnUiThread(() -> {
            if (coverDebugText != null) coverDebugText.setText(message);
        });
    }

    private void updateGameCover(String titleId) {
        android.util.Log.i("DiscBoxCover", "Title ID original: [" + titleId + "]");

        String normalizedId = titleId == null ? "" : titleId.trim();
        if (normalizedId.regionMatches(true, 0, "0x", 0, 2)) {
            normalizedId = normalizedId.substring(2);
        }
        normalizedId = normalizedId.toUpperCase(java.util.Locale.ROOT);

        setCoverDebug(getString(R.string.cover_received_id, normalizedId));
        if (!normalizedId.matches("[0-9A-F]{8}")) {
            lastCoverTitleId = "";
            setCoverDebug(getString(R.string.cover_invalid_id));
            if (gameCover != null) gameCover.setVisibility(View.GONE);
            if (discordPreviewCover != null) discordPreviewCover.setImageDrawable(null);
            return;
        }

        if (normalizedId.equals(lastCoverTitleId)) return;
        lastCoverTitleId = normalizedId;
        final String requestedId = normalizedId;
        setCoverDebug(getString(R.string.cover_searching, requestedId));

        if (gameCover != null) gameCover.setVisibility(View.GONE);
        if (discordPreviewCover != null) discordPreviewCover.setImageDrawable(null);

        coverExecutor.execute(() -> {
            Bitmap bitmap = null;
            HttpURLConnection connection = null;

            try {
                File folder = new File(getCacheDir(), "game_covers");
                if (!folder.exists()) folder.mkdirs();

                File cacheFile = new File(folder, requestedId + ".jpg");
                if (cacheFile.exists()) {
                    bitmap = BitmapFactory.decodeFile(cacheFile.getAbsolutePath());
                    if (bitmap == null) cacheFile.delete();
                    else setCoverDebug(getString(R.string.cover_cache_found, requestedId));
                }

                if (bitmap == null) {
                    URL url = new URL("https://xenia-manager.github.io/x360db/titles/" + requestedId + "/artwork/boxart.jpg");
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(15000);
                    connection.setRequestMethod("GET");
                    connection.setInstanceFollowRedirects(true);

                    int responseCode = connection.getResponseCode();
                    android.util.Log.i("DiscBoxCover", "Resposta do servidor para " + requestedId + ": " + responseCode);
                    setCoverDebug(getString(R.string.cover_http_error, responseCode, requestedId));
                    if (responseCode == HttpURLConnection.HTTP_OK) {
                        try (InputStream input = connection.getInputStream()) {
                            bitmap = BitmapFactory.decodeStream(input);
                        }
                        if (bitmap != null) {
                            try (FileOutputStream output = new FileOutputStream(cacheFile)) {
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output);
                            }
                        }
                    }
                }
            } catch (Exception e) {
                setCoverDebug(getString(R.string.cover_download_error, e.getClass().getSimpleName(), String.valueOf(e.getMessage())));
                android.util.Log.e("DiscBox", "Erro ao carregar capa: " + requestedId, e);
            } finally {
                if (connection != null) connection.disconnect();
            }

            android.util.Log.i("DiscBoxCover", "Imagem carregada para " + requestedId + ": " + (bitmap != null));
            final Bitmap result = bitmap;
            if (result != null) setCoverDebug(getString(R.string.cover_loaded, requestedId));
            else setCoverDebug(getString(R.string.cover_not_received, requestedId));
            runOnUiThread(() -> {
                if (gameCover == null || !requestedId.equals(lastCoverTitleId)) return;
                if (result != null) {
                    gameCover.setImageBitmap(result);
                    gameCover.setVisibility(View.VISIBLE);

                    if (discordPreviewCover != null) {
                        discordPreviewCover.setImageBitmap(result);
                    }
                } else {
                    gameCover.setVisibility(View.GONE);

                    if (discordPreviewCover != null) {
                        discordPreviewCover.setImageDrawable(null);
                    }
                }
            });
        });
    }


    private void exportDiagnostics() {
        try {
            pendingDiagnosticsExport = Diagnostics.createExportArchive(this);

            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/zip");
            intent.putExtra(
                    Intent.EXTRA_TITLE,
                    "DiscBox-Diagnostics-" + System.currentTimeMillis() + ".zip"
            );

            startActivityForResult(intent, REQUEST_EXPORT_DIAGNOSTICS);
        } catch (Exception e) {
            android.util.Log.e("DiscBox", "Falha ao preparar exportação.", e);
            Toast.makeText(
                    this,
                    R.string.diagnostics_export_failed,
                    Toast.LENGTH_LONG
            ).show();
            deletePendingDiagnosticsExport();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode != REQUEST_EXPORT_DIAGNOSTICS) return;

        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            deletePendingDiagnosticsExport();
            return;
        }

        if (pendingDiagnosticsExport == null) {
            Toast.makeText(
                    this,
                    R.string.diagnostics_export_failed,
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        try (
                InputStream input = new java.io.FileInputStream(pendingDiagnosticsExport);
                java.io.OutputStream output =
                        getContentResolver().openOutputStream(data.getData())
        ) {
            if (output == null) {
                throw new java.io.IOException("Não foi possível abrir o destino.");
            }

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            output.flush();

            Toast.makeText(
                    this,
                    R.string.diagnostics_export_saved,
                    Toast.LENGTH_LONG
            ).show();

        } catch (Exception e) {
            android.util.Log.e("DiscBox", "Falha ao salvar diagnóstico.", e);
            Toast.makeText(
                    this,
                    R.string.diagnostics_export_failed,
                    Toast.LENGTH_LONG
            ).show();
        } finally {
            deletePendingDiagnosticsExport();
        }
    }

    private void deletePendingDiagnosticsExport() {
        if (pendingDiagnosticsExport != null) {
            if (pendingDiagnosticsExport.exists()) {
                pendingDiagnosticsExport.delete();
            }
            pendingDiagnosticsExport = null;
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (pendingDiagnosticsExport != null
                && pendingDiagnosticsExport.isFile()
                && pendingDiagnosticsExport.length() > 0L) {
            outState.putString(
                    STATE_PENDING_DIAGNOSTICS_EXPORT,
                    pendingDiagnosticsExport.getAbsolutePath()
            );
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        connected = false;
        handler.removeCallbacks(callbackLoop);
        handler.removeCallbacks(pollLoop);
        handler.removeCallbacks(gameStateLoop);
        executor.shutdownNow();
        coverExecutor.shutdownNow();
        discoveryCancelled.set(true);
        discoveryExecutor.shutdownNow();
        super.onDestroy();
    }
}
