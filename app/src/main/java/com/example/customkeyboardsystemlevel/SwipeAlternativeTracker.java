package com.example.customkeyboardsystemlevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Controlador en memoria para las palabras alternativas del último trazo (SUG-92, SUG-106).
 *
 * <p>Guarda únicamente en memoria (nunca en disco ni en logs) la palabra que escribió el último
 * trazo y su lista ordenada de alternativas más probables (ya con las mayúsculas aplicadas por
 * {@code Shift}). Permite recorrerlas con {@link #stepAlternative(int)} y reemplazar la palabra
 * escrita usando la alternativa actualmente seleccionada. Se limpia ante cualquier otra tecla,
 * movimiento de cursor, selección de texto o cambio de campo.
 *
 * <p>Lógica pura sin dependencias de Android para poder probarla con JUnit.
 */
public final class SwipeAlternativeTracker {

    /**
     * Plan inmutable de reemplazo al tocar el botón «Sugerencia» mientras hay una alternativa activa.
     */
    public static final class ReplacementPlan {
        private final int deleteBeforeCount;
        private final String replacementWord;
        private final String textToCommit;

        public ReplacementPlan(int deleteBeforeCount, String replacementWord, String textToCommit) {
            this.deleteBeforeCount = Math.max(0, deleteBeforeCount);
            this.replacementWord = replacementWord != null ? replacementWord : "";
            this.textToCommit = textToCommit != null ? textToCommit : "";
        }

        public int getDeleteBeforeCount() {
            return deleteBeforeCount;
        }

        public String getReplacementWord() {
            return replacementWord;
        }

        public String getTextToCommit() {
            return textToCommit;
        }
    }

    private String committedWord = "";
    private final List<String> alternativeWords = new ArrayList<>();
    private int currentAlternativeIndex = 0;
    private int expectedCursorPos = -1;

    /**
     * Registra la palabra escrita por el último trazo y su segunda candidata.
     * Si hay una segunda opción distinta y no vacía, la guarda en memoria y la devuelve para
     * mostrarla en el botón «Sugerencia». En caso contrario limpia el estado y devuelve {@code ""}.
     */
    public String recordSwipe(String committedWord, String alternativeWord) {
        if (alternativeWord == null) {
            clear();
            return "";
        }
        return recordSwipeAlternatives(committedWord, Collections.singletonList(alternativeWord));
    }

    /**
     * Registra la palabra escrita por el último trazo y su lista ordenada de alternativas
     * (descartando vacías, repetidas o iguales a {@code committedWord}). Reinicia siempre el
     * índice visible a {@code 0} y devuelve la primera alternativa o {@code ""} si no hay ninguna.
     */
    public String recordSwipeAlternatives(String committedWord, List<String> alternatives) {
        clear();
        String cleanCommitted = sanitize(committedWord);
        if (cleanCommitted.isEmpty() || alternatives == null || alternatives.isEmpty()) {
            return "";
        }
        String committedLower = cleanCommitted.toLowerCase(Locale.ROOT);
        Set<String> seenLower = new HashSet<>();
        for (int i = 0; i < alternatives.size(); i++) {
            String cleanAlt = sanitize(alternatives.get(i));
            if (cleanAlt.isEmpty() || cleanCommitted.equals(cleanAlt)) {
                continue;
            }
            String altLower = cleanAlt.toLowerCase(Locale.ROOT);
            if (committedLower.equals(altLower)) {
                continue;
            }
            if (seenLower.add(altLower)) {
                alternativeWords.add(cleanAlt);
            }
        }
        if (alternativeWords.isEmpty()) {
            return "";
        }
        this.committedWord = cleanCommitted;
        this.currentAlternativeIndex = 0;
        this.expectedCursorPos = -1;
        return getAlternativeWord();
    }

    /**
     * Avanza ({@code delta > 0}) o retrocede ({@code delta < 0}) de forma circular por las
     * alternativas del último trazo. Si hay 0 o 1 alternativa, no cambia nada.
     */
    public String stepAlternative(int delta) {
        if (!isActive()) {
            return "";
        }
        int size = alternativeWords.size();
        if (size <= 1 || delta == 0) {
            return getAlternativeWord();
        }
        currentAlternativeIndex = ((currentAlternativeIndex + delta) % size + size) % size;
        return getAlternativeWord();
    }

    /**
     * Indica si hay al menos una alternativa de trazo activa lista para mostrarse o aplicarse.
     */
    public boolean isActive() {
        return !committedWord.isEmpty() && !alternativeWords.isEmpty();
    }

    public String getCommittedWord() {
        return committedWord;
    }

    public String getAlternativeWord() {
        return alternativeWords.isEmpty() ? "" : alternativeWords.get(currentAlternativeIndex);
    }

    public int getAlternativeCount() {
        return alternativeWords.size();
    }

    public int getCurrentAlternativeIndex() {
        return currentAlternativeIndex;
    }

    public List<String> getAlternativeWords() {
        return alternativeWords.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(alternativeWords));
    }

    /**
     * Cantidad mínima de caracteres antes del cursor necesaria para validar el sufijo del trazo.
     */
    public int getRequiredLookbackChars() {
        return Math.max(CurrentWordExtractor.MAX_CONTEXT_LOOKBACK_CHARS, committedWord.length() + 2);
    }

    /**
     * Evalúa un aviso {@code onUpdateSelection} del sistema.
     *
     * <p>Mantiene la alternativa activa en el primer aviso provocado por el propio {@code commitText}
     * del trazo (y en avisos repetidos en la misma posición) mientras no haya selección y el texto
     * antes del cursor siga terminando exactamente en {@code "<committedWord> "}. Ante cualquier
     * movimiento real del cursor, selección o edición del texto, limpia el estado y devuelve
     * {@code false} para que el botón vuelva al comportamiento normal (SUG-82).
     */
    public boolean onSelectionChanged(CharSequence textBeforeCursor, int selStart, int selEnd) {
        if (!isActive()) {
            return false;
        }
        if (selStart != selEnd) {
            clear();
            return false;
        }
        if (!matchesCommittedSuffix(textBeforeCursor)) {
            clear();
            return false;
        }
        if (expectedCursorPos < 0) {
            if (selEnd >= 0) {
                expectedCursorPos = selEnd;
            }
            return true;
        }
        if (selEnd == expectedCursorPos) {
            return true;
        }
        clear();
        return false;
    }

    /**
     * Calcula el reemplazo al tocar el botón «Sugerencia».
     *
     * <p>Verifica que haya alternativa activa, que no haya selección y que el texto justo antes
     * del cursor termine en {@code "<committedWord> "}. Borra únicamente {@code committedWord.length() + 1}
     * caracteres (la palabra y su espacio final, preservando cualquier espacio inicial previo) y
     * escribe {@code "<alternativeWord> "}. Siempre limpia el estado en memoria al terminar.
     */
    public ReplacementPlan planReplacement(CharSequence textBeforeCursor, boolean hasSelection) {
        if (!isActive() || hasSelection || !matchesCommittedSuffix(textBeforeCursor)) {
            clear();
            return null;
        }
        int deleteCount = committedWord.length() + 1;
        String replacement = getAlternativeWord();
        clear();
        return new ReplacementPlan(deleteCount, replacement, replacement + " ");
    }

    /**
     * Olvida las alternativas en memoria.
     */
    public void clear() {
        committedWord = "";
        alternativeWords.clear();
        currentAlternativeIndex = 0;
        expectedCursorPos = -1;
    }

    private boolean matchesCommittedSuffix(CharSequence textBeforeCursor) {
        if (textBeforeCursor == null || committedWord.isEmpty()) {
            return false;
        }
        String suffix = committedWord + " ";
        int textLen = textBeforeCursor.length();
        int suffixLen = suffix.length();
        if (textLen < suffixLen) {
            return false;
        }
        int startIndex = textLen - suffixLen;
        for (int i = 0; i < suffixLen; i++) {
            if (textBeforeCursor.charAt(startIndex + i) != suffix.charAt(i)) {
                return false;
            }
        }
        if (startIndex > 0 && Character.isLetter(textBeforeCursor.charAt(startIndex - 1))) {
            return false;
        }
        return true;
    }

    private static String sanitize(String value) {
        return value != null ? value.trim() : "";
    }
}
