package com.example.customkeyboardsystemlevel.clipboard;

/**
 * Storage abstraction for persisting serialized clipboard history independently from keyboard config.
 */
public interface ClipboardStorage {
    String getHistoryJson();

    void saveHistoryJson(String json);
}
