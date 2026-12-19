package com.takeda.xbox360presence;

public final class DiscordBridge {

    static {
        System.loadLibrary("xbox360presence");
    }

    private DiscordBridge() {}

    public static native String startPresence(String gameName, String titleId);

    public static native void runDiscordCallbacks();

    public static native void clearRichPresence();
}
