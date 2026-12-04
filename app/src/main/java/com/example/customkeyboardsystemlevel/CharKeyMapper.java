package com.example.customkeyboardsystemlevel;

import android.view.KeyCharacterMap;
import android.view.KeyEvent;

/**
 * Traduce un carácter individual a su KeyEvent.KEYCODE_* para poder enviarlo
 * como pulsación real junto con modificadores (Ctrl, Alt, Meta).
 * Nunca guarda ni registra caracteres en Log.
 */
public final class CharKeyMapper {

    private CharKeyMapper() {
    }

    /**
     * Resuelve el keyCode para un carácter usando primero una tabla directa
     * (letras a-z, A-Z, dígitos 0-9 y signos comunes) y, si no está en la tabla,
     * consulta KeyCharacterMap.VIRTUAL_KEYBOARD como respaldo.
     */
    public static int resolveKeyCode(char ch) {
        int fromTable = resolveFromTable(ch);
        if (fromTable != KeyEvent.KEYCODE_UNKNOWN) {
            return fromTable;
        }
        return resolveFromVirtualKeyboard(ch);
    }

    /**
     * Tabla directa sin dependencias de runtime de Android (usable en tests JVM puros).
     */
    public static int resolveFromTable(char ch) {
        if (ch >= 'a' && ch <= 'z') {
            return letterKeyCode(ch);
        }
        if (ch >= 'A' && ch <= 'Z') {
            return letterKeyCode((char) (ch - 'A' + 'a'));
        }
        if (ch >= '0' && ch <= '9') {
            return digitKeyCode(ch);
        }
        switch (ch) {
            case ' ':
                return KeyEvent.KEYCODE_SPACE;
            case '\n':
                return KeyEvent.KEYCODE_ENTER;
            case '\t':
                return KeyEvent.KEYCODE_TAB;
            case '-':
                return KeyEvent.KEYCODE_MINUS;
            case '=':
                return KeyEvent.KEYCODE_EQUALS;
            case '[':
                return KeyEvent.KEYCODE_LEFT_BRACKET;
            case ']':
                return KeyEvent.KEYCODE_RIGHT_BRACKET;
            case '\\':
                return KeyEvent.KEYCODE_BACKSLASH;
            case ';':
                return KeyEvent.KEYCODE_SEMICOLON;
            case '\'':
                return KeyEvent.KEYCODE_APOSTROPHE;
            case ',':
                return KeyEvent.KEYCODE_COMMA;
            case '.':
                return KeyEvent.KEYCODE_PERIOD;
            case '/':
                return KeyEvent.KEYCODE_SLASH;
            case '`':
                return KeyEvent.KEYCODE_GRAVE;
            case '@':
                return KeyEvent.KEYCODE_AT;
            case '#':
                return KeyEvent.KEYCODE_POUND;
            case '*':
                return KeyEvent.KEYCODE_STAR;
            case '+':
                return KeyEvent.KEYCODE_PLUS;
            default:
                return KeyEvent.KEYCODE_UNKNOWN;
        }
    }

    private static int letterKeyCode(char lower) {
        switch (lower) {
            case 'a': return KeyEvent.KEYCODE_A;
            case 'b': return KeyEvent.KEYCODE_B;
            case 'c': return KeyEvent.KEYCODE_C;
            case 'd': return KeyEvent.KEYCODE_D;
            case 'e': return KeyEvent.KEYCODE_E;
            case 'f': return KeyEvent.KEYCODE_F;
            case 'g': return KeyEvent.KEYCODE_G;
            case 'h': return KeyEvent.KEYCODE_H;
            case 'i': return KeyEvent.KEYCODE_I;
            case 'j': return KeyEvent.KEYCODE_J;
            case 'k': return KeyEvent.KEYCODE_K;
            case 'l': return KeyEvent.KEYCODE_L;
            case 'm': return KeyEvent.KEYCODE_M;
            case 'n': return KeyEvent.KEYCODE_N;
            case 'o': return KeyEvent.KEYCODE_O;
            case 'p': return KeyEvent.KEYCODE_P;
            case 'q': return KeyEvent.KEYCODE_Q;
            case 'r': return KeyEvent.KEYCODE_R;
            case 's': return KeyEvent.KEYCODE_S;
            case 't': return KeyEvent.KEYCODE_T;
            case 'u': return KeyEvent.KEYCODE_U;
            case 'v': return KeyEvent.KEYCODE_V;
            case 'w': return KeyEvent.KEYCODE_W;
            case 'x': return KeyEvent.KEYCODE_X;
            case 'y': return KeyEvent.KEYCODE_Y;
            case 'z': return KeyEvent.KEYCODE_Z;
            default: return KeyEvent.KEYCODE_UNKNOWN;
        }
    }

    private static int digitKeyCode(char digit) {
        switch (digit) {
            case '0': return KeyEvent.KEYCODE_0;
            case '1': return KeyEvent.KEYCODE_1;
            case '2': return KeyEvent.KEYCODE_2;
            case '3': return KeyEvent.KEYCODE_3;
            case '4': return KeyEvent.KEYCODE_4;
            case '5': return KeyEvent.KEYCODE_5;
            case '6': return KeyEvent.KEYCODE_6;
            case '7': return KeyEvent.KEYCODE_7;
            case '8': return KeyEvent.KEYCODE_8;
            case '9': return KeyEvent.KEYCODE_9;
            default: return KeyEvent.KEYCODE_UNKNOWN;
        }
    }

    private static int resolveFromVirtualKeyboard(char ch) {
        try {
            KeyCharacterMap kcm = KeyCharacterMap.load(KeyCharacterMap.VIRTUAL_KEYBOARD);
            if (kcm == null) {
                return KeyEvent.KEYCODE_UNKNOWN;
            }
            KeyEvent[] events = kcm.getEvents(new char[]{ch});
            if (events == null) {
                return KeyEvent.KEYCODE_UNKNOWN;
            }
            for (KeyEvent event : events) {
                if (event != null
                        && event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getKeyCode() > KeyEvent.KEYCODE_UNKNOWN) {
                    return event.getKeyCode();
                }
            }
        } catch (RuntimeException ignored) {
            // En tests JVM puros KeyCharacterMap.load no está mockeado.
        }
        return KeyEvent.KEYCODE_UNKNOWN;
    }
}
