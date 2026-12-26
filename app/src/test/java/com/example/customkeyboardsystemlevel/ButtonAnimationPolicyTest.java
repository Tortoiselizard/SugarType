package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ButtonAnimationPolicyTest {

    @Test
    public void defaultsMatchApprovedEffect() {
        assertTrue(ButtonAnimationPolicy.DEFAULT_ANIMATIONS_ENABLED);
        assertEquals(0f, ButtonAnimationPolicy.ENTER_START_ALPHA, 0.0001f);
        assertEquals(1f, ButtonAnimationPolicy.ENTER_END_ALPHA, 0.0001f);
        assertEquals(0.65f, ButtonAnimationPolicy.ENTER_START_SCALE, 0.0001f);
        assertEquals(1f, ButtonAnimationPolicy.ENTER_END_SCALE, 0.0001f);
        assertEquals(0f, ButtonAnimationPolicy.EXIT_END_ALPHA, 0.0001f);
        assertEquals(0.65f, ButtonAnimationPolicy.EXIT_END_SCALE, 0.0001f);
        assertEquals(250L, ButtonAnimationPolicy.ENTER_DURATION_MS);
        assertEquals(200L, ButtonAnimationPolicy.EXIT_DURATION_MS);
    }

    @Test
    public void animatesEnterInNormalWorkingOpen() {
        assertTrue(ButtonAnimationPolicy.shouldAnimateEnter(
                StatefulButtonView.State.WORKING,
                true,
                1.0f,
                false,
                false
        ));
    }

    @Test
    public void animatesExitInNormalWorkingClose() {
        assertTrue(ButtonAnimationPolicy.shouldAnimateExit(
                StatefulButtonView.State.WORKING,
                true,
                1.0f,
                true
        ));
    }

    @Test
    public void skipsAnimationsWhenFlagDisabled() {
        assertFalse(ButtonAnimationPolicy.shouldAnimateEnter(
                StatefulButtonView.State.WORKING,
                false,
                1.0f,
                false,
                false
        ));
        assertFalse(ButtonAnimationPolicy.shouldAnimateExit(
                StatefulButtonView.State.WORKING,
                false,
                1.0f,
                true
        ));
    }

    @Test
    public void skipsAnimationsWhenSystemAnimationsDisabled() {
        assertFalse(ButtonAnimationPolicy.areSystemAnimationsEnabled(0f));
        assertFalse(ButtonAnimationPolicy.areSystemAnimationsEnabled(-1f));
        assertFalse(ButtonAnimationPolicy.areSystemAnimationsEnabled(Float.NaN));
        assertTrue(ButtonAnimationPolicy.areSystemAnimationsEnabled(0.5f));

        assertFalse(ButtonAnimationPolicy.shouldAnimateEnter(
                StatefulButtonView.State.WORKING,
                true,
                0f,
                false,
                false
        ));
        assertFalse(ButtonAnimationPolicy.shouldAnimateExit(
                StatefulButtonView.State.WORKING,
                true,
                0f,
                true
        ));
    }

    @Test
    public void skipsAnimationsInEditingModeOrNullState() {
        assertFalse(ButtonAnimationPolicy.shouldAnimateEnter(
                StatefulButtonView.State.EDITING,
                true,
                1.0f,
                false,
                false
        ));
        assertFalse(ButtonAnimationPolicy.shouldAnimateExit(
                StatefulButtonView.State.EDITING,
                true,
                1.0f,
                true
        ));
        assertFalse(ButtonAnimationPolicy.shouldAnimateEnter(
                null,
                true,
                1.0f,
                false,
                false
        ));
        assertFalse(ButtonAnimationPolicy.shouldAnimateExit(
                null,
                true,
                1.0f,
                true
        ));
    }

    @Test
    public void skipsEnterAnimationOnRotationOrImmediateReload() {
        assertFalse(ButtonAnimationPolicy.shouldAnimateEnter(
                StatefulButtonView.State.WORKING,
                true,
                1.0f,
                false,
                true
        ));
    }

    @Test
    public void skipsEnterWhenAlreadyVisibleAndExitWhenAlreadyHidden() {
        assertFalse(ButtonAnimationPolicy.shouldAnimateEnter(
                StatefulButtonView.State.WORKING,
                true,
                1.0f,
                true,
                false
        ));
        assertFalse(ButtonAnimationPolicy.shouldAnimateExit(
                StatefulButtonView.State.WORKING,
                true,
                1.0f,
                false
        ));
    }

    @Test
    public void startsEnterOnlyWhenGenerationMatchesAndStillVisible() {
        assertTrue(ButtonAnimationPolicy.shouldStartEnter(5, 5, true));
        assertFalse(ButtonAnimationPolicy.shouldStartEnter(5, 6, true));
        assertFalse(ButtonAnimationPolicy.shouldStartEnter(5, 5, false));
        assertFalse(ButtonAnimationPolicy.shouldStartEnter(5, 6, false));
    }

    @Test
    public void finalizesExitOnlyWhenGenerationMatchesAndStillHidden() {
        assertTrue(ButtonAnimationPolicy.shouldFinalizeExit(3, 3, false));
        assertFalse(ButtonAnimationPolicy.shouldFinalizeExit(3, 4, false));
        assertFalse(ButtonAnimationPolicy.shouldFinalizeExit(3, 3, true));
        assertFalse(ButtonAnimationPolicy.shouldFinalizeExit(3, 4, true));
    }
}
