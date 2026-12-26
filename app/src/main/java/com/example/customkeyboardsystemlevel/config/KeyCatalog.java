package com.example.customkeyboardsystemlevel.config;

import android.view.KeyEvent;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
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

    public enum Category {
        NAVIGATION,
        EDITING,
        FUNCTION
    }

    public static final class SpecialKey {
        private final String codeName;
        private final String label;
        private final String shortLabel;
        private final int keyCode;
        private final Category category;

        private SpecialKey(
                String codeName,
                String label,
                String shortLabel,
                int keyCode,
                Category category
        ) {
            this.codeName = codeName;
            this.label = label;
            this.shortLabel = shortLabel;
            this.keyCode = keyCode;
            this.category = category;
        }

        public String getCodeName() {
            return codeName;
        }

        public String getLabel() {
            return label;
        }

        public String getShortLabel() {
            return shortLabel;
        }

        public int getKeyCode() {
            return keyCode;
        }

        public Category getCategory() {
            return category;
        }
    }

    private static final List<SpecialKey> ALL_KEYS;
    private static final Map<String, SpecialKey> BY_NAME;
    private static final Map<Category, List<SpecialKey>> BY_CATEGORY;

    static {
        List<SpecialKey> list = new ArrayList<>(33);
        // Navegación (8): flechas + Home/End/PgUp/PgDn
        list.add(new SpecialKey("KEYCODE_DPAD_LEFT", "←", "←", KeyEvent.KEYCODE_DPAD_LEFT, Category.NAVIGATION));
        list.add(new SpecialKey("KEYCODE_DPAD_RIGHT", "→", "→", KeyEvent.KEYCODE_DPAD_RIGHT, Category.NAVIGATION));
        list.add(new SpecialKey("KEYCODE_DPAD_UP", "↑", "↑", KeyEvent.KEYCODE_DPAD_UP, Category.NAVIGATION));
        list.add(new SpecialKey("KEYCODE_DPAD_DOWN", "↓", "↓", KeyEvent.KEYCODE_DPAD_DOWN, Category.NAVIGATION));
        list.add(new SpecialKey("KEYCODE_MOVE_HOME", "Home", "Home", KeyEvent.KEYCODE_MOVE_HOME, Category.NAVIGATION));
        list.add(new SpecialKey("KEYCODE_MOVE_END", "End", "End", KeyEvent.KEYCODE_MOVE_END, Category.NAVIGATION));
        list.add(new SpecialKey("KEYCODE_PAGE_UP", "PageUp", "PgUp", KeyEvent.KEYCODE_PAGE_UP, Category.NAVIGATION));
        list.add(new SpecialKey("KEYCODE_PAGE_DOWN", "PageDown", "PgDn", KeyEvent.KEYCODE_PAGE_DOWN, Category.NAVIGATION));

        // Edición y sistema (13)
        list.add(new SpecialKey("KEYCODE_ESCAPE", "Esc", "Esc", KeyEvent.KEYCODE_ESCAPE, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_ENTER", "Enter", "Enter", KeyEvent.KEYCODE_ENTER, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_DEL", "Backspace", "⌫ Back", KeyEvent.KEYCODE_DEL, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_FORWARD_DEL", "Delete", "Del", KeyEvent.KEYCODE_FORWARD_DEL, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_TAB", "Tab", "Tab", KeyEvent.KEYCODE_TAB, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_SPACE", "Space", "Space", KeyEvent.KEYCODE_SPACE, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_INSERT", "Insert", "Ins", KeyEvent.KEYCODE_INSERT, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_CAPS_LOCK", "Caps Lock", "Caps", KeyEvent.KEYCODE_CAPS_LOCK, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_NUM_LOCK", "Num Lock", "Num", KeyEvent.KEYCODE_NUM_LOCK, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_SCROLL_LOCK", "Scroll Lock", "Scroll", KeyEvent.KEYCODE_SCROLL_LOCK, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_SYSRQ", "Print Screen", "PrtSc", KeyEvent.KEYCODE_SYSRQ, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_BREAK", "Pause/Break", "Pause", KeyEvent.KEYCODE_BREAK, Category.EDITING));
        list.add(new SpecialKey("KEYCODE_MENU", "Menu", "Menu", KeyEvent.KEYCODE_MENU, Category.EDITING));

        // Teclas de función F1-F12 (12)
        list.add(new SpecialKey("KEYCODE_F1", "F1", "F1", KeyEvent.KEYCODE_F1, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F2", "F2", "F2", KeyEvent.KEYCODE_F2, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F3", "F3", "F3", KeyEvent.KEYCODE_F3, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F4", "F4", "F4", KeyEvent.KEYCODE_F4, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F5", "F5", "F5", KeyEvent.KEYCODE_F5, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F6", "F6", "F6", KeyEvent.KEYCODE_F6, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F7", "F7", "F7", KeyEvent.KEYCODE_F7, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F8", "F8", "F8", KeyEvent.KEYCODE_F8, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F9", "F9", "F9", KeyEvent.KEYCODE_F9, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F10", "F10", "F10", KeyEvent.KEYCODE_F10, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F11", "F11", "F11", KeyEvent.KEYCODE_F11, Category.FUNCTION));
        list.add(new SpecialKey("KEYCODE_F12", "F12", "F12", KeyEvent.KEYCODE_F12, Category.FUNCTION));

        ALL_KEYS = Collections.unmodifiableList(list);

        Map<String, SpecialKey> byName = new HashMap<>(list.size() * 2);
        Map<Category, List<SpecialKey>> byCategoryTemp = new EnumMap<>(Category.class);
        for (Category category : Category.values()) {
            byCategoryTemp.put(category, new ArrayList<>());
        }
        for (SpecialKey key : list) {
            byName.put(key.codeName, key);
            byCategoryTemp.get(key.category).add(key);
        }
        BY_NAME = Collections.unmodifiableMap(byName);

        Map<Category, List<SpecialKey>> byCategory = new EnumMap<>(Category.class);
        for (Map.Entry<Category, List<SpecialKey>> entry : byCategoryTemp.entrySet()) {
            byCategory.put(entry.getKey(), Collections.unmodifiableList(entry.getValue()));
        }
        BY_CATEGORY = Collections.unmodifiableMap(byCategory);
    }

    private KeyCatalog() {
    }

    public static List<SpecialKey> getAll() {
        return ALL_KEYS;
    }

    public static List<SpecialKey> getKeysByCategory(Category category) {
        if (category == null) {
            return Collections.emptyList();
        }
        List<SpecialKey> keys = BY_CATEGORY.get(category);
        return keys != null ? keys : Collections.emptyList();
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
