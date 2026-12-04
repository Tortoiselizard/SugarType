package com.example.customkeyboardsystemlevel.config;

import android.content.Context;
import android.content.SharedPreferences;

import com.example.customkeyboardsystemlevel.MainActivity;
import com.example.customkeyboardsystemlevel.MyAdapter;

public final class SharedPrefsConfigStorage implements ConfigStorage {
    public static final String CONFIG_PREFS_NAME = "SugarTypeConfigPrefs";
    public static final String KEY_CONFIG_JSON = "keyboard_config_json";
    public static final String KEY_MIGRATED_VERSION = "migrated_from_legacy_version";

    private static final String LEGACY_FLOATING_PREFS_NAME = "FloatingButtonPrefs";
    private static final String LEGACY_X_POS_KEY_PREFIX = "button_x_";
    private static final String LEGACY_Y_POS_KEY_PREFIX = "button_y_";

    private final SharedPreferences configPrefs;
    private final SharedPreferences legacyKeyboardPrefs;
    private final SharedPreferences legacyFloatingPrefs;

    public SharedPrefsConfigStorage(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context must not be null");
        }
        Context appContext = context.getApplicationContext();
        this.configPrefs = appContext.getSharedPreferences(CONFIG_PREFS_NAME, Context.MODE_PRIVATE);
        this.legacyKeyboardPrefs = appContext.getSharedPreferences(MainActivity.SHARED_PREFS_NAME, Context.MODE_PRIVATE);
        this.legacyFloatingPrefs = appContext.getSharedPreferences(LEGACY_FLOATING_PREFS_NAME, Context.MODE_PRIVATE);
    }

    @Override
    public String getConfigJson() {
        return configPrefs.getString(KEY_CONFIG_JSON, null);
    }

    @Override
    public void saveConfigJson(String json) {
        configPrefs.edit().putString(KEY_CONFIG_JSON, json).apply();
    }

    @Override
    public int getMigratedVersion() {
        return configPrefs.getInt(KEY_MIGRATED_VERSION, 0);
    }

    @Override
    public void setMigratedVersion(int version) {
        configPrefs.edit().putInt(KEY_MIGRATED_VERSION, version).apply();
    }

    @Override
    public String getLegacyDataList() {
        return legacyKeyboardPrefs.getString(MainActivity.DATA_LIST_KEY, "");
    }

    @Override
    public String getLegacyItemText(String keySuffix) {
        if (keySuffix == null || keySuffix.isEmpty()) {
            return "";
        }
        return legacyKeyboardPrefs.getString(MyAdapter.TEXT_KEY_PREFIX + keySuffix, "");
    }

    @Override
    public boolean hasLegacyButtonX(int buttonNumber) {
        return legacyFloatingPrefs.contains(LEGACY_X_POS_KEY_PREFIX + buttonNumber);
    }

    @Override
    public int getLegacyButtonX(int buttonNumber, int defaultValue) {
        return legacyFloatingPrefs.getInt(LEGACY_X_POS_KEY_PREFIX + buttonNumber, defaultValue);
    }

    @Override
    public boolean hasLegacyButtonY(int buttonNumber) {
        return legacyFloatingPrefs.contains(LEGACY_Y_POS_KEY_PREFIX + buttonNumber);
    }

    @Override
    public int getLegacyButtonY(int buttonNumber, int defaultValue) {
        return legacyFloatingPrefs.getInt(LEGACY_Y_POS_KEY_PREFIX + buttonNumber, defaultValue);
    }
}
