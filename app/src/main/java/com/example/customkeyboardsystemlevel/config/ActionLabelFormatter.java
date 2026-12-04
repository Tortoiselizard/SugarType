package com.example.customkeyboardsystemlevel.config;

/**
 * Formatea acciones de gestos para mostrar etiquetas cortas en teclas flotantes
 * y resúmenes legibles en la lista de configuración.
 * Nunca escribe en Log para preservar la privacidad del teclado.
 */
public final class ActionLabelFormatter {

    public static final String SUMMARY_NONE = "Sin acción";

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
                return value.isEmpty() ? fallback : value;
            case NONE:
            default:
                return fallback;
        }
    }

    /**
     * Resumen corto para el chip de la lista (ej. Sin acción, Texto: "b", Tecla: Esc, Mod: Ctrl).
     */
    public static String formatListSummary(KeyAction action) {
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
                return "Capa: " + (value.isEmpty() ? "?" : value);
            case NONE:
            default:
                return SUMMARY_NONE;
        }
    }
}
