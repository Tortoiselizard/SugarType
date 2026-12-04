package com.example.customkeyboardsystemlevel.config;

import android.content.Context;

public final class KeyboardConfigRepository {
    private final ConfigStorage storage;
    private final LegacyConfigMigrator migrator;

    public KeyboardConfigRepository(Context context) {
        this(new SharedPrefsConfigStorage(context));
    }

    public KeyboardConfigRepository(ConfigStorage storage) {
        if (storage == null) {
            throw new IllegalArgumentException("ConfigStorage must not be null");
        }
        this.storage = storage;
        this.migrator = new LegacyConfigMigrator();
    }

    public KeyboardConfig load() {
        String savedJson = storage.getConfigJson();
        if (savedJson != null && !savedJson.trim().isEmpty()) {
            return KeyboardConfigSerializer.fromJson(savedJson);
        }

        KeyboardConfig initialConfig = migrator.migrateOrCreateDefault(storage);
        save(initialConfig);
        return initialConfig;
    }

    public void save(KeyboardConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("KeyboardConfig must not be null");
        }
        String json = KeyboardConfigSerializer.toJson(config);
        storage.saveConfigJson(json);
        if (storage.getMigratedVersion() < config.getSchemaVersion()) {
            storage.setMigratedVersion(config.getSchemaVersion());
        }
    }

    public boolean isMigrated() {
        return storage.getMigratedVersion() >= KeyboardConfig.CURRENT_SCHEMA_VERSION;
    }
}
