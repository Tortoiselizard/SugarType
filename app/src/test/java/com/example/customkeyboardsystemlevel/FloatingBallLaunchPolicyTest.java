package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.LayerType;
import com.example.customkeyboardsystemlevel.config.Orientation;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FloatingBallLaunchPolicyTest {

    private static final int INPUT_TYPE_TEXT = 1;

    @Test
    public void detectsRealTextInputAndIgnoresNullOrDisconnectedInputs() {
        assertTrue(FloatingBallLaunchPolicy.hasActiveTextInput(true, INPUT_TYPE_TEXT, true));
        assertFalse(FloatingBallLaunchPolicy.hasActiveTextInput(true, FloatingBallLaunchPolicy.INPUT_TYPE_NULL, true));
        assertFalse(FloatingBallLaunchPolicy.hasActiveTextInput(false, INPUT_TYPE_TEXT, true));
        assertFalse(FloatingBallLaunchPolicy.hasActiveTextInput(true, INPUT_TYPE_TEXT, false));
        assertFalse(FloatingBallLaunchPolicy.hasActiveTextInput(false, FloatingBallLaunchPolicy.INPUT_TYPE_NULL, false));
    }

    @Test
    public void opensFirstTrackpadLayerWhenNoActiveInputAndTrackpadExists() {
        LayerConfig base = new LayerConfig("base", "Base");
        LayerConfig symbols = new LayerConfig("symbols", "Simbolos");
        LayerConfig trackpad1 = new LayerConfig("tp_1", "Trackpad 1", null, LayerType.TRACKPAD, null, null);
        LayerConfig trackpad2 = new LayerConfig("tp_2", "Trackpad 2", null, LayerType.TRACKPAD, null, null);
        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "layout_1",
                "Principal",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.emptyList(),
                Arrays.asList(base, symbols, trackpad1, trackpad2),
                "base"
        );

        assertEquals("tp_1", FloatingBallLaunchPolicy.findFirstTrackpadLayerId(layout));
        assertEquals("tp_1", FloatingBallLaunchPolicy.resolveTargetLayerId(layout, false));
    }

    @Test
    public void fallsBackToBaseLayerWhenNoActiveInputAndNoTrackpadConfigured() {
        LayerConfig base = new LayerConfig("base", "Base");
        LayerConfig symbols = new LayerConfig("symbols", "Simbolos");
        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "layout_1",
                "Principal",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.emptyList(),
                Arrays.asList(base, symbols),
                "base"
        );

        assertEquals("", FloatingBallLaunchPolicy.findFirstTrackpadLayerId(layout));
        assertEquals("base", FloatingBallLaunchPolicy.resolveTargetLayerId(layout, false));
    }

    @Test
    public void prioritizesBaseLayerWhenActiveInputEvenIfTrackpadExists() {
        LayerConfig base = new LayerConfig("base", "Base");
        LayerConfig trackpad = new LayerConfig("tp_1", "Trackpad", null, LayerType.TRACKPAD, null, null);
        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "layout_1",
                "Principal",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.emptyList(),
                Arrays.asList(base, trackpad),
                "base"
        );

        assertEquals("base", FloatingBallLaunchPolicy.resolveTargetLayerId(layout, true));
    }

    @Test
    public void handlesNullOrEmptyLayoutSafely() {
        assertEquals("", FloatingBallLaunchPolicy.findFirstTrackpadLayerId(null));
        assertEquals("", FloatingBallLaunchPolicy.resolveTargetLayerId(null, false));
        assertEquals("", FloatingBallLaunchPolicy.resolveTargetLayerId(null, true));

        KeyboardLayoutConfig emptyLayout = new KeyboardLayoutConfig(
                "empty",
                "Vacia",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.emptyList(),
                Collections.emptyList(),
                ""
        );
        assertEquals("", FloatingBallLaunchPolicy.resolveTargetLayerId(emptyLayout, false));
        assertEquals("", FloatingBallLaunchPolicy.resolveTargetLayerId(emptyLayout, true));
    }

    @Test
    public void keepsManualOverlayWithoutInputUntilRealInputAppears() {
        assertTrue(FloatingBallLaunchPolicy.shouldKeepManualOverlayWithoutInput(
                true, false, FloatingBallLaunchPolicy.INPUT_TYPE_NULL, false));
        assertTrue(FloatingBallLaunchPolicy.shouldKeepManualOverlayWithoutInput(
                true, true, FloatingBallLaunchPolicy.INPUT_TYPE_NULL, true));
        assertTrue(FloatingBallLaunchPolicy.shouldKeepManualOverlayWithoutInput(
                true, true, INPUT_TYPE_TEXT, false));

        assertFalse(FloatingBallLaunchPolicy.shouldKeepManualOverlayWithoutInput(
                true, true, INPUT_TYPE_TEXT, true));
        assertFalse(FloatingBallLaunchPolicy.shouldKeepManualOverlayWithoutInput(
                false, false, FloatingBallLaunchPolicy.INPUT_TYPE_NULL, false));
    }

    @Test
    public void blocksLaunchFromFloatingBallWhileEditingIsActive() {
        assertFalse(FloatingBallLaunchPolicy.canLaunchFromFloatingBall(true));
        assertTrue(FloatingBallLaunchPolicy.canLaunchFromFloatingBall(false));
    }
}
