package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.ModifierKey;

/**
 * Reglas puras (sin dependencias de Android) para fijar un modificador (LOCKED / FIJO)
 * al deslizar hacia una dirección con acción MODIFIER y mantener presionado (SUG-76).
 */
public final class SwipeModifierLockPolicy {

    public enum DirectionTransition {
        KEEP,
        CANCEL,
        START
    }

    private SwipeModifierLockPolicy() {
    }

    public static boolean isModifierDirectionAction(KeyAction action) {
        return action != null
                && action.getType() == ActionType.MODIFIER
                && ModifierKey.findByName(action.getValue()) != null;
    }

    public static boolean canLockDirectionModifier(
            boolean isWorkingMode,
            boolean buttonsVisible,
            StatefulButtonView.Direction direction,
            KeyAction directionAction
    ) {
        return isWorkingMode
                && buttonsVisible
                && direction != null
                && direction != StatefulButtonView.Direction.NONE
                && isModifierDirectionAction(directionAction);
    }

    public static DirectionTransition evaluateDirectionTransition(
            StatefulButtonView.Direction previousDirection,
            StatefulButtonView.Direction currentDirection,
            boolean currentDirectionIsModifier
    ) {
        StatefulButtonView.Direction prev = previousDirection != null
                ? previousDirection
                : StatefulButtonView.Direction.NONE;
        StatefulButtonView.Direction curr = currentDirection != null
                ? currentDirection
                : StatefulButtonView.Direction.NONE;
        if (curr == StatefulButtonView.Direction.NONE || !currentDirectionIsModifier) {
            return DirectionTransition.CANCEL;
        }
        if (prev == curr) {
            return DirectionTransition.KEEP;
        }
        return DirectionTransition.START;
    }

    public static boolean shouldTriggerSwipeOnRelease(
            boolean isWorkingMode,
            boolean buttonsVisible,
            boolean swipeModifierLocked
    ) {
        return isWorkingMode && buttonsVisible && !swipeModifierLocked;
    }
}
