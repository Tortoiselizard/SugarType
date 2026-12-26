package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.KeyAction;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Reglas puras (sin dependencias de Android) para la repetición continua
 * de la tecla principal (SUG-71) y de acciones direccionales al deslizar y mantener
 * en botones con HOLD = REPEAT_PRIMARY (SUG-74).
 */
public final class KeyRepeatPolicy {

    public static final long INITIAL_DELAY_MS = 400L;
    public static final long REPEAT_INTERVAL_MS = 50L;

    public enum DirectionTransition {
        KEEP,
        CANCEL,
        START
    }

    private static final String KEYCODE_PREFIX = "KEYCODE_";

    private static final Set<String> REPEATABLE_KEY_CODES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "KEYCODE_SPACE",
                    "KEYCODE_DEL",
                    "KEYCODE_FORWARD_DEL",
                    "KEYCODE_ENTER",
                    "KEYCODE_TAB",
                    "KEYCODE_DPAD_LEFT",
                    "KEYCODE_DPAD_RIGHT",
                    "KEYCODE_DPAD_UP",
                    "KEYCODE_DPAD_DOWN",
                    "KEYCODE_PAGE_UP",
                    "KEYCODE_PAGE_DOWN"
            ))
    );

    private KeyRepeatPolicy() {
    }

    public static boolean isRepeatHoldAction(KeyAction holdAction) {
        return holdAction != null && holdAction.getType() == ActionType.REPEAT_PRIMARY;
    }

    public static boolean isRepeatableAction(KeyAction action) {
        if (action == null || action.isNone()) {
            return false;
        }
        ActionType type = action.getType();
        String value = action.getValue();
        if (type == ActionType.TEXT) {
            return value != null && !value.isEmpty();
        }
        if (type == ActionType.KEY) {
            return isRepeatableKeyCodeName(value);
        }
        return false;
    }

    public static boolean isRepeatablePrimaryAction(KeyAction primaryAction) {
        return isRepeatableAction(primaryAction);
    }

    public static boolean canRepeat(
            boolean isWorkingMode,
            boolean buttonsVisible,
            KeyAction holdAction,
            KeyAction primaryAction
    ) {
        return isWorkingMode
                && buttonsVisible
                && isRepeatHoldAction(holdAction)
                && isRepeatableAction(primaryAction);
    }

    public static boolean canRepeatDirection(
            boolean isWorkingMode,
            boolean buttonsVisible,
            KeyAction holdAction,
            KeyAction directionAction
    ) {
        return isWorkingMode
                && buttonsVisible
                && isRepeatHoldAction(holdAction)
                && isRepeatableAction(directionAction);
    }

    public static boolean shouldTriggerTapOnRelease(
            boolean isWorkingMode,
            boolean buttonsVisible,
            boolean repeatStarted
    ) {
        return isWorkingMode && buttonsVisible && !repeatStarted;
    }

    public static boolean shouldTriggerSwipeOnRelease(
            boolean isWorkingMode,
            boolean buttonsVisible,
            boolean repeatStarted
    ) {
        return isWorkingMode && buttonsVisible && !repeatStarted;
    }

    public static DirectionTransition evaluateDirectionTransition(
            StatefulButtonView.Direction previousDirection,
            StatefulButtonView.Direction currentDirection
    ) {
        StatefulButtonView.Direction prev = previousDirection != null
                ? previousDirection
                : StatefulButtonView.Direction.NONE;
        StatefulButtonView.Direction curr = currentDirection != null
                ? currentDirection
                : StatefulButtonView.Direction.NONE;
        if (prev == curr) {
            return DirectionTransition.KEEP;
        }
        if (curr == StatefulButtonView.Direction.NONE) {
            return DirectionTransition.CANCEL;
        }
        return DirectionTransition.START;
    }

    private static boolean isRepeatableKeyCodeName(String codeName) {
        if (codeName == null) {
            return false;
        }
        String normalized = codeName.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return false;
        }
        if (!normalized.startsWith(KEYCODE_PREFIX)) {
            normalized = KEYCODE_PREFIX + normalized;
        }
        return REPEATABLE_KEY_CODES.contains(normalized);
    }
}
