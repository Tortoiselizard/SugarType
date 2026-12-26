package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.KeyAction;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class KeyRepeatPolicyTest {

    @Test
    public void constantsMatchApprovedSpec() {
        assertEquals(400L, KeyRepeatPolicy.INITIAL_DELAY_MS);
        assertEquals(50L, KeyRepeatPolicy.REPEAT_INTERVAL_MS);
    }

    @Test
    public void authorizesRepeatInWorkingModeWithVisibleButtonsAndRepeatablePrimary() {
        KeyAction repeatHold = KeyAction.repeatPrimary();

        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.text("a")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.text("@")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.text(" ")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_SPACE")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_DEL")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_FORWARD_DEL")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_ENTER")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_TAB")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_DPAD_LEFT")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_DPAD_RIGHT")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_DPAD_UP")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_DPAD_DOWN")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_PAGE_UP")));
        assertTrue(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_PAGE_DOWN")));
    }

    @Test
    public void blocksRepeatInEditingModeOrWhenButtonsHidden() {
        KeyAction repeatHold = KeyAction.repeatPrimary();
        KeyAction primary = KeyAction.text("a");

        assertFalse(KeyRepeatPolicy.canRepeat(false, true, repeatHold, primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, false, repeatHold, primary));
        assertFalse(KeyRepeatPolicy.canRepeat(false, false, repeatHold, primary));
    }

    @Test
    public void blocksRepeatWhenHoldIsNotRepeatPrimary() {
        KeyAction primary = KeyAction.text("a");

        assertFalse(KeyRepeatPolicy.canRepeat(true, true, null, primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.none(), primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.text("A"), primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.key("KEYCODE_ENTER"), primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.modifier("SHIFT"), primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.layerSwitch("symbols"), primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.hideKeyboard(), primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.suggestion(), primary));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, KeyAction.voiceDictation(), primary));
    }

    @Test
    public void blocksRepeatWhenPrimaryActionIsNotRepeatable() {
        KeyAction repeatHold = KeyAction.repeatPrimary();

        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, null));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.none()));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.text("")));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.modifier("CTRL")));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.layerSwitch("symbols")));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.hideKeyboard()));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.suggestion()));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.voiceDictation()));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.repeatPrimary()));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_ESCAPE")));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_CAPS_LOCK")));
        assertFalse(KeyRepeatPolicy.canRepeat(true, true, repeatHold, KeyAction.key("KEYCODE_F1")));
    }

    @Test
    public void shouldTriggerTapOnReleaseOnlyIfRepeatDidNotStart() {
        assertTrue(KeyRepeatPolicy.shouldTriggerTapOnRelease(true, true, false));
        assertFalse(KeyRepeatPolicy.shouldTriggerTapOnRelease(true, true, true));
        assertFalse(KeyRepeatPolicy.shouldTriggerTapOnRelease(false, true, false));
        assertFalse(KeyRepeatPolicy.shouldTriggerTapOnRelease(true, false, false));
    }

    @Test
    public void authorizesDirectionRepeatWithRepeatableActionsAndRepeatHold() {
        KeyAction repeatHold = KeyAction.repeatPrimary();

        assertTrue(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.text("m")));
        assertTrue(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.text(" ")));
        assertTrue(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.key("KEYCODE_DEL")));
        assertTrue(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.key("KEYCODE_SPACE")));
        assertTrue(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.key("KEYCODE_ENTER")));
        assertTrue(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.key("KEYCODE_DPAD_LEFT")));
        assertTrue(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.key("KEYCODE_PAGE_DOWN")));
    }

    @Test
    public void blocksDirectionRepeatWhenModeHoldOrActionIsNotEligible() {
        KeyAction repeatHold = KeyAction.repeatPrimary();
        KeyAction repeatableDir = KeyAction.text("m");

        // Fuera de WORKING o botones ocultos
        assertFalse(KeyRepeatPolicy.canRepeatDirection(false, true, repeatHold, repeatableDir));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, false, repeatHold, repeatableDir));

        // Sin HOLD = REPEAT_PRIMARY
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, null, repeatableDir));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, KeyAction.none(), repeatableDir));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, KeyAction.text("O"), repeatableDir));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, KeyAction.layerSwitch("symbols"), repeatableDir));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, KeyAction.suggestion(), repeatableDir));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, KeyAction.voiceDictation(), repeatableDir));

        // Acciones direccionales no repetibles
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, null));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.none()));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.text("")));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.layerSwitch("symbols")));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.hideKeyboard()));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.suggestion()));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.voiceDictation()));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.modifier("SHIFT")));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.key("KEYCODE_ESCAPE")));
        assertFalse(KeyRepeatPolicy.canRepeatDirection(true, true, repeatHold, KeyAction.key("KEYCODE_F1")));
    }

    @Test
    public void shouldTriggerSwipeOnReleaseOnlyIfRepeatDidNotStart() {
        assertTrue(KeyRepeatPolicy.shouldTriggerSwipeOnRelease(true, true, false));
        assertFalse(KeyRepeatPolicy.shouldTriggerSwipeOnRelease(true, true, true));
        assertFalse(KeyRepeatPolicy.shouldTriggerSwipeOnRelease(false, true, false));
        assertFalse(KeyRepeatPolicy.shouldTriggerSwipeOnRelease(true, false, false));
    }

    @Test
    public void evaluatesDirectionTransitionsWithoutResettingOnSameDirection() {
        // Entrar desde NONE a una dirección -> START
        assertEquals(
                KeyRepeatPolicy.DirectionTransition.START,
                KeyRepeatPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.NONE,
                        StatefulButtonView.Direction.LEFT
                )
        );
        // Micro-movimientos dentro de la misma dirección -> KEEP
        assertEquals(
                KeyRepeatPolicy.DirectionTransition.KEEP,
                KeyRepeatPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.LEFT,
                        StatefulButtonView.Direction.LEFT
                )
        );
        // Cambiar de una dirección a otra -> START (cancela anterior e inicia nueva)
        assertEquals(
                KeyRepeatPolicy.DirectionTransition.START,
                KeyRepeatPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.LEFT,
                        StatefulButtonView.Direction.UP
                )
        );
        // Volver al centro (NONE) -> CANCEL
        assertEquals(
                KeyRepeatPolicy.DirectionTransition.CANCEL,
                KeyRepeatPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.UP,
                        StatefulButtonView.Direction.NONE
                )
        );
        // Permanecer en NONE (o null) -> KEEP
        assertEquals(
                KeyRepeatPolicy.DirectionTransition.KEEP,
                KeyRepeatPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.NONE,
                        StatefulButtonView.Direction.NONE
                )
        );
        assertEquals(
                KeyRepeatPolicy.DirectionTransition.KEEP,
                KeyRepeatPolicy.evaluateDirectionTransition(null, null)
        );
        assertEquals(
                KeyRepeatPolicy.DirectionTransition.START,
                KeyRepeatPolicy.evaluateDirectionTransition(null, StatefulButtonView.Direction.RIGHT)
        );
    }
}
