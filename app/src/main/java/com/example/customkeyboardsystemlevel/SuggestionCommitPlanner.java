package com.example.customkeyboardsystemlevel;

import java.util.Locale;

/**
 * Calcula de forma pura (sin dependencias de Android) cuántos caracteres borrar
 * antes del cursor y qué texto escribir al tocar el botón «Sugerencia» (SUG-83).
 *
 * Nunca registra ni guarda texto escrito o sugerido.
 */
public final class SuggestionCommitPlanner {

    private enum CaseStyle {
        ORIGINAL,
        CAPITALIZED,
        ALL_UPPER
    }

    public static final class CommitPlan {
        private final int deleteBeforeCount;
        private final String textToCommit;

        public CommitPlan(int deleteBeforeCount, String textToCommit) {
            this.deleteBeforeCount = deleteBeforeCount;
            this.textToCommit = textToCommit;
        }

        public int getDeleteBeforeCount() {
            return deleteBeforeCount;
        }

        public String getTextToCommit() {
            return textToCommit;
        }
    }

    private SuggestionCommitPlanner() {
    }

    /**
     * Calcula el reemplazo de {@code currentWord} por {@code suggestion} seguida de un espacio.
     * Devuelve {@code null} si falta la palabra o la sugerencia, o si la sugerencia ya no
     * corresponde al prefijo de {@code currentWord} (por ejemplo, si el cursor se movió).
     */
    public static CommitPlan plan(String currentWord, String suggestion) {
        if (currentWord == null || currentWord.isEmpty() || suggestion == null) {
            return null;
        }
        String trimmedSuggestion = suggestion.trim();
        if (trimmedSuggestion.isEmpty()) {
            return null;
        }
        String normalizedWord = WordPrefixPredictor.normalize(currentWord);
        String normalizedSuggestion = WordPrefixPredictor.normalize(trimmedSuggestion);
        if (normalizedWord.isEmpty() || normalizedSuggestion.isEmpty()) {
            return null;
        }
        if (!normalizedSuggestion.startsWith(normalizedWord)) {
            return null;
        }

        CaseStyle caseStyle = detectCaseStyle(currentWord);
        String casedWord = applyCaseStyle(trimmedSuggestion, caseStyle);
        return new CommitPlan(currentWord.length(), casedWord + " ");
    }

    private static CaseStyle detectCaseStyle(String rawPrefix) {
        int letterCount = 0;
        boolean allUpper = true;
        for (int i = 0; i < rawPrefix.length(); i++) {
            char c = rawPrefix.charAt(i);
            if (Character.isLetter(c)) {
                letterCount++;
                if (!Character.isUpperCase(c)) {
                    allUpper = false;
                }
            }
        }
        if (letterCount >= 2 && allUpper) {
            return CaseStyle.ALL_UPPER;
        }
        if (Character.isUpperCase(rawPrefix.charAt(0))) {
            return CaseStyle.CAPITALIZED;
        }
        return CaseStyle.ORIGINAL;
    }

    private static String applyCaseStyle(String word, CaseStyle style) {
        if (word.isEmpty() || style == CaseStyle.ORIGINAL) {
            return word;
        }
        if (style == CaseStyle.ALL_UPPER) {
            return word.toUpperCase(Locale.ROOT);
        }
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }
}
