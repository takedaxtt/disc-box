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


public class MainActivity extends Activity {

    @Override
    protected void attachBaseContext(Context newBase) {
        android.content.SharedPreferences prefs =
                newBase.getSharedPreferences("discbox_settings", MODE_PRIVATE);

        boolean darkTheme = prefs.getBoolean("dark_theme", true);

        Configuration config = new Configuration(
                newBase.getResources().getConfiguration()
        );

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
    private Button connectButton;
    private TitleDatabase database;
    private ConnectionStore connectionStore;
    private NovaClient nova;
    private String lastGame = "";
    private boolean connected = false;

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
            if (!XboxMonitorService.isRunning()) return;

            android.content.SharedPreferences prefs =
                    getSharedPreferences("discbox_game_state", MODE_PRIVATE);

            String game = prefs.getString("game", "");
            String titleId = prefs.getString("titleId", "");
            long startedAt = prefs.getLong("startedAt", 0L);

            updateGameCover(titleId);

            boolean hasGame = !game.isEmpty() && !titleId.isEmpty();

            if (discordPreviewGame != null) {
                discordPreviewGame.setText(hasGame ? game : "Aguardando jogo...");
            }

            if (connectionBadge != null) {
                connectionBadge.setText("MONITORANDO");
            }

            if (gameLiveLabel != null) {
                gameLiveLabel.setText(hasGame ? "AO VIVO" : "AGUARDANDO JOGO");
            }

            if (gameText != null) {
                if (!game.isEmpty() && !titleId.isEmpty()) {
                    gameText.setText("Jogando: " + game);
                } else {
                    gameText.setText("Aguardando jogo...");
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

        com.discord.socialsdk.DiscordSocialSdkInit.setEngineActivity(this);

        if (savedInstanceState == null) {
            setContentView(R.layout.splash_screen);
            handler.postDelayed(showMainScreenRunnable, 4700);
        } else {
            showMainScreen();
        }
    }

    private void showMainScreen() {
        database = new TitleDatabase(this);

        setContentView(R.layout.activity_main);

        ipField = findViewById(R.id.ipField);
        portField = findViewById(R.id.portField);
        userField = findViewById(R.id.userField);
        passField = findViewById(R.id.passField);

        connectionStore = new ConnectionStore(this);
        setupHistorySuggestions();

        connectButton = findViewById(R.id.connectButton);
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
        databaseInfo.setText("Base de jogos: " + database.size() + " títulos");

        boolean monitoring = XboxMonitorService.isRunning();
        connectionBadge.setText(monitoring ? "MONITORANDO" : "DESCONECTADO");
        gameLiveLabel.setText("AGUARDANDO JOGO");


        setupNavigation();
        setupSettingsControls();

        if (!XboxMonitorService.isRunning()) {
            handler.post(callbackLoop);
        } else {
            statusText.setText("Monitoramento em segundo plano ativo.");
            connectButton.setText("Monitorando");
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

        connectButton.setOnClickListener(v -> connectToXbox());
        autoConnectSaved();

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
            statusText.setText("Monitoramento automático: nenhuma conexão salva.");
            return;
        }

        ipField.setText(ips.get(0));
        portField.setText(ports.get(0));
        userField.setText(users.get(0));
        passField.setText(passwords.get(0));

        statusText.setText("Restaurando conexão salva...");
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

    private void connectToXbox() {
        if (XboxMonitorService.isRunning()) {
            statusText.setText("O monitoramento em segundo plano já está ativo.");
            return;
        }

        String ip = ipField.getText().toString().trim();
        String port = portField.getText().toString().trim();
        String user = userField.getText().toString().trim();
        String pass = passField.getText().toString();

        if (ip.isEmpty() || port.isEmpty() ||
            user.isEmpty() || pass.isEmpty()) {
            statusText.setText("Preencha todos os campos.");
            return;
        }

        connectButton.setEnabled(false);
        statusText.setText("Conectando ao Xbox...");

        executor.execute(() -> {
            NovaClient client = new NovaClient(ip, port, user, pass);
            boolean success = client.authenticate();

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

                    statusText.setText("Xbox conectado! Iniciando monitoramento...");
                    connectButton.setText("Monitorando");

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
                    statusText.setText("Falha na conexão. Confira IP, usuário e senha.");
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
                        gameText.setText("Jogando: " + game);

                        if (!game.equals(lastGame)) {
                            lastGame = game;
                            startPresence(game, titleId);
                            statusText.setText("Discord atualizado!");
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

        setCoverDebug("Title ID recebido: [" + normalizedId + "]");
        if (!normalizedId.matches("[0-9A-F]{8}")) {
            lastCoverTitleId = "";
            setCoverDebug("ID inválido ou vazio; confira o Title ID.");
            if (gameCover != null) gameCover.setVisibility(View.GONE);
            if (discordPreviewCover != null) discordPreviewCover.setImageDrawable(null);
            return;
        }

        if (normalizedId.equals(lastCoverTitleId)) return;
        lastCoverTitleId = normalizedId;
        final String requestedId = normalizedId;
        setCoverDebug("Buscando capa: " + requestedId);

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
                    else setCoverDebug("Capa encontrada no cache: " + requestedId);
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
                    setCoverDebug("Servidor respondeu HTTP " + responseCode + " para " + requestedId);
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
                setCoverDebug("Erro ao baixar capa: " + e.getClass().getSimpleName() + " - " + e.getMessage());
                android.util.Log.e("DiscBox", "Erro ao carregar capa: " + requestedId, e);
            } finally {
                if (connection != null) connection.disconnect();
            }

            android.util.Log.i("DiscBoxCover", "Imagem carregada para " + requestedId + ": " + (bitmap != null));
            final Bitmap result = bitmap;
            if (result != null) setCoverDebug("Capa carregada: " + requestedId);
            else setCoverDebug("Nenhuma imagem recebida para " + requestedId);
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

    @Override
    protected void onDestroy() {
        connected = false;
        handler.removeCallbacks(callbackLoop);
        handler.removeCallbacks(pollLoop);
        handler.removeCallbacks(gameStateLoop);
        executor.shutdownNow();
        coverExecutor.shutdownNow();
        super.onDestroy();
    }
}
