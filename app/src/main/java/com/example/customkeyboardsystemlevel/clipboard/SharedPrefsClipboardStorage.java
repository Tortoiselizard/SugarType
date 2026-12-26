package com.example.customkeyboardsystemlevel.clipboard;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Dedicated SharedPreferences storage for clipboard history, isolated from keyboard layout prefs.
 */
public final class SharedPrefsClipboardStorage implements ClipboardStorage {
    public static final String CLIPBOARD_PREFS_NAME = "SugarTypeClipboardPrefs";
    public static final String KEY_CLIPBOARD_HISTORY_JSON = "clipboard_history_json";

    private final SharedPreferences prefs;

    public SharedPrefsClipboardStorage(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context must not be null");
        }
        Context appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(CLIPBOARD_PREFS_NAME, Context.MODE_PRIVATE);
    }

    @Override
    public String getHistoryJson() {
        return prefs.getString(KEY_CLIPBOARD_HISTORY_JSON, null);
    }

    @Override
    public void saveHistoryJson(String json) {
        prefs.edit().putString(KEY_CLIPBOARD_HISTORY_JSON, json).apply();
    }
}
