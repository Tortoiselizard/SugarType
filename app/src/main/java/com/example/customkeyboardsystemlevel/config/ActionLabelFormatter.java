package com.example.customkeyboardsystemlevel.config;

/**
 * Formatea acciones de gestos para mostrar etiquetas cortas en teclas flotantes
 * y resúmenes legibles en la lista de configuración.
 * Nunca escribe en Log para preservar la privacidad del teclado.
 */
public final class ActionLabelFormatter {

    public static final String SUMMARY_NONE = "Sin acción";
    public static final String SUMMARY_DELETED_LAYER = "Capa: (eliminada)";
    public static final String SUMMARY_HIDE_KEYBOARD = "Ocultar teclado";
    public static final String SUMMARY_REPEAT_PRIMARY = "Repetir tecla";
    public static final String SUMMARY_SUGGESTION = "Sugerencia";
    public static final String SUMMARY_SWIPE_TYPING_MODE = "Modo trazo";
    public static final String SUMMARY_VOICE_DICTATION = "Dictado por voz";
    public static final String SUMMARY_CLIPBOARD = "Portapapeles";
    public static final String LABEL_HIDE_KEYBOARD = "▼";
    public static final String LABEL_SUGGESTION = "✦";
    public static final String LABEL_SWIPE_TYPING_MODE = "〰";
    public static final String LABEL_VOICE_DICTATION = "🎤";
    public static final String LABEL_CLIPBOARD = "📋";
    private static final int MAX_SHORT_LAYER_NAME_LEN = 5;
    private static final int MAX_HINT_LABEL_LEN = 4;
    private static final int MAX_HINT_LAYER_NAME_LEN = 4;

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
            case HIDE_KEYBOARD:
                return LABEL_HIDE_KEYBOARD;
            case SUGGESTION:
                return LABEL_SUGGESTION;
            case SWIPE_TYPING_MODE:
                return LABEL_SWIPE_TYPING_MODE;
            case VOICE_DICTATION:
                return LABEL_VOICE_DICTATION;
            case CLIPBOARD:
                return LABEL_CLIPBOARD;
            case REPEAT_PRIMARY:
            case NONE:
            default:
                return fallback;
        }
    }

    /**
     * Etiqueta ultracorta para las mini-etiquetas periféricas de gestos direccionales (SUG-59).
     * Devuelve cadena vacía si no hay acción o si la capa destino fue eliminada.
     */
    public static String formatDirectionalHintLabel(KeyAction action) {
        return formatDirectionalHintLabel(action, null);
    }

    /**
     * Etiqueta ultracorta para las mini-etiquetas periféricas resolviendo capas cuando aplica.
     */
    public static String formatDirectionalHintLabel(
            KeyAction action,
            KeyboardLayoutConfig layout
    ) {
        ActionType type = effectiveType(action);
        if (type == ActionType.NONE) {
            return "";
        }
        String value = action.getValue();
        switch (type) {
            case TEXT:
                if (value == null || value.isEmpty()) {
                    return "";
                }
                if (" ".equals(value)) {
                    return "␣";
                }
                return truncateDirectionalHint(value);
            case KEY:
                return formatDirectionalKeyHint(value);
            case MODIFIER:
                ModifierKey mod = ModifierKey.findByName(value);
                if (mod == ModifierKey.SHIFT) {
                    return "⇧";
                }
                if (mod != null) {
                    return truncateDirectionalHint(mod.getLabel());
                }
                return value == null || value.isEmpty() ? "" : truncateDirectionalHint(value);
            case LAYER_SWITCH:
                if (layout != null) {
                    LayerConfig target = layout.findLayerById(value);
                    if (target == null) {
                        return "";
                    }
                    return formatShortHintLayerName(target.getName());
                }
                return formatShortHintLayerName(value);
            case HIDE_KEYBOARD:
                return LABEL_HIDE_KEYBOARD;
            case SUGGESTION:
                return LABEL_SUGGESTION;
            case SWIPE_TYPING_MODE:
                return LABEL_SWIPE_TYPING_MODE;
            case VOICE_DICTATION:
                return LABEL_VOICE_DICTATION;
            case CLIPBOARD:
                return LABEL_CLIPBOARD;
            case REPEAT_PRIMARY:
            case NONE:
            default:
                return "";
        }
    }

    private static String formatDirectionalKeyHint(String value) {
        KeyCatalog.SpecialKey key = KeyCatalog.findByName(value);
        if (key != null) {
            switch (key.getCodeName()) {
                case "KEYCODE_SPACE":
                    return "␣";
                case "KEYCODE_DEL":
                    return "⌫";
                case "KEYCODE_ENTER":
                    return "↵";
                case "KEYCODE_FORWARD_DEL":
                    return "⌦";
                case "KEYCODE_TAB":
                    return "⇥";
                default:
                    return truncateDirectionalHint(key.getShortLabel());
            }
        }
        return value == null || value.isEmpty() ? "" : truncateDirectionalHint(value);
    }

    private static String formatShortHintLayerName(String layerName) {
        if (layerName == null) {
            return "";
        }
        String trimmed = layerName.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        if (trimmed.length() > MAX_HINT_LAYER_NAME_LEN) {
            return trimmed.substring(0, MAX_HINT_LAYER_NAME_LEN - 1) + ".";
        }
        return trimmed;
    }

    private static String truncateDirectionalHint(String label) {
        if (label == null || label.isEmpty()) {
            return "";
        }
        if (label.length() > MAX_HINT_LABEL_LEN) {
            return label.substring(0, MAX_HINT_LABEL_LEN - 1) + "…";
        }
        return label;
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
            case HIDE_KEYBOARD:
                return SUMMARY_HIDE_KEYBOARD;
            case REPEAT_PRIMARY:
                return SUMMARY_REPEAT_PRIMARY;
            case SUGGESTION:
                return SUMMARY_SUGGESTION;
            case SWIPE_TYPING_MODE:
                return SUMMARY_SWIPE_TYPING_MODE;
            case VOICE_DICTATION:
                return SUMMARY_VOICE_DICTATION;
            case CLIPBOARD:
                return SUMMARY_CLIPBOARD;
            case NONE:
            default:
                return SUMMARY_NONE;
        }
    }
}
