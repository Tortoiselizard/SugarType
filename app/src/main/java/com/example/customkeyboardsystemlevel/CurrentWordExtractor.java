package com.example.customkeyboardsystemlevel;

/**
 * Extractor puro (sin dependencias de Android) de la palabra a medio escribir
 * justo antes del cursor.
 */
public final class CurrentWordExtractor {

    /** Cantidad máxima de caracteres antes del cursor que se pide al campo. */
    public static final int MAX_LOOKBACK_CHARS = 48;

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

    private static boolean isWordChar(char c) {
        return Character.isLetter(c) || isConnector(c);
    }

    private static boolean isConnector(char c) {
        return c == '\'' || c == '\u2019' || c == '-';
    }
}
