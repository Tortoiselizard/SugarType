package com.example.customkeyboardsystemlevel.config;

public interface ConfigStorage {
    String getConfigJson();

    void saveConfigJson(String json);

    int getMigratedVersion();

    void setMigratedVersion(int version);

    // Solo lectura de claves heredadas para garantizar que la migración nunca las borre ni modifique.
    String getLegacyDataList();

    String getLegacyItemText(String keySuffix);

    boolean hasLegacyButtonX(int buttonNumber);

    int getLegacyButtonX(int buttonNumber, int defaultValue);

    boolean hasLegacyButtonY(int buttonNumber);

    int getLegacyButtonY(int buttonNumber, int defaultValue);
}
