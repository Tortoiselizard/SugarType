package com.example.customkeyboardsystemlevel.config;

import android.view.KeyEvent;

import java.util.Locale;

/**
 * Catálogo de teclas modificadoras combinables soportadas por SugarType.
 * Nunca escribe en Log para preservar la privacidad del teclado.
 */
public enum ModifierKey {
    CTRL("Ctrl", KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON),
    ALT("Alt", KeyEvent.META_ALT_ON | KeyEvent.META_ALT_LEFT_ON),
    SHIFT("Shift", KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON),
    META("Meta", KeyEvent.META_META_ON | KeyEvent.META_META_LEFT_ON);

    private final String label;
    private final int metaBits;

    ModifierKey(String label, int metaBits) {
        this.label = label;
        this.metaBits = metaBits;
    }

    public String getLabel() {
        return label;
    }

    public int getMetaBits() {
        return metaBits;
    }

    /**
     * Busca un modificador por nombre sin distinguir mayúsculas ni espacios.
     * Acepta nombres cortos (CTRL, ALT, SHIFT, META) y alias comunes (CONTROL, WIN, SUPER).
     * Devuelve null si no corresponde a un modificador conocido.
     */
    public static ModifierKey findByName(String rawName) {
        if (rawName == null) {
            return null;
        }
        String normalized = rawName.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        switch (normalized) {
            case "CTRL":
            case "CONTROL":
            case "KEYCODE_CTRL_LEFT":
            case "KEYCODE_CTRL_RIGHT":
                return CTRL;
            case "ALT":
            case "KEYCODE_ALT_LEFT":
            case "KEYCODE_ALT_RIGHT":
                return ALT;
            case "SHIFT":
            case "KEYCODE_SHIFT_LEFT":
            case "KEYCODE_SHIFT_RIGHT":
                return SHIFT;
            case "META":
            case "WIN":
            case "SUPER":
            case "CMD":
            case "KEYCODE_META_LEFT":
            case "KEYCODE_META_RIGHT":
                return META;
            default:
                return null;
        }
    }

    public static boolean isKnown(String rawName) {
        return findByName(rawName) != null;
    }
}
