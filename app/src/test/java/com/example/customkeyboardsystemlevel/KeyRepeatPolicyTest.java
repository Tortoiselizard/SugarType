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
}
