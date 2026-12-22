package com.takeda.xbox360presence;

public final class DiscordBridge {

    static {
        System.loadLibrary("xbox360presence");
    }

    private DiscordBridge() {}

    public static native String startPresence(String gameName, String titleId);
    public static native String startPresenceWithTimestamp(String gameName, String titleId, long startedAt);
    public static native String startPresenceWithMetadata(
        String gameName, String titleId, long startedAt,
        String gamertag, int gamerscore,
        String motherboard, String dashboardVersion
    );
    public static native void configureDiagnostics(String directory);

    public static native void runDiscordCallbacks();

    public static native void clearRichPresence();
}
