package com.example.customkeyboardsystemlevel.config;

public enum LayerType {
    NORMAL,
    TRACKPAD;

    public static LayerType fromName(String name) {
        return fromName(name, NORMAL);
    }

    public static LayerType fromName(String name, LayerType fallback) {
        if (name == null || name.trim().isEmpty()) {
            return fallback;
        }
        try {
            return LayerType.valueOf(name.trim());
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
