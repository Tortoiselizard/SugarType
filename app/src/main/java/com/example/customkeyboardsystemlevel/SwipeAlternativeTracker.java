package com.example.customkeyboardsystemlevel;

/**
 * Controlador en memoria para la palabra alternativa del último trazo (SUG-92).
 *
 * <p>Guarda únicamente en memoria (nunca en disco ni en logs) la palabra que escribió el último
 * trazo y su segunda opción más probable (ambas ya con las mayúsculas aplicadas por {@code Shift}).
 * Se limpia ante cualquier otra tecla, movimiento de cursor, selección de texto o cambio de campo.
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
    private String alternativeWord = "";
    private int expectedCursorPos = -1;

    /**
     * Registra la palabra escrita por el último trazo y su segunda candidata.
     * Si hay una segunda opción distinta y no vacía, la guarda en memoria y la devuelve para
     * mostrarla en el botón «Sugerencia». En caso contrario limpia el estado y devuelve {@code ""}.
     */
    public String recordSwipe(String committedWord, String alternativeWord) {
        clear();
        String cleanCommitted = sanitize(committedWord);
        String cleanAlternative = sanitize(alternativeWord);
        if (cleanCommitted.isEmpty()
                || cleanAlternative.isEmpty()
                || cleanCommitted.equals(cleanAlternative)) {
            return "";
        }
        this.committedWord = cleanCommitted;
        this.alternativeWord = cleanAlternative;
        this.expectedCursorPos = -1;
        return this.alternativeWord;
    }

    /**
     * Indica si hay una alternativa de trazo activa lista para mostrarse o aplicarse.
     */
    public boolean isActive() {
        return !committedWord.isEmpty() && !alternativeWord.isEmpty();
    }

    public String getCommittedWord() {
        return committedWord;
    }

    public String getAlternativeWord() {
        return alternativeWord;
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
        String replacement = alternativeWord;
        clear();
        return new ReplacementPlan(deleteCount, replacement, replacement + " ");
    }

    /**
     * Olvida la alternativa en memoria.
     */
    public void clear() {
        committedWord = "";
        alternativeWord = "";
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
