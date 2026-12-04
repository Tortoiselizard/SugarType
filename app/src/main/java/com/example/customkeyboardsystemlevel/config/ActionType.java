package com.example.customkeyboardsystemlevel.config;

public enum ActionType {
    NONE,
    TEXT,
    KEY,
    MODIFIER,
    LAYER_SWITCH;

    public static ActionType fromName(String name, ActionType fallback) {
        if (name == null || name.isEmpty()) {
            return fallback;
        }
        try {
            return ActionType.valueOf(name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
