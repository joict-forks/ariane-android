package com.limelight.utils;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Remembers per host whether the last started game got a virtual display. A resume has to ask
 * for the same kind of display: the host captures nothing when the game is on a virtual display
 * and the client asks for a physical one.
 */
final class VirtualDisplayMemory {
    private static final String PREFS_NAME = "VirtualDisplayMemory";

    private VirtualDisplayMemory() {}

    static void remember(Context context, String hostUuid, int appId, boolean virtualDisplay) {
        prefs(context).edit().putString(hostUuid, appId + ":" + virtualDisplay).apply();
    }

    /** The choice this app was started with, or the fallback if another device started it. */
    static boolean recall(Context context, String hostUuid, int appId, boolean fallback) {
        String saved = prefs(context).getString(hostUuid, "");
        String prefix = appId + ":";
        return saved.startsWith(prefix) ? Boolean.parseBoolean(saved.substring(prefix.length())) : fallback;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
