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

    @Test
    public void repeatTriggersInWorkingModeWhenVisibleAndEnabled() {
        assertTrue(ButtonHapticPolicy.shouldTriggerKeyRepeat(
                StatefulButtonView.State.WORKING,
                true,
                true
        ));
    }

    @Test
    public void repeatSkipsInEditingModeOrNullState() {
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyRepeat(
                StatefulButtonView.State.EDITING,
                true,
                true
        ));
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyRepeat(
                null,
                true,
                true
        ));
    }

    @Test
    public void repeatSkipsWhenButtonsHidden() {
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyRepeat(
                StatefulButtonView.State.WORKING,
                false,
                true
        ));
    }

    @Test
    public void repeatSkipsWhenFlagDisabled() {
        assertFalse(ButtonHapticPolicy.shouldTriggerKeyRepeat(
                StatefulButtonView.State.WORKING,
                true,
                false
        ));
    }

    @Test
    public void swipeWordCommitTriggersInWorkingModeWhenVisibleEnabledAndCommitted() {
        assertTrue(ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                StatefulButtonView.State.WORKING,
                true,
                true,
                true
        ));
    }

    @Test
    public void swipeWordCommitSkipsWhenNoWordCommitted() {
        assertFalse(ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                StatefulButtonView.State.WORKING,
                true,
                true,
                false
        ));
    }

    @Test
    public void swipeWordCommitSkipsInEditingModeOrNullState() {
        assertFalse(ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                StatefulButtonView.State.EDITING,
                true,
                true,
                true
        ));
        assertFalse(ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                null,
                true,
                true,
                true
        ));
    }

    @Test
    public void swipeWordCommitSkipsWhenButtonsHiddenOrFlagDisabled() {
        assertFalse(ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                StatefulButtonView.State.WORKING,
                false,
                true,
                true
        ));
        assertFalse(ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                StatefulButtonView.State.WORKING,
                true,
                false,
                true
        ));
    }
}
