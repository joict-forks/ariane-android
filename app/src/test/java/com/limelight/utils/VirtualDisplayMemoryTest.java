package com.limelight.utils;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class VirtualDisplayMemoryTest {
    private final Context context = ApplicationProvider.getApplicationContext();

    @Test
    public void resumeUsesTheDisplayTheGameWasStartedWith() {
        VirtualDisplayMemory.remember(context, "host", 7, true);
        assertTrue(VirtualDisplayMemory.recall(context, "host", 7, false));

        VirtualDisplayMemory.remember(context, "host", 7, false);
        assertFalse(VirtualDisplayMemory.recall(context, "host", 7, true));
    }

    @Test
    public void anotherGameOrHostUsesTheSetting() {
        VirtualDisplayMemory.remember(context, "host", 7, false);
        assertTrue(VirtualDisplayMemory.recall(context, "host", 70, true));
        assertTrue(VirtualDisplayMemory.recall(context, "other", 7, true));
        assertFalse(VirtualDisplayMemory.recall(context, "other", 7, false));
    }
}
