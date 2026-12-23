package com.limelight.preferences;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.XmlResourceParser;

import androidx.preference.PreferenceManager;

import com.limelight.R;
import com.limelight.profiles.ProfilesManager;
import com.limelight.profiles.SettingsProfile;
import com.limelight.utils.PerformanceDataTracker;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserException;

import java.io.IOException;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The settings of the settings screen, readable and writable without opening it. The keys,
 * defaults and allowed values come from the screen's own preferences.xml, and a change has
 * the same side effects as one made on the screen.
 */
final class SettingsCatalog {
    private static final String PASSTHROUGH_FORMAT = "list_passthrough_format";
    private static final String PERF_LOGGING = "checkbox_enable_perf_logging";

    enum Type { SWITCH, CHOICE, NUMBER, TEXT }

    static final class Setting {
        String key;
        String category;
        String title;
        Type type;
        String defaultValue;
        String[] choices;
        int min;
        int max;
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final Map<String, Setting> settings = new LinkedHashMap<>();

    SettingsCatalog(Context context) {
        this.context = context;
        this.prefs = PreferenceManager.getDefaultSharedPreferences(context);
        // Moves settings saved by older versions to their current keys first
        PreferenceConfiguration.readPreferences(context);
        try (XmlResourceParser xml = context.getResources().getXml(R.xml.preferences)) {
            String category = "";
            for (int event = xml.next(); event != XmlPullParser.END_DOCUMENT; event = xml.next()) {
                if (event != XmlPullParser.START_TAG) {
                    continue;
                }
                if (xml.getName().endsWith("PreferenceCategory")) {
                    category = text(xml, "title", "");
                    continue;
                }
                Setting setting = read(xml);
                if (setting != null) {
                    setting.category = category;
                    settings.put(setting.key, setting);
                }
            }
        } catch (XmlPullParserException | IOException e) {
            throw new IllegalStateException("Can't read the settings", e);
        }
    }

    // Null for rows that hold no value, such as buttons and links
    private Setting read(XmlResourceParser xml) {
        Setting setting = new Setting();
        setting.key = text(xml, "key", null);
        setting.title = text(xml, "title", "");
        setting.defaultValue = text(xml, "defaultValue", null);
        int choices = resource(xml, "entryValues");
        String max = text(xml, "max", null);
        if (setting.key == null) {
            return null;
        }
        if (choices != 0) {
            setting.type = Type.CHOICE;
            setting.choices = context.getResources().getStringArray(choices);
        }
        else if (max != null) {
            setting.type = Type.NUMBER;
            setting.max = Integer.parseInt(max);
            // The same fallback as SeekBarPreference
            setting.min = Integer.parseInt(text(xml, "min", "1"));
        }
        else if (xml.getName().toLowerCase(Locale.ROOT).endsWith("checkboxpreference")) {
            setting.type = Type.SWITCH;
        }
        else if (xml.getName().endsWith("EditTextPreference")) {
            setting.type = Type.TEXT;
        }
        else {
            return null;
        }
        return setting;
    }

    private static int resource(XmlResourceParser xml, String name) {
        for (int i = 0; i < xml.getAttributeCount(); i++) {
            if (name.equals(xml.getAttributeName(i))) {
                return xml.getAttributeResourceValue(i, 0);
            }
        }
        return 0;
    }

    private String text(XmlResourceParser xml, String name, String fallback) {
        int id = resource(xml, name);
        if (id != 0) {
            return context.getString(id);
        }
        for (int i = 0; i < xml.getAttributeCount(); i++) {
            if (name.equals(xml.getAttributeName(i))) {
                return xml.getAttributeValue(i);
            }
        }
        return fallback;
    }

    /** Every setting whose key, title or category contains the filter, one per line. */
    String list(String filter) {
        String wanted = filter == null ? "" : filter.toLowerCase(Locale.ROOT);
        StringBuilder out = new StringBuilder();
        for (Setting setting : settings.values()) {
            String names = setting.key + "\n" + setting.title + "\n" + setting.category;
            if (names.toLowerCase(Locale.ROOT).contains(wanted)) {
                out.append(describe(setting)).append('\n');
            }
        }
        return out.toString();
    }

    String get(String key) {
        return describe(find(key));
    }

    /** Applies "key=value key=value": all of them, or none when one is not allowed. */
    String set(String assignments) {
        Map<String, Object> changes = new LinkedHashMap<>();
        for (String assignment : words(assignments)) {
            int separator = assignment.indexOf('=');
            if (separator < 1) {
                throw new IllegalArgumentException("Not key=value: " + assignment);
            }
            Setting setting = find(assignment.substring(0, separator));
            changes.put(setting.key, parse(setting, assignment.substring(separator + 1)));
        }
        addSideEffects(changes);
        return save(changes);
    }

    /** Puts settings back to their defaults. */
    String reset(String keys) {
        Map<String, Object> changes = new LinkedHashMap<>();
        for (String key : words(keys)) {
            Setting setting = find(key);
            String value = defaultOf(setting);
            changes.put(setting.key, parse(setting, value));
        }
        addSideEffects(changes);
        return save(changes);
    }

    private static String[] words(String text) {
        if (text == null || text.trim().isEmpty()) {
            throw new IllegalArgumentException("Name at least one setting");
        }
        return text.trim().split("\\s+");
    }

    private Setting find(String key) {
        Setting setting = settings.get(key);
        if (setting == null) {
            throw new IllegalArgumentException("Unknown setting: " + key);
        }
        return setting;
    }

    private Object parse(Setting setting, String value) {
        switch (setting.type) {
            case SWITCH:
                if (!value.equals("true") && !value.equals("false")) {
                    throw notAllowed(setting, value);
                }
                return Boolean.valueOf(value);
            case NUMBER:
                try {
                    int number = Integer.parseInt(value);
                    if (number >= setting.min && number <= setting.max) {
                        return number;
                    }
                } catch (NumberFormatException ignored) {
                    // Reported below
                }
                throw notAllowed(setting, value);
            case CHOICE:
                // The screen also offers the display's own and a custom resolution and frame rate
                if (Arrays.asList(setting.choices).contains(value)
                        || (setting.key.equals(PreferenceConfiguration.RESOLUTION_PREF_STRING) && isResolution(value))
                        || (setting.key.equals(PreferenceConfiguration.FPS_PREF_STRING) && isPositive(value))) {
                    return value;
                }
                throw notAllowed(setting, value);
            default:
                if (setting.key.equals(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING)
                        ? isResolution(value) : isPositive(value)) {
                    return value;
                }
                throw notAllowed(setting, value);
        }
    }

    private static boolean isResolution(String value) {
        return value.matches("[1-9]\\d{0,4}x[1-9]\\d{0,4}");
    }

    private static boolean isPositive(String value) {
        return value.matches("\\d{1,4}(\\.\\d{1,3})?") && Float.parseFloat(value) > 0;
    }

    private IllegalArgumentException notAllowed(Setting setting, String value) {
        return new IllegalArgumentException(
                "Not allowed for " + setting.key + ": " + value + " (" + allowed(setting) + ")");
    }

    // What the settings screen changes along with a setting. A value given in the same
    // command wins.
    private void addSideEffects(Map<String, Object> changes) {
        Object customBitrate = changes.get(PreferenceConfiguration.CUSTOM_BITRATE_PREF_STRING);
        if (customBitrate != null) {
            putIfAbsent(changes, PreferenceConfiguration.BITRATE_PREF_STRING,
                    (int) (Float.parseFloat((String) customBitrate) * 1000));
        }
        Object resolution = changes.get(PreferenceConfiguration.RESOLUTION_PREF_STRING);
        Object fps = changes.get(PreferenceConfiguration.FPS_PREF_STRING);
        if (resolution != null || fps != null) {
            putIfAbsent(changes, PreferenceConfiguration.BITRATE_PREF_STRING, PreferenceConfiguration.getDefaultBitrate(
                    resolution != null ? (String) resolution : prefs.getString(
                            PreferenceConfiguration.RESOLUTION_PREF_STRING, PreferenceConfiguration.DEFAULT_RESOLUTION),
                    fps != null ? (String) fps : prefs.getString(
                            PreferenceConfiguration.FPS_PREF_STRING, PreferenceConfiguration.DEFAULT_FPS)));
        }

        // Passthrough needs a surround stream
        String channels = PreferenceConfiguration.AUDIO_CONFIG_PREF_STRING;
        Object passthrough = changes.get(PASSTHROUGH_FORMAT);
        if (passthrough != null && !passthrough.equals("off") && "2".equals(prefs.getString(channels, "2"))) {
            putIfAbsent(changes, channels, "51");
        }
        if ("2".equals(changes.get(channels))) {
            putIfAbsent(changes, PASSTHROUGH_FORMAT, "off");
        }
    }

    private static void putIfAbsent(Map<String, Object> changes, String key, Object value) {
        if (!changes.containsKey(key)) {
            changes.put(key, value);
        }
    }

    private String save(Map<String, Object> changes) {
        SharedPreferences.Editor editor = prefs.edit();
        for (Map.Entry<String, Object> change : changes.entrySet()) {
            Object value = change.getValue();
            if (value instanceof Boolean) {
                editor.putBoolean(change.getKey(), (Boolean) value);
            }
            else if (value instanceof Integer) {
                editor.putInt(change.getKey(), (Integer) value);
            }
            else {
                editor.putString(change.getKey(), (String) value);
            }
        }
        if (!editor.commit()) {
            throw new IllegalStateException("Can't save the settings");
        }
        if (Boolean.FALSE.equals(changes.get(PERF_LOGGING))) {
            new PerformanceDataTracker().clearLogs(context);
        }
        StringBuilder out = new StringBuilder();
        for (String key : changes.keySet()) {
            out.append(describe(find(key))).append('\n');
        }
        return out.toString();
    }

    private String defaultOf(Setting setting) {
        if (setting.key.equals(PreferenceConfiguration.SMALL_ICONS_PREF_STRING)) {
            return String.valueOf(PreferenceConfiguration.getDefaultSmallMode(context));
        }
        if (setting.key.equals(PreferenceConfiguration.BITRATE_PREF_STRING)) {
            return String.valueOf(PreferenceConfiguration.getDefaultBitrate(context));
        }
        if (setting.defaultValue != null) {
            return setting.defaultValue;
        }
        return setting.type == Type.SWITCH ? "false" : String.valueOf(setting.min);
    }

    private String describe(Setting setting) {
        Object saved = prefs.getAll().get(setting.key);
        String line = setting.key + "=" + (saved != null ? saved : defaultOf(setting))
                + "  # " + setting.category + " > " + setting.title + "; " + allowed(setting)
                + "; default " + defaultOf(setting);

        SettingsProfile profile = ProfilesManager.getInstance().getActive();
        if (profile != null && profile.getOptions() != null && profile.getOptions().containsKey(setting.key)) {
            line += "; the active profile " + profile.getName() + " uses "
                    + profile.getOptions().get(setting.key) + " instead";
        }
        return line;
    }

    private static String allowed(Setting setting) {
        switch (setting.type) {
            case SWITCH:
                return "true or false";
            case NUMBER:
                return setting.min + " to " + setting.max;
            case CHOICE:
                String choices = String.join(", ", Arrays.asList(setting.choices));
                if (setting.key.equals(PreferenceConfiguration.RESOLUTION_PREF_STRING)) {
                    return choices + ", or another WIDTHxHEIGHT";
                }
                if (setting.key.equals(PreferenceConfiguration.FPS_PREF_STRING)) {
                    return choices + ", or another number";
                }
                return choices;
            default:
                return setting.key.equals(PreferenceConfiguration.CUSTOM_RESOLUTION_PREF_STRING)
                        ? "WIDTHxHEIGHT" : "a number above 0";
        }
    }
}
