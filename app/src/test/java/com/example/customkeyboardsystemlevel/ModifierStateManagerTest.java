package com.example.customkeyboardsystemlevel;

import android.view.KeyEvent;

import com.example.customkeyboardsystemlevel.config.ModifierKey;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ModifierStateManagerTest {

    @Test
    public void modifierKeyLookupHandlesNamesAliasesAndInvalid() {
        assertEquals(ModifierKey.CTRL, ModifierKey.findByName("CTRL"));
        assertEquals(ModifierKey.CTRL, ModifierKey.findByName(" ctrl "));
        assertEquals(ModifierKey.CTRL, ModifierKey.findByName("control"));
        assertEquals(ModifierKey.ALT, ModifierKey.findByName("Alt"));
        assertEquals(ModifierKey.SHIFT, ModifierKey.findByName("SHIFT"));
        assertEquals(ModifierKey.META, ModifierKey.findByName("meta"));
        assertEquals(ModifierKey.META, ModifierKey.findByName("super"));
        assertEquals(ModifierKey.META, ModifierKey.findByName("win"));

        assertTrue(ModifierKey.isKnown("CTRL"));
        assertFalse(ModifierKey.isKnown("UNKNOWN"));
        assertNull(ModifierKey.findByName(null));
        assertNull(ModifierKey.findByName(""));
        assertNull(ModifierKey.findByName("   "));
        assertNull(ModifierKey.findByName("FN"));
    }

    @Test
    public void toggleAlternatesOffAndActiveAndTurnsOffLocked() {
        ModifierStateManager manager = new ModifierStateManager();
        assertEquals(ModifierStateManager.ModifierState.OFF, manager.getState(ModifierKey.CTRL));
        assertFalse(manager.isActive(ModifierKey.CTRL));
        assertFalse(manager.hasAnyActive());

        // 1er toque: OFF -> ACTIVE (1x)
        assertEquals(ModifierStateManager.ModifierState.ACTIVE, manager.toggle(ModifierKey.CTRL));
        assertTrue(manager.isActive(ModifierKey.CTRL));
        assertTrue(manager.hasAnyActive());
        assertTrue(manager.hasCommandModifierActive());

        // 2do toque: ACTIVE -> OFF
        assertEquals(ModifierStateManager.ModifierState.OFF, manager.toggle(ModifierKey.CTRL));
        assertFalse(manager.isActive(ModifierKey.CTRL));
        assertFalse(manager.hasAnyActive());
        assertFalse(manager.hasCommandModifierActive());

        // Mantener presionado desde OFF: lock -> LOCKED (FIJO)
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.lock(ModifierKey.CTRL));
        assertTrue(manager.isActive(ModifierKey.CTRL));
        assertTrue(manager.hasCommandModifierActive());

        // Toque cuando está LOCKED -> OFF
        assertEquals(ModifierStateManager.ModifierState.OFF, manager.toggle(ModifierKey.CTRL));
        assertFalse(manager.isActive(ModifierKey.CTRL));
        assertFalse(manager.hasAnyActive());
    }

    @Test
    public void lockTransitionsDirectlyFromAnyStateToLocked() {
        ModifierStateManager manager = new ModifierStateManager();

        // Desde OFF -> LOCKED
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.lock(ModifierKey.SHIFT));
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.getState(ModifierKey.SHIFT));

        // Desde LOCKED -> sigue LOCKED
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.lock(ModifierKey.SHIFT));
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.getState(ModifierKey.SHIFT));

        // Desde ACTIVE -> LOCKED
        manager.toggle(ModifierKey.ALT);
        assertEquals(ModifierStateManager.ModifierState.ACTIVE, manager.getState(ModifierKey.ALT));
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.lock(ModifierKey.ALT));
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.getState(ModifierKey.ALT));

        // null es seguro
        assertEquals(ModifierStateManager.ModifierState.OFF, manager.lock(null));
    }

    @Test
    public void multipleModifiersCombineMetaStateBitsAndDispatchToKeyEvent() {
        ModifierStateManager manager = new ModifierStateManager();
        manager.toggle(ModifierKey.CTRL);
        manager.toggle(ModifierKey.ALT);

        int combined = manager.getCombinedMetaState();
        int expected = KeyEvent.META_CTRL_ON | KeyEvent.META_CTRL_LEFT_ON
                | KeyEvent.META_ALT_ON | KeyEvent.META_ALT_LEFT_ON;
        assertEquals(expected, combined);
        assertTrue((combined & KeyEvent.META_CTRL_ON) != 0);
        assertTrue((combined & KeyEvent.META_ALT_ON) != 0);
        assertEquals(0, combined & KeyEvent.META_SHIFT_ON);
        assertEquals(0, combined & KeyEvent.META_META_ON);

        List<int[]> sent = new ArrayList<>();
        boolean ok = SpecialKeyDispatcher.dispatchTo(
                (downTime, eventTime, action, keyCode, repeat, metaState) -> {
                    sent.add(new int[]{action, keyCode, metaState});
                    return true;
                },
                5000L,
                KeyEvent.KEYCODE_TAB,
                combined
        );

        assertTrue(ok);
        assertEquals(2, sent.size());
        assertEquals(KeyEvent.ACTION_DOWN, sent.get(0)[0]);
        assertEquals(KeyEvent.KEYCODE_TAB, sent.get(0)[1]);
        assertEquals(expected, sent.get(0)[2]);
        assertEquals(KeyEvent.ACTION_UP, sent.get(1)[0]);
        assertEquals(KeyEvent.KEYCODE_TAB, sent.get(1)[1]);
        assertEquals(expected, sent.get(1)[2]);
    }

    @Test
    public void consumeOneShotClearsActiveButKeepsLocked() {
        ModifierStateManager manager = new ModifierStateManager();
        // Ctrl en ACTIVE (1 toque)
        manager.toggle(ModifierKey.CTRL);
        // Shift en LOCKED (mantener presionado)
        manager.lock(ModifierKey.SHIFT);

        assertTrue(manager.consumeOneShot());
        assertEquals(ModifierStateManager.ModifierState.OFF, manager.getState(ModifierKey.CTRL));
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.getState(ModifierKey.SHIFT));
        assertEquals(KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON, manager.getCombinedMetaState());
        assertFalse(manager.hasCommandModifierActive());

        // Segunda llamada no cambia nada porque solo queda LOCKED
        assertFalse(manager.consumeOneShot());
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.getState(ModifierKey.SHIFT));
    }

    @Test
    public void clearAllResetsActiveAndLockedModifiers() {
        ModifierStateManager manager = new ModifierStateManager();
        manager.toggle(ModifierKey.CTRL);
        manager.lock(ModifierKey.ALT); // LOCKED
        manager.toggle(ModifierKey.META);

        assertTrue(manager.clearAll());
        assertEquals(0, manager.getCombinedMetaState());
        assertFalse(manager.hasAnyActive());
        for (ModifierKey key : ModifierKey.values()) {
            assertEquals(ModifierStateManager.ModifierState.OFF, manager.getState(key));
        }

        // Segunda llamada devuelve false porque ya estaba todo apagado
        assertFalse(manager.clearAll());
    }

    @Test
    public void snapshotReturnsIsolatedCopyOfStates() {
        ModifierStateManager manager = new ModifierStateManager();
        manager.toggle(ModifierKey.SHIFT);
        Map<ModifierKey, ModifierStateManager.ModifierState> snapshot = manager.snapshotStates();

        assertEquals(ModifierStateManager.ModifierState.ACTIVE, snapshot.get(ModifierKey.SHIFT));
        assertEquals(ModifierStateManager.ModifierState.OFF, snapshot.get(ModifierKey.CTRL));

        manager.clearAll();
        // La copia tomada antes no debe cambiar
        assertEquals(ModifierStateManager.ModifierState.ACTIVE, snapshot.get(ModifierKey.SHIFT));
    }

    @Test
    public void charKeyMapperTranslatesLettersDigitsAndSymbols() {
        assertEquals(KeyEvent.KEYCODE_A, CharKeyMapper.resolveKeyCode('a'));
        assertEquals(KeyEvent.KEYCODE_A, CharKeyMapper.resolveKeyCode('A'));
        assertEquals(KeyEvent.KEYCODE_C, CharKeyMapper.resolveKeyCode('c'));
        assertEquals(KeyEvent.KEYCODE_Z, CharKeyMapper.resolveKeyCode('z'));
        assertEquals(KeyEvent.KEYCODE_0, CharKeyMapper.resolveKeyCode('0'));
        assertEquals(KeyEvent.KEYCODE_9, CharKeyMapper.resolveKeyCode('9'));
        assertEquals(KeyEvent.KEYCODE_SPACE, CharKeyMapper.resolveKeyCode(' '));
        assertEquals(KeyEvent.KEYCODE_SLASH, CharKeyMapper.resolveKeyCode('/'));
        assertEquals(KeyEvent.KEYCODE_MINUS, CharKeyMapper.resolveKeyCode('-'));
        assertEquals(KeyEvent.KEYCODE_ENTER, CharKeyMapper.resolveKeyCode('\n'));
        assertEquals(KeyEvent.KEYCODE_TAB, CharKeyMapper.resolveKeyCode('\t'));

        // Carácter fuera de la tabla y sin KeyCharacterMap en JVM devuelve KEYCODE_UNKNOWN sin fallar
        assertEquals(KeyEvent.KEYCODE_UNKNOWN, CharKeyMapper.resolveKeyCode('€'));
    }
}
