package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.SuggestionAnchorEdge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Regla pura de Java para decidir qué texto y qué tamaño de letra muestra
 * un botón con acción «Sugerencia» (SUG-82), sin dependencia de Android.
 * Nunca escribe texto tecleado ni sugerido en logs.
 */
public final class SuggestionDisplayPolicy {

    public static final int DEFAULT_SUGGESTION_LIMIT = 8;
    public static final float MIN_SUGGESTION_TEXT_SIZE_SP = 9.0f;
    public static final float MAX_SUGGESTION_TEXT_SIZE_SP = 18.0f;
    public static final int SUGGESTION_HORIZONTAL_PADDING_DP = 5;
    public static final float CAPSULE_WIDTH_MULTIPLIER = 2.4f;
    public static final int CAPSULE_HORIZONTAL_PADDING_DP = 12;
    public static final int MIN_DYNAMIC_WIDTH_DP = 76;
    public static final float MIN_DYNAMIC_WIDTH_HEIGHT_MULTIPLIER = 1.25f;
    public static final int DYNAMIC_TEXT_EXTRA_BREATHING_DP = 6;
    public static final int SCREEN_EDGE_MARGIN_DP = 8;
    public static final float MAX_SCREEN_WIDTH_RATIO = 0.90f;
    public static final float DYNAMIC_SUGGESTION_BASE_TEXT_SIZE_SP = 14.0f;
    public static final float MIN_DYNAMIC_SUGGESTION_TEXT_SIZE_SP = 11.0f;
    private static final float REFERENCE_BUTTON_SIZE_DP = 60.0f;
    private static final int MIN_BUTTON_SIZE_DP = 36;

    private SuggestionDisplayPolicy() {
    }

    /**
     * Devuelve la lista ordenada de palabras sugeridas (hasta {@code limit}, sin repetidos)
     * si el campo permite sugerencias, no hay selección activa y hay una palabra en curso.
     */
    public static List<String> resolveSuggestions(
            WordPrefixPredictor predictor,
            UserWordDictionary userDictionary,
            boolean suggestionsAllowed,
            boolean hasSelection,
            String currentWord,
            int limit
    ) {
        if (!suggestionsAllowed
                || hasSelection
                || predictor == null
                || currentWord == null
                || currentWord.isEmpty()
                || limit <= 0) {
            return Collections.emptyList();
        }
        List<String> raw = predictor.suggest(currentWord, limit, userDictionary);
        if (raw == null || raw.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> deduplicated = new ArrayList<>(Math.min(limit, raw.size()));
        Set<String> seenLower = new HashSet<>();
        for (int i = 0; i < raw.size() && deduplicated.size() < limit; i++) {
            String candidate = raw.get(i);
            if (candidate == null || candidate.isEmpty()) {
                continue;
            }
            String lower = candidate.toLowerCase(Locale.ROOT);
            if (seenLower.add(lower)) {
                deduplicated.add(candidate);
            }
        }
        return deduplicated.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(deduplicated);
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
        List<String> results = resolveSuggestions(
                predictor,
                userDictionary,
                suggestionsAllowed,
                hasSelection,
                currentWord,
                1
        );
        return results.isEmpty() ? "" : results.get(0);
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

    /**
     * Calcula el ancho del botón en dp según su altura:
     * - Botón con acción «Sugerencia»: cápsula de 2.4× la altura.
     * - Resto de botones: cuadrado (1× la altura).
     */
    public static int calculateButtonWidthDp(int heightDp, boolean isSuggestionAction) {
        if (heightDp <= 0) {
            return 0;
        }
        if (isSuggestionAction) {
            return Math.round(heightDp * CAPSULE_WIDTH_MULTIPLIER);
        }
        return heightDp;
    }

    /**
     * Radio lateral de la cápsula: exactamente la mitad de su altura (en la misma unidad recibida).
     */
    public static float calculateCapsuleCornerRadius(float height) {
        return Math.max(0.0f, height) / 2.0f;
    }

    /**
     * Margen interno horizontal en dp para que el texto de la cápsula no se pegue a las curvas laterales.
     */
    public static int calculateHorizontalPaddingDp(boolean isSuggestionAction) {
        return isSuggestionAction ? CAPSULE_HORIZONTAL_PADDING_DP : 0;
    }

    /**
     * Calcula un tamaño de letra legible y estable en sp para la cápsula elástica de sugerencia
     * según la altura del botón, sin necesidad de achicar la letra por palabras largas.
     */
    public static float calculateDynamicSuggestionTextSizeSp(int buttonHeightDp) {
        int safeSizeDp = Math.max(MIN_BUTTON_SIZE_DP, buttonHeightDp);
        float scaled = DYNAMIC_SUGGESTION_BASE_TEXT_SIZE_SP * (safeSizeDp / REFERENCE_BUTTON_SIZE_DP);
        float clamped = Math.max(
                MIN_DYNAMIC_SUGGESTION_TEXT_SIZE_SP,
                Math.min(MAX_SUGGESTION_TEXT_SIZE_SP, scaled)
        );
        return Math.round(clamped * 2.0f) / 2.0f;
    }

    /**
     * Calcula el ancho automático en píxeles de la cápsula de sugerencia a partir del ancho
     * medido del texto, márgenes internos (12 dp por lado + respiro), mínimo cómodo y tope
     * seguro dentro de la pantalla.
     */
    public static int calculateDynamicWidthPx(
            float measuredTextWidthPx,
            int buttonHeightPx,
            int screenWidthPx,
            float density
    ) {
        float safeDensity = density > 0.0f ? density : 1.0f;
        int minByDp = Math.round(MIN_DYNAMIC_WIDTH_DP * safeDensity);
        int minByHeight = Math.round(Math.max(0, buttonHeightPx) * MIN_DYNAMIC_WIDTH_HEIGHT_MULTIPLIER);
        int minWidthPx = Math.max(minByDp, minByHeight);

        int maxWidthPx;
        if (screenWidthPx > 0) {
            int edgeMarginPx = Math.round(SCREEN_EDGE_MARGIN_DP * safeDensity);
            int maxByMargin = Math.max(1, screenWidthPx - (edgeMarginPx * 2));
            int maxByRatio = Math.max(1, Math.round(screenWidthPx * MAX_SCREEN_WIDTH_RATIO));
            maxWidthPx = Math.min(maxByMargin, maxByRatio);
            if (minWidthPx > maxWidthPx) {
                minWidthPx = maxWidthPx;
            }
        } else {
            maxWidthPx = Integer.MAX_VALUE;
        }

        if (measuredTextWidthPx <= 0.0f) {
            return minWidthPx;
        }

        int horizontalPaddingPx = Math.round(CAPSULE_HORIZONTAL_PADDING_DP * safeDensity) * 2;
        int breathingPx = Math.round(DYNAMIC_TEXT_EXTRA_BREATHING_DP * safeDensity);
        int desiredWidthPx = (int) Math.ceil(measuredTextWidthPx) + horizontalPaddingPx + breathingPx;
        return Math.max(minWidthPx, Math.min(maxWidthPx, desiredWidthPx));
    }

    /**
     * Calcula la coordenada horizontal X de la ventana flotante según el borde fijo elegido:
     * - LEFT: mantiene baseLeftX (crece hacia la derecha).
     * - RIGHT: mantiene baseRightX (x = baseRightX - newWidthPx, crece hacia la izquierda).
     * Siempre acota el resultado dentro de [0, screenWidthPx - newWidthPx] cuando screenWidthPx > 0.
     */
    public static int calculateAnchoredX(
            int baseLeftX,
            int baseRightX,
            int newWidthPx,
            int screenWidthPx,
            SuggestionAnchorEdge anchorEdge
    ) {
        SuggestionAnchorEdge edge = anchorEdge != null ? anchorEdge : SuggestionAnchorEdge.LEFT;
        int safeWidth = Math.max(0, newWidthPx);
        int rawX = (edge == SuggestionAnchorEdge.RIGHT)
                ? (baseRightX - safeWidth)
                : baseLeftX;
        if (screenWidthPx <= 0) {
            return Math.max(0, rawX);
        }
        int maxX = Math.max(0, screenWidthPx - safeWidth);
        return Math.max(0, Math.min(maxX, rawX));
    }
}
