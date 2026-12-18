package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

/**
 * Reglas puras del modo trazo (SUG-88, SUG-95):
 * - Mientras el modo trazo está encendido, los deslizamientos direccionales (y su repetición / fijado)
 *   no aplican, mientras el toque principal sigue funcionando normal.
 * - Excepción (SUG-95): cualquier botón que tenga asignada la acción SWIPE_TYPING_MODE (en toque,
 *   mantener o cualquier dirección) nunca inicia un trazo y conserva todos sus gestos normales
 *   para poder activar y desactivar el modo trazo sin quedar atrapado.
 * - Un botón se ilumina si tiene asignada la acción SWIPE_TYPING_MODE en la capa activa, el modo
 *   está encendido y el teclado está en modo WORKING (nunca en EDITING).
 * - Al cambiar de paquete (app) en onStartInput, el modo se apaga automáticamente.
 */
public final class SwipeTypingPolicy {

    private SwipeTypingPolicy() {
    }

    public static boolean shouldStartSwipeTrace(
            boolean swipeTypingModeEnabled,
            boolean hasSwipeTypingModeAction
    ) {
        return swipeTypingModeEnabled && !hasSwipeTypingModeAction;
    }

    public static boolean shouldAllowDirectionalSwipe(boolean swipeTypingModeEnabled) {
        return !swipeTypingModeEnabled;
    }

    public static boolean shouldAllowDirectionalSwipe(
            boolean swipeTypingModeEnabled,
            boolean hasSwipeTypingModeAction
    ) {
        return hasSwipeTypingModeAction || shouldAllowDirectionalSwipe(swipeTypingModeEnabled);
    }

    public static boolean shouldAllowPrimaryTap(boolean swipeTypingModeEnabled) {
        return true;
    }

    public static boolean shouldAllowDirectionalRepeat(boolean swipeTypingModeEnabled) {
        return !swipeTypingModeEnabled;
    }

    public static boolean shouldAllowDirectionalRepeat(
            boolean swipeTypingModeEnabled,
            boolean hasSwipeTypingModeAction
    ) {
        return hasSwipeTypingModeAction || shouldAllowDirectionalRepeat(swipeTypingModeEnabled);
    }

    public static boolean shouldAllowDirectionalModifierLock(boolean swipeTypingModeEnabled) {
        return !swipeTypingModeEnabled;
    }

    public static boolean shouldAllowDirectionalModifierLock(
            boolean swipeTypingModeEnabled,
            boolean hasSwipeTypingModeAction
    ) {
        return hasSwipeTypingModeAction || shouldAllowDirectionalModifierLock(swipeTypingModeEnabled);
    }

    public static boolean hasSwipeTypingModeAction(LayerConfig layer, String buttonValue) {
        if (layer == null || buttonValue == null || buttonValue.trim().isEmpty()) {
            return false;
        }
        for (GestureType gesture : GestureType.values()) {
            KeyAction action = layer.getAction(buttonValue, gesture);
            if (action != null && action.getType() == ActionType.SWIPE_TYPING_MODE) {
                return true;
            }
        }
        return false;
    }

    public static boolean shouldHighlightButton(
            boolean hasSwipeTypingAction,
            boolean swipeTypingModeActive,
            boolean isEditing
    ) {
        return hasSwipeTypingAction && swipeTypingModeActive && !isEditing;
    }

    public static boolean shouldResetOnPackageChange(
            String previousPackageName,
            String newPackageName
    ) {
        if (previousPackageName == null || previousPackageName.isEmpty()) {
            return false;
        }
        if (newPackageName == null || newPackageName.isEmpty()) {
            return false;
        }
        return !previousPackageName.equals(newPackageName);
    }
}
