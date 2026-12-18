package com.example.customkeyboardsystemlevel.config;

/**
 * Borde lateral que permanece fijo cuando el botón «Sugerencia» cambia su ancho automáticamente.
 */
public enum SuggestionAnchorEdge {
    LEFT,
    RIGHT;

    public static SuggestionAnchorEdge fromName(String name, SuggestionAnchorEdge fallback) {
        if (name == null) {
            return fallback;
        }
        String trimmed = name.trim();
        if (trimmed.isEmpty()) {
            return fallback;
        }
        for (SuggestionAnchorEdge edge : values()) {
            if (edge.name().equalsIgnoreCase(trimmed)) {
                return edge;
            }
        }
        return fallback;
    }
}
