package com.example.customkeyboardsystemlevel;

import java.util.Locale;

/**
 * Formateador puro para escribir una palabra obtenida por trazo (SUG-91).
 *
 * <p>Reglas:
 * <ul>
 *   <li>Si el texto inmediatamente anterior al cursor termina en letra, antepone un espacio.</li>
 *   <li>Si está vacío, es null o termina en espacio/no letra, no antepone espacio.</li>
 *   <li>Aplica {@code Shift} en {@code ACTIVE} (1x: mayúscula inicial) o {@code LOCKED} (FIJO: todo mayúsculas).</li>
 *   <li>Agrega un espacio final para separar la palabra de la siguiente.</li>
 * </ul>
 *
 * <p>Lógica pura sin dependencias de Android para poder probarla con JUnit.
 */
public final class SwipeWordCommitFormatter {

    private static final Locale SPANISH_LOCALE = new Locale("es", "ES");

    private SwipeWordCommitFormatter() {
    }

    /**
     * Formatea {@code word} lista para enviarse con {@code InputConnection.commitText}.
     * Devuelve cadena vacía si la palabra es nula o vacía.
     */
    public static String format(
            String word,
            CharSequence textBeforeCursor,
            ModifierStateManager.ModifierState shiftState
    ) {
        if (word == null) {
            return "";
        }
        String trimmed = word.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String cased = applyShiftCasing(trimmed, shiftState);
        String prefix = needsLeadingSpace(textBeforeCursor) ? " " : "";
        return prefix + cased + " ";
    }

    /**
     * Indica si debe insertarse un espacio antes de la palabra del trazo:
     * solo cuando el texto anterior al cursor termina en una letra.
     */
    public static boolean needsLeadingSpace(CharSequence textBeforeCursor) {
        if (textBeforeCursor == null || textBeforeCursor.length() == 0) {
            return false;
        }
        char lastChar = textBeforeCursor.charAt(textBeforeCursor.length() - 1);
        return Character.isLetter(lastChar);
    }

    /**
     * Aplica la capitalización según el estado de {@code Shift}:
     * {@code ACTIVE} → mayúscula inicial; {@code LOCKED} → todo en mayúsculas; {@code OFF} → sin cambios.
     */
    public static String applyShiftCasing(
            String word,
            ModifierStateManager.ModifierState shiftState
    ) {
        if (word == null || word.isEmpty() || shiftState == null) {
            return word != null ? word : "";
        }
        if (shiftState == ModifierStateManager.ModifierState.LOCKED) {
            return word.toUpperCase(SPANISH_LOCALE);
        }
        if (shiftState == ModifierStateManager.ModifierState.ACTIVE) {
            int firstCodePointEnd = word.offsetByCodePoints(0, 1);
            String first = word.substring(0, firstCodePointEnd).toUpperCase(SPANISH_LOCALE);
            return first + word.substring(firstCodePointEnd);
        }
        return word;
    }
}
