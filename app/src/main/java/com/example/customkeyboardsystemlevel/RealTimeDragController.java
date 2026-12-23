package com.example.customkeyboardsystemlevel;

/**
 * Controlador puro de arrastre en tiempo real sobre coordenadas finales de pantalla.
 *
 * Recibe {@code (screenX, screenY)} para servir directamente tanto al modo actual
 * como a SUG-111 (arrastre absoluto) y SUG-112 (arrastre relativo tras mantener).
 * Elige automáticamente el canal vivo (Shizuku {@code SOURCE_MOUSE}) o cae sin errores
 * al respaldo al soltar (Accesibilidad).
 */
public final class RealTimeDragController {

    public static final long DEFAULT_MOVE_THROTTLE_MS = 8L;
    public static final float DEFAULT_MIN_MOVE_DISTANCE_PX = 1.0f;
    public static final long DEFAULT_MIN_FALLBACK_DURATION_MS = 180L;
    public static final long DEFAULT_MAX_FALLBACK_DURATION_MS = 600L;
    public static final long DEFAULT_LONG_PRESS_FALLBACK_DURATION_MS = 600L;

    public enum DragMode {
        NONE,
        SHIZUKU,
        ACCESSIBILITY
    }

    public interface LiveDragBackend {
        boolean isAvailable();

        boolean startDrag(float x, float y);

        boolean moveDrag(float x, float y);

        boolean endDrag(float x, float y);

        void cancelDrag();
    }

    public interface FallbackDragBackend {
        boolean isAvailable();

        void dispatchDrag(
                float startX,
                float startY,
                float endX,
                float endY,
                long durationMs
        );
    }

    private final LiveDragBackend liveBackend;
    private final FallbackDragBackend fallbackBackend;
    private final long moveThrottleMs;
    private final float minMoveDistancePx;
    private final long minFallbackDurationMs;
    private final long maxFallbackDurationMs;

    private DragMode activeMode = DragMode.NONE;
    private DragMode lastMode = DragMode.NONE;
    private float startX = 0f;
    private float startY = 0f;
    private float lastValidX = 0f;
    private float lastValidY = 0f;
    private float lastSentX = 0f;
    private float lastSentY = 0f;
    private long dragStartMs = 0L;
    private long lastMoveSentMs = 0L;
    private boolean hasPendingMove = false;
    private boolean activeLongPress = false;

    public RealTimeDragController(
            LiveDragBackend liveBackend,
            FallbackDragBackend fallbackBackend
    ) {
        this(
                liveBackend,
                fallbackBackend,
                DEFAULT_MOVE_THROTTLE_MS,
                DEFAULT_MIN_MOVE_DISTANCE_PX,
                DEFAULT_MIN_FALLBACK_DURATION_MS,
                DEFAULT_MAX_FALLBACK_DURATION_MS
        );
    }

    public RealTimeDragController(
            LiveDragBackend liveBackend,
            FallbackDragBackend fallbackBackend,
            long moveThrottleMs,
            float minMoveDistancePx,
            long minFallbackDurationMs,
            long maxFallbackDurationMs
    ) {
        this.liveBackend = liveBackend;
        this.fallbackBackend = fallbackBackend;
        this.moveThrottleMs = Math.max(0L, moveThrottleMs);
        this.minMoveDistancePx = Math.max(0f, minMoveDistancePx);
        this.minFallbackDurationMs = Math.max(1L, minFallbackDurationMs);
        this.maxFallbackDurationMs = Math.max(this.minFallbackDurationMs, maxFallbackDurationMs);
    }

    public static boolean isValidCoordinate(float x, float y) {
        return !Float.isNaN(x)
                && !Float.isInfinite(x)
                && !Float.isNaN(y)
                && !Float.isInfinite(y)
                && x >= 0f
                && y >= 0f;
    }

    public DragMode startDrag(float screenX, float screenY, long nowMs) {
        return startInternal(screenX, screenY, nowMs, false);
    }

    public DragMode startLongPress(float screenX, float screenY, long nowMs) {
        return startInternal(screenX, screenY, nowMs, true);
    }

    private DragMode startInternal(float screenX, float screenY, long nowMs, boolean longPress) {
        if (!isValidCoordinate(screenX, screenY)) {
            return DragMode.NONE;
        }
        if (activeMode != DragMode.NONE) {
            cancelDrag();
        }
        hasPendingMove = false;
        activeLongPress = longPress;
        startX = screenX;
        startY = screenY;
        lastValidX = screenX;
        lastValidY = screenY;
        lastSentX = screenX;
        lastSentY = screenY;
        dragStartMs = nowMs;
        lastMoveSentMs = nowMs;

        if (liveBackend != null && liveBackend.isAvailable()) {
            boolean started = false;
            try {
                started = liveBackend.startDrag(screenX, screenY);
            } catch (RuntimeException ignored) {
                started = false;
            }
            if (started) {
                activeMode = DragMode.SHIZUKU;
                lastMode = DragMode.SHIZUKU;
                return DragMode.SHIZUKU;
            }
            safeCancelLive();
        }

        if (fallbackBackend != null && fallbackBackend.isAvailable()) {
            activeMode = DragMode.ACCESSIBILITY;
            lastMode = DragMode.ACCESSIBILITY;
            return DragMode.ACCESSIBILITY;
        }

        activeLongPress = false;
        activeMode = DragMode.NONE;
        lastMode = DragMode.NONE;
        return DragMode.NONE;
    }

    public boolean moveDrag(float screenX, float screenY, long nowMs) {
        if (activeMode == DragMode.NONE || !isValidCoordinate(screenX, screenY)) {
            return false;
        }
        lastValidX = screenX;
        lastValidY = screenY;

        if (activeMode == DragMode.ACCESSIBILITY) {
            return true;
        }

        float dx = screenX - lastSentX;
        float dy = screenY - lastSentY;
        float distSq = dx * dx + dy * dy;
        float minDistSq = minMoveDistancePx * minMoveDistancePx;
        boolean movedEnough = distSq >= minDistSq && (dx != 0f || dy != 0f);
        boolean intervalElapsed = (nowMs - lastMoveSentMs) >= moveThrottleMs;

        if (!movedEnough || !intervalElapsed) {
            hasPendingMove = (screenX != lastSentX || screenY != lastSentY);
            return true;
        }

        boolean moved = false;
        if (liveBackend != null) {
            try {
                moved = liveBackend.moveDrag(screenX, screenY);
            } catch (RuntimeException ignored) {
                moved = false;
            }
        }
        if (!moved) {
            activeMode = DragMode.NONE;
            activeLongPress = false;
            hasPendingMove = false;
            safeCancelLive();
            return false;
        }
        lastSentX = screenX;
        lastSentY = screenY;
        lastMoveSentMs = nowMs;
        hasPendingMove = false;
        return true;
    }

    public boolean endDrag(float screenX, float screenY, long nowMs) {
        if (activeMode == DragMode.NONE) {
            return false;
        }
        DragMode mode = activeMode;
        boolean wasLongPress = activeLongPress;
        activeMode = DragMode.NONE;
        activeLongPress = false;

        boolean hasValidEnd = isValidCoordinate(screenX, screenY);
        float finalX = hasValidEnd ? screenX : lastValidX;
        float finalY = hasValidEnd ? screenY : lastValidY;

        if (mode == DragMode.SHIZUKU) {
            boolean needsFinalMove = hasPendingMove || finalX != lastSentX || finalY != lastSentY;
            hasPendingMove = false;
            if (liveBackend == null) {
                return false;
            }
            if (needsFinalMove) {
                boolean moved = false;
                try {
                    moved = liveBackend.moveDrag(finalX, finalY);
                } catch (RuntimeException ignored) {
                    moved = false;
                }
                if (!moved) {
                    safeCancelLive();
                    return false;
                }
            }
            boolean ended = false;
            try {
                ended = liveBackend.endDrag(finalX, finalY);
            } catch (RuntimeException ignored) {
                ended = false;
            }
            if (!ended) {
                safeCancelLive();
            }
            return ended && hasValidEnd;
        }

        hasPendingMove = false;
        if (fallbackBackend == null) {
            return false;
        }
        long elapsed = Math.max(0L, nowMs - dragStartMs);
        long effectiveMin = wasLongPress
                ? Math.max(minFallbackDurationMs, DEFAULT_LONG_PRESS_FALLBACK_DURATION_MS)
                : minFallbackDurationMs;
        long effectiveMax = Math.max(effectiveMin, maxFallbackDurationMs);
        long durationMs = Math.max(
                effectiveMin,
                Math.min(effectiveMax, elapsed)
        );
        fallbackBackend.dispatchDrag(startX, startY, finalX, finalY, durationMs);
        return hasValidEnd;
    }

    public void cancelDrag() {
        if (activeMode == DragMode.NONE) {
            return;
        }
        DragMode mode = activeMode;
        activeMode = DragMode.NONE;
        activeLongPress = false;
        hasPendingMove = false;
        if (mode == DragMode.SHIZUKU) {
            safeCancelLive();
        }
    }

    public boolean isLongPress() {
        return activeMode != DragMode.NONE && activeLongPress;
    }

    public void resetModeDump() {
        if (activeMode == DragMode.NONE) {
            lastMode = DragMode.NONE;
        }
    }

    public boolean isDragging() {
        return activeMode != DragMode.NONE;
    }

    public DragMode getActiveMode() {
        return activeMode;
    }

    public DragMode getLastMode() {
        return lastMode;
    }

    public String getModeDumpValue() {
        DragMode mode = activeMode != DragMode.NONE ? activeMode : lastMode;
        if (mode == DragMode.SHIZUKU) {
            return "shizuku";
        }
        if (mode == DragMode.ACCESSIBILITY) {
            return "a11y";
        }
        return "-";
    }

    private void safeCancelLive() {
        if (liveBackend == null) {
            return;
        }
        try {
            liveBackend.cancelDrag();
        } catch (RuntimeException ignored) {
            // Nunca dejar que una excepción al cancelar rompa la limpieza.
        }
    }
}
