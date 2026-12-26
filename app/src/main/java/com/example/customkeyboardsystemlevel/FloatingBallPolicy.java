package com.example.customkeyboardsystemlevel;

import android.view.WindowManager;

/**
 * Reglas puras (sin dependencias de vistas Android) para la bola flotante lateral:
 * - Geometría de los dos estados (comprimido y activado).
 * - Cálculo del borde más cercano y límites verticales/horizontales.
 * - Flags de WindowManager según el estado (sin robar foco ni bloquear toques).
 * - Transiciones de estado y auto-ocultado por inactividad.
 */
public final class FloatingBallPolicy {

    public enum State {
        COMPRESSED,
        ACTIVATED
    }

    public enum Edge {
        LEFT,
        RIGHT;

        public static Edge fromName(String name, Edge fallback) {
            if (name == null || name.trim().isEmpty()) {
                return fallback;
            }
            try {
                return Edge.valueOf(name.trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return fallback;
            }
        }
    }

    public static final long AUTO_HIDE_DELAY_MS = 4000L;

    public static final int COMPRESSED_WIDTH_DP = 18;
    public static final int COMPRESSED_HEIGHT_DP = 46;
    public static final int ACTIVATED_SIZE_DP = 60;
    public static final int ACTIVATED_EDGE_MARGIN_DP = 12;

    public static final int MIN_Y_MARGIN_DP = 48;
    public static final int BOTTOM_Y_MARGIN_DP = 24;
    public static final float DEFAULT_Y_RATIO = 0.56f;
    public static final Edge DEFAULT_EDGE = Edge.RIGHT;

    private FloatingBallPolicy() {
    }

    public static Edge resolveNearestEdge(int centerX, int screenWidth) {
        if (screenWidth <= 0) {
            return DEFAULT_EDGE;
        }
        return centerX < (screenWidth / 2) ? Edge.LEFT : Edge.RIGHT;
    }

    public static int clampX(int leftX, int screenWidth, int ballWidth) {
        int maxX = Math.max(0, screenWidth - Math.max(0, ballWidth));
        return Math.max(0, Math.min(maxX, leftX));
    }

    public static int clampY(
            int topY,
            int screenHeight,
            int ballHeight,
            int minTopPx,
            int bottomMarginPx
    ) {
        int safeMin = Math.max(0, minTopPx);
        int safeMax = Math.max(
                safeMin,
                screenHeight - Math.max(0, ballHeight) - Math.max(0, bottomMarginPx)
        );
        return Math.max(safeMin, Math.min(safeMax, topY));
    }

    public static int computeAnchoredX(
            Edge edge,
            State state,
            int screenWidth,
            int ballWidth,
            int activatedMarginPx
    ) {
        Edge safeEdge = edge != null ? edge : DEFAULT_EDGE;
        int margin = (state == State.ACTIVATED) ? Math.max(0, activatedMarginPx) : 0;
        if (safeEdge == Edge.LEFT) {
            return clampX(margin, screenWidth, ballWidth);
        }
        return clampX(screenWidth - Math.max(0, ballWidth) - margin, screenWidth, ballWidth);
    }

    public static float clampYRatio(float ratio) {
        if (Float.isNaN(ratio) || Float.isInfinite(ratio)) {
            return DEFAULT_Y_RATIO;
        }
        return Math.max(0f, Math.min(1f, ratio));
    }

    public static int computeYFromRatio(
            float yRatio,
            int screenHeight,
            int ballHeight,
            int minTopPx,
            int bottomMarginPx
    ) {
        float safeRatio = clampYRatio(yRatio);
        int rawTop = Math.round(screenHeight * safeRatio - Math.max(0, ballHeight) / 2f);
        return clampY(rawTop, screenHeight, ballHeight, minTopPx, bottomMarginPx);
    }

    public static float computeYRatio(int topY, int ballHeight, int screenHeight) {
        if (screenHeight <= 0) {
            return DEFAULT_Y_RATIO;
        }
        float centerY = topY + Math.max(0, ballHeight) / 2f;
        return clampYRatio(centerY / screenHeight);
    }

    public static int resolveWindowFlags(State state) {
        int baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        if (state == State.ACTIVATED) {
            return baseFlags | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH;
        }
        return baseFlags;
    }

    public static boolean isDragExceeded(float deltaX, float deltaY, float touchSlopPx) {
        float safeSlop = Math.max(0f, touchSlopPx);
        return (deltaX * deltaX + deltaY * deltaY) > (safeSlop * safeSlop);
    }

    public static State nextStateOnTap(State currentState) {
        return currentState == State.ACTIVATED ? State.COMPRESSED : State.ACTIVATED;
    }

    public static State nextStateOnDragEnd() {
        return State.ACTIVATED;
    }

    public static State nextStateOnOutsideTouch(State currentState) {
        return State.COMPRESSED;
    }

    public static State nextStateOnInactivityTimeout(State currentState) {
        return State.COMPRESSED;
    }

    public static boolean shouldScheduleAutoHide(State state) {
        return state == State.ACTIVATED;
    }
}
