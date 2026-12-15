package com.example.customkeyboardsystemlevel;

/**
 * Reglas puras (sin dependencias de Android) para decidir si el campo actual
 * permite extraer la palabra en curso y ofrecer sugerencias.
 *
 * ZONA SENSIBLE: en campos de contraseña, con bandera «sin sugerencias» o sin
 * conexión de texto (p. ej. TYPE_NULL en terminales) devuelve false para que
 * el IME ni siquiera lea el texto del campo.
 */
public final class SuggestionPolicy {

    /** Constantes de android.text.InputType (SDK 33) para probar en JVM sin Android. */
    public static final int INPUT_TYPE_NULL = 0;
    public static final int INPUT_TYPE_MASK_CLASS = 0x0000000f;
    public static final int INPUT_TYPE_CLASS_TEXT = 0x00000001;
    public static final int INPUT_TYPE_CLASS_NUMBER = 0x00000002;
    public static final int INPUT_TYPE_CLASS_PHONE = 0x00000003;
    public static final int INPUT_TYPE_CLASS_DATETIME = 0x00000004;

    public static final int INPUT_TYPE_MASK_VARIATION = 0x00000ff0;
    public static final int INPUT_TYPE_TEXT_VARIATION_PASSWORD = 0x00000080;
    public static final int INPUT_TYPE_TEXT_VARIATION_VISIBLE_PASSWORD = 0x00000090;
    public static final int INPUT_TYPE_TEXT_VARIATION_WEB_PASSWORD = 0x000000e0;
    public static final int INPUT_TYPE_NUMBER_VARIATION_PASSWORD = 0x00000010;

    public static final int INPUT_TYPE_TEXT_FLAG_NO_SUGGESTIONS = 0x00080000;

    private SuggestionPolicy() {
    }

    public static boolean shouldSuggest(
            boolean hasEditorInfo,
            boolean hasInputConnection,
            int inputType
    ) {
        if (!hasEditorInfo || !hasInputConnection || inputType == INPUT_TYPE_NULL) {
            return false;
        }
        int inputClass = inputType & INPUT_TYPE_MASK_CLASS;
        if (inputClass != INPUT_TYPE_CLASS_TEXT) {
            return false;
        }
        if ((inputType & INPUT_TYPE_TEXT_FLAG_NO_SUGGESTIONS) != 0) {
            return false;
        }
        int variation = inputType & INPUT_TYPE_MASK_VARIATION;
        return variation != INPUT_TYPE_TEXT_VARIATION_PASSWORD
                && variation != INPUT_TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                && variation != INPUT_TYPE_TEXT_VARIATION_WEB_PASSWORD;
    }
}
