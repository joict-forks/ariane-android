package com.limelight;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Dialog;
import android.view.View;
import android.view.ViewGroup;

import androidx.preference.PreferenceManager;

import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.shadows.ShadowGameManager;
import com.limelight.shadows.ShadowMoonBridge;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, qualifiers = "w960dp-h540dp-land-television-notouch",
        shadows = {ShadowMoonBridge.class, ShadowGameManager.class})
public class GameMenuQuitOnTopTest {
    private Game game;
    private Activity screen;

    @Before
    public void setUp() {
        // Not created, so no stream is started: the menu only needs its resources and settings
        game = Robolectric.buildActivity(Game.class).get();
        ReflectionHelpers.setField(game, "prefConfig", PreferenceConfiguration.readPreferences(game));
        screen = Robolectric.buildActivity(Activity.class).setup().get();
    }

    private Dialog open() {
        new GameMenu(game, screen).showMenu(null);
        return ShadowDialog.getLatestDialog();
    }

    private void quitOnTop() {
        PreferenceManager.getDefaultSharedPreferences(game).edit()
                .putBoolean("checkbox_quit_session_on_top", true).commit();
    }

    private static int position(Dialog menu, int id) {
        View view = menu.findViewById(id);
        return ((ViewGroup) view.getParent()).indexOfChild(view);
    }

    @Test
    public void byDefaultTheButtonsAreAtTheBottom() {
        Dialog menu = open();

        assertTrue(position(menu, R.id.gamePanelFooter) > position(menu, R.id.gamePanelScroll));
        assertFalse(menu.findViewById(R.id.gamePanelQuit).isFocused());
        assertTrue(((ViewGroup) menu.findViewById(R.id.gamePanelList)).getChildAt(0).isFocused());
    }

    @Test
    public void theSettingPutsThemOnTopWithQuitSelected() {
        quitOnTop();
        Dialog menu = open();

        assertTrue(position(menu, R.id.gamePanelFooter) > position(menu, R.id.gamePanelSubtitle));
        assertTrue(position(menu, R.id.gamePanelFooter) < position(menu, R.id.gamePanelScroll));
        assertTrue(menu.findViewById(R.id.gamePanelQuit).isFocused());
    }

    @Test
    public void aSubmenuStillStartsAtItsFirstOption() {
        quitOnTop();
        Dialog menu = open();
        ViewGroup list = menu.findViewById(R.id.gamePanelList);

        // More options is the last one
        list.getChildAt(list.getChildCount() - 1).performClick();

        assertEquals(View.GONE, menu.findViewById(R.id.gamePanelFooter).getVisibility());
        assertTrue(list.getChildAt(0).isFocused());
    }
}
