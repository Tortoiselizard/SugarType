package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

/**
 * Reglas puras (sin dependencias de Android) para el dictado por voz en botones del teclado:
 * - Bloquea campos de contraseña (texto, visibles, web y numéricos/PIN) y campos sin conexión activa.
 * - Detecta si un botón tiene asignada la acción {@link ActionType#VOICE_DICTATION} en toque,
 *   mantener o cualquiera de las 8 direcciones.
 * - Ilumina el botón únicamente mientras escucha en modo {@code WORKING} (nunca en {@code EDITING}).
 */
public final class VoiceDictationPolicy {

    public enum FieldStatus {
        ALLOWED,
        PASSWORD_BLOCKED,
        UNAVAILABLE
    }

    private VoiceDictationPolicy() {
    }

    public static boolean isPasswordInputType(int inputType) {
        if (inputType == SuggestionPolicy.INPUT_TYPE_NULL) {
            return false;
        }
        int inputClass = inputType & SuggestionPolicy.INPUT_TYPE_MASK_CLASS;
        int variation = inputType & SuggestionPolicy.INPUT_TYPE_MASK_VARIATION;
        if (inputClass == SuggestionPolicy.INPUT_TYPE_CLASS_TEXT) {
            return variation == SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_PASSWORD
                    || variation == SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || variation == SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_WEB_PASSWORD;
        }
        if (inputClass == SuggestionPolicy.INPUT_TYPE_CLASS_NUMBER) {
            return variation == SuggestionPolicy.INPUT_TYPE_NUMBER_VARIATION_PASSWORD;
        }
        return false;
    }

    public static FieldStatus evaluateField(
            boolean hasEditorInfo,
            boolean hasInputConnection,
            int inputType
    ) {
        if (!hasEditorInfo || !hasInputConnection || inputType == SuggestionPolicy.INPUT_TYPE_NULL) {
            return FieldStatus.UNAVAILABLE;
        }
        if (isPasswordInputType(inputType)) {
            return FieldStatus.PASSWORD_BLOCKED;
        }
        return FieldStatus.ALLOWED;
    }

    public static boolean canDictate(
            boolean hasEditorInfo,
            boolean hasInputConnection,
            int inputType
    ) {
        return evaluateField(hasEditorInfo, hasInputConnection, inputType) == FieldStatus.ALLOWED;
    }

    public static boolean hasVoiceDictationAction(LayerConfig layer, String buttonValue) {
        if (layer == null || buttonValue == null || buttonValue.trim().isEmpty()) {
            return false;
        }
        for (GestureType gesture : GestureType.values()) {
            KeyAction action = layer.getAction(buttonValue, gesture);
            if (action != null && action.getType() == ActionType.VOICE_DICTATION) {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldHighlightButton(
            boolean hasVoiceDictationAction,
            boolean isListening,
            boolean isEditing
    ) {
        return hasVoiceDictationAction && isListening && !isEditing;
    }

    public static boolean shouldCancelOnButtonState(boolean isEditing) {
        return isEditing;
    }

    public static boolean shouldAllowListeningInState(
            boolean requestedListening,
            boolean isEditing
    ) {
        return requestedListening && !isEditing;
    }
}
