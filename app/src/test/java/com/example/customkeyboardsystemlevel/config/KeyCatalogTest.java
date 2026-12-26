package com.example.customkeyboardsystemlevel.config;

import android.view.KeyEvent;

import com.example.customkeyboardsystemlevel.SpecialKeyDispatcher;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class KeyCatalogTest {

    @Test
    public void catalogContainsAll33RequiredSpecialKeys() {
        List<KeyCatalog.SpecialKey> all = KeyCatalog.getAll();
        assertEquals(33, all.size());

        Set<String> names = new HashSet<>();
        Set<Integer> codes = new HashSet<>();
        for (KeyCatalog.SpecialKey key : all) {
            assertNotNull(key.getCodeName());
            assertNotNull(key.getLabel());
            assertFalse(key.getLabel().trim().isEmpty());
            assertTrue(key.getKeyCode() > KeyEvent.KEYCODE_UNKNOWN);
            assertTrue("Duplicated codeName: " + key.getCodeName(), names.add(key.getCodeName()));
            assertTrue("Duplicated keyCode: " + key.getKeyCode(), codes.add(key.getKeyCode()));
        }

        // Flechas (4)
        assertKey("KEYCODE_DPAD_UP", KeyEvent.KEYCODE_DPAD_UP);
        assertKey("KEYCODE_DPAD_DOWN", KeyEvent.KEYCODE_DPAD_DOWN);
        assertKey("KEYCODE_DPAD_LEFT", KeyEvent.KEYCODE_DPAD_LEFT);
        assertKey("KEYCODE_DPAD_RIGHT", KeyEvent.KEYCODE_DPAD_RIGHT);

        // Edición y navegación (11)
        assertKey("KEYCODE_ESCAPE", KeyEvent.KEYCODE_ESCAPE);
        assertKey("KEYCODE_ENTER", KeyEvent.KEYCODE_ENTER);
        assertKey("KEYCODE_DEL", KeyEvent.KEYCODE_DEL);
        assertKey("KEYCODE_FORWARD_DEL", KeyEvent.KEYCODE_FORWARD_DEL);
        assertKey("KEYCODE_TAB", KeyEvent.KEYCODE_TAB);
        assertKey("KEYCODE_MOVE_HOME", KeyEvent.KEYCODE_MOVE_HOME);
        assertKey("KEYCODE_MOVE_END", KeyEvent.KEYCODE_MOVE_END);
        assertKey("KEYCODE_PAGE_UP", KeyEvent.KEYCODE_PAGE_UP);
        assertKey("KEYCODE_PAGE_DOWN", KeyEvent.KEYCODE_PAGE_DOWN);
        assertKey("KEYCODE_INSERT", KeyEvent.KEYCODE_INSERT);
        assertKey("KEYCODE_SPACE", KeyEvent.KEYCODE_SPACE);

        // Bloqueos y sistema (6)
        assertKey("KEYCODE_CAPS_LOCK", KeyEvent.KEYCODE_CAPS_LOCK);
        assertKey("KEYCODE_NUM_LOCK", KeyEvent.KEYCODE_NUM_LOCK);
        assertKey("KEYCODE_SCROLL_LOCK", KeyEvent.KEYCODE_SCROLL_LOCK);
        assertKey("KEYCODE_SYSRQ", KeyEvent.KEYCODE_SYSRQ);
        assertKey("KEYCODE_BREAK", KeyEvent.KEYCODE_BREAK);
        assertKey("KEYCODE_MENU", KeyEvent.KEYCODE_MENU);

        // F1-F12 (12)
        assertKey("KEYCODE_F1", KeyEvent.KEYCODE_F1);
        assertKey("KEYCODE_F2", KeyEvent.KEYCODE_F2);
        assertKey("KEYCODE_F3", KeyEvent.KEYCODE_F3);
        assertKey("KEYCODE_F4", KeyEvent.KEYCODE_F4);
        assertKey("KEYCODE_F5", KeyEvent.KEYCODE_F5);
        assertKey("KEYCODE_F6", KeyEvent.KEYCODE_F6);
        assertKey("KEYCODE_F7", KeyEvent.KEYCODE_F7);
        assertKey("KEYCODE_F8", KeyEvent.KEYCODE_F8);
        assertKey("KEYCODE_F9", KeyEvent.KEYCODE_F9);
        assertKey("KEYCODE_F10", KeyEvent.KEYCODE_F10);
        assertKey("KEYCODE_F11", KeyEvent.KEYCODE_F11);
        assertKey("KEYCODE_F12", KeyEvent.KEYCODE_F12);
    }

    @Test
    public void findByNameNormalizesAndRejectsUnknown() {
        assertEquals(KeyEvent.KEYCODE_DEL, KeyCatalog.resolveKeyCode("KEYCODE_DEL"));
        assertEquals(KeyEvent.KEYCODE_DEL, KeyCatalog.resolveKeyCode("del"));
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, KeyCatalog.resolveKeyCode("  dpad_left "));
        assertTrue(KeyCatalog.isKnownKey("F12"));

        assertNull(KeyCatalog.findByName(null));
        assertNull(KeyCatalog.findByName(""));
        assertNull(KeyCatalog.findByName("   "));
        assertNull(KeyCatalog.findByName("KEYCODE_DOES_NOT_EXIST"));
        assertEquals(KeyEvent.KEYCODE_UNKNOWN, KeyCatalog.resolveKeyCode("INVALID"));
        assertFalse(KeyCatalog.isKnownKey("INVALID"));
    }

    @Test
    public void dispatcherSendsActionDownThenActionUpWithSameTimestamp() {
        List<int[]> events = new ArrayList<>();
        List<Long> timestamps = new ArrayList<>();

        boolean ok = SpecialKeyDispatcher.dispatchTo((downTime, eventTime, action, keyCode, repeat, metaState) -> {
            assertEquals(downTime, eventTime);
            timestamps.add(eventTime);
            events.add(new int[]{action, keyCode, repeat, metaState});
            return true;
        }, 123456L, KeyEvent.KEYCODE_DEL, 0);

        assertTrue(ok);
        assertEquals(2, events.size());
        assertEquals(Long.valueOf(123456L), timestamps.get(0));
        assertEquals(Long.valueOf(123456L), timestamps.get(1));

        assertEquals(KeyEvent.ACTION_DOWN, events.get(0)[0]);
        assertEquals(KeyEvent.KEYCODE_DEL, events.get(0)[1]);
        assertEquals(0, events.get(0)[2]);
        assertEquals(0, events.get(0)[3]);

        assertEquals(KeyEvent.ACTION_UP, events.get(1)[0]);
        assertEquals(KeyEvent.KEYCODE_DEL, events.get(1)[1]);
        assertEquals(0, events.get(1)[2]);
        assertEquals(0, events.get(1)[3]);
    }

    @Test
    public void dispatcherRejectsInvalidInputsAndStopsIfDownFails() {
        assertFalse(SpecialKeyDispatcher.dispatch(null, KeyEvent.KEYCODE_DEL, 0));
        assertFalse(SpecialKeyDispatcher.dispatchTo(null, 100L, KeyEvent.KEYCODE_DEL, 0));

        List<Integer> actions = new ArrayList<>();
        assertFalse(SpecialKeyDispatcher.dispatchTo((d, e, action, code, r, m) -> {
            actions.add(action);
            return true;
        }, 100L, KeyEvent.KEYCODE_UNKNOWN, 0));
        assertTrue(actions.isEmpty());

        assertFalse(SpecialKeyDispatcher.dispatchTo((d, e, action, code, r, m) -> {
            actions.add(action);
            return false;
        }, 100L, KeyEvent.KEYCODE_ENTER, 0));
        assertEquals(1, actions.size());
        assertEquals(Integer.valueOf(KeyEvent.ACTION_DOWN), actions.get(0));
    }

    private static void assertKey(String codeName, int expectedKeyCode) {
        KeyCatalog.SpecialKey key = KeyCatalog.findByName(codeName);
        assertNotNull("Missing key: " + codeName, key);
        assertEquals(codeName, key.getCodeName());
        assertEquals(expectedKeyCode, key.getKeyCode());
    }
}
