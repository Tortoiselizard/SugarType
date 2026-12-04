package com.example.customkeyboardsystemlevel.config;

public enum Orientation {
    PORTRAIT,
    LANDSCAPE;

    public static Orientation fromName(String name, Orientation fallback) {
        if (name == null || name.isEmpty()) {
            return fallback;
        }
        try {
            return Orientation.valueOf(name);
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }
}
