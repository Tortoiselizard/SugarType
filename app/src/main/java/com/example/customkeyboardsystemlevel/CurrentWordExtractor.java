package com.example.customkeyboardsystemlevel;

/**
 * Extractor puro (sin dependencias de Android) de la palabra a medio escribir
 * y de la palabra anterior justo antes del cursor (SUG-80 / SUG-86).
 */
public final class CurrentWordExtractor {

    /** Cantidad máxima de caracteres antes del cursor para una sola palabra. */
    public static final int MAX_LOOKBACK_CHARS = 48;

    /** Cantidad máxima de caracteres antes del cursor para sacar palabra anterior + actual. */
    public static final int MAX_CONTEXT_LOOKBACK_CHARS = 96;

    /** Contexto de palabras inmediatamente antes del cursor. */
    public static final class WordContext {
        public static final WordContext EMPTY = new WordContext("", "", false);

        private final String previousWord;
        private final String currentWord;
        private final boolean endsWithSpace;

        public WordContext(String previousWord, String currentWord, boolean endsWithSpace) {
            this.previousWord = previousWord != null ? previousWord : "";
            this.currentWord = currentWord != null ? currentWord : "";
            this.endsWithSpace = endsWithSpace;
        }

        public String getPreviousWord() {
            return previousWord;
        }

        public String getCurrentWord() {
            return currentWord;
        }

        public boolean endsWithSpace() {
            return endsWithSpace;
        }
    }

    private CurrentWordExtractor() {
    }

    public static String extract(CharSequence textBeforeCursor) {
        if (textBeforeCursor == null || textBeforeCursor.length() == 0) {
            return "";
        }
        int end = textBeforeCursor.length();
        int start = end;
        while (start > 0 && isWordChar(textBeforeCursor.charAt(start - 1))) {
            start--;
        }
        while (start < end && isConnector(textBeforeCursor.charAt(start))) {
            start++;
        }
        if (start >= end) {
            return "";
        }
        return textBeforeCursor.subSequence(start, end).toString();
    }

    /**
     * Extrae la palabra anterior, la palabra actual a medio escribir y si el texto termina
     * en un espacio horizontal. Si entre la palabra anterior y el cursor hay puntuación de
     * cierre o salto de línea, devuelve palabra anterior vacía para no mezclar frases.
     */
    public static WordContext extractWordContext(CharSequence textBeforeCursor) {
        if (textBeforeCursor == null || textBeforeCursor.length() == 0) {
            return WordContext.EMPTY;
        }
        int end = textBeforeCursor.length();
        int wordStart = end;
        while (wordStart > 0 && isWordChar(textBeforeCursor.charAt(wordStart - 1))) {
            wordStart--;
        }
        int trimmedWordStart = wordStart;
        while (trimmedWordStart < end && isConnector(textBeforeCursor.charAt(trimmedWordStart))) {
            trimmedWordStart++;
        }
        String currentWord = trimmedWordStart < end
                ? textBeforeCursor.subSequence(trimmedWordStart, end).toString()
                : "";

        boolean endsWithSpace = currentWord.isEmpty()
                && wordStart == end
                && isHorizontalSpace(textBeforeCursor.charAt(end - 1));

        int gapEnd;
        if (!currentWord.isEmpty()) {
            if (trimmedWordStart != wordStart) {
                return new WordContext("", currentWord, false);
            }
            gapEnd = wordStart;
        } else if (endsWithSpace) {
            gapEnd = end;
        } else {
            return WordContext.EMPTY;
        }

        int prevEnd = gapEnd;
        while (prevEnd > 0 && isHorizontalSpace(textBeforeCursor.charAt(prevEnd - 1))) {
            prevEnd--;
        }
        if (prevEnd == gapEnd || prevEnd == 0) {
            return new WordContext("", currentWord, endsWithSpace);
        }
        if (!Character.isLetter(textBeforeCursor.charAt(prevEnd - 1))) {
            return new WordContext("", currentWord, endsWithSpace);
        }

        int prevStart = prevEnd;
        while (prevStart > 0 && isWordChar(textBeforeCursor.charAt(prevStart - 1))) {
            prevStart--;
        }
        if (prevStart > 0) {
            char beforePrev = textBeforeCursor.charAt(prevStart - 1);
            if (!Character.isWhitespace(beforePrev) && !isOpeningPunctuation(beforePrev)) {
                return new WordContext("", currentWord, endsWithSpace);
            }
        }
        if (isConnector(textBeforeCursor.charAt(prevStart))) {
            return new WordContext("", currentWord, endsWithSpace);
        }

        String previousWord = textBeforeCursor.subSequence(prevStart, prevEnd).toString();
        return new WordContext(previousWord, currentWord, endsWithSpace);
    }

    private static boolean isWordChar(char c) {
        return Character.isLetter(c) || isConnector(c);
    }

    private static boolean isConnector(char c) {
        return c == '\'' || c == '\u2019' || c == '-';
    }

    private static boolean isHorizontalSpace(char c) {
        return c == ' ' || c == '\u00A0';
    }

    private static boolean isOpeningPunctuation(char c) {
        switch (c) {
            case '(':
            case '[':
            case '{':
            case '"':
            case '\'':
            case '\u2018':
            case '\u201C':
            case '\u00AB':
            case '\u00A1':
            case '\u00BF':
                return true;
            default:
                return false;
        }
    }
}
