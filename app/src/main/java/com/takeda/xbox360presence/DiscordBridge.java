package com.takeda.xbox360presence;

import android.content.Context;

public final class DiscordBridge {

    static {
        System.loadLibrary("xbox360presence");
    }

    private static volatile DiscordTokenStore tokenStore;

    private DiscordBridge() {}

    public static synchronized void initializeTokenStore(Context context) {
        if (tokenStore == null) {
            tokenStore = new DiscordTokenStore(
                    context.getApplicationContext()
            );
        }
    }

    public static synchronized boolean saveDiscordTokens(
            String accessToken,
            String refreshToken,
            String tokenType,
            long expiresAt
    ) {
        return tokenStore != null && tokenStore.save(
                accessToken,
                refreshToken,
                tokenType,
                expiresAt
        );
    }

    public static synchronized String loadDiscordTokens() {
        if (tokenStore == null) {
            return null;
        }

        org.json.JSONObject data = tokenStore.load();
        return data != null ? data.toString() : null;
    }

    public static synchronized String[] loadDiscordTokensArray() {
        if (tokenStore == null) {
            return null;
        }

        org.json.JSONObject data = tokenStore.load();
        if (data == null) {
            return null;
        }

        return new String[] {
                data.optString("access_token", ""),
                data.optString("refresh_token", ""),
                data.optString("token_type", ""),
                String.valueOf(data.optLong("expires_at", 0L))
        };
    }

    public static synchronized long getDiscordExpirationRemainingMillis() {
        return tokenStore != null
                ? tokenStore.getExpirationRemainingMillis()
                : -1L;
    }

    public static synchronized boolean hasSavedDiscordTokens() {
        return tokenStore != null && tokenStore.exists();
    }

    public static synchronized void clearSavedDiscordTokens() {
        if (tokenStore != null) {
            tokenStore.clear();
        }
    }

    public static native String startPresence(String gameName, String titleId);

    public static native String startPresenceWithTimestamp(
            String gameName, String titleId, long startedAt
    );

    public static native String startPresenceWithMetadata(
            String gameName, String titleId, long startedAt,
            String gamertag, int gamerscore,
            String motherboard, String dashboardVersion
    );

    public static native void configureDiagnostics(String directory);
    public static native void runDiscordCallbacks();

    public static native void disconnectDiscordAccount();
    public static native void restoreDiscordSession();
    public static native void startDiscordAuth();
    public static native String getDiscordAuthStatus();
    public static native String getDiscordAccountName();
    public static native String[] getDiscordProfile();
    public static native void updatePresenceLargeImage(
            String titleId, String imageUrl
    );

    public static native void clearRichPresence();
}
