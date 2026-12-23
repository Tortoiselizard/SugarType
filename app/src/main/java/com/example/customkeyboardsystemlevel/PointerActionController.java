package com.example.customkeyboardsystemlevel;

import android.accessibilityservice.AccessibilityService;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;

/**
 * Lógica pura de validación y despacho de acciones del puntero (SUG-99).
 *
 * Separa las reglas que no dependen del runtime de Android para poder probarlas con tests unitarios:
 *  - Validación y clamping seguro de coordenadas (>= 0 y dentro de pantalla, evitando
 *    IllegalArgumentException en StrokeDescription).
 *  - Límites de duración seguros dentro de [1, 60000] ms según los hallazgos de SUG-96.
 *  - Traducción de acciones globales (Atrás, Inicio y Notificaciones) a códigos oficiales de Android.
 *  - Comportamiento seguro (devuelve false sin crashear) si el servicio está apagado o la API no lo soporta.
 */
public final class PointerActionController {

    public static final int MIN_GESTURE_API_LEVEL = Build.VERSION_CODES.N;
    public static final int MIN_CONTINUOUS_DRAG_API_LEVEL = Build.VERSION_CODES.O;

    public static final long MIN_GESTURE_DURATION_MS = 1L;
    public static final long MAX_GESTURE_DURATION_MS = 60000L;

    public static final long DEFAULT_CLICK_DURATION_MS = 35L;
    public static final long MIN_CLICK_DURATION_MS = 10L;
    public static final long MAX_CLICK_DURATION_MS = 1000L;

    public static final long DEFAULT_DRAG_DURATION_MS = 250L;
    public static final long MIN_DRAG_DURATION_MS = 20L;
    public static final long MAX_DRAG_DURATION_MS = MAX_GESTURE_DURATION_MS;

    public static final long DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS = 50L;

    public enum GlobalAction {
        BACK,
        HOME,
        RECENTS,
        NOTIFICATIONS
    }

    /**
     * Contrato mínimo que implementa {@link PointerAccessibilityService} para ejecutar gestos reales.
     */
    public interface ActionBackend {
        boolean isActive();

        int getApiLevel();

        int getScreenWidth();

        int getScreenHeight();

        boolean dispatchClick(float x, float y, long durationMs);

        boolean dispatchDrag(float startX, float startY, float endX, float endY, long durationMs);

        boolean dispatchStartContinuousDrag(float x, float y, long segmentDurationMs);

        boolean dispatchContinueContinuousDrag(
                float fromX,
                float fromY,
                float toX,
                float toY,
                long segmentDurationMs,
                boolean willContinue
        );

        void dispatchCancelContinuousDrag();

        boolean dispatchGlobalAction(int globalActionCode);
    }

    private final Object dragLock = new Object();
    @Nullable
    private final ActionBackend backend;
    private boolean dragActive = false;
    private float lastDragX = 0f;
    private float lastDragY = 0f;

    public PointerActionController(@Nullable ActionBackend backend) {
        this.backend = backend;
    }

    public boolean isServiceActive() {
        return backend != null && backend.isActive();
    }

    public boolean isDragActive() {
        synchronized (dragLock) {
            return dragActive;
        }
    }

    public boolean performClick(float x, float y) {
        return performClick(x, y, DEFAULT_CLICK_DURATION_MS);
    }

    public boolean performClick(float x, float y, long requestedDurationMs) {
        if (!canDispatchGestures()) {
            return false;
        }
        int width = backend.getScreenWidth();
        int height = backend.getScreenHeight();
        if (!isValidPoint(x, y, width, height)) {
            return false;
        }
        float safeX = clampCoordinate(x, width);
        float safeY = clampCoordinate(y, height);
        long safeDuration = resolveClickDurationMs(requestedDurationMs);
        return backend.dispatchClick(safeX, safeY, safeDuration);
    }

    public boolean performDrag(float startX, float startY, float endX, float endY) {
        return performDrag(startX, startY, endX, endY, DEFAULT_DRAG_DURATION_MS);
    }

    public boolean performDrag(
            float startX,
            float startY,
            float endX,
            float endY,
            long requestedDurationMs
    ) {
        if (!canDispatchGestures()) {
            return false;
        }
        int width = backend.getScreenWidth();
        int height = backend.getScreenHeight();
        if (!isValidPoint(startX, startY, width, height)
                || !isValidPoint(endX, endY, width, height)) {
            return false;
        }
        float safeStartX = clampCoordinate(startX, width);
        float safeStartY = clampCoordinate(startY, height);
        float safeEndX = clampCoordinate(endX, width);
        float safeEndY = clampCoordinate(endY, height);
        long safeDuration = resolveDragDurationMs(requestedDurationMs);
        return backend.dispatchDrag(safeStartX, safeStartY, safeEndX, safeEndY, safeDuration);
    }

    public boolean startContinuousDrag(float x, float y) {
        return startContinuousDrag(x, y, DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS);
    }

    public boolean startContinuousDrag(float x, float y, long requestedSegmentDurationMs) {
        if (!canDispatchContinuousDrag()) {
            return false;
        }
        int width = backend.getScreenWidth();
        int height = backend.getScreenHeight();
        if (!isValidPoint(x, y, width, height)) {
            return false;
        }
        float safeX = clampCoordinate(x, width);
        float safeY = clampCoordinate(y, height);
        long safeDuration = resolveSegmentDurationMs(requestedSegmentDurationMs);
        synchronized (dragLock) {
            boolean dispatched = backend.dispatchStartContinuousDrag(safeX, safeY, safeDuration);
            if (dispatched) {
                dragActive = true;
                lastDragX = safeX;
                lastDragY = safeY;
            } else {
                dragActive = false;
            }
            return dispatched;
        }
    }

    public boolean continueContinuousDrag(float toX, float toY) {
        return continueContinuousDrag(toX, toY, DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS);
    }

    public boolean continueContinuousDrag(float toX, float toY, long requestedSegmentDurationMs) {
        return advanceContinuousDrag(toX, toY, requestedSegmentDurationMs, true);
    }

    public boolean finishContinuousDrag(float toX, float toY) {
        return finishContinuousDrag(toX, toY, DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS);
    }

    public boolean finishContinuousDrag(float toX, float toY, long requestedSegmentDurationMs) {
        return advanceContinuousDrag(toX, toY, requestedSegmentDurationMs, false);
    }

    private boolean advanceContinuousDrag(
            float toX,
            float toY,
            long requestedSegmentDurationMs,
            boolean willContinue
    ) {
        if (!canDispatchContinuousDrag()) {
            resetDragState();
            return false;
        }
        int width = backend.getScreenWidth();
        int height = backend.getScreenHeight();
        if (!isValidPoint(toX, toY, width, height)) {
            return false;
        }
        float safeToX = clampCoordinate(toX, width);
        float safeToY = clampCoordinate(toY, height);
        long safeDuration = resolveSegmentDurationMs(requestedSegmentDurationMs);
        synchronized (dragLock) {
            if (!dragActive) {
                return false;
            }
            boolean dispatched = backend.dispatchContinueContinuousDrag(
                    lastDragX,
                    lastDragY,
                    safeToX,
                    safeToY,
                    safeDuration,
                    willContinue
            );
            if (dispatched && willContinue) {
                lastDragX = safeToX;
                lastDragY = safeToY;
            } else {
                dragActive = false;
            }
            return dispatched;
        }
    }

    public void cancelContinuousDrag() {
        synchronized (dragLock) {
            dragActive = false;
        }
        if (backend != null) {
            backend.dispatchCancelContinuousDrag();
        }
    }

    public void resetDragState() {
        synchronized (dragLock) {
            dragActive = false;
        }
    }

    public boolean performGlobalAction(@Nullable GlobalAction action) {
        if (backend == null || !backend.isActive() || action == null) {
            return false;
        }
        int actionCode = toAndroidGlobalAction(action);
        if (actionCode < 0) {
            return false;
        }
        return backend.dispatchGlobalAction(actionCode);
    }

    private boolean canDispatchGestures() {
        return backend != null
                && backend.isActive()
                && backend.getApiLevel() >= MIN_GESTURE_API_LEVEL;
    }

    private boolean canDispatchContinuousDrag() {
        return backend != null
                && backend.isActive()
                && backend.getApiLevel() >= MIN_CONTINUOUS_DRAG_API_LEVEL;
    }

    public static boolean isFinitePoint(float x, float y) {
        return !Float.isNaN(x)
                && !Float.isInfinite(x)
                && !Float.isNaN(y)
                && !Float.isInfinite(y);
    }

    /**
     * Valida que (x, y) sean números finitos, no negativos y dentro de los límites de pantalla
     * cuando el ancho y alto son conocidos (> 0).
     */
    public static boolean isValidPoint(float x, float y, int screenWidth, int screenHeight) {
        if (!isFinitePoint(x, y)) {
            return false;
        }
        if (x < 0f || y < 0f) {
            return false;
        }
        if (screenWidth > 0 && x >= screenWidth) {
            return false;
        }
        if (screenHeight > 0 && y >= screenHeight) {
            return false;
        }
        return true;
    }

    /**
     * Clampa una coordenada a >= 0 y, si se conoce maxExtent > 0, a [0, maxExtent - 1].
     * Garantiza que ningún Path pasado a StrokeDescription tenga coordenadas negativas.
     */
    public static float clampCoordinate(float value, int maxExtent) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return 0f;
        }
        float nonNegative = Math.max(0f, value);
        if (maxExtent > 0) {
            return Math.min(nonNegative, Math.max(0f, maxExtent - 1f));
        }
        return nonNegative;
    }

    public static long resolveClickDurationMs(long requestedMs) {
        if (requestedMs <= 0L) {
            return DEFAULT_CLICK_DURATION_MS;
        }
        return clampDuration(requestedMs, MIN_CLICK_DURATION_MS, MAX_CLICK_DURATION_MS);
    }

    public static long resolveDragDurationMs(long requestedMs) {
        if (requestedMs <= 0L) {
            return DEFAULT_DRAG_DURATION_MS;
        }
        return clampDuration(requestedMs, MIN_DRAG_DURATION_MS, MAX_DRAG_DURATION_MS);
    }

    public static long resolveSegmentDurationMs(long requestedMs) {
        if (requestedMs <= 0L) {
            return DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS;
        }
        return clampDuration(requestedMs, MIN_GESTURE_DURATION_MS, MAX_GESTURE_DURATION_MS);
    }

    public static long clampDuration(long value, long minMs, long maxMs) {
        return Math.max(minMs, Math.min(value, maxMs));
    }

    public static int toAndroidGlobalAction(@Nullable GlobalAction action) {
        if (action == null) {
            return -1;
        }
        switch (action) {
            case BACK:
                return AccessibilityService.GLOBAL_ACTION_BACK;
            case HOME:
                return AccessibilityService.GLOBAL_ACTION_HOME;
            case RECENTS:
                return AccessibilityService.GLOBAL_ACTION_RECENTS;
            case NOTIFICATIONS:
                return AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS;
            default:
                return -1;
        }
    }

    @Nullable
    public static GlobalAction parseGlobalAction(@Nullable String rawAction) {
        if (rawAction == null) {
            return null;
        }
        String normalized = rawAction.trim().toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "back":
                return GlobalAction.BACK;
            case "home":
                return GlobalAction.HOME;
            case "recents":
                return GlobalAction.RECENTS;
            case "notifications":
                return GlobalAction.NOTIFICATIONS;
            default:
                return null;
        }
    }

    @NonNull
    public static String describeAction(@Nullable GlobalAction action) {
        return action == null ? "none" : action.name().toLowerCase(Locale.ROOT);
    }
}
