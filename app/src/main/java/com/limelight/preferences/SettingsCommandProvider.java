package com.limelight.preferences;

import android.Manifest;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;

import androidx.annotation.NonNull;

/**
 * Changes settings from adb, without the screen:
 *
 *   adb shell content call --uri content://APP_ID.settings --method list [--arg bitrate]
 *   adb shell "content call --uri content://APP_ID.settings --method set \
 *       --arg 'list_resolution=3840x2160 seekbar_bitrate_kbps=80000'"
 *
 * and "get KEY" and "reset KEY KEY". A stream picks changes up when it next starts.
 * Only callers with the DUMP permission get in: adb has it, other apps can't ask for it.
 */
public class SettingsCommandProvider extends ContentProvider {
    @Override
    public Bundle call(@NonNull String method, String arg, Bundle extras) {
        // Android leaves the permission check of call() to the provider
        getContext().enforceCallingOrSelfPermission(Manifest.permission.DUMP, "Settings are for adb only");

        Bundle result = new Bundle();
        try {
            result.putString("settings", "\n" + run(method, arg));
        } catch (IllegalArgumentException | IllegalStateException e) {
            result.putString("error", e.getMessage());
        }
        return result;
    }

    private String run(String method, String arg) {
        SettingsCatalog catalog = new SettingsCatalog(getContext());
        switch (method) {
            case "list":
                return catalog.list(arg);
            case "get":
                return catalog.get(arg);
            case "set":
                return catalog.set(arg);
            case "reset":
                return catalog.reset(arg);
            default:
                throw new IllegalArgumentException("Unknown method: " + method + " (list, get, set or reset)");
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(@NonNull Uri uri, String[] projection, String selection, String[] args, String order) {
        return null;
    }

    @Override
    public String getType(@NonNull Uri uri) {
        return null;
    }

    @Override
    public Uri insert(@NonNull Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(@NonNull Uri uri, String selection, String[] args) {
        return 0;
    }

    @Override
    public int update(@NonNull Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
