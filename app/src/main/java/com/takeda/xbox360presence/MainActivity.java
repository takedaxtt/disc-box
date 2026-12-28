package com.takeda.xbox360presence;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.LinearLayoutManager;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.Set;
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
    private XboxGameCaseView homeGameCase;
    private XboxGameCase3DView preview3D;
    private android.graphics.Bitmap currentGameCoverBitmap;
    private ImageView gameCoverBackground;
    private TextView coverDebugText;
    private ImageView discordPreviewCover;
    private ImageView discordPagePreviewCover;
    private TextView discordPagePreviewGame, discordPagePreviewDetails;
    private TextView discordPagePreviewState, discordPagePreviewTimer;
    private TextView discordPreviewGame;
    private TextView discordPreviewDetails;
    private TextView discordPreviewState;
    private TextView connectionBadge;
    private TextView gameLiveLabel;
    private TextView discordPagePreviewPlayer;
    private TextView discordPagePreviewPlaying;
    private TextView discordConsoleStatus;
    private TextView discordConsoleIp;
    private TextView discordConsoleLastSync;
    private String lastCoverTitleId = "";
    private String lastStatsTitleId = "";
    private String lastStatsListSignature = "";
    private int statsRankingPeriod = 2;
    private TextView statsPeriodWeek;
    private TextView statsPeriodMonth;
    private TextView statsPeriodTotal;
    private String lastHomeWeekSignature = "";
    private GameCoverLoader gameCoverLoader;
    private BackCoverLoader backCoverLoader;
    private Box3DLoader box3dLoader;
    private final ExecutorService detailsExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService discoveryExecutor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean discoveryCancelled = new AtomicBoolean(false);
    private Button connectButton, discoveryButton, stopButton;
    private Button discordAuthButton;
    private TextView discordAuthStatus, discordAccountName;
    private LinearLayout discordProfileCard;
    private ImageView discordProfileAvatar;
    private TextView discordProfileDisplayName, discordProfileUsername;
    private TextView discordProfileId;
    private Button discordProfileCopyId, discordProfileRefresh;

    private final ExecutorService avatarExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService communityExecutor = Executors.newSingleThreadExecutor();
    private final ExecutorService communityImageExecutor = Executors.newFixedThreadPool(2);
    private final AtomicBoolean communityRefreshInFlight = new AtomicBoolean(false);

    private WebView communityVideoWebView;
    private TextView videoPlayerBack;
    private TextView videoPlayerTitle;
    private TextView videoPlayerChannel;
    private Button videoPlayerOpenYoutube;
    private String activeCommunityVideoUrl = "";

    private LinearLayout communityFeedContainer;
    private LinearLayout communityCreatorsSection;
    private LinearLayout communityCreatorsContainer;
    private LinearLayout communityFeaturedCard;
    private ImageView communityFeaturedImage;
    private EditText communitySearchInput;
    private TextView communityFeaturedCategory;
    private TextView communityFeaturedTitle;
    private TextView communityFeaturedDescription;
    private TextView communityFeaturedBadge;
    private TextView communityFeaturedNote;
    private TextView communitySeeAll;
    private TextView[] communityCategoryViews;

    private List<CommunityFeedManager.Article> communityArticles = new ArrayList<>();
    private String communitySelectedCategory = "NEWS";
    private String communitySearchQuery = "";
    private boolean communityShowPrereleases = true;
    private boolean communityUiInitialized = false;
    private volatile boolean communityDestroyed = false;
    private String loadedDiscordProfileId = "";
    private String requestedAvatarUrl = "";
    private boolean discordProfileRequestInFlight = false;
    private boolean discordProfileAttemptedForSession = false;
    private ProgressBar discoveryProgress;
    private TextView discoveryStatus;
    private boolean discoveryRunning = false;
    private TitleDatabase database;
    private GameDetailsDatabase gameDetailsDatabase;
    private String activeSynopsisTitleId = "";
    private ConnectionStore connectionStore;
    private FtpClientManager ftpClient;
    private final ExecutorService ftpExecutor = Executors.newSingleThreadExecutor();
    private TextView ftpConnectionStatus;
    private TextView ftpConnectButton;
    private TextView ftpCurrentPath;
    private TextView ftpBackButton;
    private TextView ftpRefreshButton;
    private TextView ftpEmptyTitle;
    private TextView ftpEmptyMessage;
    private RecyclerView ftpFileRecyclerView;
    private FtpFileAdapter ftpFileAdapter;
    private boolean ftpConnecting = false;
    private boolean filesLocalMode = true;
    private java.io.File localCurrentDir =
            android.os.Environment.getExternalStorageDirectory();
    private NovaClient nova;
    private String lastGame = "";
    private boolean connected = false;
    private int currentPage = 0;
    private static final int REQUEST_EXPORT_DIAGNOSTICS = 7421;
    private static final int REQUEST_EXPORT_DISCBOX_BACKUP = 7422;
    private static final int REQUEST_IMPORT_DISCBOX_BACKUP = 7423;
    private static final String STATE_PENDING_DIAGNOSTICS_EXPORT = "pending_diagnostics_export";
    private static final String STATE_PENDING_DISCBOX_BACKUP_EXPORT = "pending_discbox_backup_export";
    private File pendingDiagnosticsExport;
    private File pendingDiscBoxBackupExport;


    private final Runnable callbackLoop = new Runnable() {
        @Override
        public void run() {
            runDiscordCallbacks();
            handler.postDelayed(this, 100);
        }
    };

    private final Runnable discordAuthUiLoop = new Runnable() {
        @Override
        public void run() {
            updateDiscordAuthUi();
            handler.postDelayed(this, 500);
        }
    };

    private final Runnable gameStateLoop = new Runnable() {
        @Override
        public void run() {
            if (!XboxMonitorService.isRunning()) {
                boolean stopping = XboxMonitorService.isStopping();

                if (connectionBadge != null)
                    connectionBadge.setText(getString(R.string.disconnected));

                refreshDiscordConsoleCard(false, false);
                if (gameLiveLabel != null) {
                    gameLiveLabel.setText(getString(R.string.waiting_status));
                    gameLiveLabel.setBackgroundResource(R.drawable.bg_badge_waiting);
                    gameLiveLabel.setTextColor(getColor(R.color.text_secondary));
                }
                if (discordPreviewGame != null)
                    discordPreviewGame.setText(getString(R.string.waiting_game));
                if (discordPagePreviewGame != null)
                    discordPagePreviewGame.setText(getString(R.string.waiting_game));
                if (discordPagePreviewDetails != null)
                    discordPagePreviewDetails.setText("");
                if (discordPagePreviewState != null)
                    discordPagePreviewState.setText("");
                if (discordPagePreviewTimer != null)
                    discordPagePreviewTimer.setText("00:00:00");
                if (discordPagePreviewCover != null)
                    discordPagePreviewCover.setImageDrawable(null);
                if (discordPreviewDetails != null)
                    discordPreviewDetails.setText("");
                if (discordPreviewState != null)
                    discordPreviewState.setText("");
                if (gameText != null)
                    gameText.setText(getString(R.string.waiting_game));
                if (gameTimerText != null)
                    gameTimerText.setText("00:00:00");

                lastCoverTitleId = "";
                if (gameCover != null)
                    gameCover.setVisibility(View.GONE);
                if (homeGameCase != null)
                    homeGameCase.setVisibility(View.GONE);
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

                if (!lastStatsTitleId.isEmpty()) {
                    lastStatsTitleId = "";
                    if (currentPage == 0 || currentPage == 2) refreshStatsUi(true);
                } else if (currentPage == 0 || currentPage == 2) {
                    refreshStatsUi(false);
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
            if (homeGameCase != null) {
                homeGameCase.setGameInfo(game, "XBOX 360");
                homeGameCase.setVisibility(hasGame ? View.VISIBLE : View.GONE);
            }

            refreshDiscordConsoleCard(true, hasGame);

            if (discordPreviewGame != null) {
                discordPreviewGame.setText(hasGame ? game : getString(R.string.waiting_game));
            }
            if (discordPagePreviewGame != null) {
                discordPagePreviewGame.setText(
                        hasGame ? game : getString(R.string.waiting_game)
                );
            }

            String previewDetails = hasGame
                    ? prefs.getString("presenceDetails", "") : "";
            String previewState = hasGame
                    ? prefs.getString("presenceState", "") : "";

            if (discordPreviewDetails != null) {
                discordPreviewDetails.setText(previewDetails);
                discordPreviewDetails.setVisibility(
                        previewDetails.isEmpty() ? View.GONE : View.VISIBLE);
            }

            if (discordPreviewState != null) {
                discordPreviewState.setText(previewState);
                discordPreviewState.setVisibility(
                        previewState.isEmpty() ? View.GONE : View.VISIBLE);
            }
            if (discordPagePreviewDetails != null) {
                discordPagePreviewDetails.setText(
                        previewDetails.isEmpty() ? "Xbox 360" : previewDetails
                );
            }
            if (discordPagePreviewState != null) {
                discordPagePreviewState.setText(previewState);
                discordPagePreviewState.setVisibility(
                        previewState.isEmpty() ? View.GONE : View.VISIBLE
                );
            }

            if (connectionBadge != null) {
                connectionBadge.setText(getString(R.string.monitoring));
            }

            if (gameLiveLabel != null) {
                gameLiveLabel.setText(hasGame ? getString(R.string.live) : getString(R.string.waiting_status));
                gameLiveLabel.setBackgroundResource(
                        hasGame ? R.drawable.bg_badge_live : R.drawable.bg_badge_waiting
                );
                gameLiveLabel.setTextColor(getColor(
                        hasGame ? R.color.xbox_green_light : R.color.text_secondary
                ));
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
                    if (discordPagePreviewTimer != null)
                        discordPagePreviewTimer.setText(elapsedText);
                } else {
                    gameTimerText.setText("00:00:00");
                    if (discordPagePreviewTimer != null)
                        discordPagePreviewTimer.setText("00:00:00");
                }
            }

            boolean statsGameChanged = !titleId.equals(lastStatsTitleId);
            if (statsGameChanged) {
                lastStatsTitleId = titleId;
            }

            if (currentPage == 0 || currentPage == 2) {
                refreshStatsUi(statsGameChanged);
            }

            handler.postDelayed(this, 1000);
        }
    };

    private void refreshDiscordConsoleCard(boolean monitoring, boolean hasGame) {
        android.widget.ImageView consoleImage = findViewById(R.id.homeConsoleImage);
        TextView consoleKicker = findViewById(R.id.homeConsoleKicker);
        TextView consoleTitle = findViewById(R.id.homeConsoleTitle);
        TextView consoleSubtitle = findViewById(R.id.homeConsoleSubtitle);
        if (consoleImage != null) {
            consoleImage.setAlpha(monitoring ? 1f : 0.35f);
            consoleImage.setColorFilter(monitoring ? null :
                    new android.graphics.PorterDuffColorFilter(0xFF555555,
                            android.graphics.PorterDuff.Mode.MULTIPLY));
        }
        if (consoleKicker != null) {
            consoleKicker.setText(monitoring ? "CONECTADO AO" : "AGUARDANDO");
            consoleKicker.setTextColor(monitoring ? 0xFF7CFF8A : 0xFF8A8A8A);
        }
        if (consoleTitle != null) {
            consoleTitle.setText(monitoring ? "Xbox 360" : "Xbox 360 desligado");
            consoleTitle.setTextSize(monitoring ? 30f : 22f);
        }
        if (consoleSubtitle != null) {
            consoleSubtitle.setText(monitoring
                    ? "Seu console está pronto para jogar"
                    : "Ligue o console para começar");
        }
        if (discordPagePreviewPlayer != null) {
            android.content.SharedPreferences profile =
                    getSharedPreferences("discbox_profile_state", MODE_PRIVATE);
            String gamertag = profile.getString("gamertag", "");
            if (gamertag == null || gamertag.trim().isEmpty()) {
                gamertag = "Disc Box";
            }
            discordPagePreviewPlayer.setText(
                    gamertag.trim() + (hasGame
                            ? " está jogando"
                            : monitoring ? " está conectado" : " está offline")
            );
        }

        if (discordPagePreviewPlaying != null) {
            discordPagePreviewPlaying.setText("Jogando no Xbox 360");
            discordPagePreviewPlaying.setVisibility(
                    hasGame ? View.VISIBLE : View.GONE
            );
        }

        if (discordConsoleStatus != null) {
            discordConsoleStatus.setText(monitoring ? "Ativo" : "Inativo");
        }

        if (discordConsoleIp != null) {
            java.util.List<String> ips = connectionStore != null
                    ? connectionStore.getValues("ips", false)
                    : java.util.Collections.emptyList();
            discordConsoleIp.setText(
                    ips.isEmpty() ? "Não configurado" : ips.get(0)
            );
        }

        if (discordConsoleLastSync != null) {
            discordConsoleLastSync.setText("—");
        }
    }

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

            String backupPath = savedInstanceState.getString(
                    STATE_PENDING_DISCBOX_BACKUP_EXPORT
            );

            if (backupPath != null && !backupPath.isEmpty()) {
                File restoredBackup = new File(backupPath);

                if (restoredBackup.isFile() && restoredBackup.length() > 0L) {
                    pendingDiscBoxBackupExport = restoredBackup;
                }
            }
        }

        com.discord.socialsdk.DiscordSocialSdkInit.setEngineActivity(this);

        if (savedInstanceState == null) {
            setContentView(R.layout.splash_screen);
            IntroAnimationView intro = findViewById(R.id.introAnimation);
            if (intro != null) {
                intro.start(this::showMainScreen);
            } else {
                handler.postDelayed(showMainScreenRunnable, 2600);
            }
        } else {
            showMainScreen();
        }
    }

    private void showMainScreen() {
        Diagnostics.startSession(this);
        database = new TitleDatabase(this);

        try {
            gameDetailsDatabase = new GameDetailsDatabase(this);
            android.util.Log.i(
                    "DiscBoxGameDetails",
                    "Catálogo carregado: " + gameDetailsDatabase.size() + " jogos"
            );
        } catch (Exception e) {
            gameDetailsDatabase = null;
            android.util.Log.e(
                    "DiscBoxGameDetails",
                    "Falha ao carregar catálogo de detalhes",
                    e
            );
        }

        setContentView(R.layout.activity_main);
        Onboarding.showIfFirst(this);


        ipField = findViewById(R.id.ipField);
        portField = findViewById(R.id.portField);
        userField = findViewById(R.id.userField);
        passField = findViewById(R.id.passField);

        connectionStore = new ConnectionStore(this);
        DiscordBridge.initializeTokenStore(getApplicationContext());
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
        homeGameCase = findViewById(R.id.homeGameCase);

        if (homeGameCase != null) {
            homeGameCase.setOnClickListener(v -> openCurrentHomeGameDetails());
        }
        gameCoverBackground = findViewById(R.id.gameCoverBackground);
        coverDebugText = findViewById(R.id.coverDebugText);
        discordPagePreviewCover = findViewById(R.id.discordPagePreviewCover);
        discordPagePreviewGame = findViewById(R.id.discordPagePreviewGame);
        discordPagePreviewDetails = findViewById(R.id.discordPagePreviewDetails);
        discordPagePreviewState = findViewById(R.id.discordPagePreviewState);
        discordPagePreviewTimer = findViewById(R.id.discordPagePreviewTimer);
        gameCoverLoader = new GameCoverLoader(getApplicationContext(), database);
        backCoverLoader = new BackCoverLoader(getApplicationContext());
        box3dLoader = new Box3DLoader(getApplicationContext());
        connectionBadge = findViewById(R.id.connectionBadge);
        gameLiveLabel = findViewById(R.id.gameLiveLabel);

        discordPagePreviewPlayer = findViewById(R.id.discordPagePreviewPlayer);
        discordPagePreviewPlaying = findViewById(R.id.discordPagePreviewPlaying);
        discordConsoleStatus = findViewById(R.id.discordConsoleStatus);
        discordConsoleIp = findViewById(R.id.discordConsoleIp);
        discordConsoleLastSync = findViewById(R.id.discordConsoleLastSync);

        TextView databaseInfo = findViewById(R.id.databaseInfo);
        databaseInfo.setText(getString(R.string.database_info, database.size()));

        boolean monitoring = XboxMonitorService.isRunning();
        boolean stopping = XboxMonitorService.isStopping();
        connectionBadge.setText(monitoring ? getString(R.string.monitoring) : getString(R.string.disconnected));
        refreshDiscordConsoleCard(monitoring, false);
        gameLiveLabel.setText(getString(R.string.waiting_status));
        gameLiveLabel.setBackgroundResource(R.drawable.bg_badge_waiting);
        gameLiveLabel.setTextColor(getColor(R.color.text_secondary));
        stopButton.setEnabled(monitoring);
        connectButton.setEnabled(!stopping);


        setupNavigation();
        setupFtpFileManager();
        setupFilesTabs();
        setupFilesActions();
        setupCommunityTopButtons();
        findViewById(R.id.communityMenuButton).setOnLongClickListener(v -> {
            new Thread(() -> {
                String game = gameText != null
                        ? String.valueOf(gameText.getText()) : "Xbox 360";
                String cover = lastCoverTitleId.isEmpty() ? ""
                        : "https://xenia-manager.github.io/x360db/titles/"
                        + lastCoverTitleId + "/artwork/boxart.jpg";
                String result = HeadlessTest.run(this, game, cover, "Xbox 360", null, 0L);
                runOnUiThread(() -> new android.app.AlertDialog.Builder(this)
                        .setTitle("Teste headless")
                        .setMessage(result)
                        .setPositiveButton("OK", null)
                        .show());
            }).start();
            return true;
        });
        updateCommunityBadge();
        ftpCurrentPath.setOnClickListener(v -> showPathBreadcrumb());
        setupStatsRankingFilters();
        setupCommunityVideoPlayer();
        setupCommunityFeed();
        setupLanguageSelector();
        setupSettingsControls();

        setupDiscordAuthUi();
        handler.removeCallbacks(discordAuthUiLoop);
        handler.post(discordAuthUiLoop);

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
        stopButton.setOnClickListener(v -> {
            new Thread(() -> HeadlessTest.clear(this)).start();
            requestStopMonitoring();
        });
        autoConnectSaved();

    }


    private void setupFtpFileManager() {
        ftpClient = new FtpClientManager();

        ftpConnectionStatus = findViewById(R.id.ftpConnectionStatus);
        ftpConnectButton = findViewById(R.id.ftpConnectButton);
        ftpCurrentPath = findViewById(R.id.ftpCurrentPath);
        ftpBackButton = findViewById(R.id.ftpBackButton);
        ftpRefreshButton = findViewById(R.id.ftpRefreshButton);
        ftpEmptyTitle = findViewById(R.id.ftpEmptyTitle);
        ftpEmptyMessage = findViewById(R.id.ftpEmptyMessage);
        ftpFileRecyclerView = findViewById(R.id.ftpFileRecyclerView);
        ftpFileRecyclerView.setLayoutManager(new LinearLayoutManager(this));

        ftpFileAdapter = new FtpFileAdapter(this,
                new FtpFileAdapter.OnEntryClickListener() {
            @Override
            public void onEntryLongClick(
                    FtpClientManager.RemoteEntry entry) {
                if (filesLocalMode) showLocalEntryMenu(entry);
                else showRemoteEntryMenu(entry);
            }

            @Override
            public void onEntryClick(FtpClientManager.RemoteEntry entry) {
            if (!entry.directory) return;
            if (filesLocalMode) {
                loadLocalDirectory(new java.io.File(entry.path), true);
                return;
            }

            ftpConnectionStatus.setText("Abrindo pasta...");
            ftpExecutor.execute(() -> {
                try {
                    ftpClient.changeDirectory(entry.path);
                    List<FtpClientManager.RemoteEntry> children =
                            ftpClient.listFiles();
                    String path = ftpClient.getCurrentPath();

                    handler.post(() -> {
                        ftpConnectionStatus.setText("Conectado ao Xbox");
                        ftpCurrentPath.setText(path);
                        renderFtpEntries(children);
                    });
                } catch (Exception e) {
                    handler.post(() -> ftpConnectionStatus.setText(
                            "Erro ao abrir pasta: " + e.getMessage()));
                }
            });
            }
        });

        ftpFileRecyclerView.setAdapter(ftpFileAdapter);

        ftpConnectButton.setOnClickListener(v -> showFtpConnectionDialog());

        ftpRefreshButton.setOnClickListener(v -> {
            if (filesLocalMode) loadLocalDirectory(localCurrentDir);
            else loadFtpDirectory();
        });

        ftpBackButton.setOnClickListener(v -> {
            if (filesLocalMode) {
                java.io.File parent = localCurrentDir.getParentFile();
                if (parent != null) loadLocalDirectory(parent);
                return;
            }
            ftpConnectionStatus.setText("Voltando...");
            ftpExecutor.execute(() -> {
                try {
                    ftpClient.goToParent();
                    List<FtpClientManager.RemoteEntry> entries = ftpClient.listFiles();
                    String path = ftpClient.getCurrentPath();

                    handler.post(() -> {
                        ftpConnectionStatus.setText("Conectado ao Xbox");
                        ftpCurrentPath.setText(path);
                        renderFtpEntries(entries);
                    });
                } catch (Exception e) {
                    handler.post(() -> ftpConnectionStatus.setText(
                            "Erro: " + e.getMessage()));
                }
            });
        });
    }

    private void setupFilesTabs() {
        TextView tabLocal = findViewById(R.id.filesTabLocal);
        TextView tabXbox = findViewById(R.id.filesTabXbox);
        if (tabLocal == null || tabXbox == null) return;
        tabLocal.setOnClickListener(v -> setFilesMode(true, tabLocal, tabXbox));
        tabXbox.setOnClickListener(v -> setFilesMode(false, tabLocal, tabXbox));
        setFilesMode(true, tabLocal, tabXbox);
    }

    private void setFilesMode(boolean local, TextView tabLocal, TextView tabXbox) {
        filesLocalMode = local;
        tabLocal.setBackgroundResource(local
                ? R.drawable.bg_primary_button : android.R.color.transparent);
        tabXbox.setBackgroundResource(local
                ? android.R.color.transparent : R.drawable.bg_primary_button);
        tabLocal.setTextColor(getColor(local
                ? R.color.text_primary : R.color.text_secondary));
        tabXbox.setTextColor(getColor(local
                ? R.color.text_secondary : R.color.text_primary));
        if (local) {
            ftpConnectButton.setText("Permissão");
            ftpConnectButton.setOnClickListener(v -> requestAllFilesAccess());
            loadLocalDirectory(localCurrentDir);
        } else {
            ftpConnectButton.setText("Conectar");
            ftpConnectButton.setOnClickListener(v -> showFtpConnectionDialog());
            ftpConnectionStatus.setText(ftpClient.isConnected()
                    ? "Conectado ao Xbox" : "Desconectado");
            if (ftpClient.isConnected()) loadFtpDirectory();
        }
    }

    private void requestAllFilesAccess() {
        if (android.os.Build.VERSION.SDK_INT >= 30
                && !android.os.Environment.isExternalStorageManager()) {
            try {
                startActivity(new android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new android.content.Intent(
                        android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            Toast.makeText(this, "Acesso já liberado", Toast.LENGTH_SHORT).show();
            loadLocalDirectory(localCurrentDir);
        }
    }

    private void loadLocalDirectory(java.io.File dir) {
        localCurrentDir = dir;
        ftpCurrentPath.setText(dir.getAbsolutePath());
        java.io.File[] files = dir.listFiles();
        if (files == null) {
            ftpConnectionStatus.setText("Sem acesso. Toque em Permissão e libere.");
            renderFtpEntries(new java.util.ArrayList<>());
            return;
        }
        List<FtpClientManager.RemoteEntry> entries = new java.util.ArrayList<>();
        for (java.io.File f : files) {
            entries.add(new FtpClientManager.RemoteEntry(
                    f.getName(), f.getAbsolutePath(), f.isDirectory(),
                    f.isDirectory() ? 0 : f.length(), f.lastModified()));
        }
        java.util.Collections.sort(entries, (a, b) -> {
            if (a.directory != b.directory) return a.directory ? -1 : 1;
            return a.name.compareToIgnoreCase(b.name);
        });
        ftpConnectionStatus.setText(entries.size() + " itens no celular");
        renderFtpEntries(entries);
    }

    private java.io.File filesClipboard;
    private boolean filesClipboardCut;
    private final java.util.ArrayDeque<java.io.File> localHistory =
            new java.util.ArrayDeque<>();

    private void loadLocalDirectory(java.io.File dir, boolean pushHistory) {
        if (pushHistory && localCurrentDir != null
                && !localCurrentDir.equals(dir)) {
            localHistory.push(localCurrentDir);
        }
        loadLocalDirectory(dir);
    }

    private void showLocalEntryMenu(FtpClientManager.RemoteEntry entry) {
        String[] options = {"Enviar pro Xbox", "Copiar", "Recortar",
                "Renomear", "Excluir"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(entry.name)
                .setItems(options, (dialog, which) -> {
                    java.io.File file = new java.io.File(entry.path);
                    if (which == 0) {
                        uploadToXbox(file);
                    } else if (which == 1) {
                        filesClipboard = file;
                        filesClipboardCut = false;
                        Toast.makeText(this, "Copiado: " + entry.name,
                                Toast.LENGTH_SHORT).show();
                    } else if (which == 2) {
                        filesClipboard = file;
                        filesClipboardCut = true;
                        Toast.makeText(this, "Recortado: " + entry.name,
                                Toast.LENGTH_SHORT).show();
                    } else if (which == 3) {
                        showRenameDialog(file);
                    } else {
                        confirmDeleteLocal(file);
                    }
                })
                .show();
    }

    private void showRenameDialog(java.io.File file) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(file.getName());
        new android.app.AlertDialog.Builder(this)
                .setTitle("Renomear")
                .setView(input)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    java.io.File target =
                            new java.io.File(file.getParentFile(), name);
                    if (file.renameTo(target)) {
                        loadLocalDirectory(localCurrentDir, false);
                    } else {
                        Toast.makeText(this, "Não consegui renomear",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void confirmDeleteLocal(java.io.File file) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Excluir " + file.getName() + "?")
                .setMessage(file.isDirectory()
                        ? "A pasta e tudo dentro dela serão apagados."
                        : "O arquivo será apagado do celular.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Excluir", (d, w) -> {
                    ftpExecutor.execute(() -> {
                        boolean ok = deleteRecursively(file);
                        handler.post(() -> {
                            Toast.makeText(this, ok
                                    ? "Excluído" : "Falha ao excluir",
                                    Toast.LENGTH_SHORT).show();
                            loadLocalDirectory(localCurrentDir, false);
                        });
                    });
                })
                .show();
    }

    private boolean deleteRecursively(java.io.File file) {
        if (file.isDirectory()) {
            java.io.File[] children = file.listFiles();
            if (children != null) {
                for (java.io.File child : children) {
                    deleteRecursively(child);
                }
            }
        }
        return file.delete();
    }

    private void setupFilesActions() {
        TextView paste = findViewById(R.id.filesPasteButton);
        TextView newFolder = findViewById(R.id.filesNewFolderButton);
        if (paste != null) paste.setOnClickListener(v -> pasteLocal());
        if (newFolder != null) {
            newFolder.setOnClickListener(v -> showNewFolderDialog());
        }
    }

    private void showNewFolderDialog() {
        if (!filesLocalMode) {
            showRemoteNewFolderDialog();
            return;
        }
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Nome da pasta");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Nova pasta")
                .setView(input)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Criar", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    java.io.File folder =
                            new java.io.File(localCurrentDir, name);
                    if (folder.mkdirs()) {
                        loadLocalDirectory(localCurrentDir, false);
                    } else {
                        Toast.makeText(this, "Não consegui criar",
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    private void pasteLocal() {
        if (!filesLocalMode) {
            pasteRemote();
            return;
        }
        if (filesClipboard == null || !filesClipboard.exists()) {
            if (remoteClipboard != null) {
                FtpClientManager.RemoteEntry entry = remoteClipboard;
                boolean cut = remoteClipboardCut;
                downloadFromXbox(entry);
                if (cut) {
                    ftpExecutor.execute(() -> {
                        try {
                            ftpClient.delete(entry.path, entry.directory);
                        } catch (Exception ignored) {
                        }
                    });
                    remoteClipboard = null;
                }
                return;
            }
            Toast.makeText(this, "Nada copiado ainda",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        java.io.File source = filesClipboard;
        java.io.File target = new java.io.File(localCurrentDir,
                source.getName());
        if (target.getAbsolutePath().equals(source.getAbsolutePath())) {
            Toast.makeText(this, "Já está nesta pasta",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        ftpConnectionStatus.setText(filesClipboardCut
                ? "Movendo..." : "Copiando...");
        ftpExecutor.execute(() -> {
            boolean ok;
            try {
                ok = copyRecursively(source, target);
                if (ok && filesClipboardCut) {
                    deleteRecursively(source);
                    filesClipboard = null;
                }
            } catch (Exception e) {
                ok = false;
            }
            final boolean result = ok;
            handler.post(() -> {
                Toast.makeText(this, result
                        ? "Pronto" : "Falha ao colar",
                        Toast.LENGTH_SHORT).show();
                loadLocalDirectory(localCurrentDir, false);
            });
        });
    }

    private boolean copyRecursively(java.io.File source, java.io.File target)
            throws java.io.IOException {
        if (source.isDirectory()) {
            if (!target.exists() && !target.mkdirs()) return false;
            java.io.File[] children = source.listFiles();
            if (children == null) return true;
            for (java.io.File child : children) {
                if (!copyRecursively(child,
                        new java.io.File(target, child.getName()))) {
                    return false;
                }
            }
            return true;
        }
        try (java.io.FileInputStream in =
                     new java.io.FileInputStream(source);
             java.io.FileOutputStream out =
                     new java.io.FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        }
        return true;
    }


    private void showPathBreadcrumb() {
        String path = ftpCurrentPath.getText().toString();
        String[] parts = path.split("/");
        java.util.List<String> labels = new java.util.ArrayList<>();
        java.util.List<String> targets = new java.util.ArrayList<>();
        StringBuilder current = new StringBuilder();
        if (filesLocalMode) {
            java.io.File root =
                    android.os.Environment.getExternalStorageDirectory();
            labels.add("Armazenamento interno");
            targets.add(root.getAbsolutePath());
            labels.add("Download");
            targets.add(new java.io.File(root, "Download").getAbsolutePath());
            labels.add("DCIM");
            targets.add(new java.io.File(root, "DCIM").getAbsolutePath());
        }
        labels.add("/");
        targets.add("/");
        for (String part : parts) {
            if (part.isEmpty()) continue;
            current.append("/").append(part);
            labels.add(part);
            targets.add(current.toString());
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Ir para")
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    String target = targets.get(which);
                    if (filesLocalMode) {
                        loadLocalDirectory(new java.io.File(target), true);
                    } else {
                        ftpExecutor.execute(() -> {
                            try {
                                ftpClient.changeDirectory(target);
                                List<FtpClientManager.RemoteEntry> entries =
                                        ftpClient.listFiles();
                                String now = ftpClient.getCurrentPath();
                                handler.post(() -> {
                                    ftpCurrentPath.setText(now);
                                    renderFtpEntries(entries);
                                });
                            } catch (Exception e) {
                                handler.post(() -> ftpConnectionStatus
                                        .setText("Erro: " + e.getMessage()));
                            }
                        });
                    }
                })
                .show();
    }

    private void showRemoteEntryMenu(FtpClientManager.RemoteEntry entry) {
        String[] options = {"Baixar pro celular", "Copiar", "Recortar",
                "Renomear", "Excluir"};
        new android.app.AlertDialog.Builder(this)
                .setTitle(entry.name)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        downloadFromXbox(entry);
                    } else if (which == 1) {
                        remoteClipboard = entry;
                        remoteClipboardCut = false;
                        Toast.makeText(this, "Copiado: " + entry.name,
                                Toast.LENGTH_SHORT).show();
                    } else if (which == 2) {
                        remoteClipboard = entry;
                        remoteClipboardCut = true;
                        Toast.makeText(this, "Recortado: " + entry.name,
                                Toast.LENGTH_SHORT).show();
                    } else if (which == 3) {
                        showRemoteRenameDialog(entry);
                    } else {
                        confirmDeleteRemote(entry);
                    }
                })
                .show();
    }

    private void downloadFromXbox(FtpClientManager.RemoteEntry entry) {
        java.io.File target = new java.io.File(localCurrentDir, entry.name);
        ftpConnectionStatus.setText("Baixando " + entry.name + "...");
        ftpExecutor.execute(() -> {
            boolean ok;
            try {
                ok = ftpClient.download(entry.path, target, entry.directory,
                        (done, total) -> handler.post(() ->
                                ftpConnectionStatus.setText(
                                        "Baixando " + entry.name + " "
                                                + progressText(done, total))));
            } catch (Exception e) {
                ok = false;
            }
            final boolean result = ok;
            handler.post(() -> {
                ftpConnectionStatus.setText(result
                        ? "Baixado pra " + target.getAbsolutePath()
                        : "Falha no download");
                Toast.makeText(this, result
                        ? "Download concluído" : "Falha no download",
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void uploadToXbox(java.io.File file) {
        if (!ftpClient.isConnected()) {
            Toast.makeText(this,
                    "Conecta no Xbox na aba XBOX 360 primeiro",
                    Toast.LENGTH_LONG).show();
            return;
        }
        ftpConnectionStatus.setText("Enviando " + file.getName() + "...");
        ftpExecutor.execute(() -> {
            boolean ok;
            try {
                ok = ftpClient.upload(file, file.getName(),
                        (done, total) -> handler.post(() ->
                                ftpConnectionStatus.setText(
                                        "Enviando " + file.getName() + " "
                                                + progressText(done, total))));
            } catch (Exception e) {
                ok = false;
            }
            final boolean result = ok;
            handler.post(() -> {
                ftpConnectionStatus.setText(result
                        ? "Enviado: " + file.getName()
                        : "Falha no envio");
                Toast.makeText(this, result
                        ? "Envio concluído" : "Falha no envio",
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    private String progressText(long done, long total) {
        if (total <= 0) return "";
        return (done * 100 / total) + "%";
    }

    private void showRemoteRenameDialog(
            FtpClientManager.RemoteEntry entry) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setText(entry.name);
        new android.app.AlertDialog.Builder(this)
                .setTitle("Renomear no Xbox")
                .setView(input)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    ftpExecutor.execute(() -> {
                        boolean ok;
                        try {
                            ok = ftpClient.rename(entry.path, name);
                        } catch (Exception e) {
                            ok = false;
                        }
                        final boolean result = ok;
                        handler.post(() -> {
                            Toast.makeText(this, result
                                    ? "Renomeado" : "Falha ao renomear",
                                    Toast.LENGTH_SHORT).show();
                            loadFtpDirectory();
                        });
                    });
                })
                .show();
    }

    private void confirmDeleteRemote(FtpClientManager.RemoteEntry entry) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Excluir " + entry.name + " do Xbox?")
                .setMessage(entry.directory
                        ? "A pasta e tudo dentro dela serão apagados do console."
                        : "O arquivo será apagado do console.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Excluir", (d, w) -> {
                    ftpExecutor.execute(() -> {
                        boolean ok;
                        try {
                            ok = ftpClient.delete(entry.path, entry.directory);
                        } catch (Exception e) {
                            ok = false;
                        }
                        final boolean result = ok;
                        handler.post(() -> {
                            Toast.makeText(this, result
                                    ? "Excluído" : "Falha ao excluir",
                                    Toast.LENGTH_SHORT).show();
                            loadFtpDirectory();
                        });
                    });
                })
                .show();
    }

    private void showRemoteNewFolderDialog() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("Nome da pasta");
        new android.app.AlertDialog.Builder(this)
                .setTitle("Nova pasta no Xbox")
                .setView(input)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Criar", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    ftpExecutor.execute(() -> {
                        boolean ok;
                        try {
                            ok = ftpClient.makeDirectory(name);
                        } catch (Exception e) {
                            ok = false;
                        }
                        final boolean result = ok;
                        handler.post(() -> {
                            Toast.makeText(this, result
                                    ? "Pasta criada" : "Falha ao criar",
                                    Toast.LENGTH_SHORT).show();
                            loadFtpDirectory();
                        });
                    });
                })
                .show();
    }

    private FtpClientManager.RemoteEntry remoteClipboard;
    private boolean remoteClipboardCut;

    private void pasteRemote() {
        if (remoteClipboard == null) {
            if (filesClipboard != null && filesClipboard.exists()) {
                uploadToXbox(filesClipboard);
            } else {
                Toast.makeText(this, "Nada copiado ainda",
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }
        FtpClientManager.RemoteEntry source = remoteClipboard;
        boolean cut = remoteClipboardCut;
        ftpConnectionStatus.setText(cut ? "Movendo no Xbox..."
                : "Copiando no Xbox...");
        ftpExecutor.execute(() -> {
            boolean ok;
            try {
                String current = ftpClient.getCurrentPath();
                String target = current.endsWith("/")
                        ? current + source.name
                        : current + "/" + source.name;
                if (target.equals(source.path)) {
                    ok = false;
                } else if (cut) {
                    ok = ftpClient.renameTo(source.path, target);
                    if (ok) remoteClipboard = null;
                } else {
                    java.io.File temp = new java.io.File(
                            getCacheDir(), "ftp_copy_" + source.name);
                    ok = ftpClient.download(source.path, temp,
                            source.directory,
                            (done, total) -> handler.post(() ->
                                    ftpConnectionStatus.setText(
                                            "Copiando " + source.name + " "
                                                    + progressText(done, total))));
                    if (ok) {
                        java.io.File named = new java.io.File(
                                getCacheDir(), source.name);
                        if (temp.isDirectory()) {
                            named = temp;
                        } else {
                            temp.renameTo(named);
                        }
                        ok = ftpClient.upload(named, source.name,
                                (done, total) -> handler.post(() ->
                                        ftpConnectionStatus.setText(
                                                "Colando " + source.name + " "
                                                        + progressText(done, total))));
                        deleteRecursively(temp);
                        deleteRecursively(named);
                    }
                }
            } catch (Exception e) {
                ok = false;
            }
            final boolean result = ok;
            handler.post(() -> {
                Toast.makeText(this, result
                        ? "Pronto" : "Falha ao colar no Xbox",
                        Toast.LENGTH_SHORT).show();
                loadFtpDirectory();
            });
        });
    }

    private void setupCommunityTopButtons() {
        View bell = findViewById(R.id.communityNotificationsButton);
        View menu = findViewById(R.id.communityMenuButton);
        if (bell != null) {
            bell.setOnClickListener(v -> showCommunityNotifications());
        }
        if (menu != null) {
            menu.setOnClickListener(v -> showCommunityMenu());
        }
    }


    private void updateCommunityBadge() {
        TextView badge = findViewById(R.id.communityNotificationsBadge);
        if (badge == null) return;
        long lastSeen = getSharedPreferences("discbox_community", MODE_PRIVATE)
                .getLong("last_seen_millis", 0L);
        int count = 0;
        for (CommunityFeedManager.Article article : communityArticles) {
            if (parseCommunityDate(article.publishedAt) > lastSeen) count++;
        }
        badge.setText(count > 99 ? "99+" : String.valueOf(count));
        badge.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
    }

    private void showPremiumListDialog(String title, String[] items,
                                       java.util.function.IntConsumer onPick) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.bg_stats_game_card);
        int pad = dpCommunity(20);
        root.setPadding(pad, pad, pad, dpCommunity(8));

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(getColor(R.color.xbox_green_light));
        titleView.setTextSize(17);
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        root.addView(titleView);

        android.app.AlertDialog dialog =
                new android.app.AlertDialog.Builder(this)
                        .setView(root)
                        .create();

        for (int i = 0; i < items.length; i++) {
            final int index = i;
            TextView item = new TextView(this);
            item.setText(items[i]);
            item.setTextColor(getColor(R.color.text_primary));
            item.setTextSize(14);
            item.setPadding(dpCommunity(4), dpCommunity(14),
                    dpCommunity(4), dpCommunity(14));
            item.setClickable(true);
            item.setFocusable(true);
            item.setOnClickListener(v -> {
                dialog.dismiss();
                if (onPick != null) onPick.accept(index);
            });
            root.addView(item);

            if (i < items.length - 1) {
                View divider = new View(this);
                divider.setBackgroundColor(getColor(R.color.divider));
                root.addView(divider, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1));
            }
        }

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(
                            android.graphics.Color.TRANSPARENT));
        }
    }

    private void showCommunityNotifications() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_community", MODE_PRIVATE);
        long lastSeen = prefs.getLong("last_seen_millis", 0L);
        java.util.List<CommunityFeedManager.Article> fresh =
                new java.util.ArrayList<>();
        for (CommunityFeedManager.Article article : communityArticles) {
            long published = parseCommunityDate(article.publishedAt);
            if (published > lastSeen) fresh.add(article);
        }
        prefs.edit().putLong("last_seen_millis",
                System.currentTimeMillis()).apply();
        updateCommunityBadge();

        if (fresh.isEmpty()) {
            showPremiumListDialog("🔔 Notificações",
                    new String[]{"Nenhuma novidade desde tua última visita, meu nobre."},
                    null);
            return;
        }
        String[] titles = new String[Math.min(fresh.size(), 12)];
        for (int i = 0; i < titles.length; i++) {
            titles[i] = "• " + fresh.get(i).title;
        }
        showPremiumListDialog(
                "🔔 " + fresh.size() + " novidade(s) na comunidade",
                titles, which -> {
                    CommunityFeedManager.Article article = fresh.get(which);
                    if ("YOUTUBE".equals(article.sourceType)) {
                        openCommunityVideo(article);
                    } else if (article.url != null
                            && !article.url.isEmpty()) {
                        openCommunityArticle(article.url);
                    }
                });
    }

    private long parseCommunityDate(String value) {
        if (value == null || value.isEmpty()) return 0L;
        String[] patterns = {
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd HH:mm:ss"
        };
        for (String pattern : patterns) {
            try {
                java.text.SimpleDateFormat format =
                        new java.text.SimpleDateFormat(pattern,
                                java.util.Locale.US);
                format.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                java.util.Date date = format.parse(value);
                if (date != null) return date.getTime();
            } catch (Exception ignored) {
            }
        }
        return 0L;
    }

    private void showCommunityMenu() {
        String[] options = {
                "Notícias", "Desbloqueio", "Ports", "Homebrew",
                "Tutoriais", "Atualizar feed agora"
        };
        String[] categories = {
                "NEWS", "DESBLOQUEIO", "PORTS", "HOMEBREW", "TUTORIAIS"
        };
        showPremiumListDialog("☰ Comunidade", options, which -> {
            if (which < categories.length) {
                communitySelectedCategory = categories[which];
                updateCommunityCategoryStyles();
                renderCommunityFeed();
            } else {
                loadCommunityFeed();
                Toast.makeText(this, "Atualizando feed...",
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showFtpConnectionDialog() {
        List<String> ips = connectionStore.getValues("ips", false);
        List<String> ports = connectionStore.getValues("ftp_ports", false);
        List<String> users = connectionStore.getValues("ftp_users", false);
        List<String> passwords = connectionStore.getValues("ftp_passwords", true);

        android.widget.LinearLayout form = new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad, pad, 0);

        EditText hostInput = new EditText(this);
        hostInput.setSingleLine(true);
        hostInput.setHint("IP do Xbox");
        if (!ips.isEmpty()) hostInput.setText(ips.get(0));
        form.addView(hostInput);

        EditText portInput = new EditText(this);
        portInput.setSingleLine(true);
        portInput.setHint("Porta FTP");
        portInput.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        portInput.setText(ports.isEmpty() ? "21" : ports.get(0));
        form.addView(portInput);

        EditText userInput = new EditText(this);
        userInput.setSingleLine(true);
        userInput.setHint("Usuário FTP");
        if (!users.isEmpty()) userInput.setText(users.get(0));
        form.addView(userInput);

        EditText passwordInput = new EditText(this);
        passwordInput.setSingleLine(true);
        passwordInput.setHint("Senha FTP");
        passwordInput.setInputType(
                android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        if (!passwords.isEmpty()) passwordInput.setText(passwords.get(0));
        form.addView(passwordInput);

        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                .setTitle("Conectar ao Xbox por FTP")
                .setMessage("Use as credenciais configuradas no servidor FTP do Aurora.")
                .setView(form)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Conectar", null)
                .create();

        dialog.setOnShowListener(ignored ->
                dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(v -> {
                            String host = hostInput.getText().toString().trim();
                            String portText = portInput.getText().toString().trim();
                            String username = userInput.getText().toString().trim();
                            String password = passwordInput.getText().toString();

                            if (host.isEmpty() || portText.isEmpty()
                                    || username.isEmpty() || password.isEmpty()) {
                                Toast.makeText(this,
                                        "Preencha todos os campos.",
                                        Toast.LENGTH_SHORT).show();
                                return;
                            }

                            int port;
                            try {
                                port = Integer.parseInt(portText);
                                if (port < 1 || port > 65535) throw new NumberFormatException();
                            } catch (NumberFormatException e) {
                                portInput.setError("Porta inválida");
                                return;
                            }

                            connectionStore.save("ftp_ports", portText, false);
                            connectionStore.save("ftp_users", username, false);
                            connectionStore.save("ftp_passwords", password, true);

                            dialog.dismiss();
                            connectFtp(host, port, username, password);
                        }));

        dialog.show();
    }

    private void connectFtp(String host, int port,
                            String username, String password) {
        if (ftpConnecting) return;

        ftpConnecting = true;
        ftpConnectButton.setEnabled(false);
        ftpConnectionStatus.setText("Conectando ao Xbox...");

        ftpExecutor.execute(() -> {
            try {
                ftpClient.connect(host, port, username, password);
                List<FtpClientManager.RemoteEntry> entries = ftpClient.listFiles();
                String path = ftpClient.getCurrentPath();

                handler.post(() -> {
                    ftpConnecting = false;
                    ftpConnectButton.setEnabled(true);
                    ftpConnectionStatus.setText("Conectado ao Xbox");
                    renderFtpEntries(entries);
                    ftpCurrentPath.setText(path);
                    ftpConnectButton.setText("Configurar");
                });
            } catch (Exception e) {
                try {
                    ftpClient.disconnect();
                } catch (Exception ignored) {
                }

                handler.post(() -> {
                    ftpConnecting = false;
                    ftpConnectButton.setEnabled(true);
                    ftpConnectionStatus.setText("Falha na conexão: " + e.getMessage());
                    Toast.makeText(this, "Não foi possível conectar ao FTP.",
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void loadFtpDirectory() {
        if (ftpClient == null || !ftpClient.isConnected()) {
            ftpConnectionStatus.setText("Conecte ao Xbox primeiro.");
            return;
        }

        ftpConnectionStatus.setText("Carregando arquivos...");

        ftpExecutor.execute(() -> {
            try {
                List<FtpClientManager.RemoteEntry> entries = ftpClient.listFiles();
                String path = ftpClient.getCurrentPath();

                handler.post(() -> {
                    ftpConnectionStatus.setText("Conectado ao Xbox");
                    ftpCurrentPath.setText(path);
                    renderFtpEntries(entries);
                });
            } catch (Exception e) {
                handler.post(() ->
                        ftpConnectionStatus.setText("Erro ao listar: " + e.getMessage()));
            }
        });
    }

    private void renderFtpEntries(List<FtpClientManager.RemoteEntry> entries) {
        View emptyCard = (View) ftpEmptyTitle.getParent();

        if (entries == null || entries.isEmpty()) {
            ftpFileRecyclerView.setVisibility(View.GONE);
            ftpFileAdapter.setItems(new ArrayList<>());
            emptyCard.setVisibility(View.VISIBLE);
            ftpEmptyTitle.setText("Pasta vazia");
            ftpEmptyMessage.setText("Não há arquivos ou pastas neste diretório.");
            return;
        }

        emptyCard.setVisibility(View.GONE);
        ftpFileRecyclerView.setVisibility(View.VISIBLE);
        ftpFileAdapter.setItems(entries);
    }

    private void setupDiscordAuthUi() {
        discordAuthButton = findViewById(R.id.discordAuthButton);
        discordAuthStatus = findViewById(R.id.discordAuthStatus);
        discordAccountName = findViewById(R.id.discordAccountName);

        discordProfileCard = findViewById(R.id.discordProfileCard);
        discordProfileAvatar = findViewById(R.id.discordProfileAvatar);
        discordProfileDisplayName = findViewById(R.id.discordProfileDisplayName);
        discordProfileUsername = findViewById(R.id.discordProfileUsername);
        discordProfileId = findViewById(R.id.discordProfileId);
        discordProfileCopyId = findViewById(R.id.discordProfileCopyId);
        discordProfileRefresh = findViewById(R.id.discordProfileRefresh);


        if (discordAuthButton == null ||
                discordAuthStatus == null ||
                discordAccountName == null) {
            Diagnostics.log("discord_auth_ui_views_missing");
            return;
        }

        if (discordProfileRefresh != null) {
            discordProfileRefresh.setOnClickListener(v -> {
                requestDiscordProfile(true);
            });
        }

        if (discordProfileCopyId != null) {
            discordProfileCopyId.setOnClickListener(v -> {
                String id = discordProfileId != null
                        ? discordProfileId.getText().toString().trim()
                        : "";

                if (!id.isEmpty()) {
                    android.content.ClipboardManager clipboard =
                            (android.content.ClipboardManager)
                                    getSystemService(CLIPBOARD_SERVICE);
                    if (clipboard != null) {
                        clipboard.setPrimaryClip(
                                android.content.ClipData.newPlainText(
                                        "Discord ID", id
                                )
                        );
                        Toast.makeText(
                                this,
                                R.string.discord_profile_copied,
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                }
            });
        }

        discordAuthButton.setOnClickListener(v -> {
            discordAuthButton.setEnabled(false);
            discordAuthStatus.setText(R.string.discord_auth_authorizing);

            try {
                if (DiscordBridge.hasSavedDiscordTokens()) {
                    DiscordBridge.restoreDiscordSession();
                    Diagnostics.log("discord_session_restore_requested_from_ui");
                } else {
                    DiscordBridge.startDiscordAuth();
                    Diagnostics.log("discord_auth_started_from_ui");
                }
            } catch (Exception e) {
                Diagnostics.log("discord_auth_start_failed");
                discordAuthStatus.setText(R.string.discord_auth_error);
                discordAuthButton.setEnabled(true);
            }
        });

        updateDiscordAuthUi();

        try {
            long remaining = DiscordBridge.getDiscordExpirationRemainingMillis();
            Diagnostics.log("discord_token_expiration_remaining_ms=" + remaining);

            DiscordBridge.restoreDiscordSession();
            Diagnostics.log("discord_session_restore_requested");
        } catch (Exception e) {
            Diagnostics.log("discord_session_restore_failed");
        }

    }

    private void requestDiscordProfile(boolean forceRefresh) {
        if (discordProfileRequestInFlight) return;

        if (!forceRefresh && discordProfileAttemptedForSession) return;

        if (!forceRefresh && !loadedDiscordProfileId.isEmpty()) return;

        discordProfileAttemptedForSession = true;
        discordProfileRequestInFlight = true;

        try {
            avatarExecutor.execute(() -> {
                String[] profile = null;

                try {
                    profile = DiscordBridge.getDiscordProfile();
                } catch (Exception e) {
                    Diagnostics.log("discord_profile_request_failed");
                }

                final String[] result = profile;

                handler.post(() -> {
                    discordProfileRequestInFlight = false;

                    if (!"connected".equals(
                            DiscordBridge.getDiscordAuthStatus())) {
                        return;
                    }

                    if (result == null || result.length < 4 ||
                            result[2] == null || result[2].isEmpty()) {
                        discordProfileAttemptedForSession = false;
                        Diagnostics.log("discord_profile_unavailable");
                        return;
                    }

                    String displayName = result[0] != null
                            ? result[0] : "";
                    String username = result[1] != null
                            ? result[1] : "";
                    String userId = result[2];
                    String avatarUrl = result[3] != null
                            ? result[3] : "";

                    if (discordProfileDisplayName != null) {
                        discordProfileDisplayName.setText(displayName);
                    }

                    if (discordProfileUsername != null) {
                        discordProfileUsername.setText(
                                username.isEmpty() ? "" : "@" + username
                        );
                    }

                    if (discordProfileId != null) {
                        discordProfileId.setText(userId);
                    }

                    loadedDiscordProfileId = userId;
                    requestedAvatarUrl = avatarUrl;
                    loadDiscordAvatar(avatarUrl, userId);

                    if (discordProfileCard != null) {
                        discordProfileCard.setVisibility(View.VISIBLE);
                    }

                    Diagnostics.log("discord_profile_loaded");
                });
            });
        } catch (Exception e) {
            discordProfileRequestInFlight = false;
            Diagnostics.log("discord_profile_executor_failed");
        }
    }

    private void loadDiscordAvatar(String avatarUrl, String userId) {
        if (userId == null || userId.isEmpty() ||
                discordProfileAvatar == null) {
            return;
        }

        if (avatarUrl == null || !avatarUrl.startsWith("https://")) {
            discordProfileAvatar.setImageDrawable(null);
            return;
        }

        final String expectedUrl = avatarUrl;
        final String expectedUserId = userId;

        try {
            avatarExecutor.execute(() -> {
                HttpURLConnection connection = null;
                File cacheFile = null;
                Bitmap bitmap = null;

                try {
                    File folder = new File(getCacheDir(), "discord_avatar");

                    if (!folder.exists() && !folder.mkdirs()) {
                        Diagnostics.log("discord_avatar_cache_folder_failed");
                        return;
                    }

                    String filename = expectedUserId + "_" +
                            Integer.toHexString(expectedUrl.hashCode()) +
                            ".png";

                    cacheFile = new File(folder, filename);
                    File temporaryFile = new File(
                            folder, filename + ".tmp"
                    );

                    if (cacheFile.exists() && cacheFile.length() > 0) {
                        bitmap = BitmapFactory.decodeFile(
                                cacheFile.getAbsolutePath()
                        );
                    }

                    if (bitmap == null) {
                        URL url = new URL(expectedUrl);
                        connection = (HttpURLConnection) url.openConnection();
                        connection.setConnectTimeout(10000);
                        connection.setReadTimeout(15000);
                        connection.setInstanceFollowRedirects(true);
                        connection.setRequestProperty(
                                "User-Agent", "DISC-BOX-Android"
                        );
                        connection.setRequestProperty("Accept", "image/*");

                        int responseCode = connection.getResponseCode();

                        if (responseCode == HttpURLConnection.HTTP_OK) {
                            try (InputStream input = connection.getInputStream();
                                 FileOutputStream output =
                                         new FileOutputStream(temporaryFile)) {

                                byte[] buffer = new byte[8192];
                                int count;

                                while ((count = input.read(buffer)) != -1) {
                                    output.write(buffer, 0, count);
                                }
                            }

                            if (!temporaryFile.exists() ||
                                    temporaryFile.length() == 0) {
                                temporaryFile.delete();
                                return;
                            }

                            if (cacheFile.exists() && !cacheFile.delete()) {
                                temporaryFile.delete();
                                return;
                            }

                            if (!temporaryFile.renameTo(cacheFile)) {
                                temporaryFile.delete();
                                return;
                            }

                            bitmap = BitmapFactory.decodeFile(
                                    cacheFile.getAbsolutePath()
                            );

                            if (bitmap == null) {
                                cacheFile.delete();
                            }
                        }
                    }
                } catch (Exception e) {
                    if (cacheFile != null) {
                        File temporaryFile = new File(
                                cacheFile.getParentFile(),
                                cacheFile.getName() + ".tmp"
                        );
                        if (temporaryFile.exists()) {
                            temporaryFile.delete();
                        }
                    }
                    Diagnostics.log("discord_avatar_download_failed");
                } finally {
                    if (connection != null) {
                        connection.disconnect();
                    }
                }

                final Bitmap result = bitmap;

                if (result != null) {
                    handler.post(() -> {
                        if (!isFinishing() && !isDestroyed() &&
                                expectedUserId.equals(loadedDiscordProfileId) &&
                                expectedUrl.equals(requestedAvatarUrl) &&
                                discordProfileAvatar != null) {
                            discordProfileAvatar.setImageBitmap(result);
                            Diagnostics.log("discord_avatar_loaded");
                        }
                    });
                }
            });
        } catch (Exception e) {
            Diagnostics.log("discord_avatar_executor_failed");
        }
    }

    private void updateDiscordAuthUi() {
        if (discordAuthButton == null ||
                discordAuthStatus == null ||
                discordAccountName == null) {
            return;
        }

        String state;
        String account;

        try {
            state = DiscordBridge.getDiscordAuthStatus();
            account = DiscordBridge.getDiscordAccountName();
        } catch (Exception e) {
            return;
        }

        if (state == null) state = "error";

        switch (state) {
            case "authorizing":
                discordAuthStatus.setText(R.string.discord_auth_authorizing);
                discordAuthButton.setEnabled(false);
                break;

            case "exchanging":
                discordAuthStatus.setText(R.string.discord_auth_exchanging);
                discordAuthButton.setEnabled(false);
                break;

            case "connected":
                discordAuthStatus.setText(R.string.discord_auth_connected);
                discordAuthButton.setVisibility(View.GONE);
                discordAuthButton.setEnabled(false);

                if (account != null && !account.isEmpty()) {
                    discordAccountName.setText(account);
                    discordAccountName.setVisibility(View.VISIBLE);
                }

                requestDiscordProfile(false);
                break;

            case "disconnecting":
                discordAuthStatus.setText(R.string.discord_auth_disconnecting);
                discordAuthButton.setEnabled(false);
                break;

            case "cancelled":
                discordAuthButton.setText(R.string.discord_connect_account);
                discordAuthButton.setVisibility(View.VISIBLE);
                if (discordProfileCard != null) {
                    discordProfileCard.setVisibility(View.GONE);
                }
                loadedDiscordProfileId = "";
                requestedAvatarUrl = "";
                if (discordProfileAvatar != null) discordProfileAvatar.setImageDrawable(null);
                discordProfileAttemptedForSession = false;
                discordAuthStatus.setText(R.string.discord_auth_cancelled);
                discordAuthButton.setEnabled(true);
                discordAccountName.setVisibility(View.GONE);
                break;

            case "error":
                discordAuthButton.setText(R.string.discord_connect_account);
                discordAuthButton.setVisibility(View.VISIBLE);
                if (discordProfileCard != null) {
                    discordProfileCard.setVisibility(View.GONE);
                }
                loadedDiscordProfileId = "";
                requestedAvatarUrl = "";
                if (discordProfileAvatar != null) discordProfileAvatar.setImageDrawable(null);
                discordProfileAttemptedForSession = false;
                discordAuthStatus.setText(R.string.discord_auth_error);
                discordAuthButton.setEnabled(true);
                discordAccountName.setVisibility(View.GONE);
                break;

            default:
                discordAuthButton.setText(R.string.discord_connect_account);
                discordAuthButton.setVisibility(View.VISIBLE);
                if (discordProfileCard != null) {
                    discordProfileCard.setVisibility(View.GONE);
                }
                loadedDiscordProfileId = "";
                requestedAvatarUrl = "";
                if (discordProfileAvatar != null) discordProfileAvatar.setImageDrawable(null);
                discordProfileAttemptedForSession = false;
                discordAuthStatus.setText(R.string.discord_auth_not_connected);
                discordAuthButton.setEnabled(true);
                discordAccountName.setVisibility(View.GONE);
                break;
        }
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

    private void showGameCase3DPreviewDialog() {
        android.app.Dialog dialog = createDiscBoxDialog(
                "Estojo Xbox 360 em 3D",
                "Prévia do modelo GLB original renderizado com Filament.");

        LinearLayout panel = (LinearLayout) dialog.getWindow()
                .getDecorView().findViewWithTag("discbox_dialog_panel");

        FrameLayout previewFrame = new FrameLayout(this);
        previewFrame.setBackground(discBoxDialogBackground(
                0xFF090D0B, 0xFF29312C));

        XboxGameCase3DView preview = new XboxGameCase3DView(this);
        preview3D = preview;
        if (currentGameCoverBitmap != null) {
            preview.setCover(currentGameCoverBitmap);
        }
        String previewGameName = lastGame;
        if (previewGameName == null || previewGameName.isEmpty()) {
            previewGameName = getSharedPreferences(
                    "discbox_game_state", MODE_PRIVATE)
                    .getString("game", "");
        }
        if (previewGameName != null && !previewGameName.isEmpty()) {
            preview.setGameInfo(previewGameName, null);
        }
        if (backCoverLoader != null
                && lastCoverTitleId != null
                && !lastCoverTitleId.isEmpty()) {
            backCoverLoader.load(lastCoverTitleId, bitmap -> {
                if (bitmap != null && preview3D == preview) {
                    preview.setBackCover(bitmap);
                }
            });
        }
        previewFrame.addView(preview, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout.LayoutParams previewParams =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        dpCommunity(340));
        previewParams.bottomMargin = dpCommunity(16);
        panel.addView(previewFrame, previewParams);

        TextView closeButton = discBoxDialogText(
                "FECHAR PRÉVIA", 13, 0xFF22C55E, true);
        closeButton.setGravity(android.view.Gravity.CENTER);
        closeButton.setPadding(
                0, dpCommunity(12), 0, dpCommunity(8));
        closeButton.setBackground(discBoxDialogBackground(
                0xFF173B23, 0xFF22C55E));
        closeButton.setClickable(true);
        closeButton.setFocusable(true);
        panel.addView(closeButton, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpCommunity(46)));

        closeButton.setOnClickListener(v -> {
            preview.shutdown();
            dialog.dismiss();
        });
        dialog.setOnDismissListener(d -> {
            preview.shutdown();
            previewFrame.removeView(preview);
            if (preview3D == preview) preview3D = null;
        });

        android.view.Window window = dialog.getWindow();
        if (window != null) {
            android.view.WindowManager.LayoutParams params =
                    window.getAttributes();
            params.height = android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            window.setAttributes(params);
        }
    }

    private void setupLanguageSelector() {
        TextView languageButton = findViewById(R.id.languageButton);
        if (languageButton == null) return;

        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_settings", MODE_PRIVATE);

        String currentLanguage = prefs.getString("language", "pt-BR");
        languageButton.setText(currentLanguage.equals("en") ? "EN  ▾" : "PT-BR  ▾");

        languageButton.setOnClickListener(v ->
                showDiscBoxLanguageDialog(prefs));
    }

    private android.graphics.drawable.GradientDrawable discBoxDialogBackground(
            int color, int strokeColor) {
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        bg.setColor(color);
        bg.setCornerRadius(dpCommunity(20));
        bg.setStroke(dpCommunity(1), strokeColor);
        return bg;
    }

    private TextView discBoxDialogText(
            String value, float size, int color, boolean bold) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setGravity(android.view.Gravity.CENTER_VERTICAL);
        if (bold) text.setTypeface(null, android.graphics.Typeface.BOLD);
        return text;
    }

    private android.app.Dialog createDiscBoxDialog(
            String title, String subtitle) {
        android.app.Dialog dialog = new android.app.Dialog(this);

        LinearLayout panel = new LinearLayout(this);
        panel.setTag("discbox_dialog_panel");
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(
                dpCommunity(22), dpCommunity(22),
                dpCommunity(22), dpCommunity(18));
        panel.setBackground(discBoxDialogBackground(
                0xFF171B19, 0xFF29312C));
        panel.setElevation(dpCommunity(12));

        TextView eyebrow = discBoxDialogText(
                "DISC BOX  •  PERSONALIZAÇÃO",
                11, 0xFF22C55E, true);
        panel.addView(eyebrow);

        TextView heading = discBoxDialogText(
                title, 22, 0xFFFFFFFF, true);
        LinearLayout.LayoutParams headingParams =
                new LinearLayout.LayoutParams(
                        -1, -2);
        headingParams.topMargin = dpCommunity(9);
        panel.addView(heading, headingParams);

        TextView description = discBoxDialogText(
                subtitle, 13, 0xFF9BA69F, false);
        description.setGravity(
                android.view.Gravity.TOP | android.view.Gravity.START);
        LinearLayout.LayoutParams descriptionParams =
                new LinearLayout.LayoutParams(-1, -2);
        descriptionParams.topMargin = dpCommunity(8);
        descriptionParams.bottomMargin = dpCommunity(18);
        panel.addView(description, descriptionParams);

        dialog.setContentView(panel);
        dialog.setCancelable(true);
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();

        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(
                    android.R.color.transparent);
            window.addFlags(
                    android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            android.view.WindowManager.LayoutParams params =
                    new android.view.WindowManager.LayoutParams();
            params.copyFrom(window.getAttributes());
            params.width = getResources().getDisplayMetrics().widthPixels
                    - dpCommunity(36);
            params.height =
                    android.view.WindowManager.LayoutParams.WRAP_CONTENT;
            params.dimAmount = 0.72f;
            window.setAttributes(params);
        }

        return dialog;
    }

    private void addDiscBoxDialogOption(
            LinearLayout panel,
            String title,
            String description,
            boolean selected,
            boolean primary,
            Runnable action) {
        LinearLayout option = new LinearLayout(this);
        option.setOrientation(LinearLayout.VERTICAL);
        option.setGravity(android.view.Gravity.CENTER_VERTICAL);
        option.setPadding(
                dpCommunity(15), dpCommunity(12),
                dpCommunity(15), dpCommunity(12));

        int backgroundColor = primary
                ? 0xFF173B23
                : selected ? 0xFF202F25 : 0xFF202622;
        int borderColor = primary || selected
                ? 0xFF22C55E : 0xFF29312C;

        option.setBackground(discBoxDialogBackground(
                backgroundColor, borderColor));
        option.setClickable(true);
        option.setFocusable(true);

        TextView name = discBoxDialogText(
                (selected ? "✓  " : "") + title,
                15, primary || selected
                        ? 0xFF22C55E : 0xFFFFFFFF, true);
        option.addView(name);

        TextView detail = discBoxDialogText(
                description, 12, 0xFF9BA69F, false);
        LinearLayout.LayoutParams detailParams =
                new LinearLayout.LayoutParams(-1, -2);
        detailParams.topMargin = dpCommunity(4);
        option.addView(detail, detailParams);

        LinearLayout.LayoutParams optionParams =
                new LinearLayout.LayoutParams(-1, -2);
        optionParams.bottomMargin = dpCommunity(9);
        panel.addView(option, optionParams);

        option.setOnClickListener(v -> action.run());
    }

    private void showDiscBoxLanguageDialog(
            android.content.SharedPreferences prefs) {
        String current = prefs.getString("language", "pt-BR");

        android.app.Dialog dialog = createDiscBoxDialog(
                getString(R.string.language),
                "Escolha o idioma da interface do Disc Box.");

        LinearLayout panel = (LinearLayout) dialog.getWindow()
                .getDecorView().findViewWithTag("discbox_dialog_panel");
        if (panel == null) return;

        addDiscBoxDialogOption(
                panel, "Português (Brasil)", "PT-BR",
                current.equals("pt-BR"), false, () -> {
                    dialog.dismiss();
                    prefs.edit().putString("language", "pt-BR").apply();
                    recreate();
                });

        addDiscBoxDialogOption(
                panel, "English", "EN",
                current.equals("en"), false, () -> {
                    dialog.dismiss();
                    prefs.edit().putString("language", "en").apply();
                    recreate();
                });
    }

    private void setupSettingsControls() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_settings", MODE_PRIVATE);

        // Identidade permanente do Disc Box.
        String discBoxId = DiscBoxBackupManager.getOrCreateId(this);

        TextView discBoxIdValue = findViewById(R.id.discBoxIdValue);
        TextView discBoxIdCopy = findViewById(R.id.discBoxIdCopy);

        if (discBoxIdValue != null) {
            discBoxIdValue.setText(discBoxId);
        }

        View discBoxBackupManageRow =
                findViewById(R.id.discBoxBackupManageRow);

        if (discBoxBackupManageRow != null) {
            discBoxBackupManageRow.setOnClickListener(
                    v -> showDiscBoxBackupManager()
            );
        }

        if (discBoxIdCopy != null) {
            discBoxIdCopy.setOnClickListener(v -> {
                android.content.ClipboardManager clipboard =
                        (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);

                if (clipboard != null) {
                    clipboard.setPrimaryClip(
                            android.content.ClipData.newPlainText(
                                    "Disc Box ID",
                                    discBoxId
                            )
                    );

                    Toast.makeText(
                            this,
                            "Disc Box ID copiado!",
                            Toast.LENGTH_SHORT
                    ).show();
                }
            });
        }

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

        View openConnectionsRow = findViewById(R.id.openConnectionsRow);
        if (openConnectionsRow != null) {
            openConnectionsRow.setOnClickListener(v -> showPage(PAGE_CONNECTIONS));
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

    // Índices das páginas. Conexões (5) não é uma aba inferior:
    // é acessada a partir de Configurações e do card inicial da Home.
    private static final int PAGE_HOME = 0;
    private static final int PAGE_ACHIEVEMENTS = 1;
    private static final int PAGE_STATS = 2;
    private static final int PAGE_DISCORD = 3;
    private static final int PAGE_SETTINGS = 4;
    private static final int PAGE_CONNECTIONS = 5;
    private static final int PAGE_GAME_DETAILS = 6;
    private int gameDetailsReturnPage = PAGE_STATS;
    private static final int PAGE_COMMUNITY = 7;
    private static final int PAGE_VIDEO_PLAYER = 8;
    private static final int PAGE_FILES = 9;

    private void setupNavigation() {
        findViewById(R.id.navHome).setOnClickListener(v -> showPage(PAGE_HOME));
        findViewById(R.id.navCommunity).setOnClickListener(v -> showPage(PAGE_COMMUNITY));
        findViewById(R.id.navStats).setOnClickListener(v -> showPage(PAGE_STATS));
        findViewById(R.id.navDiscord).setOnClickListener(v -> showPage(PAGE_DISCORD));
        findViewById(R.id.navSettings).setOnClickListener(v -> showPage(PAGE_SETTINGS));
        findViewById(R.id.navFiles).setOnClickListener(v -> showPage(PAGE_FILES));

        View homeStatsCard = findViewById(R.id.homeStatsCard);
        if (homeStatsCard != null) {
            homeStatsCard.setOnClickListener(v -> showPage(PAGE_STATS));
        }

        View homeConnectionsCard = findViewById(R.id.homeConnectionsCard);
        if (homeConnectionsCard != null) {
            homeConnectionsCard.setOnClickListener(v -> showPage(PAGE_CONNECTIONS));
        }

        showPage(PAGE_HOME);
    }

    private void showPage(int page) {
        if (currentPage == PAGE_VIDEO_PLAYER
                && page != PAGE_VIDEO_PLAYER
                && communityVideoWebView != null) {
            communityVideoWebView.evaluateJavascript(
                    "if(window.discBoxPlayer && window.discBoxPlayer.pauseVideo){" +
                    "window.discBoxPlayer.pauseVideo();}",
                    null
            );
        }

        currentPage = page;

        int[] pages = {
            R.id.pageHome,
            R.id.pageAchievements,
            R.id.pageStats,
            R.id.pageDiscord,
            R.id.pageSettings,
            R.id.pageConnections,
            R.id.pageGameDetails,
            R.id.pageCommunity,
            R.id.pageVideoPlayer,
            R.id.pageFiles
        };

        int[] navigation = {
            R.id.navHome,
            R.id.navCommunity,
            R.id.navStats,
            R.id.navDiscord,
            R.id.navSettings,
            R.id.navFiles
        };

        // Conexões destaca a aba Configurações, de onde é acessada.
        int selectedNavigation = page == PAGE_CONNECTIONS
                ? PAGE_SETTINGS
                : page == PAGE_GAME_DETAILS ? gameDetailsReturnPage
                : page == PAGE_FILES ? 5
                : (page == PAGE_COMMUNITY || page == PAGE_VIDEO_PLAYER) ? 1 : page;

        for (int i = 0; i < pages.length; i++) {
            findViewById(pages[i]).setVisibility(
                i == page ? View.VISIBLE : View.GONE
            );
        }

        for (int i = 0; i < navigation.length; i++) {
            TextView item = findViewById(navigation[i]);
            boolean selected = i == selectedNavigation;
            item.setSelected(selected);
            int tint = getColor(selected
                    ? R.color.xbox_green_light : R.color.nav_item_tint);
            item.setTextColor(tint);
            item.setCompoundDrawableTintList(ColorStateList.valueOf(tint));
        }

        if (page == PAGE_HOME || page == PAGE_STATS) {
            refreshStatsUi(true);
        }

        if (page == PAGE_COMMUNITY && communityUiInitialized) {
            loadCommunityFeed();
        }
    }


    private void setupCommunityFeed() {
        communityFeedContainer = findViewById(R.id.communityFeedContainer);
        communityCreatorsSection = findViewById(R.id.communityCreatorsSection);
        communityCreatorsContainer = findViewById(R.id.communityCreatorsContainer);
        communityFeaturedCard = findViewById(R.id.communityFeaturedCard);
        communityFeaturedImage = findViewById(R.id.communityFeaturedImage);
        communitySearchInput = findViewById(R.id.communitySearchInput);
        communityFeaturedCategory = findViewById(R.id.communityFeaturedCategory);
        communityFeaturedTitle = findViewById(R.id.communityFeaturedTitle);
        communityFeaturedDescription = findViewById(R.id.communityFeaturedDescription);
        communityFeaturedBadge = findViewById(R.id.communityFeaturedBadge);
        communityFeaturedNote = findViewById(R.id.communityFeaturedNote);
        communitySeeAll = findViewById(R.id.communitySeeAll);

        communityCategoryViews = new TextView[] {
                findViewById(R.id.communityCategoryNews),
                findViewById(R.id.communityCategoryModding),
                findViewById(R.id.communityCategoryPorts),
                findViewById(R.id.communityCategoryHomebrew),
                findViewById(R.id.communityCategoryTutorials)
        };

        final String[] categories = {
                "NEWS", "DESBLOQUEIO", "PORTS", "HOMEBREW", "TUTORIAIS"
        };

        for (int i = 0; i < communityCategoryViews.length; i++) {
            final String category = categories[i];
            communityCategoryViews[i].setOnClickListener(v -> {
                communitySelectedCategory = category;
                updateCommunityCategoryStyles();
                renderCommunityFeed();
            });
        }

        communitySearchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                communitySearchQuery = s == null
                        ? ""
                        : s.toString().trim().toLowerCase(Locale.ROOT);
                renderCommunityFeed();
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        findViewById(R.id.communityFilterButton).setOnClickListener(v -> {
            communityShowPrereleases = !communityShowPrereleases;
            Toast.makeText(
                    this,
                    communityShowPrereleases
                            ? R.string.community_prerelease_on
                            : R.string.community_prerelease_off,
                    Toast.LENGTH_SHORT
            ).show();
            renderCommunityFeed();
        });

        communitySeeAll.setOnClickListener(v -> {
            communitySelectedCategory = "NEWS";
            communitySearchInput.setText("");
            updateCommunityCategoryStyles();
            renderCommunityFeed();

            ScrollView scroll = findViewById(R.id.pageCommunity);
            scroll.post(() -> scroll.smoothScrollTo(
                    0,
                    communityFeedContainer.getTop()
            ));
        });

        communityArticles = combineCommunityArticles(
                YouTubeCommunityFeedManager.loadCached(this),
                CommunityFeedManager.loadCached(this)
        );
        communityUiInitialized = true;
        updateCommunityCategoryStyles();
        renderCommunityFeed();
    }

    private void loadCommunityFeed() {
        if (!communityUiInitialized || communityDestroyed) return;

        renderCommunityFeed();

        if (!communityRefreshInFlight.compareAndSet(false, true)) return;

        try {
            communityExecutor.execute(() -> {
                try {
                    List<CommunityFeedManager.Article> github =
                            CommunityFeedManager.loadCached(getApplicationContext());
                    List<CommunityFeedManager.Article> youtube =
                            YouTubeCommunityFeedManager.loadCached(getApplicationContext());

                    try {
                        List<CommunityFeedManager.Article> refreshedGithub =
                                CommunityFeedManager.refresh(getApplicationContext());
                        if (refreshedGithub != null) github = refreshedGithub;
                    } catch (Exception e) {
                        android.util.Log.e(
                                "DiscBoxCommunity",
                                "Falha ao atualizar GitHub; mantendo cache.",
                                e
                        );
                    }

                    try {
                        List<CommunityFeedManager.Article> refreshedYoutube =
                                YouTubeCommunityFeedManager.refresh(getApplicationContext());
                        if (refreshedYoutube != null) youtube = refreshedYoutube;
                    } catch (Exception e) {
                        android.util.Log.e(
                                "DiscBoxCommunity",
                                "Falha ao atualizar YouTube; mantendo cache.",
                                e
                        );
                    }

                    final List<CommunityFeedManager.Article> merged =
                            combineCommunityArticles(youtube, github);

                    handler.post(() -> {
                        if (communityDestroyed) return;

                        communityArticles = merged;

                        if (currentPage == PAGE_COMMUNITY) {
                            renderCommunityFeed();
                        }
                    });

                } catch (Exception e) {
                    android.util.Log.e(
                            "DiscBoxCommunity",
                            "Falha inesperada ao carregar o feed.",
                            e
                    );
                } finally {
                    communityRefreshInFlight.set(false);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            communityRefreshInFlight.set(false);
            android.util.Log.w("DiscBoxCommunity", "Atualização cancelada.");
        }
    }

    private List<CommunityFeedManager.Article> combineCommunityArticles(
            List<CommunityFeedManager.Article> youtube,
            List<CommunityFeedManager.Article> github
    ) {
        List<CommunityFeedManager.Article> merged = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();

        // Os vídeos dos criadores prioritários aparecem primeiro.
        if (youtube != null) {
            for (CommunityFeedManager.Article article : youtube) {
                if (article == null) continue;
                String key = article.id == null ? "" : article.id;
                if (!key.isEmpty() && seen.add(key)) merged.add(article);
            }
        }

        if (github != null) {
            for (CommunityFeedManager.Article article : github) {
                if (article == null) continue;
                String key = article.id == null ? "" : article.id;
                if (!key.isEmpty() && seen.add(key)) merged.add(article);
            }
        }

        return merged;
    }

    private void renderCommunityCreators(
            List<CommunityFeedManager.Article> filtered
    ) {
        if (communityCreatorsSection == null
                || communityCreatorsContainer == null) return;

        communityCreatorsContainer.removeAllViews();

        java.util.LinkedHashMap<String, List<CommunityFeedManager.Article>> channels =
                new java.util.LinkedHashMap<>();

        for (CommunityFeedManager.Article article : filtered) {
            if (article == null
                    || !"YOUTUBE".equals(article.sourceType)
                    || article.channelName == null) {
                continue;
            }

            String channel = article.channelName.trim();

            if (channel.isEmpty()
                    || "YouTube".equalsIgnoreCase(channel)) {
                continue;
            }

            List<CommunityFeedManager.Article> videos =
                    channels.get(channel);

            if (videos == null) {
                videos = new java.util.ArrayList<>();
                channels.put(channel, videos);
            }

            if (videos.size() < 2) {
                videos.add(article);
            }
        }

        int total = 0;

        for (List<CommunityFeedManager.Article> videos : channels.values()) {
            for (CommunityFeedManager.Article article : videos) {
                communityCreatorsContainer.addView(
                        createCommunityArticleCard(article)
                );
                total++;
            }
        }

        communityCreatorsSection.setVisibility(
                total > 0 ? View.VISIBLE : View.GONE
        );
    }

    private void updateCommunityCategoryStyles() {
        if (communityCategoryViews == null) return;

        for (int i = 0; i < communityCategoryViews.length; i++) {
            boolean selected = i == 0
                    ? "NEWS".equals(communitySelectedCategory)
                    : new String[] {
                            "DESBLOQUEIO", "PORTS", "HOMEBREW", "TUTORIAIS"
                    }[i - 1].equals(communitySelectedCategory);

            TextView view = communityCategoryViews[i];
            String[] labels = {
                    "📰 NOTÍCIAS", "🔓 DESBLOQUEIO", "🎮 PORTS",
                    "🏠 HOMEBREW", "🎓 TUTORIAIS"
            };
            if (i < labels.length) view.setText(labels[i]);
            view.setTextColor(getColor(
                    selected
                            ? R.color.text_primary
                            : R.color.text_secondary
            ));
            view.setTypeface(null, selected
                    ? android.graphics.Typeface.BOLD
                    : android.graphics.Typeface.NORMAL);
            view.setBackgroundResource(
                    selected ? R.drawable.bg_chip_selected
                            : R.drawable.bg_chip_unselected
            );
        }
    }

    private void renderCommunityFeed() {
        if (!communityUiInitialized || communityFeedContainer == null) return;

        List<CommunityFeedManager.Article> filtered = new ArrayList<>();

        for (CommunityFeedManager.Article article : communityArticles) {
            if (article == null) continue;

            if (!communityShowPrereleases && article.prerelease) continue;

            if (!"NEWS".equals(communitySelectedCategory)
                    && !communitySelectedCategory.equals(article.category)) {
                continue;
            }

            if (!communitySearchQuery.isEmpty()) {
                String searchable = (
                        article.project + " "
                        + article.title + " "
                        + article.version + " "
                        + article.description + " "
                        + article.repository
                ).toLowerCase(Locale.ROOT);

                if (!searchable.contains(communitySearchQuery)) continue;
            }

            filtered.add(article);
        }

        communityFeedContainer.removeAllViews();
        renderCommunityCreators(communityArticles);

        if (filtered.isEmpty()) {
            communityFeaturedCard.setVisibility(View.GONE);

            TextView empty = new TextView(this);
            empty.setText(R.string.community_empty);
            empty.setTextColor(getColor(R.color.text_secondary));
            empty.setTextSize(13);
            empty.setGravity(android.view.Gravity.CENTER);
            empty.setPadding(20, 28, 20, 28);
            communityFeedContainer.addView(
                    empty,
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                    )
            );
            return;
        }

        communityFeaturedCard.setVisibility(View.VISIBLE);
        CommunityFeedManager.Article featured = filtered.get(0);

        communityFeaturedCategory.setText(
                getCommunityCategoryLabel(featured.category)
        );
        communityFeaturedTitle.setText(featured.title);
        communityFeaturedDescription.setText(
                cleanCommunityDescription(featured.description)
        );
        boolean featuredYoutube = "YOUTUBE".equals(featured.sourceType);

        communityFeaturedBadge.setText(
                featuredYoutube
                        ? "VÍDEO DO YOUTUBE"
                        : featured.prerelease
                                ? "PRÉ-LANÇAMENTO"
                                : getString(R.string.community_official_release)
        );

        communityFeaturedNote.setText(
                featuredYoutube
                        ? featured.channelName + " • YouTube"
                        : getString(
                                R.string.community_featured_note_format,
                                featured.version,
                                formatCommunityDate(featured.publishedAt)
                        )
        );
        loadCommunityImage(
                communityFeaturedImage,
                featured.imageUrl,
                "featured:" + featured.id
        );

        communityFeaturedCard.setOnClickListener(v -> {
            if ("YOUTUBE".equals(featured.sourceType)) {
                openCommunityVideo(featured);
            } else {
                openCommunityArticle(featured.url);
            }
        });

        for (CommunityFeedManager.Article article : filtered) {
            communityFeedContainer.addView(createCommunityArticleCard(article));
        }
    }

    private View createCommunityArticleCard(
            CommunityFeedManager.Article article
    ) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_stats_game_card);
        card.setClickable(true);
        card.setFocusable(true);
        card.setClipToOutline(true);

        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        cardParams.bottomMargin = dpCommunity(14);
        card.setLayoutParams(cardParams);

        FrameLayout artwork = new FrameLayout(this);
        artwork.setBackgroundResource(R.drawable.bg_community_hero);
        LinearLayout.LayoutParams artworkParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dpCommunity(178)
        );
        artwork.setLayoutParams(artworkParams);

        ImageView thumbnail = new ImageView(this);
        thumbnail.setImageResource(R.drawable.ic_xbox360_header);
        thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.addView(thumbnail, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        loadCommunityImage(
                thumbnail,
                article.imageUrl,
                "article:" + article.id
        );

        TextView badge = new TextView(this);
        badge.setText("YOUTUBE".equals(article.sourceType)
                ? "▶ VÍDEO"
                : getCommunityCategoryLabel(article.category));
        badge.setTextColor(getColor(R.color.text_primary));
        badge.setTextSize(10);
        badge.setTypeface(null, android.graphics.Typeface.BOLD);
        badge.setPadding(dpCommunity(10), dpCommunity(5),
                dpCommunity(10), dpCommunity(5));
        badge.setBackgroundResource(R.drawable.bg_timer_pill);
        FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        badgeParams.leftMargin = dpCommunity(12);
        badgeParams.topMargin = dpCommunity(12);
        artwork.addView(badge, badgeParams);
        card.addView(artwork);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dpCommunity(14), dpCommunity(12),
                dpCommunity(14), dpCommunity(14));
        card.addView(content);

        TextView title = new TextView(this);
        title.setText(article.title);
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(16);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        content.addView(title);

        TextView metadata = new TextView(this);
        String source = "YOUTUBE".equals(article.sourceType)
                ? article.channelName + " • YouTube"
                : article.project + " • " + article.version;
        metadata.setText(source + "  •  "
                + relativeCommunityTime(article.publishedAt));
        metadata.setTextColor(getColor(R.color.text_secondary));
        metadata.setTextSize(11);
        LinearLayout.LayoutParams metadataParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        metadataParams.topMargin = dpCommunity(7);
        content.addView(metadata, metadataParams);

        card.setOnClickListener(v -> {
            if ("YOUTUBE".equals(article.sourceType)) {
                openCommunityVideo(article);
            } else {
                openCommunityArticle(article.url);
            }
        });
        return card;
    }

    private String relativeCommunityTime(String publishedAt) {
        long published = parseCommunityDate(publishedAt);
        if (published <= 0) return formatCommunityDate(publishedAt);
        long diff = System.currentTimeMillis() - published;
        long minutes = diff / 60000L;
        if (minutes < 1) return "agora";
        if (minutes < 60) return "há " + minutes + " min";
        long hours = minutes / 60;
        if (hours < 24) return "há " + hours + "h";
        long days = hours / 24;
        if (days < 30) return "há " + days + (days == 1 ? " dia" : " dias");
        return formatCommunityDate(publishedAt);
    }

    private void loadCommunityImage(
            ImageView imageView,
            String imageUrl,
            String cacheKey
    ) {
        if (imageView == null) return;

        imageView.setTag(cacheKey);
        if (imageUrl == null || imageUrl.trim().isEmpty() || communityDestroyed) return;

        communityImageExecutor.execute(() -> {
            HttpURLConnection connection = null;
            Bitmap bitmap = null;
            File cacheDirectory = new File(getCacheDir(), "community_images");
            File cachedImage = new File(
                    cacheDirectory,
                    Integer.toHexString(cacheKey.hashCode()) + ".jpg"
            );

            try {
                if (cachedImage.isFile() && cachedImage.length() > 0) {
                    bitmap = BitmapFactory.decodeFile(cachedImage.getAbsolutePath());
                }

                if (bitmap == null) {
                    URL url = new URL(imageUrl);
                    connection = (HttpURLConnection) url.openConnection();
                    connection.setRequestMethod("GET");
                    connection.setConnectTimeout(10000);
                    connection.setReadTimeout(15000);
                    connection.setInstanceFollowRedirects(true);
                    connection.setRequestProperty("User-Agent", "DISC-BOX-Android");

                    if (connection.getResponseCode() == HttpURLConnection.HTTP_OK) {
                        try (InputStream input = connection.getInputStream()) {
                            bitmap = BitmapFactory.decodeStream(input);
                        }

                        if (bitmap != null) {
                            if (!cacheDirectory.exists()) cacheDirectory.mkdirs();
                            try (FileOutputStream output = new FileOutputStream(cachedImage)) {
                                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output);
                                output.flush();
                            }
                        }
                    }
                }
            } catch (Exception e) {
                android.util.Log.w("DiscBoxCommunity", "Falha ao carregar miniatura", e);
            } finally {
                if (connection != null) connection.disconnect();
            }

            Bitmap result = bitmap;
            if (result != null && !communityDestroyed) {
                runOnUiThread(() -> {
                    Object currentTag = imageView.getTag();
                    if (!communityDestroyed && cacheKey.equals(currentTag)) {
                        imageView.setImageBitmap(result);
                    }
                });
            }
        });
    }

    private String getCommunityCategoryLabel(String category) {
        if ("DESBLOQUEIO".equals(category)) {
            return getString(R.string.community_modding);
        }
        if ("PORTS".equals(category)) {
            return getString(R.string.community_ports);
        }
        if ("HOMEBREW".equals(category)) {
            return getString(R.string.community_homebrew);
        }
        if ("TUTORIAIS".equals(category)) {
            return getString(R.string.community_tutorials);
        }
        return getString(R.string.community_news);
    }

    private String cleanCommunityDescription(String description) {
        if (description == null || description.trim().isEmpty()) {
            return getString(R.string.community_empty_description);
        }

        String clean = description
                .replaceAll("(?m)^#{1,6}\\s*", "")
                .replaceAll("\\[([^]]+)\\]\\((https?://[^)]+)\\)", "$1")
                .replaceAll("(?m)^\\s*[-*+]\\s+", "• ")
                .trim();

        if (clean.length() > 650) {
            clean = clean.substring(0, 647) + "...";
        }
        return clean;
    }

    private String formatCommunityDate(String value) {
        if (value == null || value.length() < 10) {
            return getString(R.string.community_date_unknown);
        }
        return value.substring(0, 10);
    }

    private int dpCommunity(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setupCommunityVideoPlayer() {
        communityVideoWebView = findViewById(R.id.communityVideoWebView);
        videoPlayerBack = findViewById(R.id.videoPlayerBack);
        videoPlayerTitle = findViewById(R.id.videoPlayerTitle);
        videoPlayerChannel = findViewById(R.id.videoPlayerChannel);
        videoPlayerOpenYoutube = findViewById(R.id.videoPlayerOpenYoutube);

        if (communityVideoWebView == null) {
            android.util.Log.e("DiscBoxVideo", "WebView não encontrado.");
            return;
        }

        WebSettings settings = communityVideoWebView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);

        android.webkit.CookieManager cookieManager =
                android.webkit.CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        cookieManager.setAcceptThirdPartyCookies(
                communityVideoWebView,
                true
        );

        settings.setMediaPlaybackRequiresUserGesture(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        communityVideoWebView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url,
                                      android.graphics.Bitmap favicon) {
                android.util.Log.i("DiscBoxVideo", "PAGE_STARTED: " + url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                android.util.Log.i("DiscBoxVideo", "PAGE_FINISHED: " + url);
            }

            @Override
            public void onReceivedError(
                    WebView view,
                    android.webkit.WebResourceRequest request,
                    android.webkit.WebResourceError error
            ) {
                android.util.Log.e(
                        "DiscBoxVideo",
                        "WEB_ERROR: code=" + error.getErrorCode()
                                + " description=" + error.getDescription()
                                + " url=" + request.getUrl()
                );
            }

            @Override
            public void onReceivedHttpError(
                    WebView view,
                    android.webkit.WebResourceRequest request,
                    android.webkit.WebResourceResponse response
            ) {
                android.util.Log.e(
                        "DiscBoxVideo",
                        "HTTP_ERROR: status=" + response.getStatusCode()
                                + " reason=" + response.getReasonPhrase()
                                + " url=" + request.getUrl()
                );
            }
        });

        communityVideoWebView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(
                    android.webkit.ConsoleMessage consoleMessage
            ) {
                android.util.Log.i(
                        "DiscBoxVideo",
                        "JS_CONSOLE: " + consoleMessage.message()
                                + " source=" + consoleMessage.sourceId()
                                + " line=" + consoleMessage.lineNumber()
                );
                return true;
            }

            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                android.util.Log.d(
                        "DiscBoxVideo",
                        "PAGE_PROGRESS: " + newProgress
                );
            }
        });

        if (videoPlayerBack != null) {
            videoPlayerBack.setOnClickListener(v -> {
                stopCommunityVideo();
                showPage(PAGE_COMMUNITY);
            });
        }

        if (videoPlayerOpenYoutube != null) {
            videoPlayerOpenYoutube.setOnClickListener(v -> {
                if (!activeCommunityVideoUrl.isEmpty()) {
                    openCommunityArticle(activeCommunityVideoUrl);
                }
            });
        }
    }

    private void openCommunityVideo(CommunityFeedManager.Article article) {
        if (article == null || !"YOUTUBE".equals(article.sourceType)) {
            return;
        }

        String videoId = article.videoId == null ? "" : article.videoId.trim();

        if (!videoId.matches("[A-Za-z0-9_-]{11}")) {
            Toast.makeText(this, "ID de vídeo inválido.", Toast.LENGTH_SHORT).show();
            android.util.Log.w("DiscBoxVideo", "ID de vídeo rejeitado.");
            return;
        }

        if (communityVideoWebView == null) {
            Toast.makeText(this, "Reprodutor indisponível.", Toast.LENGTH_SHORT).show();
            return;
        }

        activeCommunityVideoUrl = "https://www.youtube.com/watch?v=" + videoId;

        if (videoPlayerTitle != null) {
            videoPlayerTitle.setText(article.title == null ? "" : article.title);
        }

        if (videoPlayerChannel != null) {
            String channel = article.channelName == null
                    ? "YouTube"
                    : article.channelName;
            videoPlayerChannel.setText(channel + " • YOUTUBE");
        }

        String html =
                "<!DOCTYPE html>" +
                "<html><head>" +
                "<meta name=\"referrer\" content=\"strict-origin-when-cross-origin\">" +
                "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">" +
                "<style>" +
                "html,body{margin:0;padding:0;width:100%;height:100%;background:#000;overflow:hidden;}" +
                "#player{width:100%;height:100%;}" +
                "</style>" +
                "<script>" +
                "var discBoxPlayer;" +
                "function onYouTubeIframeAPIReady(){" +
                "discBoxPlayer=new YT.Player('player',{" +
                "videoId:'" + videoId + "'," +
                "playerVars:{autoplay:0,playsinline:1,rel:0,enablejsapi:1," +
                "origin:'https://com.takeda.xbox360presence'}," +
                "events:{onReady:function(event){console.log('DISC BOX YouTube player ready');}}" +
                "});" +
                "}" +
                "</script>" +
                "<script src=\"https://www.youtube.com/iframe_api\"></script>" +
                "</head><body>" +
                "<div id=\"player\"></div>" +
                "</body></html>";

        showPage(PAGE_VIDEO_PLAYER);

        communityVideoWebView.loadDataWithBaseURL(
                "https://com.takeda.xbox360presence/",
                html,
                "text/html",
                "UTF-8",
                null
        );

        android.util.Log.i("DiscBoxVideo", "Player oficial inicializado: " + videoId);
    }

    private void stopCommunityVideo() {
        if (communityVideoWebView != null) {
            communityVideoWebView.stopLoading();
            communityVideoWebView.loadUrl("about:blank");
        }
        activeCommunityVideoUrl = "";
    }

    @Override
    protected void onPause() {
        if (communityVideoWebView != null) {
            communityVideoWebView.evaluateJavascript(
                    "if(window.discBoxPlayer && window.discBoxPlayer.pauseVideo){" +
                    "window.discBoxPlayer.pauseVideo();}",
                    null
            );
            communityVideoWebView.onPause();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (communityVideoWebView != null && currentPage == PAGE_VIDEO_PLAYER) {
            communityVideoWebView.onResume();
        }
    }

    private void openCommunityArticle(String address) {
        try {
            if (address == null || address.trim().isEmpty()) {
                throw new IllegalArgumentException("Link vazio.");
            }

            android.net.Uri uri = android.net.Uri.parse(address);
            String host = uri.getHost() == null
                    ? ""
                    : uri.getHost().toLowerCase(Locale.ROOT);

            boolean allowedHost =
                    "github.com".equals(host)
                    || "youtube.com".equals(host)
                    || "www.youtube.com".equals(host)
                    || "m.youtube.com".equals(host)
                    || "youtu.be".equals(host);

            if (!"https".equalsIgnoreCase(uri.getScheme()) || !allowedHost) {
                throw new IllegalArgumentException("Link externo não permitido.");
            }

            Intent intent = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);

        } catch (Exception e) {
            Toast.makeText(
                    this,
                    R.string.community_open_link_error,
                    Toast.LENGTH_SHORT
            ).show();
            android.util.Log.w("DiscBoxCommunity", "Link não aberto.", e);
        }
    }

    private void openGameDetails(PlayStatsStore.GameStat game) {
        if (game == null) return;
        gameDetailsReturnPage = currentPage == PAGE_HOME
                ? PAGE_HOME : PAGE_STATS;

        TextView title = findViewById(R.id.gameDetailsTitle);
        TextView playtime = findViewById(R.id.gameDetailsPlaytime);
        TextView sessions = findViewById(R.id.gameDetailsSessions);
        TextView streak = findViewById(R.id.gameDetailsStreak);
        XboxGameCaseView gameCase = findViewById(R.id.gameDetailsCover3d);
        ImageView detailsBackground =
                findViewById(R.id.gameDetailsBackground);

        if (detailsBackground != null) {
            detailsBackground.setImageDrawable(null);
            detailsBackground.setTag(game.titleId);
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                detailsBackground.setRenderEffect(null);
            }
        }

        GameDetailsDatabase.GameInfo info =
                gameDetailsDatabase != null
                        ? gameDetailsDatabase.getGame(game.titleId)
                        : null;

        String displayName = info != null && !info.title.isEmpty()
                ? info.title
                : game.name;

        title.setText(displayName);
        TextView lastPlayedView =
                findViewById(R.id.gameDetailsLastPlayed);
        if (lastPlayedView != null) {
            String dateLabel;
            if (game.lastPlayed <= 0L) {
                dateLabel = "—";
            } else {
                Calendar played = Calendar.getInstance();
                played.setTimeInMillis(game.lastPlayed);

                Calendar today = Calendar.getInstance();
                Calendar yesterday = (Calendar) today.clone();
                yesterday.add(Calendar.DAY_OF_YEAR, -1);

                if (played.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                        && played.get(Calendar.DAY_OF_YEAR)
                        == today.get(Calendar.DAY_OF_YEAR)) {
                    dateLabel = getString(R.string.home_recent_today);
                } else if (played.get(Calendar.YEAR)
                        == yesterday.get(Calendar.YEAR)
                        && played.get(Calendar.DAY_OF_YEAR)
                        == yesterday.get(Calendar.DAY_OF_YEAR)) {
                    dateLabel = getString(R.string.home_recent_yesterday);
                } else {
                    dateLabel = new SimpleDateFormat(
                            "d MMM yyyy", Locale.getDefault()
                    ).format(played.getTime());
                }
            }

            lastPlayedView.setText(
                    getString(R.string.home_recent_date, dateLabel));
        }

        playtime.setText(formatPlayDuration(game.millis));
        sessions.setText(getResources().getQuantityString(
                R.plurals.stats_sessions_count,
                (int) Math.min(Integer.MAX_VALUE, game.sessions),
                game.sessions
        ));

        if (game.streak > 0) {
            streak.setText(getString(R.string.stats_game_streak, game.streak));
            streak.setVisibility(View.VISIBLE);
        } else {
            streak.setVisibility(View.GONE);
        }

        TextView synopsis = findViewById(R.id.gameDetailsSynopsis);
        TextView genres = findViewById(R.id.gameDetailsGenres);
        TextView developer = findViewById(R.id.gameDetailsDeveloper);
        TextView publisher = findViewById(R.id.gameDetailsPublisher);
        TextView release = findViewById(R.id.gameDetailsRelease);

        if (info != null) {
            synopsis.setText("Carregando sinopse do jogo...");

            String genreText = info.genres.isEmpty()
                    ? "Não informado"
                    : info.genres;

            if (!info.rating.isEmpty()) {
                genreText += " • Avaliação: " + info.rating + "/5";
            }

            genres.setText(genreText);

            developer.setText(
                    "Desenvolvedora: "
                    + (info.developer.isEmpty() ? "Não informado" : info.developer)
            );

            publisher.setText(
                    "Distribuidora: "
                    + (info.publisher.isEmpty() ? "Não informado" : info.publisher)
            );

            release.setText(
                    "Lançamento: "
                    + (info.releaseDate.isEmpty() ? "Não informado" : info.releaseDate)
            );
        } else {
            synopsis.setText("Informações deste jogo ainda não cadastradas.");
            genres.setText("Não informado");
            developer.setText("Desenvolvedora: Não informado");
            publisher.setText("Distribuidora: Não informado");
            release.setText("Lançamento: Não informado");
        }

        String backMeta = "TITLE ID: " + game.titleId
                + "\\n\\nGÊNEROS: "
                + (info != null && !info.genres.isEmpty()
                    ? info.genres : "Não informado")
                + "\\n\\nDESENVOLVEDORA: "
                + (info != null && !info.developer.isEmpty()
                    ? info.developer : "Não informado")
                + "\\n\\nDISTRIBUIDORA: "
                + (info != null && !info.publisher.isEmpty()
                    ? info.publisher : "Não informado");

        gameCase.resetCase();
        gameCase.setAlpha(1f);
        gameCase.setBox3D(null);
        gameCase.setAlpha(0f);
        gameCase.setScaleX(0.92f);
        gameCase.setScaleY(0.92f);
        gameCase.animate().alpha(1f).scaleX(1f).scaleY(1f)
                .setDuration(320).start();
        gameCase.setGameInfo(displayName, backMeta);
        gameCase.setCover(null);
        gameCase.setBackCover(null);
        loadStatsGameCover(gameCase, game.titleId);
        loadStatsGameBackCover(gameCase, game.titleId);
        loadStatsGameCover(detailsBackground, game.titleId);

        findViewById(R.id.gameDetailsBack)
                .setOnClickListener(v -> showPage(gameDetailsReturnPage));

        View statsButton = findViewById(R.id.gameDetailsStatsButton);
        if (statsButton != null) {
            statsButton.setOnClickListener(v -> showPage(PAGE_STATS));
        }

        showPage(PAGE_GAME_DETAILS);
        loadGameSynopsis(game.titleId, synopsis);
    }

    private void loadGameSynopsis(String titleId, TextView synopsisView) {
        if (titleId == null || titleId.trim().isEmpty()) {
            synopsisView.setText("Sinopse indisponível para este jogo.");
            return;
        }

        String requestedId = titleId.trim()
                .replace("0x", "")
                .replace("0X", "")
                .toUpperCase(Locale.ROOT);

        activeSynopsisTitleId = requestedId;

        detailsExecutor.execute(() -> {
            try {
                android.content.SharedPreferences languagePrefs =
                        getSharedPreferences("discbox_settings", MODE_PRIVATE);

                String selectedLanguage =
                        languagePrefs.getString("language", "pt-BR");

                String result = GameSynopsisLoader.load(
                        getApplicationContext(),
                        requestedId,
                        selectedLanguage
                );

                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!requestedId.equals(activeSynopsisTitleId)) return;

                    synopsisView.setText(result);
                });

            } catch (Exception e) {
                android.util.Log.e(
                        "DiscBoxSynopsis",
                        "Falha ao carregar sinopse de " + requestedId,
                        e
                );

                handler.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!requestedId.equals(activeSynopsisTitleId)) return;

                    synopsisView.setText(
                            "Não foi possível carregar a sinopse. "
                            + "Verifique sua conexão e abra os detalhes novamente."
                    );
                });
            }
        });
    }

    @Override
    public void onBackPressed() {
        if (currentPage == PAGE_FILES && filesLocalMode
                && !localHistory.isEmpty()) {
            loadLocalDirectory(localHistory.pop(), false);
            return;
        }
        if (currentPage == PAGE_VIDEO_PLAYER) {
            stopCommunityVideo();
            showPage(PAGE_COMMUNITY);
            return;
        }
        if (currentPage == PAGE_GAME_DETAILS) {
            showPage(gameDetailsReturnPage);
            return;
        }
        super.onBackPressed();
    }

    private String formatPlayDuration(long millis) {
        long totalMinutes = millis / 60000L;
        if (totalMinutes < 1L) {
            return getString(R.string.duration_less_than_minute);
        }
        long hours = totalMinutes / 60L;
        long minutes = totalMinutes % 60L;
        if (hours > 0L) {
            return getString(R.string.duration_hours_minutes, hours, minutes);
        }
        return getString(R.string.duration_minutes, minutes);
    }

    /**
     * Atualiza o resumo da Home e a aba Estatísticas com os dados locais
     * reais do PlayStatsStore (começando do zero; nada é estimado).
     * Com full=false, só os valores de resumo são atualizados.
     */
    private void setupStatsRankingFilters() {
        statsPeriodWeek = findViewById(R.id.statsPeriodWeek);
        statsPeriodMonth = findViewById(R.id.statsPeriodMonth);
        statsPeriodTotal = findViewById(R.id.statsPeriodTotal);

        if (statsPeriodWeek == null || statsPeriodMonth == null
                || statsPeriodTotal == null) return;

        statsPeriodWeek.setOnClickListener(v -> selectStatsRankingPeriod(0));
        statsPeriodMonth.setOnClickListener(v -> selectStatsRankingPeriod(1));
        statsPeriodTotal.setOnClickListener(v -> selectStatsRankingPeriod(2));

        updateStatsRankingFilterUi();
    }

    private void selectStatsRankingPeriod(int period) {
        statsRankingPeriod = period;
        updateStatsRankingFilterUi();
        buildStatsGamesList(getStatsRankingGames());
    }

    private void updateStatsRankingFilterUi() {
        TextView[] filters = {
                statsPeriodWeek, statsPeriodMonth, statsPeriodTotal
        };

        for (int i = 0; i < filters.length; i++) {
            TextView filter = filters[i];
            if (filter == null) continue;

            boolean selected = i == statsRankingPeriod;

            android.graphics.drawable.GradientDrawable background =
                    new android.graphics.drawable.GradientDrawable();
            background.setShape(
                    android.graphics.drawable.GradientDrawable.RECTANGLE);
            background.setCornerRadius(
                    8 * getResources().getDisplayMetrics().density);
            background.setColor(selected ? 0xFF263B2B : 0x00171D19);

            filter.setBackground(background);
            filter.setTextColor(selected
                    ? 0xFF22C55E : 0xFF9BA69F);
        }
    }

    private List<PlayStatsStore.GameStat> getStatsRankingGames() {
        if (statsRankingPeriod == 2) {
            return PlayStatsStore.gamesByTime(this);
        }

        java.util.Calendar start = java.util.Calendar.getInstance();
        start.set(java.util.Calendar.HOUR_OF_DAY, 0);
        start.set(java.util.Calendar.MINUTE, 0);
        start.set(java.util.Calendar.SECOND, 0);
        start.set(java.util.Calendar.MILLISECOND, 0);

        if (statsRankingPeriod == 0) {
            int day = start.get(java.util.Calendar.DAY_OF_WEEK);
            int daysSinceMonday = (day + 5) % 7;
            start.add(java.util.Calendar.DAY_OF_MONTH, -daysSinceMonday);
        } else {
            start.set(java.util.Calendar.DAY_OF_MONTH, 1);
        }

        return PlayStatsStore.gamesByPeriod(
                this, start.getTimeInMillis());
    }

    private void refreshStatsUi(boolean full) {
        try {
            refreshGamerscoreCard();

            int streak = PlayStatsStore.currentStreak(this);
            long totalMillis = PlayStatsStore.totalMillis(this);
            List<PlayStatsStore.GameStat> games =
                    PlayStatsStore.gamesByTime(this);

            buildHomeWeeklySummary();

            TextView homeStreak = findViewById(R.id.homeStreakValue);
            if (homeStreak != null) homeStreak.setText(String.valueOf(streak));

            TextView dots = findViewById(R.id.homeStreakDots);
            if (dots != null) {
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < 7; i++) {
                    if (i > 0) sb.append(" ");
                    sb.append(i < Math.min(streak, 7) ? "●" : "○");
                }
                dots.setText(sb.toString());
            }

            long weekMillis = PlayStatsStore.weeklyMillis(this);
            TextView goalText = findViewById(R.id.homeWeekGoalText);
            if (goalText != null) {
                goalText.setText("Meta da semana: "
                        + formatPlayDuration(weekMillis) + " de 5h");
            }
            View goalBar = findViewById(R.id.homeWeekGoalBar);
            if (goalBar != null) {
                goalBar.post(() -> {
                    View parent = (View) goalBar.getParent();
                    float frac = Math.min(1f, weekMillis / (5f * 3600000f));
                    android.view.ViewGroup.LayoutParams lp = goalBar.getLayoutParams();
                    lp.width = Math.max(12, (int) (parent.getWidth() * frac));
                    goalBar.setLayoutParams(lp);
                });
            }

            TextView homeHours = findViewById(R.id.homeHoursValue);
            if (homeHours != null) homeHours.setText(formatPlayDuration(totalMillis));

            TextView homeGames = findViewById(R.id.homeGamesValue);
            if (homeGames != null) homeGames.setText(String.valueOf(games.size()));

            TextView pill = findViewById(R.id.homeGamerscorePill);
            if (pill != null) {
                int score = getSharedPreferences("discbox_community",
                        MODE_PRIVATE).getInt("last_gamerscore", -1);
                pill.setText(score >= 0
                        ? "G " + java.text.NumberFormat
                                .getIntegerInstance().format(score) + "G"
                        : "— G");
            }

            StreakFlameView flame = findViewById(R.id.statsStreakFlame);
            if (flame != null) flame.setStreakDays(streak);
            TextView streakValue = findViewById(R.id.statsStreakValue);
            if (streakValue != null) {
                streakValue.setText(getString(R.string.stats_streak_days, streak));
            }

            TextView streakDesc = findViewById(R.id.statsStreakDesc);
            if (streakDesc != null) {
                streakDesc.setText(streak > 0
                        ? R.string.stats_streak_keep
                        : R.string.stats_streak_none);
            }

            TextView totalTime = findViewById(R.id.statsTotalTimeValue);
            if (totalTime != null) totalTime.setText(formatPlayDuration(totalMillis));

            TextView gamesCount = findViewById(R.id.statsGamesCountValue);
            if (gamesCount != null) gamesCount.setText(String.valueOf(games.size()));

            StringBuilder signatureBuilder = new StringBuilder();
            for (PlayStatsStore.GameStat game : games) {
                signatureBuilder
                        .append(game.titleId).append('|')
                        .append(game.sessions).append('|')
                        .append(game.lastPlayed).append('|')
                        .append(game.millis).append(';');
            }

            String statsListSignature = signatureBuilder.toString();

            if (!full && statsListSignature.equals(lastStatsListSignature)) {
                return;
            }

            lastStatsListSignature = statsListSignature;

            List<PlayStatsStore.GameStat> recentGames =
                    new java.util.ArrayList<>(games);

            recentGames.removeIf(g -> {
                String name = g.name == null ? "" : g.name.toLowerCase();
                try {
                    GameDetailsDatabase.GameInfo info =
                            gameDetailsDatabase.getGame(g.titleId);
                    if (info != null && info.title != null) {
                        name += " " + info.title.toLowerCase();
                    }
                } catch (Exception ignored) {}
                String id = g.titleId == null ? "" : g.titleId.toUpperCase();
                return name.contains("unknown") || name.contains("aurora")
                        || name.contains("dashboard")
                        || name.contains("xbox live")
                        || name.contains("dashlaunch")
                        || id.startsWith("F5D1") || id.equals("FFFE07D1");
            });
            java.util.Collections.sort(recentGames,
                    (a, b) -> Long.compare(b.lastPlayed, a.lastPlayed));

            buildHomeRecentGames(recentGames);
            buildStatsWeekRow();
            buildStatsGamesList(getStatsRankingGames());
        } catch (Exception e) {
            Diagnostics.log("stats_ui_refresh_failed");
        }
    }

    private void buildHomeWeeklySummary() {
        TextView total = findViewById(R.id.homeWeeklyHoursValue);
        LinearLayout row = findViewById(R.id.homeWeekDaysRow);

        if (total == null || row == null) return;

        long weeklyMillis = PlayStatsStore.weeklyMillis(this);
        total.setText(formatPlayDuration(weeklyMillis));

        Calendar cursor = Calendar.getInstance();
        int daysSinceMonday =
                (cursor.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        cursor.add(Calendar.DAY_OF_YEAR, -daysSinceMonday);

        long[] dailyMillis = new long[7];
        long maxMillis = 1L;

        for (int i = 0; i < 7; i++) {
            dailyMillis[i] =
                    PlayStatsStore.millisPlayedOnDay(this, cursor.getTimeInMillis());
            maxMillis = Math.max(maxMillis, dailyMillis[i]);
            cursor.add(Calendar.DAY_OF_YEAR, 1);
        }

        StringBuilder weekSignature = new StringBuilder();
        Calendar signatureDay = Calendar.getInstance();
        signatureDay.add(Calendar.DAY_OF_YEAR, -daysSinceMonday);
        SimpleDateFormat signatureDate =
                new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        for (int i = 0; i < 7; i++) {
            weekSignature.append(signatureDate.format(signatureDay.getTime()))
                    .append(':').append(dailyMillis[i]).append(';');
            signatureDay.add(Calendar.DAY_OF_YEAR, 1);
        }

        String currentWeekSignature = weekSignature.toString();
        if (currentWeekSignature.equals(lastHomeWeekSignature)) return;

        lastHomeWeekSignature = currentWeekSignature;
        row.removeAllViews();

        float density = getResources().getDisplayMetrics().density;
        SimpleDateFormat dayFormat =
                new SimpleDateFormat("EEEEE", Locale.getDefault());

        cursor = Calendar.getInstance();
        cursor.add(Calendar.DAY_OF_YEAR, -daysSinceMonday);

        for (int i = 0; i < 7; i++) {
            LinearLayout column = new LinearLayout(this);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setGravity(android.view.Gravity.CENTER_HORIZONTAL);

            column.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView dayLabel = new TextView(this);
            dayLabel.setText(dayFormat.format(cursor.getTime()));
            dayLabel.setTextSize(9);
            dayLabel.setGravity(android.view.Gravity.CENTER);
            dayLabel.setTextColor(getColor(R.color.text_secondary));

            LinearLayout track = new LinearLayout(this);
            track.setOrientation(LinearLayout.VERTICAL);
            track.setGravity(android.view.Gravity.BOTTOM);
            track.setBackgroundResource(R.drawable.bg_input);

            LinearLayout.LayoutParams trackParams =
                    new LinearLayout.LayoutParams(
                            (int) (26 * density),
                            (int) (110 * density));
            trackParams.topMargin = (int) (10 * density);
            trackParams.bottomMargin = (int) (6 * density);
            track.setLayoutParams(trackParams);

            if (dailyMillis[i] > 0L) {
                int height = Math.max((int) (8 * density), (int) (
                        110f * density * dailyMillis[i] / maxMillis));

                View fill = new View(this);
                fill.setBackgroundResource(R.drawable.bg_week_bar);
                track.addView(fill, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, height));
            }

            dayLabel.setTextSize(11);
            dayLabel.setTypeface(null, android.graphics.Typeface.BOLD);
            column.addView(track);
            column.addView(dayLabel);
            row.addView(column);

            cursor.add(Calendar.DAY_OF_YEAR, 1);
        }
    }

    private void buildHomeRecentGames(
            List<PlayStatsStore.GameStat> games) {

        LinearLayout list = findViewById(R.id.homeRecentGamesList);
        TextView empty = findViewById(R.id.homeRecentGamesEmpty);

        if (list == null || empty == null) return;

        list.removeAllViews();

        if (games == null || games.isEmpty()) {
            empty.setVisibility(View.VISIBLE);
            return;
        }

        empty.setVisibility(View.GONE);

        int count = Math.min(3, games.size());
        float density = getResources().getDisplayMetrics().density;

        Calendar today = Calendar.getInstance();
        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);

        SimpleDateFormat dateFormat =
                new SimpleDateFormat("d MMM", Locale.getDefault());

        for (int i = 0; i < count; i++) {
            PlayStatsStore.GameStat game = games.get(i);

            GameDetailsDatabase.GameInfo info =
                    gameDetailsDatabase != null
                            ? gameDetailsDatabase.getGame(game.titleId)
                            : null;

            String displayName =
                    info != null && info.title != null
                            && !info.title.trim().isEmpty()
                            ? info.title
                            : game.name;

            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(android.view.Gravity.CENTER_VERTICAL);
            item.setPadding(
                    (int) (8 * density), (int) (6 * density),
                    (int) (8 * density), (int) (6 * density));
            item.setBackgroundResource(R.drawable.bg_stats_game_card);
            item.setClickable(true);
            item.setFocusable(true);

            LinearLayout.LayoutParams itemParams =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
            itemParams.topMargin = (int) (7 * density);
            item.setLayoutParams(itemParams);

            ImageView cover = new ImageView(this);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setContentDescription("Capa de " + displayName);

            LinearLayout.LayoutParams coverParams =
                    new LinearLayout.LayoutParams(
                            (int) (104 * density),
                            (int) (64 * density));
            coverParams.setMarginEnd((int) (14 * density));
            cover.setLayoutParams(coverParams);
            item.addView(cover);

            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            details.setLayoutParams(new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            TextView name = new TextView(this);
            name.setText(displayName);
            name.setTextSize(15);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setTypeface(null, android.graphics.Typeface.BOLD);
            name.setTextColor(getColor(R.color.text_primary));
            details.addView(name);

            TextView duration = new TextView(this);
            duration.setText(formatPlayDuration(game.millis));
            duration.setTextSize(12);
            duration.setTextColor(getColor(R.color.xbox_green_light));

            LinearLayout.LayoutParams durationParams =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
            durationParams.topMargin = (int) (2 * density);
            duration.setLayoutParams(durationParams);
            details.addView(duration);

            long maxMillis = 1;
            for (PlayStatsStore.GameStat g : games) {
                maxMillis = Math.max(maxMillis, g.millis);
            }
            FrameLayout barBg = new FrameLayout(this);
            barBg.setBackgroundResource(R.drawable.bg_input);
            LinearLayout.LayoutParams barParams =
                    new LinearLayout.LayoutParams(
                            (int) (130 * density), (int) (5 * density));
            barParams.topMargin = (int) (6 * density);
            barBg.setLayoutParams(barParams);
            View barFill = new View(this);
            barFill.setBackgroundResource(R.drawable.bg_primary_button);
            float frac = Math.max(0.06f,
                    game.millis / (float) maxMillis);
            barBg.addView(barFill, new FrameLayout.LayoutParams(
                    (int) (130 * density * frac),
                    FrameLayout.LayoutParams.MATCH_PARENT));
            details.addView(barBg);

            TextView lastPlayed = new TextView(this);
            String dateLabel;

            if (game.lastPlayed <= 0L) {
                dateLabel = "—";
            } else {
                Calendar played = Calendar.getInstance();
                played.setTimeInMillis(game.lastPlayed);

                if (played.get(Calendar.YEAR) == today.get(Calendar.YEAR)
                        && played.get(Calendar.DAY_OF_YEAR)
                        == today.get(Calendar.DAY_OF_YEAR)) {
                    dateLabel = getString(R.string.home_recent_today);
                } else if (played.get(Calendar.YEAR)
                        == yesterday.get(Calendar.YEAR)
                        && played.get(Calendar.DAY_OF_YEAR)
                        == yesterday.get(Calendar.DAY_OF_YEAR)) {
                    dateLabel = getString(R.string.home_recent_yesterday);
                } else {
                    dateLabel = dateFormat.format(played.getTime());
                }
            }

            lastPlayed.setText(getString(
                    R.string.home_recent_date, dateLabel));
            lastPlayed.setTextSize(11);
            lastPlayed.setTextColor(getColor(R.color.text_secondary));

            LinearLayout.LayoutParams dateParams =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.WRAP_CONTENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
            dateParams.topMargin = (int) (1 * density);
            lastPlayed.setLayoutParams(dateParams);
            details.addView(lastPlayed);

            item.addView(details);

            TextView arrow = new TextView(this);
            arrow.setText("›");
            arrow.setTextSize(21);
            arrow.setTypeface(null, android.graphics.Typeface.BOLD);
            arrow.setTextColor(getColor(R.color.xbox_green_light));
            arrow.setGravity(android.view.Gravity.CENTER);

            item.addView(arrow, new LinearLayout.LayoutParams(
                    (int) (18 * density),
                    LinearLayout.LayoutParams.MATCH_PARENT));

            item.setOnClickListener(v -> openGameDetails(game));
            list.addView(item);

            loadStatsGameCover(cover, game.titleId);
        }
    }

    private void refreshGamerscoreCard() {
        TextView gamertagView = findViewById(R.id.statsGamertag);
        TextView gamerscoreView = findViewById(R.id.statsGamerscore);
        TextView statusView = findViewById(R.id.statsProfileStatus);

        if (gamertagView == null || gamerscoreView == null
                || statusView == null) {
            return;
        }

        android.content.SharedPreferences profile =
                getSharedPreferences("discbox_profile_state", MODE_PRIVATE);

        boolean available = profile.getBoolean("available", false);
        String gamertag = profile.getString("gamertag", "");
        int gamerscore = profile.getInt("gamerscore", 0);

        if (!available || gamertag == null || gamertag.trim().isEmpty()) {
            gamertagView.setText(R.string.stats_profile_unavailable);
            gamerscoreView.setText("—");
            statusView.setText(R.string.stats_profile_waiting);
            statusView.setTextColor(getColor(R.color.text_secondary));
            return;
        }

        gamertagView.setText(gamertag.trim());

        String formattedScore =
                java.text.NumberFormat.getIntegerInstance(Locale.getDefault())
                        .format(Math.max(0, gamerscore));

        gamerscoreView.setText(formattedScore);

        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_community", MODE_PRIVATE);
        int lastScore = prefs.getInt("last_gamerscore", -1);
        if (lastScore >= 0 && gamerscore > lastScore) {
            XboxRingView ring = findViewById(R.id.statsGamerscoreRing);
            if (ring != null) ring.celebrate();
            Toast.makeText(this,
                    "🏆 Gamerscore +" + (gamerscore - lastScore) + "G",
                    Toast.LENGTH_LONG).show();
        }
        prefs.edit().putInt("last_gamerscore", gamerscore).apply();

        if (XboxMonitorService.isRunning()) {
            statusView.setText(R.string.stats_profile_connected);
            statusView.setTextColor(getColor(R.color.xbox_green_light));
        } else {
            statusView.setText(R.string.stats_profile_saved);
            statusView.setTextColor(getColor(R.color.text_secondary));
        }
    }

    private void buildStatsWeekRow() {
        LinearLayout row = findViewById(R.id.statsWeekRow);
        if (row == null) return;
        row.removeAllViews();

        Set<String> playedDays = PlayStatsStore.playedDays(this);
        java.text.SimpleDateFormat keyFormat =
                new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
        java.text.SimpleDateFormat labelFormat =
                new java.text.SimpleDateFormat("EEEEE", Locale.getDefault());

        Calendar cursor = Calendar.getInstance();
        int daysSinceMonday =
                (cursor.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        cursor.add(Calendar.DAY_OF_YEAR, -daysSinceMonday);

        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < 7; i++) {
            boolean played = playedDays.contains(
                    keyFormat.format(cursor.getTime()));

            LinearLayout day = new LinearLayout(this);
            day.setOrientation(LinearLayout.VERTICAL);
            day.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
            LinearLayout.LayoutParams dayParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            day.setLayoutParams(dayParams);

            TextView dot = new TextView(this);
            dot.setText("●");
            dot.setTextSize(14);
            dot.setGravity(android.view.Gravity.CENTER);
            dot.setTextColor(getColor(played
                    ? R.color.xbox_green_light : R.color.divider));

            TextView label = new TextView(this);
            label.setText(labelFormat.format(cursor.getTime())
                    .toUpperCase(Locale.getDefault()));
            label.setTextSize(10);
            label.setGravity(android.view.Gravity.CENTER);
            label.setTextColor(getColor(R.color.text_secondary));
            label.setPadding(0, (int) (4 * density), 0, 0);

            day.addView(dot);
            day.addView(label);
            row.addView(day);

            cursor.add(Calendar.DAY_OF_YEAR, 1);
        }
    }

    private void buildStatsGamesList(List<PlayStatsStore.GameStat> games) {
        if (games != null) {
            List<PlayStatsStore.GameStat> filtered =
                    new java.util.ArrayList<>();
            for (PlayStatsStore.GameStat g : games) {
                String name = g.name == null ? "" : g.name.trim();
                String id = g.titleId == null ? "" : g.titleId.trim();
                if (gameDetailsDatabase != null) {
                    GameDetailsDatabase.GameInfo info =
                            gameDetailsDatabase.getGame(g.titleId);
                    if (info != null && info.title != null) {
                        name = name + " " + info.title;
                    }
                }
                String lower = name.toLowerCase(java.util.Locale.ROOT);
                if (lower.contains("unknown")
                        || lower.contains("aurora")
                        || lower.contains("dashboard")
                        || lower.contains("xbox live")
                        || id.toUpperCase(java.util.Locale.ROOT).startsWith("F5D1")
                        || id.equalsIgnoreCase("FFFE07D1")) {
                    continue;
                }
                filtered.add(g);
            }
            games = filtered;
        }
        LinearLayout list = findViewById(R.id.statsGamesList);
        TextView empty = findViewById(R.id.statsEmptyText);

        if (list == null) return;

        list.removeAllViews();
        list.setClipChildren(false);
        list.setClipToPadding(false);

        if (games == null || games.isEmpty()) {
            if (empty != null) empty.setVisibility(View.VISIBLE);
            return;
        }

        if (empty != null) empty.setVisibility(View.GONE);

        final float density = getResources().getDisplayMetrics().density;
        LinearLayout currentRow = null;

        for (int i = 0; i < games.size(); i++) {
            final PlayStatsStore.GameStat game = games.get(i);

            if (i % 3 == 0) {
                currentRow = new LinearLayout(this);
                currentRow.setOrientation(LinearLayout.HORIZONTAL);
                currentRow.setGravity(android.view.Gravity.TOP);
                currentRow.setClipChildren(false);
                currentRow.setClipToPadding(false);

                LinearLayout.LayoutParams rowParams =
                        new LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT);
                rowParams.topMargin = (int) (10 * density);
                currentRow.setLayoutParams(rowParams);
                list.addView(currentRow);
            }

            String displayName = game.name;

            if (gameDetailsDatabase != null) {
                GameDetailsDatabase.GameInfo info =
                        gameDetailsDatabase.getGame(game.titleId);

                if (info != null && info.title != null
                        && !info.title.trim().isEmpty()) {
                    displayName = info.title;
                }
            }

            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
            tile.setPadding(0, 0, 0, (int) (5 * density));
            tile.setClipChildren(false);
            tile.setClipToPadding(false);
            tile.setClickable(true);
            tile.setFocusable(true);
            tile.setContentDescription(
                    displayName + ", " + formatPlayDuration(game.millis));

            LinearLayout.LayoutParams tileParams =
                    new LinearLayout.LayoutParams(
                            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tileParams.setMargins(
                    (int) (4 * density), 0,
                    (int) (4 * density), (int) (2 * density));
            tile.setLayoutParams(tileParams);

            android.widget.FrameLayout caseFrame =
                    new android.widget.FrameLayout(this);
            caseFrame.setClipChildren(false);
            caseFrame.setClipToPadding(false);

            LinearLayout.LayoutParams frameParams =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            (int) (126 * density));
            caseFrame.setLayoutParams(frameParams);

            XboxGameCaseView gameCase = new XboxGameCaseView(this);
            gameCase.setCompactMode(true);
            gameCase.setCameraDistance(9000f * density);
            gameCase.setGameInfo(
                    displayName, "TITLE ID: " + game.titleId);

            FrameLayout.LayoutParams caseParams =
                    new FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT);
            gameCase.setLayoutParams(caseParams);
            caseFrame.addView(gameCase);

            if (i < 3) {
                TextView medal = new TextView(this);
                medal.setText(i == 0 ? "🥇" : i == 1 ? "🥈" : "🥉");
                medal.setTextSize(17);
                medal.setGravity(android.view.Gravity.CENTER);
                medal.setElevation(12 * density);

                android.graphics.drawable.GradientDrawable medalBg =
                        new android.graphics.drawable.GradientDrawable();
                medalBg.setShape(
                        android.graphics.drawable.GradientDrawable.OVAL);
                medalBg.setColor(0xDD101510);
                medalBg.setStroke(
                        (int) density, i == 0 ? 0xFFFFD54F
                                : i == 1 ? 0xFFC0C0C0 : 0xFFCD7F32);
                medal.setBackground(medalBg);

                android.widget.FrameLayout.LayoutParams medalParams =
                        new android.widget.FrameLayout.LayoutParams(
                                (int) (27 * density),
                                (int) (27 * density),
                                android.view.Gravity.TOP | android.view.Gravity.END);
                medalParams.setMargins(0, (int) (3 * density),
                        (int) (3 * density), 0);
                caseFrame.addView(medal, medalParams);
            }

            tile.addView(caseFrame);

            TextView nameView = new TextView(this);
            nameView.setText(displayName);
            nameView.setTextColor(0xFFF5F5F5);
            nameView.setTextSize(11);
            nameView.setTypeface(
                    android.graphics.Typeface.create(
                            "sans-serif-medium",
                            android.graphics.Typeface.NORMAL));
            nameView.setGravity(android.view.Gravity.CENTER);
            nameView.setMaxLines(2);
            nameView.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nameView.setIncludeFontPadding(false);

            LinearLayout.LayoutParams nameParams =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
            nameParams.topMargin = (int) (5 * density);
            tile.addView(nameView, nameParams);

            TextView timeView = new TextView(this);
            timeView.setText(formatPlayDuration(game.millis));
            timeView.setTextColor(getColor(R.color.xbox_green_light));
            timeView.setTextSize(10);
            timeView.setTypeface(
                    android.graphics.Typeface.DEFAULT_BOLD);
            timeView.setGravity(android.view.Gravity.CENTER);
            timeView.setIncludeFontPadding(false);

            LinearLayout.LayoutParams timeParams =
                    new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT);
            timeParams.topMargin = (int) (3 * density);
            tile.addView(timeView, timeParams);

            gameCase.setContentDescription("Estojo 3D de " + displayName);
            gameCase.setOnClickListener(v ->
                    animateLibraryCaseTransition(gameCase, tile, game));

            tile.setOnClickListener(v ->
                    animateLibraryCaseTransition(gameCase, tile, game));

            currentRow.addView(tile);
            loadStatsGameCover(gameCase, game.titleId);
        }

        if (currentRow != null) {
            int remaining = 3 - currentRow.getChildCount();

            for (int i = 0; i < remaining; i++) {
                View spacer = new View(this);
                currentRow.addView(spacer, new LinearLayout.LayoutParams(
                        0, 1, 1f));
            }
        }
    }

    private void animateLibraryCaseTransition(
            ImageView source, View tile, PlayStatsStore.GameStat game) {
        animateGameCaseTransition(source, source, tile, game);
    }

    private void animateLibraryCaseTransition(
            XboxGameCaseView source, View tile,
            PlayStatsStore.GameStat game) {

        if (source == null || source.getCoverBitmap() == null) {
            openGameDetails(game);
            return;
        }

        ImageView bitmapSource = new ImageView(this);
        bitmapSource.setImageBitmap(source.getCoverBitmap());

        animateGameCaseTransition(bitmapSource, source, tile, game);
    }

    private void animateGameCaseTransition(
            ImageView bitmapSource, View sourceSurface,
            View tile, PlayStatsStore.GameStat game) {
        openGameDetails(game);
    }

    private void loadStatsGameCover(ImageView imageView, String titleId) {
        if (imageView == null || gameCoverLoader == null) return;

        String normalizedId = titleId == null ? "" : titleId.trim();
        if (normalizedId.regionMatches(true, 0, "0x", 0, 2)) {
            normalizedId = normalizedId.substring(2);
        }
        normalizedId = normalizedId.toUpperCase(Locale.ROOT);

        if (!normalizedId.matches("[0-9A-F]{8}")) return;

        final String requestedId = normalizedId;
        imageView.setTag(requestedId);

        gameCoverLoader.load(requestedId, 10, (bitmap, imageUrl) -> {
            Object tag = imageView.getTag();
            if (bitmap != null && tag != null && requestedId.equals(tag)) {
                imageView.setImageBitmap(bitmap);

                if (imageView.getId() == R.id.gameDetailsBackground
                        && android.os.Build.VERSION.SDK_INT >= 31) {
                    imageView.setRenderEffect(
                            android.graphics.RenderEffect.createBlurEffect(
                                    25f,
                                    25f,
                                    android.graphics.Shader.TileMode.CLAMP
                            )
                    );
                }
            }
        });
    }

    private void loadStatsGameCover(XboxGameCaseView caseView, String titleId) {
        if (caseView == null || gameCoverLoader == null) return;

        String normalizedId = titleId == null ? "" : titleId.trim();
        if (normalizedId.regionMatches(true, 0, "0x", 0, 2)) {
            normalizedId = normalizedId.substring(2);
        }
        normalizedId = normalizedId.toUpperCase(Locale.ROOT);

        if (!normalizedId.matches("[0-9A-F]{8}")) return;

        final String requestedId = normalizedId;
        caseView.setTag(requestedId);
        caseView.setBox3D(null);
        caseView.setAlpha(0f);
        caseView.postDelayed(() -> {
            Object tag = caseView.getTag();
            if (tag != null && requestedId.equals(tag)) {
                caseView.setAlpha(1f);
            }
        }, 900);

        gameCoverLoader.load(requestedId, 10, (bitmap, imageUrl) -> {
            Object tag = caseView.getTag();
            if (bitmap != null && tag != null && requestedId.equals(tag)) {
                caseView.setCover(bitmap);
            }
        });
        if (box3dLoader != null) {
            box3dLoader.load(requestedId, bitmap -> {
                Object tag = caseView.getTag();
                if (bitmap != null && tag != null && requestedId.equals(tag)) {
                    caseView.setBox3D(bitmap);
                    caseView.setAlpha(1f);
                }
            });
        }
    }

    private void loadStatsGameCover3D(XboxGameCase3DView caseView, String titleId) {
        if (caseView == null || gameCoverLoader == null) return;

        String normalizedId = titleId == null ? "" : titleId.trim();
        if (normalizedId.regionMatches(true, 0, "0x", 0, 2)) {
            normalizedId = normalizedId.substring(2);
        }
        normalizedId = normalizedId.toUpperCase(Locale.ROOT);

        if (!normalizedId.matches("[0-9A-F]{8}")) return;

        final String requestedId = normalizedId;
        caseView.setTag(requestedId);

        gameCoverLoader.load(requestedId, 10, (bitmap, imageUrl) -> {
            Object tag = caseView.getTag();
            if (bitmap != null && tag != null && requestedId.equals(tag)) {
                caseView.setCover(bitmap);
            }
        });
    }

    private void loadStatsGameBackCover(XboxGameCaseView caseView, String titleId) {
        if (caseView == null || backCoverLoader == null) return;

        String normalizedId = titleId == null ? "" : titleId.trim();
        if (normalizedId.regionMatches(true, 0, "0x", 0, 2)) {
            normalizedId = normalizedId.substring(2);
        }
        normalizedId = normalizedId.toUpperCase(Locale.ROOT);

        if (!normalizedId.matches("[0-9A-F]{8}")) return;

        final String requestedId = normalizedId;

        backCoverLoader.load(requestedId, bitmap -> {
            Object tag = caseView.getTag();

            if (!isFinishing()
                    && !isDestroyed()
                    && bitmap != null
                    && tag != null
                    && requestedId.equals(tag)) {
                caseView.setBackCover(bitmap);
            }
        });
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
                            DiscordBridge.clearRichPresence();
                            new Thread(() -> HeadlessTest.run(
                                    MainActivity.this, game,
                                    "https://xenia-manager.github.io/x360db/titles/"
                                            + titleId + "/artwork/boxart.jpg", "Xbox 360", null, 0L)).start();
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


    private void showGameCoverBackground(Bitmap bitmap) {
        if (gameCoverBackground == null || bitmap == null) return;

        gameCoverBackground.setImageBitmap(bitmap);
        gameCoverBackground.setVisibility(View.VISIBLE);

        if (android.os.Build.VERSION.SDK_INT >= 31) {
            gameCoverBackground.setRenderEffect(
                    android.graphics.RenderEffect.createBlurEffect(
                            26f,
                            26f,
                            android.graphics.Shader.TileMode.CLAMP
                    )
            );
        }
    }

    private void clearGameCoverBackground() {
        if (gameCoverBackground == null) return;

        if (android.os.Build.VERSION.SDK_INT >= 31) {
            gameCoverBackground.setRenderEffect(null);
        }

        gameCoverBackground.setImageDrawable(null);
        gameCoverBackground.setVisibility(View.GONE);
    }

    private void openCurrentHomeGameDetails() {
        android.content.SharedPreferences prefs =
                getSharedPreferences("discbox_game_state", MODE_PRIVATE);

        String titleId = prefs.getString("titleId", "");
        String gameName = prefs.getString("game", "");
        long startedAt = prefs.getLong("startedAt", 0L);

        if (titleId == null || titleId.trim().isEmpty()
                || gameName == null || gameName.trim().isEmpty()) {
            return;
        }

        PlayStatsStore.GameStat current = null;
        for (PlayStatsStore.GameStat item : PlayStatsStore.gamesByTime(this)) {
            if (titleId.equalsIgnoreCase(item.titleId)) {
                current = item;
                break;
            }
        }

        if (current == null) {
            current = new PlayStatsStore.GameStat(
                    titleId, gameName, 0L, 1L, 0, startedAt);
        }

        animateGameCaseTransition(gameCover, homeGameCase, homeGameCase, current);
    }

    private void updateGameCover(String titleId) {
        android.util.Log.i("DiscBoxCover", "Title ID original: [" + titleId + "]");

        String normalizedId = titleId == null ? "" : titleId.trim();
        if (normalizedId.regionMatches(true, 0, "0x", 0, 2)) {
            normalizedId = normalizedId.substring(2);
        }
        normalizedId = normalizedId.toUpperCase(Locale.ROOT);

        setCoverDebug(getString(R.string.cover_received_id, normalizedId));
        if (!normalizedId.matches("[0-9A-F]{8}")) {
            lastCoverTitleId = "";
            setCoverDebug(getString(R.string.cover_invalid_id));
            if (gameCover != null) gameCover.setVisibility(View.GONE);
            if (homeGameCase != null) {
                currentGameCoverBitmap = null;
                if (preview3D != null) preview3D.setCover(null);
homeGameCase.setCover(null);
                homeGameCase.setVisibility(View.GONE);
            }
            clearGameCoverBackground();
            if (discordPreviewCover != null) discordPreviewCover.setImageDrawable(null);
            if (discordPagePreviewCover != null)
                discordPagePreviewCover.setImageDrawable(null);
            return;
        }

        if (normalizedId.equals(lastCoverTitleId)) return;
        lastCoverTitleId = normalizedId;
        final String requestedId = normalizedId;
        setCoverDebug(getString(R.string.cover_searching, requestedId));

        if (gameCover != null) gameCover.setVisibility(View.GONE);
        if (homeGameCase != null) {
            currentGameCoverBitmap = null;
                if (preview3D != null) preview3D.setCover(null);
homeGameCase.setCover(null);
            homeGameCase.setVisibility(View.GONE);
        }
        clearGameCoverBackground();
        if (discordPreviewCover != null) discordPreviewCover.setImageDrawable(null);
        if (discordPagePreviewCover != null)
            discordPagePreviewCover.setImageDrawable(null);

        if (gameCoverLoader == null) {
            setCoverDebug(getString(R.string.cover_not_received, requestedId));
            return;
        }

        gameCoverLoader.load(requestedId, 0, (bitmap, imageUrl) -> {
            if (gameCover == null || !requestedId.equals(lastCoverTitleId)) return;

            if (bitmap != null) {
                setCoverDebug(getString(R.string.cover_loaded, requestedId));
                currentGameCoverBitmap = bitmap;
                if (preview3D != null) preview3D.setCover(bitmap);
                gameCover.setImageBitmap(bitmap);
                if (homeGameCase != null) {
                    homeGameCase.setCover(bitmap);
                    if (box3dLoader != null && lastCoverTitleId != null) {
                        final String homeId = lastCoverTitleId;
                        box3dLoader.load(homeId, boxBitmap -> {
                            if (boxBitmap != null
                                    && homeId.equals(lastCoverTitleId)) {
                                homeGameCase.setBox3D(boxBitmap);
                            }
                        });
                    }
                    homeGameCase.setVisibility(View.VISIBLE);
                }
                showGameCoverBackground(bitmap);
                gameCover.setVisibility(View.VISIBLE);

                if (discordPreviewCover != null) {
                    discordPreviewCover.setImageBitmap(bitmap);
                }
                if (discordPagePreviewCover != null) {
                    discordPagePreviewCover.setImageBitmap(bitmap);
                }

                if (imageUrl != null) {
                    DiscordBridge.updatePresenceLargeImage(
                            requestedId, imageUrl
                    );
                }
            } else {
                setCoverDebug(getString(R.string.cover_not_received, requestedId));
                gameCover.setVisibility(View.GONE);
                if (homeGameCase != null) {
                    currentGameCoverBitmap = null;
                if (preview3D != null) preview3D.setCover(null);
homeGameCase.setCover(null);
                    homeGameCase.setVisibility(View.GONE);
                }
                clearGameCoverBackground();

                if (discordPreviewCover != null) {
                    discordPreviewCover.setImageDrawable(null);
                }
                if (discordPagePreviewCover != null) {
                    discordPagePreviewCover.setImageDrawable(null);
                }
            }
        });
    }


    private void showDiscBoxBackupManager() {
        android.app.Dialog dialog = createDiscBoxDialog(
                "Disc Box ID",
                "Proteja seus dados e transfira seu histórico entre dispositivos. "
                + "O backup inclui configurações, perfil, estatísticas e histórico "
                + "de conexões. Senhas, credenciais e tokens do Discord nunca "
                + "são incluídos.");

        LinearLayout panel = (LinearLayout) dialog.getWindow()
                .getDecorView().findViewWithTag("discbox_dialog_panel");
        if (panel == null) return;

        addDiscBoxDialogOption(
                panel, "Criar backup", "Exportar seus dados para um arquivo ZIP.",
                false, true, () -> {
                    dialog.dismiss();
                    exportDiscBoxBackup();
                });

        addDiscBoxDialogOption(
                panel, "Restaurar backup", "Importar um backup salvo anteriormente.",
                false, false, () -> {
                    dialog.dismiss();
                    importDiscBoxBackup();
                });

        addDiscBoxDialogOption(
                panel, "Fechar", "Voltar às configurações.",
                false, false, dialog::dismiss);
    }

    private void exportDiscBoxBackup() {
        try {
            pendingDiscBoxBackupExport =
                    DiscBoxBackupManager.createExportArchive(this);

            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/zip");
            intent.putExtra(
                    Intent.EXTRA_TITLE,
                    "DiscBox-Backup-" + System.currentTimeMillis() + ".zip"
            );

            startActivityForResult(intent, REQUEST_EXPORT_DISCBOX_BACKUP);

        } catch (Exception e) {
            android.util.Log.e("DiscBox", "Falha ao preparar backup.", e);
            deletePendingDiscBoxBackupExport();
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Backup não criado")
                    .setMessage("Não foi possível preparar o arquivo:\n" + e.getMessage())
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private void importDiscBoxBackup() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/zip");

        try {
            startActivityForResult(intent, REQUEST_IMPORT_DISCBOX_BACKUP);
        } catch (Exception e) {
            android.util.Log.e("DiscBox", "Falha ao abrir seletor de backup.", e);
            Toast.makeText(
                    this,
                    "Não foi possível abrir os arquivos.",
                    Toast.LENGTH_LONG
            ).show();
        }
    }

    private void deletePendingDiscBoxBackupExport() {
        if (pendingDiscBoxBackupExport != null) {
            if (pendingDiscBoxBackupExport.exists()) {
                pendingDiscBoxBackupExport.delete();
            }
            pendingDiscBoxBackupExport = null;
        }
    }

    private void showDiscBoxBackupRestoreConfirmation(
            android.net.Uri uri,
            org.json.JSONObject validated
    ) {
        org.json.JSONObject manifest = validated.optJSONObject("manifest");

        String sourceId = manifest == null
                ? "Desconhecido"
                : manifest.optString("disc_box_id", "Desconhecido");

        String createdAt = manifest == null
                ? "Desconhecida"
                : manifest.optString("created_at", "Desconhecida");

        String message =
                "Backup de origem:\n" + sourceId
                + "\n\nCriado em:\n" + createdAt
                + "\n\nSerão restaurados:\n"
                + "• Configurações do aplicativo\n"
                + "• Gamertag e Gamerscore\n"
                + "• Estatísticas e histórico de jogos\n"
                + "• Histórico de conexões\n\n"
                + "Seu Disc Box ID atual, login do Discord e senhas serão preservados.\n"
                + "A sessão de jogo em andamento não será importada.\n\n"
                + "O monitoramento do Xbox precisa estar parado. Deseja continuar?";

        new android.app.AlertDialog.Builder(this)
                .setTitle("Confirmar restauração")
                .setMessage(message)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Restaurar", (dialog, which) -> {
                    if (XboxMonitorService.isRunning()
                            || XboxMonitorService.isStopping()) {
                        new android.app.AlertDialog.Builder(this)
                                .setTitle("Monitoramento ativo")
                                .setMessage(
                                        "Pare o monitoramento do Xbox antes de restaurar o backup."
                                )
                                .setPositiveButton("OK", null)
                                .show();
                        return;
                    }

                    try (InputStream input =
                                 getContentResolver().openInputStream(uri)) {
                        if (input == null) {
                            throw new java.io.IOException(
                                    "Não foi possível abrir o arquivo selecionado."
                            );
                        }

                        DiscBoxBackupManager.restoreArchive(this, input);

                        Toast.makeText(
                                this,
                                "Backup restaurado com sucesso!",
                                Toast.LENGTH_LONG
                        ).show();

                        recreate();

                    } catch (Exception e) {
                        android.util.Log.e(
                                "DiscBox",
                                "Falha ao restaurar backup.",
                                e
                        );

                        new android.app.AlertDialog.Builder(this)
                                .setTitle("Restauração não concluída")
                                .setMessage(
                                        e.getMessage() == null
                                                ? "O backup não pôde ser restaurado."
                                                : e.getMessage()
                                )
                                .setPositiveButton("OK", null)
                                .show();
                    }
                })
                .show();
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

        if (requestCode == REQUEST_EXPORT_DISCBOX_BACKUP) {
            handleDiscBoxBackupExport(resultCode, data);
            return;
        }

        if (requestCode == REQUEST_IMPORT_DISCBOX_BACKUP) {
            handleDiscBoxBackupImport(resultCode, data);
            return;
        }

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

    private void handleDiscBoxBackupExport(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            deletePendingDiscBoxBackupExport();
            return;
        }

        if (pendingDiscBoxBackupExport == null
                || !pendingDiscBoxBackupExport.isFile()
                || pendingDiscBoxBackupExport.length() <= 0L) {
            deletePendingDiscBoxBackupExport();
            Toast.makeText(
                    this,
                    "Arquivo temporário de backup indisponível.",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        try (
                InputStream input =
                        new java.io.FileInputStream(pendingDiscBoxBackupExport);
                java.io.OutputStream output =
                        getContentResolver().openOutputStream(data.getData())
        ) {
            if (output == null) {
                throw new java.io.IOException(
                        "Não foi possível abrir o destino escolhido."
                );
            }

            byte[] buffer = new byte[8192];
            int count;

            while ((count = input.read(buffer)) != -1) {
                output.write(buffer, 0, count);
            }

            output.flush();

            Toast.makeText(
                    this,
                    "Backup Disc Box salvo com sucesso!",
                    Toast.LENGTH_LONG
            ).show();

        } catch (Exception e) {
            android.util.Log.e(
                    "DiscBox",
                    "Falha ao salvar backup.",
                    e
            );

            Toast.makeText(
                    this,
                    "Não foi possível salvar o backup: " + e.getMessage(),
                    Toast.LENGTH_LONG
            ).show();

        } finally {
            deletePendingDiscBoxBackupExport();
        }
    }

    private void handleDiscBoxBackupImport(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }

        android.net.Uri uri = data.getData();

        try (InputStream input = getContentResolver().openInputStream(uri)) {
            if (input == null) {
                throw new java.io.IOException(
                        "Não foi possível abrir o arquivo selecionado."
                );
            }

            org.json.JSONObject validated =
                    DiscBoxBackupManager.validateArchive(input);

            showDiscBoxBackupRestoreConfirmation(uri, validated);

        } catch (Exception e) {
            android.util.Log.e(
                    "DiscBox",
                    "Backup inválido ou não foi possível ler o arquivo.",
                    e
            );

            new android.app.AlertDialog.Builder(this)
                    .setTitle("Backup inválido")
                    .setMessage(
                            e.getMessage() == null
                                    ? "Não foi possível validar esse arquivo."
                                    : e.getMessage()
                    )
                    .setPositiveButton("OK", null)
                    .show();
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

        if (pendingDiscBoxBackupExport != null
                && pendingDiscBoxBackupExport.isFile()
                && pendingDiscBoxBackupExport.length() > 0L) {
            outState.putString(
                    STATE_PENDING_DISCBOX_BACKUP_EXPORT,
                    pendingDiscBoxBackupExport.getAbsolutePath()
            );
        }

        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onDestroy() {
        connected = false;
        handler.removeCallbacks(showMainScreenRunnable);
        handler.removeCallbacks(callbackLoop);
        handler.removeCallbacks(pollLoop);
        handler.removeCallbacks(gameStateLoop);
        executor.shutdownNow();
        if (gameCoverLoader != null) gameCoverLoader.shutdown();
        if (backCoverLoader != null) backCoverLoader.shutdown();
        detailsExecutor.shutdownNow();
        discoveryCancelled.set(true);
        discoveryExecutor.shutdownNow();
        avatarExecutor.shutdownNow();
        communityDestroyed = true;
        communityExecutor.shutdownNow();
        communityImageExecutor.shutdownNow();
        ftpExecutor.shutdownNow();
        if (ftpClient != null) ftpClient.disconnect();

        if (communityVideoWebView != null) {
            communityVideoWebView.stopLoading();
            communityVideoWebView.loadUrl("about:blank");
            communityVideoWebView.onPause();
            communityVideoWebView.setWebChromeClient(null);
            communityVideoWebView.setWebViewClient(null);
            communityVideoWebView.removeAllViews();
            communityVideoWebView.destroy();
            communityVideoWebView = null;
        }

        super.onDestroy();
    }
}
