package com.example.customkeyboardsystemlevel;

import android.view.MotionEvent;

/**
 * Reglas puras para disparar la vibración ligera (haptic feedback)
 * al tocar una tecla flotante (SUG-68) y en cada repetición continua (SUG-77).
 */
public final class ButtonHapticPolicy {

    /** Bandera por defecto lista para conectarse con un ajuste en Estilo general más adelante. */
    public static final boolean DEFAULT_HAPTIC_FEEDBACK_ENABLED = true;

    private ButtonHapticPolicy() {
    }

    public static boolean shouldTriggerKeyTap(
            StatefulButtonView.State state,
            boolean buttonsVisible,
            boolean hapticFeedbackEnabled,
            int motionEventAction
    ) {
        return state == StatefulButtonView.State.WORKING
                && buttonsVisible
                && hapticFeedbackEnabled
                && motionEventAction == MotionEvent.ACTION_DOWN;
    }

    public static boolean shouldTriggerKeyRepeat(
            StatefulButtonView.State state,
            boolean buttonsVisible,
            boolean hapticFeedbackEnabled
    ) {
        return state == StatefulButtonView.State.WORKING
                && buttonsVisible
                && hapticFeedbackEnabled;
    }

    /**
     * Decide si disparar la vibración ligera del toque al escribir una palabra por trazo (SUG-91).
     * Si el trazo no encajó con ninguna palabra o el campo fue ignorado ({@code wordCommitted == false}),
     * no vibra nada (decisión de Troy, 2026-12-14).
     */
    public static boolean shouldTriggerSwipeWordCommit(
            StatefulButtonView.State state,
            boolean buttonsVisible,
            boolean hapticFeedbackEnabled,
            boolean wordCommitted
    ) {
        return state == StatefulButtonView.State.WORKING
                && buttonsVisible
                && hapticFeedbackEnabled
                && wordCommitted;
    }
}
