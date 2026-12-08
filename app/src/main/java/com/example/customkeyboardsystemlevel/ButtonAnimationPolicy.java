package com.example.customkeyboardsystemlevel;

/**
 * Reglas puras y constantes para animar la aparición y desaparición
 * de los botones flotantes (SUG-62).
 */
public final class ButtonAnimationPolicy {

    /** Bandera por defecto lista para conectarse con KeyboardConfig en SUG-63. */
    public static final boolean DEFAULT_ANIMATIONS_ENABLED = true;

    public static final float ENTER_START_ALPHA = 0f;
    public static final float ENTER_END_ALPHA = 1f;
    public static final float ENTER_START_SCALE = 0.65f;
    public static final float ENTER_END_SCALE = 1f;

    public static final float EXIT_END_ALPHA = 0f;
    public static final float EXIT_END_SCALE = 0.65f;

    public static final long ENTER_DURATION_MS = 250L;
    public static final long EXIT_DURATION_MS = 200L;

    private ButtonAnimationPolicy() {
    }

    public static boolean areSystemAnimationsEnabled(float animatorDurationScale) {
        return animatorDurationScale > 0f;
    }

    public static boolean shouldAnimateEnter(
            StatefulButtonView.State state,
            boolean animationsEnabled,
            float animatorDurationScale,
            boolean alreadyVisible,
            boolean immediateReload
    ) {
        return state == StatefulButtonView.State.WORKING
                && animationsEnabled
                && areSystemAnimationsEnabled(animatorDurationScale)
                && !alreadyVisible
                && !immediateReload;
    }

    public static boolean shouldAnimateExit(
            StatefulButtonView.State state,
            boolean animationsEnabled,
            float animatorDurationScale,
            boolean wasVisible
    ) {
        return state == StatefulButtonView.State.WORKING
                && animationsEnabled
                && areSystemAnimationsEnabled(animatorDurationScale)
                && wasVisible;
    }

    public static boolean shouldStartEnter(
            int expectedGeneration,
            int currentGeneration,
            boolean buttonsVisible
    ) {
        return expectedGeneration == currentGeneration && buttonsVisible;
    }

    public static boolean shouldFinalizeExit(
            int expectedGeneration,
            int currentGeneration,
            boolean buttonsVisible
    ) {
        return expectedGeneration == currentGeneration && !buttonsVisible;
    }
}
