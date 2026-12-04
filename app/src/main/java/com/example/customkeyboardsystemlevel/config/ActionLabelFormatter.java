package com.example.customkeyboardsystemlevel.config;

/**
 * Formatea acciones de gestos para mostrar etiquetas cortas en teclas flotantes
 * y resúmenes legibles en la lista de configuración.
 * Nunca escribe en Log para preservar la privacidad del teclado.
 */
public final class ActionLabelFormatter {

    public static final String SUMMARY_NONE = "Sin acción";
    public static final String SUMMARY_DELETED_LAYER = "Capa: (eliminada)";
    private static final int MAX_SHORT_LAYER_NAME_LEN = 5;

    private ActionLabelFormatter() {
    }

    /**
     * Devuelve el tipo efectivo para estilo y presentación:
     * un TEXT vacío o una acción nula se tratan como NONE.
     */
    public static ActionType effectiveType(KeyAction action) {
        if (action == null || action.isNone()) {
            return ActionType.NONE;
        }
        if (action.getType() == ActionType.TEXT && action.getValue().isEmpty()) {
            return ActionType.NONE;
        }
        return action.getType();
    }

    /**
     * Etiqueta corta para la tecla flotante (ej. "b", "Esc", "←", "Ctrl", o el número del botón).
     */
    public static String formatButtonLabel(KeyAction action, String fallbackButtonNumber) {
        return formatButtonLabel(action, fallbackButtonNumber, null);
    }

    /**
     * Etiqueta corta para la tecla flotante resolviendo nombres de capas cuando aplica.
     */
    public static String formatButtonLabel(
            KeyAction action,
            String fallbackButtonNumber,
            KeyboardLayoutConfig layout
    ) {
        String fallback = fallbackButtonNumber != null ? fallbackButtonNumber : "";
        ActionType type = effectiveType(action);
        if (type == ActionType.NONE) {
            return fallback;
        }
        String value = action.getValue();
        switch (type) {
            case TEXT:
                return value.isEmpty() ? fallback : value;
            case KEY:
                KeyCatalog.SpecialKey key = KeyCatalog.findByName(value);
                if (key != null) {
                    return key.getShortLabel();
                }
                return value.isEmpty() ? fallback : value;
            case MODIFIER:
                ModifierKey mod = ModifierKey.findByName(value);
                if (mod != null) {
                    return mod.getLabel();
                }
                return value.isEmpty() ? fallback : value;
            case LAYER_SWITCH:
                if (layout != null) {
                    LayerConfig target = layout.findLayerById(value);
                    if (target == null) {
                        return fallback;
                    }
                    return formatShortLayerName(target.getName(), fallback);
                }
                return formatShortLayerName(value, fallback);
            case NONE:
            default:
                return fallback;
        }
    }

    /**
     * Recorta el nombre de una capa para que quepa en el círculo flotante (ej. "Base", "Símb.").
     */
    public static String formatShortLayerName(String layerName, String fallback) {
        String safeFallback = fallback != null ? fallback : "";
        if (layerName == null) {
            return safeFallback;
        }
        String trimmed = layerName.trim();
        if (trimmed.isEmpty()) {
            return safeFallback;
        }
        if (trimmed.length() > MAX_SHORT_LAYER_NAME_LEN) {
            return trimmed.substring(0, MAX_SHORT_LAYER_NAME_LEN - 1) + ".";
        }
        return trimmed;
    }

    /**
     * Resumen corto para el chip de la lista (ej. Sin acción, Texto: "b", Tecla: Esc, Mod: Ctrl).
     */
    public static String formatListSummary(KeyAction action) {
        return formatListSummary(action, null);
    }

    /**
     * Resumen corto para el chip de la lista resolviendo el nombre real de la capa destino.
     */
    public static String formatListSummary(KeyAction action, KeyboardLayoutConfig layout) {
        ActionType type = effectiveType(action);
        if (type == ActionType.NONE) {
            return SUMMARY_NONE;
        }
        String value = action.getValue();
        switch (type) {
            case TEXT:
                return "Texto: \"" + value + "\"";
            case KEY:
                KeyCatalog.SpecialKey key = KeyCatalog.findByName(value);
                String keyLabel = key != null ? key.getShortLabel() : (value.isEmpty() ? "?" : value);
                return "Tecla: " + keyLabel;
            case MODIFIER:
                ModifierKey mod = ModifierKey.findByName(value);
                String modLabel = mod != null ? mod.getLabel() : (value.isEmpty() ? "?" : value);
                return "Mod: " + modLabel;
            case LAYER_SWITCH:
                if (layout != null) {
                    LayerConfig target = layout.findLayerById(value);
                    return target != null ? ("Capa: " + target.getName()) : SUMMARY_DELETED_LAYER;
                }
                return value.isEmpty() ? SUMMARY_DELETED_LAYER : ("Capa: " + value);
            case NONE:
            default:
                return SUMMARY_NONE;
        }
    }
}
