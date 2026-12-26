package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.ModifierKey;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Regla pura para extraer modificadores asignados a gestos secundarios (HOLD y direcciones)
 * y resolver el estado visual de iluminación y etiqueta de un botón (SUG-75).
 */
public final class ModifierVisualPolicy {

    private ModifierVisualPolicy() {
    }

    /**
     * Extrae todos los modificadores asignados a gestos secundarios (HOLD y las 8 direcciones),
     * excluyendo CLICK. Devuelve un conjunto inmutable vacío si no hay ninguno.
     */
    public static Set<ModifierKey> extractSecondaryModifiers(LayerConfig layer, String buttonValue) {
        if (layer == null || buttonValue == null || buttonValue.trim().isEmpty()) {
            return Collections.emptySet();
        }
        EnumSet<ModifierKey> result = EnumSet.noneOf(ModifierKey.class);
        for (GestureType gesture : GestureType.values()) {
            if (gesture == GestureType.CLICK) {
                continue;
            }
            KeyAction action = layer.getAction(buttonValue, gesture);
            if (action != null && action.getType() == ActionType.MODIFIER) {
                ModifierKey modifier = ModifierKey.findByName(action.getValue());
                if (modifier != null) {
                    result.add(modifier);
                }
            }
        }
        return result.isEmpty() ? Collections.emptySet() : Collections.unmodifiableSet(result);
    }

    /**
     * Resuelve el estado visual exclusivo del modificador principal (CLICK),
     * usado para decidir la etiqueta 1x / FIJO.
     */
    public static StatefulButtonView.ModifierVisualState resolvePrimaryVisualState(
            ModifierKey primaryModifier,
            Map<ModifierKey, ModifierStateManager.ModifierState> states
    ) {
        if (primaryModifier == null || states == null || states.isEmpty()) {
            return StatefulButtonView.ModifierVisualState.OFF;
        }
        return toVisualState(states.get(primaryModifier));
    }

    /**
     * Resuelve el estado visual general de iluminación del botón combinando el modificador
     * principal y los secundarios. LOCKED tiene prioridad sobre ACTIVE y este sobre OFF.
     */
    public static StatefulButtonView.ModifierVisualState resolveOverallVisualState(
            ModifierKey primaryModifier,
            Set<ModifierKey> secondaryModifiers,
            Map<ModifierKey, ModifierStateManager.ModifierState> states
    ) {
        if (states == null || states.isEmpty()) {
            return StatefulButtonView.ModifierVisualState.OFF;
        }
        StatefulButtonView.ModifierVisualState best = resolvePrimaryVisualState(primaryModifier, states);
        if (best == StatefulButtonView.ModifierVisualState.LOCKED) {
            return best;
        }
        if (secondaryModifiers != null) {
            for (ModifierKey secondary : secondaryModifiers) {
                if (secondary == null) {
                    continue;
                }
                StatefulButtonView.ModifierVisualState candidate = toVisualState(states.get(secondary));
                if (candidate == StatefulButtonView.ModifierVisualState.LOCKED) {
                    return StatefulButtonView.ModifierVisualState.LOCKED;
                }
                if (candidate == StatefulButtonView.ModifierVisualState.ACTIVE) {
                    best = StatefulButtonView.ModifierVisualState.ACTIVE;
                }
            }
        }
        return best;
    }

    private static StatefulButtonView.ModifierVisualState toVisualState(
            ModifierStateManager.ModifierState state
    ) {
        if (state == ModifierStateManager.ModifierState.LOCKED) {
            return StatefulButtonView.ModifierVisualState.LOCKED;
        }
        if (state == ModifierStateManager.ModifierState.ACTIVE) {
            return StatefulButtonView.ModifierVisualState.ACTIVE;
        }
        return StatefulButtonView.ModifierVisualState.OFF;
    }
}
