package com.example.customkeyboardsystemlevel;

import android.view.MotionEvent;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ButtonHapticPolicyTest {

    @Test
    public void defaultFlagIsEnabled() {
        assertTrue(ButtonHapticPolicy.DEFAULT_HAPTIC_FEEDBACK_ENABLED);
    }

    @Test
    public void triggersOnActionDownInWorkingModeWhenVisibleAndEnabled() {
        assertTrue(ButtonHapticPolicy.shouldTriggerKeyTap(
                StatefulButtonView.State.WORKING,
                true,
                true,
                MotionEvent.ACTION_DOWN
        ));
    }

    @Test
    public void skipsInEditingModeOrNullState() {
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyTap(
                StatefulButtonView.State.EDITING,
                true,
                true,
                MotionEvent.ACTION_DOWN
        ));
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyTap(
                null,
                true,
                true,
                MotionEvent.ACTION_DOWN
        ));
    }

    @Test
    public void skipsWhenButtonsHidden() {
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyTap(
                StatefulButtonView.State.WORKING,
                false,
                true,
                MotionEvent.ACTION_DOWN
        ));
    }

    @Test
    public void skipsWhenFlagDisabled() {
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyTap(
                StatefulButtonView.State.WORKING,
                true,
                false,
                MotionEvent.ACTION_DOWN
        ));
    }

    @Test
    public void skipsOnNonDownMotionEvents() {
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyTap(
                StatefulButtonView.State.WORKING,
                true,
                true,
                MotionEvent.ACTION_MOVE
        ));
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyTap(
                StatefulButtonView.State.WORKING,
                true,
                true,
                MotionEvent.ACTION_UP
        ));
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyTap(
                StatefulButtonView.State.WORKING,
                true,
                true,
                MotionEvent.ACTION_CANCEL
        ));
    }
}
