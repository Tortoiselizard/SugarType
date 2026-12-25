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

    public String exportConfigJson() {
        return ConfigImportExport.exportConfig(load());
    }

    public ConfigImportExport.ImportResult importConfigJson(String json) {
        ConfigImportExport.ImportResult result = ConfigImportExport.parseAndValidate(json);
        if (result.isSuccess()) {
            save(result.getConfig());
        }
        return result;
    }

    public LayerConfig addLayer(Orientation orientation, String name) {
        return addLayer(orientation, null, name, LayerType.NORMAL);
    }

    public LayerConfig addLayer(Orientation orientation, String layoutId, String name) {
        return addLayer(orientation, layoutId, name, LayerType.NORMAL);
    }

    public LayerConfig addLayer(Orientation orientation, String name, LayerType type) {
        return addLayer(orientation, null, name, type);
    }

    public LayerConfig addLayer(
            Orientation orientation,
            String layoutId,
            String name,
            LayerType type
    ) {
        return addLayer(orientation, layoutId, name, type, null);
    }

    public LayerConfig addLayer(
            Orientation orientation,
            String layoutId,
            String name,
            LayerType type,
            String sourceLayerId
    ) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig targetLayout = LayoutManager.resolveLayout(config, orientation, layoutId);
        LayerConfig created = LayerManager.addLayer(targetLayout, name, type, sourceLayerId);
        if (created == null) {
            return null;
        }
        save(config);
        return created;
    }

    public boolean updateTrackpadPanel(
            Orientation orientation,
            String layerId,
            int x,
            int y,
            int widthDp,
            int heightDp
    ) {
        return updateTrackpadPanel(orientation, null, layerId, x, y, widthDp, heightDp);
    }

    public boolean updateTrackpadPanel(
            Orientation orientation,
            String layoutId,
            String layerId,
            int x,
            int y,
            int widthDp,
            int heightDp
    ) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig targetLayout = LayoutManager.resolveLayout(config, orientation, layoutId);
        boolean updated = LayerManager.updateTrackpadPanel(
                targetLayout,
                layerId,
                x,
                y,
                widthDp,
                heightDp
        );
        if (!updated) {
            return false;
        }
        save(config);
        return true;
    }

    public boolean updateTrackpadSwitchButton(
            Orientation orientation,
            String layerId,
            int x,
            int y,
            int widthDp,
            int heightDp
    ) {
        return updateTrackpadSwitchButton(orientation, null, layerId, x, y, widthDp, heightDp);
    }

    public boolean updateTrackpadSwitchButton(
            Orientation orientation,
            String layoutId,
            String layerId,
            int x,
            int y,
            int widthDp,
            int heightDp
    ) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig targetLayout = LayoutManager.resolveLayout(config, orientation, layoutId);
        boolean updated = LayerManager.updateTrackpadSwitchButton(
                targetLayout,
                layerId,
                x,
                y,
                widthDp,
                heightDp
        );
        if (!updated) {
            return false;
        }
        save(config);
        return true;
    }

    public boolean updateTrackpadButtons(
            Orientation orientation,
            String layerId,
            List<ButtonConfig> buttons
    ) {
        return updateTrackpadButtons(orientation, null, layerId, buttons);
    }

    public boolean updateTrackpadButtons(
            Orientation orientation,
            String layoutId,
            String layerId,
            List<ButtonConfig> buttons
    ) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig targetLayout = LayoutManager.resolveLayout(config, orientation, layoutId);
        boolean updated = LayerManager.updateTrackpadButtons(targetLayout, layerId, buttons);
        if (!updated) {
            return false;
        }
        save(config);
        return true;
    }

    public boolean renameLayer(Orientation orientation, String layerId, String newName) {
        return renameLayer(orientation, null, layerId, newName);
    }

    public boolean renameLayer(Orientation orientation, String layoutId, String layerId, String newName) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig targetLayout = LayoutManager.resolveLayout(config, orientation, layoutId);
        boolean renamed = LayerManager.renameLayer(targetLayout, layerId, newName);
        if (!renamed) {
            return false;
        }
        save(config);
        return true;
    }

    public boolean deleteLayer(Orientation orientation, String layerId) {
        return deleteLayer(orientation, null, layerId);
    }

    public boolean deleteLayer(Orientation orientation, String layoutId, String layerId) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig targetLayout = LayoutManager.resolveLayout(config, orientation, layoutId);
        boolean deleted = LayerManager.deleteLayer(targetLayout, layerId);
        if (!deleted) {
            return false;
        }
        save(config);
        return true;
    }

    public KeyboardLayoutConfig addLayout(Orientation orientation, String name) {
        KeyboardConfig config = load();
        KeyboardLayoutConfig created = LayoutManager.addLayout(config, orientation, name);
        if (created == null) {
            return null;
        }
        save(config);
        return created;
    }

    public boolean renameLayout(String layoutId, String newName) {
        KeyboardConfig config = load();
        boolean renamed = LayoutManager.renameLayout(config, layoutId, newName);
        if (!renamed) {
            return false;
        }
        save(config);
        return true;
    }

    public boolean setActiveLayout(Orientation orientation, String layoutId) {
        KeyboardConfig config = load();
        boolean updated = LayoutManager.setActiveLayout(config, orientation, layoutId);
        if (!updated) {
            return false;
        }
        save(config);
        return true;
    }

    public boolean deleteLayout(Orientation orientation, String layoutId) {
        KeyboardConfig config = load();
        boolean deleted = LayoutManager.deleteLayout(config, orientation, layoutId);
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
