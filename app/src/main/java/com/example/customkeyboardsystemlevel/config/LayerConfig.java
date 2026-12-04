package com.example.customkeyboardsystemlevel.config;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

public final class LayerConfig {
    private final String id;
    private String name;
    private final Map<String, Map<GestureType, KeyAction>> buttonActions;

    public LayerConfig(String id, String name) {
        this(id, name, null);
    }

    public LayerConfig(
            String id,
            String name,
            Map<String, Map<GestureType, KeyAction>> buttonActions
    ) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("LayerConfig id must not be empty");
        }
        this.id = id.trim();
        this.name = (name == null || name.trim().isEmpty()) ? this.id : name.trim();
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
        return new LayerConfig(id, name, buttonActions);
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
                && Objects.equals(buttonActions, that.buttonActions);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, buttonActions);
    }
}
