package com.example.customkeyboardsystemlevel.config;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class LayerConfig {
    public static final String TRACKPAD_SWITCH_BUTTON_ID = "trackpad_switch";
    public static final int DEFAULT_TRACKPAD_SWITCH_X = 40;
    public static final int DEFAULT_TRACKPAD_SWITCH_Y = 140;

    private final String id;
    private String name;
    private LayerType type;
    private TrackpadPanelConfig trackpadPanel;
    private ButtonConfig trackpadSwitchButton;
    private final Map<String, Map<GestureType, KeyAction>> buttonActions;

    public LayerConfig(String id, String name) {
        this(id, name, null, LayerType.NORMAL, null, null);
    }

    public LayerConfig(
            String id,
            String name,
            Map<String, Map<GestureType, KeyAction>> buttonActions
    ) {
        this(id, name, buttonActions, LayerType.NORMAL, null, null);
    }

    public LayerConfig(
            String id,
            String name,
            Map<String, Map<GestureType, KeyAction>> buttonActions,
            LayerType type,
            TrackpadPanelConfig trackpadPanel,
            ButtonConfig trackpadSwitchButton
    ) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("LayerConfig id must not be empty");
        }
        this.id = id.trim();
        this.name = (name == null || name.trim().isEmpty()) ? this.id : name.trim();
        this.type = type != null ? type : LayerType.NORMAL;
        if (this.type == LayerType.TRACKPAD) {
            this.trackpadPanel = trackpadPanel != null
                    ? trackpadPanel.copy()
                    : TrackpadPanelConfig.defaultConfig();
            this.trackpadSwitchButton = trackpadSwitchButton != null
                    ? trackpadSwitchButton.copy()
                    : defaultTrackpadSwitchButton();
        } else {
            this.trackpadPanel = trackpadPanel != null ? trackpadPanel.copy() : null;
            this.trackpadSwitchButton = trackpadSwitchButton != null
                    ? trackpadSwitchButton.copy()
                    : null;
        }
        this.buttonActions = new LinkedHashMap<>();
        if (buttonActions != null) {
            for (Map.Entry<String, Map<GestureType, KeyAction>> entry : buttonActions.entrySet()) {
                String buttonId = entry.getKey();
                Map<GestureType, KeyAction> gestures = entry.getValue();
                if (buttonId == null || buttonId.trim().isEmpty() || gestures == null) {
                    continue;
                }
                for (Map.Entry<GestureType, KeyAction> gestureEntry : gestures.entrySet()) {
                    setAction(buttonId, gestureEntry.getKey(), gestureEntry.getValue());
                }
            }
        }
    }

    public static ButtonConfig defaultTrackpadSwitchButton() {
        return new ButtonConfig(
                TRACKPAD_SWITCH_BUTTON_ID,
                DEFAULT_TRACKPAD_SWITCH_X,
                DEFAULT_TRACKPAD_SWITCH_Y
        );
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.trim().isEmpty()) {
            this.name = name.trim();
        }
    }

    public LayerType getType() {
        return type;
    }

    public boolean isTrackpad() {
        return type == LayerType.TRACKPAD;
    }

    public void setType(LayerType type) {
        this.type = type != null ? type : LayerType.NORMAL;
        if (this.type == LayerType.TRACKPAD) {
            if (this.trackpadPanel == null) {
                this.trackpadPanel = TrackpadPanelConfig.defaultConfig();
            }
            if (this.trackpadSwitchButton == null) {
                this.trackpadSwitchButton = defaultTrackpadSwitchButton();
            }
        }
    }

    public TrackpadPanelConfig getTrackpadPanel() {
        return trackpadPanel;
    }

    public void setTrackpadPanel(TrackpadPanelConfig trackpadPanel) {
        if (trackpadPanel != null) {
            this.trackpadPanel = trackpadPanel.copy();
        } else if (this.type == LayerType.TRACKPAD) {
            this.trackpadPanel = TrackpadPanelConfig.defaultConfig();
        } else {
            this.trackpadPanel = null;
        }
    }

    public ButtonConfig getTrackpadSwitchButton() {
        return trackpadSwitchButton;
    }

    public void setTrackpadSwitchButton(ButtonConfig trackpadSwitchButton) {
        if (trackpadSwitchButton != null) {
            this.trackpadSwitchButton = trackpadSwitchButton.copy();
        } else if (this.type == LayerType.TRACKPAD) {
            this.trackpadSwitchButton = defaultTrackpadSwitchButton();
        } else {
            this.trackpadSwitchButton = null;
        }
    }

    public KeyAction getAction(String buttonId, GestureType gesture) {
        if (buttonId == null || gesture == null) {
            return KeyAction.none();
        }
        Map<GestureType, KeyAction> gestures = buttonActions.get(buttonId);
        if (gestures == null) {
            return KeyAction.none();
        }
        KeyAction action = gestures.get(gesture);
        return action != null ? action : KeyAction.none();
    }

    public void setAction(String buttonId, GestureType gesture, KeyAction action) {
        if (buttonId == null || buttonId.trim().isEmpty() || gesture == null) {
            return;
        }
        String normalizedId = buttonId.trim();
        if (action == null || action.isNone()) {
            Map<GestureType, KeyAction> gestures = buttonActions.get(normalizedId);
            if (gestures != null) {
                gestures.remove(gesture);
                if (gestures.isEmpty()) {
                    buttonActions.remove(normalizedId);
                }
            }
            return;
        }
        Map<GestureType, KeyAction> gestures = buttonActions.get(normalizedId);
        if (gestures == null) {
            gestures = new EnumMap<>(GestureType.class);
            buttonActions.put(normalizedId, gestures);
        }
        gestures.put(gesture, action.copy());
    }

    public Map<String, Map<GestureType, KeyAction>> getButtonActions() {
        Map<String, Map<GestureType, KeyAction>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Map<GestureType, KeyAction>> entry : buttonActions.entrySet()) {
            result.put(entry.getKey(), Collections.unmodifiableMap(new EnumMap<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(result);
    }

    public LayerConfig copy() {
        return new LayerConfig(id, name, buttonActions, type, trackpadPanel, trackpadSwitchButton);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LayerConfig)) {
            return false;
        }
        LayerConfig that = (LayerConfig) o;
        return Objects.equals(id, that.id)
                && Objects.equals(name, that.name)
                && type == that.type
                && Objects.equals(trackpadPanel, that.trackpadPanel)
                && Objects.equals(trackpadSwitchButton, that.trackpadSwitchButton)
                && Objects.equals(buttonActions, that.buttonActions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, type, trackpadPanel, trackpadSwitchButton, buttonActions);
    }
}
