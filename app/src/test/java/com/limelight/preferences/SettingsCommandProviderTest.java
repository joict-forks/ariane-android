package com.limelight.preferences;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.Manifest;
import android.app.Application;
import android.content.SharedPreferences;
import android.content.pm.ProviderInfo;
import android.os.Bundle;

import androidx.preference.PreferenceManager;
import androidx.test.core.app.ApplicationProvider;

import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, shadows = {ShadowMoonBridge.class})
public class SettingsCommandProviderTest {
    private final Application app = ApplicationProvider.getApplicationContext();
    private final SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(app);
    private SettingsCommandProvider provider;

    @Before
    public void setUp() {
        ProviderInfo info = new ProviderInfo();
        info.authority = app.getPackageName() + ".settings";
        provider = Robolectric.buildContentProvider(SettingsCommandProvider.class).create(info).get();
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.DUMP);
    }

    private String ok(String method, String arg) {
        Bundle result = provider.call(method, arg, null);
        assertEquals(null, result.getString("error"));
        return result.getString("settings");
    }

    private String error(String method, String arg) {
        return provider.call(method, arg, null).getString("error");
    }

    @Test
    public void otherAppsAreRefused() {
        Shadows.shadowOf(app).denyPermissions(Manifest.permission.DUMP);
        assertThrows(SecurityException.class, () -> provider.call("list", null, null));
    }

    @Test
    public void setsWhatTheStreamReads() {
        ok("set", "list_resolution=3840x2160 list_fps=60 seekbar_bitrate_kbps=65000 checkbox_enable_hdr=true");
        PreferenceConfiguration config = PreferenceConfiguration.readPreferences(app);
        assertEquals(3840, config.width);
        assertEquals(2160, config.height);
        assertEquals(65000, config.bitrate);
        assertTrue(config.enableHdr);
    }

    @Test
    public void resolutionBringsItsOwnBitrate() {
        ok("set", "seekbar_bitrate_kbps=10000");
        ok("set", "list_resolution=3840x2160");
        assertEquals(80000, prefs.getInt("seekbar_bitrate_kbps", 0));
    }

    @Test
    public void passthroughNeedsSurround() {
        ok("set", "list_passthrough_format=ac3");
        assertEquals("51", prefs.getString("list_audio_config", null));
        ok("set", "list_audio_config=2");
        assertEquals("off", prefs.getString("list_passthrough_format", null));
    }

    @Test
    public void oneWrongValueChangesNothing() {
        assertTrue(error("set", "list_fps=30 frame_pacing=nonsense").contains("frame_pacing"));
        assertFalse(prefs.contains("list_fps"));
        assertTrue(error("set", "seekbar_bitrate_kbps=1").contains("500 to 300000"));
        assertTrue(error("set", "checkbox_enable_hdr=yes").contains("true or false"));
        assertTrue(error("set", "list_resolution=4K").contains("3840x2160"));
        assertTrue(error("set", "nope=1").contains("Unknown setting"));
        assertTrue(error("set", null).contains("at least one"));
    }

    @Test
    public void everySettingIsListedAndItsDefaultIsAllowed() {
        String all = ok("list", null);
        assertTrue(all.contains("list_resolution=1280x720"));
        assertTrue(ok("list", "bitrate").contains("seekbar_bitrate_kbps=10000"));
        int settings = 0;
        for (String line : all.trim().split("\n")) {
            ok("reset", line.substring(0, line.indexOf('=')));
            settings++;
        }
        assertTrue("only " + settings + " settings", settings > 100);
    }
}
