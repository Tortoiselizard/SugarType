package com.example.customkeyboardsystemlevel;

import java.util.List;

/**
 * Regla pura de Java para decidir qué texto y qué tamaño de letra muestra
 * un botón con acción «Sugerencia» (SUG-82), sin dependencia de Android.
 * Nunca escribe texto tecleado ni sugerido en logs.
 */
public final class SuggestionDisplayPolicy {

    public static final float MIN_SUGGESTION_TEXT_SIZE_SP = 9.0f;
    public static final float MAX_SUGGESTION_TEXT_SIZE_SP = 18.0f;
    public static final int SUGGESTION_HORIZONTAL_PADDING_DP = 5;
    private static final float REFERENCE_BUTTON_SIZE_DP = 60.0f;
    private static final int MIN_BUTTON_SIZE_DP = 36;

    private SuggestionDisplayPolicy() {
    }

    /**
     * Devuelve la mejor palabra sugerida (1 resultado) si el campo permite sugerencias,
     * no hay selección activa y hay una palabra en curso; de lo contrario devuelve cadena vacía.
     */
    public static String resolveBestSuggestion(
            WordPrefixPredictor predictor,
            UserWordDictionary userDictionary,
            boolean suggestionsAllowed,
            boolean hasSelection,
            String currentWord
    ) {
        if (!suggestionsAllowed || hasSelection || predictor == null || currentWord == null || currentWord.isEmpty()) {
            return "";
        }
        List<String> results = predictor.suggest(currentWord, 1, userDictionary);
        if (results == null || results.isEmpty()) {
            return "";
        }
        String best = results.get(0);
        return best != null ? best : "";
    }

    public static String resolveBestSuggestion(
            WordPrefixPredictor predictor,
            boolean suggestionsAllowed,
            boolean hasSelection,
            String currentWord
    ) {
        return resolveBestSuggestion(predictor, null, suggestionsAllowed, hasSelection, currentWord);
    }

    public static String resolveBestSuggestion(
            WordPrefixPredictor predictor,
            boolean suggestionsAllowed,
            String currentWord
    ) {
        return resolveBestSuggestion(predictor, suggestionsAllowed, false, currentWord);
    }

    /**
     * Indica si el botón debe pintarse con formato de sugerencia (una línea con elipsis
     * y tamaño adaptado) o con su formato normal de tecla.
     */
    public static boolean shouldUseSuggestionPresentation(boolean isSuggestionAction, boolean isEditing) {
        return isSuggestionAction && !isEditing;
    }

    /**
     * Decide el texto visible del botón:
     * - Si no es botón de sugerencia o está en modo edición: su etiqueta normal (ej. "✦").
     * - Si es botón de sugerencia en uso normal: la sugerencia actual (o vacío si no hay).
     */
    public static String resolveDisplayText(
            boolean isSuggestionAction,
            boolean isEditing,
            String baseLabel,
            String currentSuggestion
    ) {
        if (!shouldUseSuggestionPresentation(isSuggestionAction, isEditing)) {
            return baseLabel != null ? baseLabel : "";
        }
        return currentSuggestion != null ? currentSuggestion : "";
    }

    /**
     * Calcula el tamaño de letra en sp para que la sugerencia quepa cómodamente en un botón
     * circular de tamaño fijo (sin agrandarlo), reduciéndola progresivamente para palabras largas.
     */
    public static float calculateSuggestionTextSizeSp(int buttonSizeDp, String suggestion) {
        int safeSizeDp = Math.max(MIN_BUTTON_SIZE_DP, buttonSizeDp);
        int length = suggestion != null ? suggestion.length() : 0;

        float baseSp;
        if (length == 0) {
            baseSp = 13.0f;
        } else if (length <= 3) {
            baseSp = 14.0f;
        } else if (length <= 5) {
            baseSp = 13.0f;
        } else if (length <= 7) {
            baseSp = 11.5f;
        } else if (length <= 9) {
            baseSp = 10.5f;
        } else {
            baseSp = 9.5f;
        }

        float scaled = baseSp * (safeSizeDp / REFERENCE_BUTTON_SIZE_DP);
        float clamped = Math.max(MIN_SUGGESTION_TEXT_SIZE_SP, Math.min(MAX_SUGGESTION_TEXT_SIZE_SP, scaled));
        return Math.round(clamped * 2.0f) / 2.0f;
    }
}
