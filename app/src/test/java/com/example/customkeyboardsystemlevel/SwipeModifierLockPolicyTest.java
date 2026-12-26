package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.KeyAction;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SwipeModifierLockPolicyTest {

    @Test
    public void recognizesValidModifierDirectionActions() {
        assertTrue(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.modifier("SHIFT")));
        assertTrue(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.modifier("CTRL")));
        assertTrue(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.modifier("ALT")));
        assertTrue(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.modifier("META")));
    }

    @Test
    public void rejectsNonModifierOrInvalidActions() {
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(null));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.none()));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.text("a")));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.key("KEYCODE_ENTER")));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.layerSwitch("symbols")));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.hideKeyboard()));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.repeatPrimary()));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.voiceDictation()));
        assertFalse(SwipeModifierLockPolicy.isModifierDirectionAction(KeyAction.modifier("INVALID_MOD")));
    }

    @Test
    public void authorizesDirectionalModifierLockInWorkingModeWithoutRepeatPrimary() {
        KeyAction shift = KeyAction.modifier("SHIFT");

        assertTrue(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, StatefulButtonView.Direction.UP, shift));
        assertTrue(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, StatefulButtonView.Direction.DOWN_LEFT, KeyAction.modifier("CTRL")));
        assertTrue(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, StatefulButtonView.Direction.RIGHT, KeyAction.modifier("ALT")));
        assertTrue(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, StatefulButtonView.Direction.UP_RIGHT, KeyAction.modifier("META")));
    }

    @Test
    public void blocksDirectionalModifierLockInEditingHiddenOrNoneDirection() {
        KeyAction shift = KeyAction.modifier("SHIFT");

        assertFalse(SwipeModifierLockPolicy.canLockDirectionModifier(
                false, true, StatefulButtonView.Direction.UP, shift));
        assertFalse(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, false, StatefulButtonView.Direction.UP, shift));
        assertFalse(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, StatefulButtonView.Direction.NONE, shift));
        assertFalse(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, null, shift));
        assertFalse(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, StatefulButtonView.Direction.UP, KeyAction.text("a")));
        assertFalse(SwipeModifierLockPolicy.canLockDirectionModifier(
                true, true, StatefulButtonView.Direction.UP, KeyAction.voiceDictation()));
    }

    @Test
    public void keepsTimerOnSameModifierDirectionAndRestartsOnOtherModifier() {
        assertEquals(
                SwipeModifierLockPolicy.DirectionTransition.START,
                SwipeModifierLockPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.NONE,
                        StatefulButtonView.Direction.UP,
                        true
                )
        );
        assertEquals(
                SwipeModifierLockPolicy.DirectionTransition.KEEP,
                SwipeModifierLockPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.UP,
                        StatefulButtonView.Direction.UP,
                        true
                )
        );
        assertEquals(
                SwipeModifierLockPolicy.DirectionTransition.START,
                SwipeModifierLockPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.UP,
                        StatefulButtonView.Direction.DOWN,
                        true
                )
        );
    }

    @Test
    public void cancelsTimerWhenReturningToCenterOrEnteringNonModifierDirection() {
        assertEquals(
                SwipeModifierLockPolicy.DirectionTransition.CANCEL,
                SwipeModifierLockPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.UP,
                        StatefulButtonView.Direction.NONE,
                        false
                )
        );
        assertEquals(
                SwipeModifierLockPolicy.DirectionTransition.CANCEL,
                SwipeModifierLockPolicy.evaluateDirectionTransition(
                        StatefulButtonView.Direction.UP,
                        StatefulButtonView.Direction.RIGHT,
                        false
                )
        );
        assertEquals(
                SwipeModifierLockPolicy.DirectionTransition.CANCEL,
                SwipeModifierLockPolicy.evaluateDirectionTransition(
                        null,
                        null,
                        true
                )
        );
    }

    @Test
    public void blocksSwipeToggleOnReleaseAfterDirectionalLockTriggered() {
        assertTrue(SwipeModifierLockPolicy.shouldTriggerSwipeOnRelease(true, true, false));
        assertFalse(SwipeModifierLockPolicy.shouldTriggerSwipeOnRelease(true, true, true));
        assertFalse(SwipeModifierLockPolicy.shouldTriggerSwipeOnRelease(false, true, false));
        assertFalse(SwipeModifierLockPolicy.shouldTriggerSwipeOnRelease(true, false, false));
    }
}
