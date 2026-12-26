package com.example.customkeyboardsystemlevel.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class KeyboardConfig {
    public static final int CURRENT_SCHEMA_VERSION = 1;
    public static final boolean DEFAULT_FLOATING_BUTTON_ANIMATION_ENABLED = true;
    public static final boolean DEFAULT_USER_WORD_LEARNING_ENABLED = true;
    public static final boolean DEFAULT_FLOATING_BALL_ENABLED = false;
    public static final int DEFAULT_TRACKPAD_EDGE_STRIP_DP = 24;
    public static final int MIN_TRACKPAD_EDGE_STRIP_DP = 8;
    public static final int MAX_TRACKPAD_EDGE_STRIP_DP = 64;

    private final int schemaVersion;
    private final List<KeyboardLayoutConfig> layouts;
    private final Map<Orientation, String> activeLayoutIds;
    private boolean floatingButtonAnimationEnabled;
    private boolean userWordLearningEnabled;
    private boolean floatingBallEnabled;
    private int trackpadEdgeStripDp;

    public KeyboardConfig(
            int schemaVersion,
            List<KeyboardLayoutConfig> layouts,
            Map<Orientation, String> activeLayoutIds
    ) {
        this(
                schemaVersion,
                layouts,
                activeLayoutIds,
                DEFAULT_FLOATING_BUTTON_ANIMATION_ENABLED,
                DEFAULT_USER_WORD_LEARNING_ENABLED
        );
    }

    public KeyboardConfig(
            int schemaVersion,
            List<KeyboardLayoutConfig> layouts,
            Map<Orientation, String> activeLayoutIds,
            boolean floatingButtonAnimationEnabled
    ) {
        this(
                schemaVersion,
                layouts,
                activeLayoutIds,
                floatingButtonAnimationEnabled,
                DEFAULT_USER_WORD_LEARNING_ENABLED
        );
    }

    public KeyboardConfig(
            int schemaVersion,
            List<KeyboardLayoutConfig> layouts,
            Map<Orientation, String> activeLayoutIds,
            boolean floatingButtonAnimationEnabled,
            boolean userWordLearningEnabled
    ) {
        this(
                schemaVersion,
                layouts,
                activeLayoutIds,
                floatingButtonAnimationEnabled,
                userWordLearningEnabled,
                DEFAULT_FLOATING_BALL_ENABLED
        );
    }

    public KeyboardConfig(
            int schemaVersion,
            List<KeyboardLayoutConfig> layouts,
            Map<Orientation, String> activeLayoutIds,
            boolean floatingButtonAnimationEnabled,
            boolean userWordLearningEnabled,
            boolean floatingBallEnabled
    ) {
        this(
                schemaVersion,
                layouts,
                activeLayoutIds,
                floatingButtonAnimationEnabled,
                userWordLearningEnabled,
                floatingBallEnabled,
                DEFAULT_TRACKPAD_EDGE_STRIP_DP
        );
    }

    public KeyboardConfig(
            int schemaVersion,
            List<KeyboardLayoutConfig> layouts,
            Map<Orientation, String> activeLayoutIds,
            boolean floatingButtonAnimationEnabled,
            boolean userWordLearningEnabled,
            boolean floatingBallEnabled,
            int trackpadEdgeStripDp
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
        this.floatingButtonAnimationEnabled = floatingButtonAnimationEnabled;
        this.userWordLearningEnabled = userWordLearningEnabled;
        this.floatingBallEnabled = floatingBallEnabled;
        this.trackpadEdgeStripDp = clampTrackpadEdgeStripDp(trackpadEdgeStripDp);
    }

    public static int clampTrackpadEdgeStripDp(int widthDp) {
        return Math.max(MIN_TRACKPAD_EDGE_STRIP_DP, Math.min(MAX_TRACKPAD_EDGE_STRIP_DP, widthDp));
    }

    public int getSchemaVersion() {
        return schemaVersion;
    }

    public boolean isFloatingButtonAnimationEnabled() {
        return floatingButtonAnimationEnabled;
    }

    public void setFloatingButtonAnimationEnabled(boolean floatingButtonAnimationEnabled) {
        this.floatingButtonAnimationEnabled = floatingButtonAnimationEnabled;
    }

    public boolean isUserWordLearningEnabled() {
        return userWordLearningEnabled;
    }

    public void setUserWordLearningEnabled(boolean userWordLearningEnabled) {
        this.userWordLearningEnabled = userWordLearningEnabled;
    }

    public boolean isFloatingBallEnabled() {
        return floatingBallEnabled;
    }

    public void setFloatingBallEnabled(boolean floatingBallEnabled) {
        this.floatingBallEnabled = floatingBallEnabled;
    }

    public int getTrackpadEdgeStripDp() {
        return trackpadEdgeStripDp;
    }

    public void setTrackpadEdgeStripDp(int trackpadEdgeStripDp) {
        this.trackpadEdgeStripDp = clampTrackpadEdgeStripDp(trackpadEdgeStripDp);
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

    public boolean addLayout(KeyboardLayoutConfig layout) {
        if (layout == null || findLayoutById(layout.getId()) != null) {
            return false;
        }
        layouts.add(layout.copy());
        Orientation orientation = layout.getOrientation();
        if (!activeLayoutIds.containsKey(orientation)) {
            activeLayoutIds.put(orientation, layout.getId());
        }
        return true;
    }

    public boolean setActiveLayoutId(Orientation orientation, String layoutId) {
        if (orientation == null || layoutId == null || layoutId.trim().isEmpty()) {
            return false;
        }
        String cleanId = layoutId.trim();
        KeyboardLayoutConfig target = findLayoutById(cleanId);
        if (target == null || target.getOrientation() != orientation) {
            return false;
        }
        activeLayoutIds.put(orientation, cleanId);
        return true;
    }

    public boolean removeLayout(String layoutId) {
        if (layoutId == null) {
            return false;
        }
        KeyboardLayoutConfig target = findLayoutById(layoutId);
        if (target == null) {
            return false;
        }
        Orientation orientation = target.getOrientation();
        List<KeyboardLayoutConfig> sameOrientation = getLayoutsForOrientation(orientation);
        if (sameOrientation.size() <= 1) {
            return false;
        }
        for (int i = 0; i < layouts.size(); i++) {
            if (layoutId.equals(layouts.get(i).getId())) {
                layouts.remove(i);
                break;
            }
        }
        if (layoutId.equals(activeLayoutIds.get(orientation))) {
            List<KeyboardLayoutConfig> remaining = getLayoutsForOrientation(orientation);
            if (!remaining.isEmpty()) {
                activeLayoutIds.put(orientation, remaining.get(0).getId());
            } else {
                activeLayoutIds.remove(orientation);
            }
        }
        return true;
    }

    public KeyboardConfig copy() {
        return new KeyboardConfig(
                schemaVersion,
                layouts,
                activeLayoutIds,
                floatingButtonAnimationEnabled,
                userWordLearningEnabled,
                floatingBallEnabled,
                trackpadEdgeStripDp
        );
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
                && floatingButtonAnimationEnabled == that.floatingButtonAnimationEnabled
                && userWordLearningEnabled == that.userWordLearningEnabled
                && floatingBallEnabled == that.floatingBallEnabled
                && trackpadEdgeStripDp == that.trackpadEdgeStripDp
                && Objects.equals(layouts, that.layouts)
                && Objects.equals(activeLayoutIds, that.activeLayoutIds);
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                schemaVersion,
                floatingButtonAnimationEnabled,
                userWordLearningEnabled,
                floatingBallEnabled,
                trackpadEdgeStripDp,
                layouts,
                activeLayoutIds
        );
    }
}
