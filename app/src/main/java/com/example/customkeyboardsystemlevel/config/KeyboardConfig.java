package com.example.customkeyboardsystemlevel.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class KeyboardConfig {
    public static final int CURRENT_SCHEMA_VERSION = 1;

    private final int schemaVersion;
    private final List<KeyboardLayoutConfig> layouts;
    private final Map<Orientation, String> activeLayoutIds;

    public KeyboardConfig(
            int schemaVersion,
            List<KeyboardLayoutConfig> layouts,
            Map<Orientation, String> activeLayoutIds
    ) {
        this.schemaVersion = schemaVersion > 0 ? schemaVersion : CURRENT_SCHEMA_VERSION;
        this.layouts = new ArrayList<>();
        if (layouts != null) {
            for (KeyboardLayoutConfig layout : layouts) {
                if (layout != null) {
                    this.layouts.add(layout.copy());
                }
            }
        }
        this.activeLayoutIds = new EnumMap<>(Orientation.class);
        if (activeLayoutIds != null) {
            for (Map.Entry<Orientation, String> entry : activeLayoutIds.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null && !entry.getValue().trim().isEmpty()) {
                    this.activeLayoutIds.put(entry.getKey(), entry.getValue().trim());
                }
            }
        }
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public List<KeyboardLayoutConfig> getLayouts() {
        return Collections.unmodifiableList(layouts);
    }

    public List<KeyboardLayoutConfig> getLayoutsForOrientation(Orientation orientation) {
        List<KeyboardLayoutConfig> matching = new ArrayList<>();
        if (orientation == null) {
            return matching;
        }
        for (KeyboardLayoutConfig layout : layouts) {
            if (layout.getOrientation() == orientation) {
                matching.add(layout);
            }
        }
        return matching;
    }

    public KeyboardLayoutConfig findLayoutById(String layoutId) {
        if (layoutId == null) {
            return null;
        }
        for (KeyboardLayoutConfig layout : layouts) {
            if (layoutId.equals(layout.getId())) {
                return layout;
            }
        }
        return null;
    }

    public Map<Orientation, String> getActiveLayoutIds() {
        return Collections.unmodifiableMap(new EnumMap<>(activeLayoutIds));
    }

    public String getActiveLayoutId(Orientation orientation) {
        if (orientation == null) {
            return null;
        }
        return activeLayoutIds.get(orientation);
    }

    public KeyboardLayoutConfig getActiveLayout(Orientation orientation) {
        if (orientation == null) {
            return null;
        }
        String activeId = activeLayoutIds.get(orientation);
        if (activeId != null) {
            KeyboardLayoutConfig active = findLayoutById(activeId);
            if (active != null && active.getOrientation() == orientation) {
                return active;
            }
        }
        List<KeyboardLayoutConfig> forOrientation = getLayoutsForOrientation(orientation);
        return forOrientation.isEmpty() ? null : forOrientation.get(0);
    }

    public KeyboardConfig copy() {
        return new KeyboardConfig(schemaVersion, layouts, activeLayoutIds);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof KeyboardConfig)) {
            return false;
        }
        KeyboardConfig that = (KeyboardConfig) o;
        return schemaVersion == that.schemaVersion
                && Objects.equals(layouts, that.layouts)
                && Objects.equals(activeLayoutIds, that.activeLayoutIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(schemaVersion, layouts, activeLayoutIds);
    }
}
