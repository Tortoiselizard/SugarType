package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ModifierKey;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Gestor del estado de las teclas modificadoras (Ctrl, Alt, Shift, Meta).
 * Implementa el modelo tipo Gboard:
 * - Toque corto: OFF -> ACTIVE (1 tecla), y ACTIVE o LOCKED -> OFF.
 * - Mantener presionado: pasa directamente a LOCKED (fijo para varias teclas).
 *
 * Solo vive en memoria y nunca registra teclas en Log.
 */
public final class ModifierStateManager {

    public enum ModifierState {
        OFF,
        ACTIVE,
        LOCKED
    }

    private final EnumMap<ModifierKey, ModifierState> states = new EnumMap<>(ModifierKey.class);

    public ModifierStateManager() {
        for (ModifierKey key : ModifierKey.values()) {
            states.put(key, ModifierState.OFF);
        }
    }

    /**
     * Alterna el estado de un modificador con un toque corto:
     * - OFF -> ACTIVE (1 tecla)
     * - ACTIVE o LOCKED -> OFF (apagado)
     */
    public ModifierState toggle(ModifierKey key) {
        if (key == null) {
            return ModifierState.OFF;
        }
        ModifierState current = getState(key);
        ModifierState next = (current == ModifierState.OFF)
                ? ModifierState.ACTIVE
                : ModifierState.OFF;
        states.put(key, next);
        return next;
    }

    /**
     * Fija un modificador directamente en LOCKED (FIJO) desde cualquier estado
     * al mantenerlo presionado.
     */
    public ModifierState lock(ModifierKey key) {
        if (key == null) {
            return ModifierState.OFF;
        }
        states.put(key, ModifierState.LOCKED);
        return ModifierState.LOCKED;
    }

    public ModifierState getState(ModifierKey key) {
        if (key == null) {
            return ModifierState.OFF;
        }
        ModifierState state = states.get(key);
        return state != null ? state : ModifierState.OFF;
    }

    public boolean isActive(ModifierKey key) {
        ModifierState state = getState(key);
        return state == ModifierState.ACTIVE || state == ModifierState.LOCKED;
    }

    public boolean hasAnyActive() {
        for (ModifierState state : states.values()) {
            if (state == ModifierState.ACTIVE || state == ModifierState.LOCKED) {
                return true;
            }
        }
        return false;
    }

    /**
     * Indica si hay al menos un modificador de comando activo (Ctrl, Alt o Meta).
     */
    public boolean hasCommandModifierActive() {
        return isActive(ModifierKey.CTRL)
                || isActive(ModifierKey.ALT)
                || isActive(ModifierKey.META);
    }

    /**
     * Combina los bits metaState de todos los modificadores activos o bloqueados.
     */
    public int getCombinedMetaState() {
        int meta = 0;
        for (ModifierKey key : ModifierKey.values()) {
            if (isActive(key)) {
                meta |= key.getMetaBits();
            }
        }
        return meta;
    }

    /**
     * Apaga únicamente los modificadores en estado ACTIVE (1 tecla),
     * manteniendo intactos los que están en estado LOCKED (fijo).
     *
     * @return true si al menos un modificador cambió de estado.
     */
    public boolean consumeOneShot() {
        boolean changed = false;
        for (ModifierKey key : ModifierKey.values()) {
            if (states.get(key) == ModifierState.ACTIVE) {
                states.put(key, ModifierState.OFF);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Apaga todos los modificadores, incluidos los bloqueados (ej. al ocultar el teclado).
     *
     * @return true si al menos un modificador estaba encendido.
     */
    public boolean clearAll() {
        boolean changed = false;
        for (ModifierKey key : ModifierKey.values()) {
            if (states.get(key) != ModifierState.OFF) {
                states.put(key, ModifierState.OFF);
                changed = true;
            }
        }
        return changed;
    }

    /**
     * Devuelve una copia inmutable del estado actual de los 4 modificadores.
     */
    public Map<ModifierKey, ModifierState> snapshotStates() {
        return Collections.unmodifiableMap(new EnumMap<>(states));
    }
}
