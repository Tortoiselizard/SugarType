package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SwipeTypingPolicyTest {

    @Test
    public void swipeTypingModeOnBlocksDirectionalGesturesButKeepsPrimaryTap() {
        assertFalse(SwipeTypingPolicy.shouldAllowDirectionalSwipe(true));
        assertFalse(SwipeTypingPolicy.shouldAllowDirectionalRepeat(true));
        assertFalse(SwipeTypingPolicy.shouldAllowDirectionalModifierLock(true));
        assertTrue(SwipeTypingPolicy.shouldAllowPrimaryTap(true));
    }

    @Test
    public void swipeTypingModeOffAllowsAllGesturesNormally() {
        assertTrue(SwipeTypingPolicy.shouldAllowDirectionalSwipe(false));
        assertTrue(SwipeTypingPolicy.shouldAllowDirectionalRepeat(false));
        assertTrue(SwipeTypingPolicy.shouldAllowDirectionalModifierLock(false));
        assertTrue(SwipeTypingPolicy.shouldAllowPrimaryTap(false));
    }

    @Test
    public void hasSwipeTypingModeActionDetectsActionInAnyGesture() {
        LayerConfig layer = new LayerConfig("base", "Base");
        layer.setAction("1", GestureType.CLICK, KeyAction.text("a"));
        layer.setAction("2", GestureType.CLICK, KeyAction.swipeTypingMode());
        layer.setAction("3", GestureType.HOLD, KeyAction.swipeTypingMode());
        layer.setAction("4", GestureType.UP, KeyAction.swipeTypingMode());

        assertFalse(SwipeTypingPolicy.hasSwipeTypingModeAction(null, "2"));
        assertFalse(SwipeTypingPolicy.hasSwipeTypingModeAction(layer, null));
        assertFalse(SwipeTypingPolicy.hasSwipeTypingModeAction(layer, "  "));
        assertFalse(SwipeTypingPolicy.hasSwipeTypingModeAction(layer, "1"));
        assertTrue(SwipeTypingPolicy.hasSwipeTypingModeAction(layer, "2"));
        assertTrue(SwipeTypingPolicy.hasSwipeTypingModeAction(layer, "3"));
        assertTrue(SwipeTypingPolicy.hasSwipeTypingModeAction(layer, "4"));
    }

    @Test
    public void shouldHighlightButtonOnlyWhenActiveInWorkingMode() {
        assertTrue(SwipeTypingPolicy.shouldHighlightButton(true, true, false));
        assertFalse(SwipeTypingPolicy.shouldHighlightButton(true, false, false));
        assertFalse(SwipeTypingPolicy.shouldHighlightButton(false, true, false));
        assertFalse(SwipeTypingPolicy.shouldHighlightButton(true, true, true));
    }

    @Test
    public void shouldResetOnPackageChangeTriggersOnlyBetweenDifferentApps() {
        assertTrue(SwipeTypingPolicy.shouldResetOnPackageChange("com.app.one", "com.app.two"));
        assertFalse(SwipeTypingPolicy.shouldResetOnPackageChange("com.app.one", "com.app.one"));
        assertFalse(SwipeTypingPolicy.shouldResetOnPackageChange(null, "com.app.two"));
        assertFalse(SwipeTypingPolicy.shouldResetOnPackageChange("", "com.app.two"));
        assertFalse(SwipeTypingPolicy.shouldResetOnPackageChange("com.app.one", null));
        assertFalse(SwipeTypingPolicy.shouldResetOnPackageChange("com.app.one", ""));
    }

    @Test
    public void resolveHintsAlphaDimsDirectionalHintsOnlyInWorkingWhenSwipeTypingIsActive() {
        assertEquals(0.35f, StatefulButtonView.resolveHintsAlpha(true, false), 0.0001f);
        assertEquals(1.0f, StatefulButtonView.resolveHintsAlpha(false, false), 0.0001f);
        assertEquals(1.0f, StatefulButtonView.resolveHintsAlpha(true, true), 0.0001f);
        assertEquals(1.0f, StatefulButtonView.resolveHintsAlpha(false, true), 0.0001f);
    }
}
