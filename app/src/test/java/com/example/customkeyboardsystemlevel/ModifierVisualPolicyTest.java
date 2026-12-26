package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.ModifierKey;

import org.junit.Test;

import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ModifierVisualPolicyTest {

    @Test
    public void extractSecondaryModifiersReadsHoldAndDirectionsIgnoringClick() {
        LayerConfig layer = new LayerConfig("base", "Base");
        layer.setAction("1", GestureType.CLICK, KeyAction.modifier("CTRL"));
        layer.setAction("1", GestureType.HOLD, KeyAction.modifier("SHIFT"));
        layer.setAction("1", GestureType.UP, KeyAction.modifier("ALT"));
        layer.setAction("1", GestureType.DOWN_LEFT, KeyAction.modifier("META"));
        layer.setAction("1", GestureType.RIGHT, KeyAction.text("x"));
        layer.setAction("1", GestureType.LEFT, KeyAction.modifier("UNKNOWN"));

        Set<ModifierKey> secondary = ModifierVisualPolicy.extractSecondaryModifiers(layer, "1");

        assertEquals(
                EnumSet.of(ModifierKey.SHIFT, ModifierKey.ALT, ModifierKey.META),
                secondary
        );
    }

    @Test
    public void extractSecondaryModifiersReturnsEmptyWhenNoneOrNull() {
        LayerConfig layer = new LayerConfig("base", "Base");
        layer.setAction("2", GestureType.CLICK, KeyAction.modifier("SHIFT"));
        layer.setAction("2", GestureType.UP, KeyAction.text("a"));

        assertTrue(ModifierVisualPolicy.extractSecondaryModifiers(layer, "2").isEmpty());
        assertTrue(ModifierVisualPolicy.extractSecondaryModifiers(layer, "99").isEmpty());
        assertTrue(ModifierVisualPolicy.extractSecondaryModifiers(null, "2").isEmpty());
        assertTrue(ModifierVisualPolicy.extractSecondaryModifiers(layer, null).isEmpty());
        assertTrue(ModifierVisualPolicy.extractSecondaryModifiers(layer, "  ").isEmpty());
    }

    @Test
    public void secondaryModifierIlluminatesWithoutPrimaryBadge() {
        Map<ModifierKey, ModifierStateManager.ModifierState> states = new EnumMap<>(ModifierKey.class);
        states.put(ModifierKey.SHIFT, ModifierStateManager.ModifierState.ACTIVE);

        Set<ModifierKey> secondary = EnumSet.of(ModifierKey.SHIFT);

        assertEquals(
                StatefulButtonView.ModifierVisualState.ACTIVE,
                ModifierVisualPolicy.resolveOverallVisualState(null, secondary, states)
        );
        assertEquals(
                StatefulButtonView.ModifierVisualState.OFF,
                ModifierVisualPolicy.resolvePrimaryVisualState(null, states)
        );
    }

    @Test
    public void primaryModifierKeepsOverallAndPrimaryVisualState() {
        Map<ModifierKey, ModifierStateManager.ModifierState> states = new EnumMap<>(ModifierKey.class);
        states.put(ModifierKey.CTRL, ModifierStateManager.ModifierState.LOCKED);

        assertEquals(
                StatefulButtonView.ModifierVisualState.LOCKED,
                ModifierVisualPolicy.resolveOverallVisualState(ModifierKey.CTRL, Collections.emptySet(), states)
        );
        assertEquals(
                StatefulButtonView.ModifierVisualState.LOCKED,
                ModifierVisualPolicy.resolvePrimaryVisualState(ModifierKey.CTRL, states)
        );
    }

    @Test
    public void lockedTakesPriorityOverActiveAcrossSecondaryModifiers() {
        Map<ModifierKey, ModifierStateManager.ModifierState> states = new EnumMap<>(ModifierKey.class);
        states.put(ModifierKey.SHIFT, ModifierStateManager.ModifierState.ACTIVE);
        states.put(ModifierKey.CTRL, ModifierStateManager.ModifierState.LOCKED);

        Set<ModifierKey> secondary = EnumSet.of(ModifierKey.SHIFT, ModifierKey.CTRL);

        assertEquals(
                StatefulButtonView.ModifierVisualState.LOCKED,
                ModifierVisualPolicy.resolveOverallVisualState(null, secondary, states)
        );
    }

    @Test
    public void mixedButtonPrimaryOffAndSecondaryActiveLightsOverallOnly() {
        Map<ModifierKey, ModifierStateManager.ModifierState> states = new EnumMap<>(ModifierKey.class);
        states.put(ModifierKey.CTRL, ModifierStateManager.ModifierState.OFF);
        states.put(ModifierKey.SHIFT, ModifierStateManager.ModifierState.ACTIVE);

        Set<ModifierKey> secondary = EnumSet.of(ModifierKey.SHIFT);

        assertEquals(
                StatefulButtonView.ModifierVisualState.ACTIVE,
                ModifierVisualPolicy.resolveOverallVisualState(ModifierKey.CTRL, secondary, states)
        );
        assertEquals(
                StatefulButtonView.ModifierVisualState.OFF,
                ModifierVisualPolicy.resolvePrimaryVisualState(ModifierKey.CTRL, states)
        );
    }

    @Test
    public void buttonWithoutModifiersStaysOffEvenWhenModifiersActive() {
        Map<ModifierKey, ModifierStateManager.ModifierState> states = new EnumMap<>(ModifierKey.class);
        states.put(ModifierKey.SHIFT, ModifierStateManager.ModifierState.LOCKED);
        states.put(ModifierKey.CTRL, ModifierStateManager.ModifierState.ACTIVE);

        assertEquals(
                StatefulButtonView.ModifierVisualState.OFF,
                ModifierVisualPolicy.resolveOverallVisualState(null, Collections.emptySet(), states)
        );
        assertEquals(
                StatefulButtonView.ModifierVisualState.OFF,
                ModifierVisualPolicy.resolvePrimaryVisualState(null, states)
        );
    }

    @Test
    public void nullOrEmptyStatesAlwaysResolveToOff() {
        Set<ModifierKey> secondary = EnumSet.of(ModifierKey.ALT);

        assertEquals(
                StatefulButtonView.ModifierVisualState.OFF,
                ModifierVisualPolicy.resolveOverallVisualState(ModifierKey.CTRL, secondary, null)
        );
        assertEquals(
                StatefulButtonView.ModifierVisualState.OFF,
                ModifierVisualPolicy.resolveOverallVisualState(ModifierKey.CTRL, secondary, Collections.emptyMap())
        );
        assertEquals(
                StatefulButtonView.ModifierVisualState.OFF,
                ModifierVisualPolicy.resolvePrimaryVisualState(ModifierKey.CTRL, null)
        );
    }
}
