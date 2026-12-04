package com.example.customkeyboardsystemlevel.config;

import android.content.Context;
import android.content.res.Configuration;

import java.util.List;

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

    public LayerConfig addLayer(Orientation orientation, String name) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig activeLayout = resolveActiveLayout(config, orientation);
        LayerConfig created = LayerManager.addLayer(activeLayout, name);
        if (created == null) {
            return null;
        }
        save(config);
        return created;
    }

    public boolean renameLayer(Orientation orientation, String layerId, String newName) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig activeLayout = resolveActiveLayout(config, orientation);
        boolean renamed = LayerManager.renameLayer(activeLayout, layerId, newName);
        if (!renamed) {
            return false;
        }
        save(config);
        return true;
    }

    public boolean deleteLayer(Orientation orientation, String layerId) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig activeLayout = resolveActiveLayout(config, orientation);
        boolean deleted = LayerManager.deleteLayer(activeLayout, layerId);
        if (!deleted) {
            return false;
        }
        save(config);
        return true;
    }

    public static Orientation resolveOrientation(Context context) {
        if (context != null && context.getResources() != null
                && context.getResources().getConfiguration() != null
                && context.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE) {
            return Orientation.LANDSCAPE;
        }
        return Orientation.PORTRAIT;
    }

    public static KeyboardLayoutConfig resolveActiveLayout(KeyboardConfig config, Orientation orientation) {
        if (config == null) {
            return null;
        }
        KeyboardLayoutConfig active = config.getActiveLayout(orientation);
        if (active != null) {
            return active;
        }
        active = config.getActiveLayout(Orientation.PORTRAIT);
        if (active != null) {
            return active;
        }
        List<KeyboardLayoutConfig> layouts = config.getLayouts();
        return layouts.isEmpty() ? null : layouts.get(0);
    }
}
