package com.example.customkeyboardsystemlevel;

import java.util.Locale;

/**
 * Reglas puras (sin dependencias de Android) para decidir cuándo el teclado
 * puede aprender palabras del usuario, qué palabras son válidas y cuándo
 * una palabra se considera terminada (SUG-84).
 *
 * ZONA SENSIBLE: nunca permite aprender en contraseñas, campos con «sin sugerencias»,
 * TYPE_NULL ni apps que pidan modo incógnito (IME_FLAG_NO_PERSONALIZED_LEARNING).
 * Nunca registra texto tecleado en logs.
 */
public final class UserWordLearningPolicy {

    /** Constante android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING (SDK 26+). */
    public static final int IME_FLAG_NO_PERSONALIZED_LEARNING = 0x01000000;

    /** Constantes de android.view.KeyEvent para probar en JVM sin Android. */
    public static final int KEYCODE_TAB = 61;
    public static final int KEYCODE_SPACE = 62;
    public static final int KEYCODE_ENTER = 66;
    public static final int KEYCODE_NUMPAD_ENTER = 160;

    public static final int MIN_WORD_LENGTH = 2;
    public static final int MAX_WORD_LENGTH = 40;

    private UserWordLearningPolicy() {
    }

    /**
     * Devuelve {@code true} solo si el campo actual permite sugerencias (bloqueando
     * contraseñas, «sin sugerencias» y TYPE_NULL) y la app no solicitó modo incógnito
     * ni desactivar el aprendizaje personalizado.
     */
    public static boolean canLearn(
            boolean hasEditorInfo,
            boolean hasInputConnection,
            int inputType,
            int imeOptions
    ) {
        return canLearn(hasEditorInfo, hasInputConnection, inputType, imeOptions, true);
    }

    /**
     * Devuelve {@code true} solo si el interruptor del usuario está encendido, el campo
     * actual permite sugerencias (bloqueando contraseñas, «sin sugerencias» y TYPE_NULL)
     * y la app no solicitó modo incógnito ni desactivar el aprendizaje personalizado.
     */
    public static boolean canLearn(
            boolean hasEditorInfo,
            boolean hasInputConnection,
            int inputType,
            int imeOptions,
            boolean userLearningEnabled
    ) {
        if (!userLearningEnabled) {
            return false;
        }
        if (!SuggestionPolicy.shouldSuggest(hasEditorInfo, hasInputConnection, inputType)) {
            return false;
        }
        return (imeOptions & IME_FLAG_NO_PERSONALIZED_LEARNING) == 0;
    }

    /**
     * Verifica si una palabra suelta es válida para aprenderse.
     * Descarta vacíos, palabras de 1 letra, muy largas, números, dígitos,
     * correos electrónicos, enlaces y tokens con símbolos no válidos.
     */
    public static boolean isLearnableWord(String rawWord) {
        if (rawWord == null) {
            return false;
        }
        int length = rawWord.length();
        if (length < MIN_WORD_LENGTH || length > MAX_WORD_LENGTH) {
            return false;
        }

        int letterCount = 0;
        boolean previousWasConnector = false;
        for (int i = 0; i < length; i++) {
            char c = rawWord.charAt(i);
            if (Character.isLetter(c)) {
                letterCount++;
                previousWasConnector = false;
            } else if (isInternalConnector(c)) {
                if (i == 0 || i == length - 1 || previousWasConnector) {
                    return false;
                }
                previousWasConnector = true;
            } else {
                return false;
            }
        }

        if (letterCount < MIN_WORD_LENGTH) {
            return false;
        }

        String lower = rawWord.toLowerCase(Locale.ROOT);
        return !isDisallowedUrlToken(lower);
    }

    /**
     * Indica si una tecla especial termina la palabra en curso (espacio, Enter o Tab).
     */
    public static boolean isWordTerminatorKeyCode(int keyCode) {
        return keyCode == KEYCODE_SPACE
                || keyCode == KEYCODE_ENTER
                || keyCode == KEYCODE_NUMPAD_ENTER
                || keyCode == KEYCODE_TAB;
    }

    /**
     * Indica si el texto recién escrito empieza por un delimitador que cierra
     * la palabra anterior (espacio, salto de línea o signos de puntuación de cierre).
     * No incluye {@code @}, {@code /} ni {@code :} para evitar aprender fragmentos
     * de correos o enlaces mientras se escriben.
     */
    public static boolean startsWithWordTerminator(String textToWrite) {
        if (textToWrite == null || textToWrite.isEmpty()) {
            return false;
        }
        return isWordTerminatorChar(textToWrite.charAt(0));
    }

    public static boolean isWordTerminatorChar(char c) {
        if (Character.isWhitespace(c)) {
            return true;
        }
        switch (c) {
            case '.':
            case ',':
            case ';':
            case '!':
            case '?':
            case ')':
            case ']':
            case '}':
            case '"':
            case '\u00BB': // »
            case '\u201D': // ”
                return true;
            default:
                return false;
        }
    }

    /**
     * Extrae la palabra completa inmediatamente anterior al cursor cuando está a punto
     * de escribirse un delimitador. Si el texto antes del cursor no termina en letra
     * (por ejemplo, ya había un punto o espacio) o forma parte de un correo, enlace
     * o número, devuelve cadena vacía.
     */
    public static String extractCompletedWordBeforeTerminator(CharSequence textBeforeCursor) {
        if (textBeforeCursor == null || textBeforeCursor.length() == 0) {
            return "";
        }
        int end = textBeforeCursor.length();
        char lastChar = textBeforeCursor.charAt(end - 1);
        if (!Character.isLetter(lastChar)) {
            return "";
        }

        int start = end;
        while (start > 0 && !Character.isWhitespace(textBeforeCursor.charAt(start - 1))) {
            start--;
        }
        while (start < end && isOpeningPunctuation(textBeforeCursor.charAt(start))) {
            start++;
        }
        if (start >= end) {
            return "";
        }

        String candidate = textBeforeCursor.subSequence(start, end).toString();
        return isLearnableWord(candidate) ? candidate : "";
    }

    private static boolean isInternalConnector(char c) {
        return c == '\'' || c == '\u2019' || c == '-';
    }

    private static boolean isOpeningPunctuation(char c) {
        switch (c) {
            case '(':
            case '[':
            case '{':
            case '"':
            case '\'':
            case '\u2018': // ‘
            case '\u201C': // “
            case '\u00AB': // «
            case '\u00A1': // ¡
            case '\u00BF': // ¿
                return true;
            default:
                return false;
        }
    }

    private static boolean isDisallowedUrlToken(String lower) {
        return "http".equals(lower)
                || "https".equals(lower)
                || "www".equals(lower)
                || "ftp".equals(lower);
    }
}
