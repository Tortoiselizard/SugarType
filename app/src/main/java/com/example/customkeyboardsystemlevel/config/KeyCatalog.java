package com.example.customkeyboardsystemlevel.config;

import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Catálogo central de teclas especiales de computadora soportadas por SugarType.
 * Sirve tanto para despachar KeyEvent reales como para el selector de teclas en la UI.
 */
public final class KeyCatalog {

    private static final String KEYCODE_PREFIX = "KEYCODE_";

    public static final class SpecialKey {
        private final String codeName;
        private final String label;
        private final int keyCode;

        private SpecialKey(String codeName, String label, int keyCode) {
            this.codeName = codeName;
            this.label = label;
            this.keyCode = keyCode;
        }

        public String getCodeName() {
            return codeName;
        }

        public String getLabel() {
            return label;
        }

        public int getKeyCode() {
            return keyCode;
        }
    }

    private static final List<SpecialKey> ALL_KEYS;
    private static final Map<String, SpecialKey> BY_NAME;

    static {
        List<SpecialKey> list = new ArrayList<>(33);
        // Flechas (4)
        list.add(new SpecialKey("KEYCODE_DPAD_UP", "↑", KeyEvent.KEYCODE_DPAD_UP));
        list.add(new SpecialKey("KEYCODE_DPAD_DOWN", "↓", KeyEvent.KEYCODE_DPAD_DOWN));
        list.add(new SpecialKey("KEYCODE_DPAD_LEFT", "←", KeyEvent.KEYCODE_DPAD_LEFT));
        list.add(new SpecialKey("KEYCODE_DPAD_RIGHT", "→", KeyEvent.KEYCODE_DPAD_RIGHT));

        // Edición y control básico (11)
        list.add(new SpecialKey("KEYCODE_ESCAPE", "Esc", KeyEvent.KEYCODE_ESCAPE));
        list.add(new SpecialKey("KEYCODE_ENTER", "Enter", KeyEvent.KEYCODE_ENTER));
        list.add(new SpecialKey("KEYCODE_DEL", "Backspace", KeyEvent.KEYCODE_DEL));
        list.add(new SpecialKey("KEYCODE_FORWARD_DEL", "Delete", KeyEvent.KEYCODE_FORWARD_DEL));
        list.add(new SpecialKey("KEYCODE_TAB", "Tab", KeyEvent.KEYCODE_TAB));
        list.add(new SpecialKey("KEYCODE_MOVE_HOME", "Home", KeyEvent.KEYCODE_MOVE_HOME));
        list.add(new SpecialKey("KEYCODE_MOVE_END", "End", KeyEvent.KEYCODE_MOVE_END));
        list.add(new SpecialKey("KEYCODE_PAGE_UP", "PageUp", KeyEvent.KEYCODE_PAGE_UP));
        list.add(new SpecialKey("KEYCODE_PAGE_DOWN", "PageDown", KeyEvent.KEYCODE_PAGE_DOWN));
        list.add(new SpecialKey("KEYCODE_INSERT", "Insert", KeyEvent.KEYCODE_INSERT));
        list.add(new SpecialKey("KEYCODE_SPACE", "Space", KeyEvent.KEYCODE_SPACE));

        // Bloqueos y sistema (6)
        list.add(new SpecialKey("KEYCODE_CAPS_LOCK", "Caps Lock", KeyEvent.KEYCODE_CAPS_LOCK));
        list.add(new SpecialKey("KEYCODE_NUM_LOCK", "Num Lock", KeyEvent.KEYCODE_NUM_LOCK));
        list.add(new SpecialKey("KEYCODE_SCROLL_LOCK", "Scroll Lock", KeyEvent.KEYCODE_SCROLL_LOCK));
        list.add(new SpecialKey("KEYCODE_SYSRQ", "Print Screen", KeyEvent.KEYCODE_SYSRQ));
        list.add(new SpecialKey("KEYCODE_BREAK", "Pause/Break", KeyEvent.KEYCODE_BREAK));
        list.add(new SpecialKey("KEYCODE_MENU", "Menu", KeyEvent.KEYCODE_MENU));

        // Teclas de función F1-F12 (12)
        list.add(new SpecialKey("KEYCODE_F1", "F1", KeyEvent.KEYCODE_F1));
        list.add(new SpecialKey("KEYCODE_F2", "F2", KeyEvent.KEYCODE_F2));
        list.add(new SpecialKey("KEYCODE_F3", "F3", KeyEvent.KEYCODE_F3));
        list.add(new SpecialKey("KEYCODE_F4", "F4", KeyEvent.KEYCODE_F4));
        list.add(new SpecialKey("KEYCODE_F5", "F5", KeyEvent.KEYCODE_F5));
        list.add(new SpecialKey("KEYCODE_F6", "F6", KeyEvent.KEYCODE_F6));
        list.add(new SpecialKey("KEYCODE_F7", "F7", KeyEvent.KEYCODE_F7));
        list.add(new SpecialKey("KEYCODE_F8", "F8", KeyEvent.KEYCODE_F8));
        list.add(new SpecialKey("KEYCODE_F9", "F9", KeyEvent.KEYCODE_F9));
        list.add(new SpecialKey("KEYCODE_F10", "F10", KeyEvent.KEYCODE_F10));
        list.add(new SpecialKey("KEYCODE_F11", "F11", KeyEvent.KEYCODE_F11));
        list.add(new SpecialKey("KEYCODE_F12", "F12", KeyEvent.KEYCODE_F12));

        ALL_KEYS = Collections.unmodifiableList(list);

        Map<String, SpecialKey> byName = new HashMap<>(list.size() * 2);
        for (SpecialKey key : list) {
            byName.put(key.codeName, key);
        }
        BY_NAME = Collections.unmodifiableMap(byName);
    }

    private KeyCatalog() {
    }

    public static List<SpecialKey> getAll() {
        return ALL_KEYS;
    }

    /**
     * Busca una tecla especial por nombre (acepta con o sin prefijo "KEYCODE_", sin distinguir mayúsculas).
     * Devuelve null si el nombre está vacío o no pertenece al catálogo.
     */
    public static SpecialKey findByName(String rawName) {
        if (rawName == null) {
            return null;
        }
        String normalized = rawName.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return null;
        }
        if (!normalized.startsWith(KEYCODE_PREFIX)) {
            normalized = KEYCODE_PREFIX + normalized;
        }
        return BY_NAME.get(normalized);
    }

    public static int resolveKeyCode(String rawName) {
        SpecialKey key = findByName(rawName);
        return key != null ? key.getKeyCode() : KeyEvent.KEYCODE_UNKNOWN;
    }

    public static boolean isKnownKey(String rawName) {
        return findByName(rawName) != null;
    }
}
