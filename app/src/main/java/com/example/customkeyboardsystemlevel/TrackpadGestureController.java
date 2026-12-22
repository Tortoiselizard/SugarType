package com.example.customkeyboardsystemlevel;

/**
 * Detector puro de gestos sobre el panel Trackpad en modo WORKING (SUG-101).
 *
 * Sin dependencias de Android para facilitar pruebas unitarias deterministas.
 * Distingue:
 *  - Deslizar de inmediato (< {@link #DEFAULT_IMMEDIATE_SWIPE_MAX_MS}): movimiento absoluto
 *    del cursor mapeado a toda la pantalla (SUG-109).
 *  - Mantener el dedo quieto (>= {@link #DEFAULT_IMMEDIATE_SWIPE_MAX_MS}) y luego arrastrar:
 *    movimiento relativo desde donde está el cursor, sin saltar (SUG-110).
 *  - Toque corto (<= {@link #DEFAULT_MAX_TAP_DURATION_MS} y dentro de {@code tapSlopPx}):
 *    clic simple en la posición actual del cursor tras una ventana corta para descartar doble toque.
 *  - Doble toque manteniendo el dedo y arrastrando (arrastre continuo).
 *  - Gestos desde los bordes del panel (izquierdo/derecho -> Atrás, inferior -> Inicio,
 *    superior -> Notificaciones), exigiendo que el toque nazca en la franja de borde y
 *    se deslice hacia adentro.
 */
public final class TrackpadGestureController {

    public static final float DEFAULT_EDGE_MARGIN_DP = 18f;
    public static final float DEFAULT_EDGE_SWIPE_MIN_DP = 36f;
    public static final float DEFAULT_TAP_SLOP_DP = 8f;
    public static final float DEFAULT_DOUBLE_TAP_SLOP_DP = 36f;
    public static final long DEFAULT_MAX_TAP_DURATION_MS = 220L;
    public static final long DEFAULT_DOUBLE_TAP_TIMEOUT_MS = 220L;
    public static final long DEFAULT_IMMEDIATE_SWIPE_MAX_MS = 250L;

    /** Coincide con {@code MotionEvent.TOOL_TYPE_FINGER} sin depender de Android. */
    public static final int TOOL_TYPE_FINGER = 1;

    private static final float MAX_EDGE_RATIO_OF_PANEL = 0.25f;
    private static final float INWARD_DIRECTION_TOLERANCE = 0.5f;

    private static final int EDGE_NONE = 0;
    private static final int EDGE_LEFT = 1;
    private static final int EDGE_RIGHT = 1 << 1;
    private static final int EDGE_TOP = 1 << 2;
    private static final int EDGE_BOTTOM = 1 << 3;

    public enum EdgeGesture {
        BACK,
        HOME,
        NOTIFICATIONS
    }

    public interface Listener {
        void onPointerMove(float dx, float dy);

        void onPointerMoveAbsolute(float localX, float localY, float panelWidthPx, float panelHeightPx);

        void onSingleClick();

        void onDragStart();

        void onDragMove(float dx, float dy);

        void onDragEnd();

        void onDragCancel();

        void onEdgeGesture(EdgeGesture gesture);

        void onSchedulePendingClick(long delayMs);

        void onCancelPendingClick();
    }

    private enum State {
        IDLE,
        FIRST_DOWN,
        MOVING_POINTER,
        MOVING_POINTER_ABSOLUTE,
        EDGE_TRIGGERED,
        WAITING_DOUBLE_TAP,
        SECOND_DOWN,
        DRAGGING
    }

    private final Listener listener;
    private final float edgeMarginPx;
    private final float edgeSwipeMinPx;
    private final float tapSlopPx;
    private final float doubleTapSlopPx;
    private final long maxTapDurationMs;
    private final long doubleTapTimeoutMs;
    private final long immediateSwipeMaxMs;

    private State state = State.IDLE;
    private int edgeMask = EDGE_NONE;
    private float downRawX = 0f;
    private float downRawY = 0f;
    private float lastRawX = 0f;
    private float lastRawY = 0f;
    private float downPanelWidthPx = 0f;
    private float downPanelHeightPx = 0f;
    private long downTimeMs = 0L;

    private long firstTapUpTimeMs = 0L;
    private float firstTapRawX = 0f;
    private float firstTapRawY = 0f;

    public TrackpadGestureController(float density, Listener listener) {
        this(
                density,
                DEFAULT_TAP_SLOP_DP * safeDensity(density),
                listener
        );
    }

    public TrackpadGestureController(float density, float tapSlopPx, Listener listener) {
        this(
                DEFAULT_EDGE_MARGIN_DP * safeDensity(density),
                DEFAULT_EDGE_SWIPE_MIN_DP * safeDensity(density),
                resolveTapSlopPx(density, tapSlopPx),
                DEFAULT_DOUBLE_TAP_SLOP_DP * safeDensity(density),
                DEFAULT_MAX_TAP_DURATION_MS,
                DEFAULT_DOUBLE_TAP_TIMEOUT_MS,
                DEFAULT_IMMEDIATE_SWIPE_MAX_MS,
                listener
        );
    }

    public TrackpadGestureController(
            float edgeMarginPx,
            float edgeSwipeMinPx,
            float tapSlopPx,
            float doubleTapSlopPx,
            long maxTapDurationMs,
            long doubleTapTimeoutMs,
            Listener listener
    ) {
        this(
                edgeMarginPx,
                edgeSwipeMinPx,
                tapSlopPx,
                doubleTapSlopPx,
                maxTapDurationMs,
                doubleTapTimeoutMs,
                DEFAULT_IMMEDIATE_SWIPE_MAX_MS,
                listener
        );
    }

    public TrackpadGestureController(
            float edgeMarginPx,
            float edgeSwipeMinPx,
            float tapSlopPx,
            float doubleTapSlopPx,
            long maxTapDurationMs,
            long doubleTapTimeoutMs,
            long immediateSwipeMaxMs,
            Listener listener
    ) {
        if (listener == null) {
            throw new IllegalArgumentException("Listener must not be null");
        }
        this.listener = listener;
        this.edgeMarginPx = Math.max(1f, sanitizeFinite(edgeMarginPx, DEFAULT_EDGE_MARGIN_DP));
        this.edgeSwipeMinPx = Math.max(1f, sanitizeFinite(edgeSwipeMinPx, DEFAULT_EDGE_SWIPE_MIN_DP));
        this.tapSlopPx = Math.max(1f, sanitizeFinite(tapSlopPx, DEFAULT_TAP_SLOP_DP));
        this.doubleTapSlopPx = Math.max(this.tapSlopPx, sanitizeFinite(doubleTapSlopPx, DEFAULT_DOUBLE_TAP_SLOP_DP));
        this.maxTapDurationMs = Math.max(1L, maxTapDurationMs);
        this.doubleTapTimeoutMs = Math.max(1L, doubleTapTimeoutMs);
        this.immediateSwipeMaxMs = Math.max(0L, immediateSwipeMaxMs);
    }

    public boolean isDragging() {
        return state == State.DRAGGING;
    }

    public boolean isWaitingDoubleTap() {
        return state == State.WAITING_DOUBLE_TAP;
    }

    public float getEdgeMarginPx() {
        return edgeMarginPx;
    }

    public float getEdgeSwipeMinPx() {
        return edgeSwipeMinPx;
    }

    public float getTapSlopPx() {
        return tapSlopPx;
    }

    public long getDoubleTapTimeoutMs() {
        return doubleTapTimeoutMs;
    }

    public long getImmediateSwipeMaxMs() {
        return immediateSwipeMaxMs;
    }

    public void onDown(
            float localX,
            float localY,
            float rawX,
            float rawY,
            float panelWidthPx,
            float panelHeightPx,
            long nowMs
    ) {
        if (!Float.isFinite(localX) || !Float.isFinite(localY)
                || !Float.isFinite(rawX) || !Float.isFinite(rawY)) {
            return;
        }

        if (state == State.DRAGGING) {
            state = State.IDLE;
            edgeMask = EDGE_NONE;
            listener.onDragCancel();
        } else if (state == State.WAITING_DOUBLE_TAP) {
            listener.onCancelPendingClick();
            long elapsedSinceFirstUp = nowMs - firstTapUpTimeMs;
            float distFromFirstTap = distance(rawX - firstTapRawX, rawY - firstTapRawY);
            if (elapsedSinceFirstUp >= 0L
                    && elapsedSinceFirstUp <= doubleTapTimeoutMs
                    && distFromFirstTap <= doubleTapSlopPx) {
                downRawX = rawX;
                downRawY = rawY;
                lastRawX = rawX;
                lastRawY = rawY;
                downTimeMs = nowMs;
                edgeMask = EDGE_NONE;
                state = State.SECOND_DOWN;
                return;
            }
            // El primer toque ya venció o el segundo toque cayó lejos: confirma el primer clic
            // antes de iniciar este nuevo gesto.
            state = State.IDLE;
            listener.onSingleClick();
        }

        downRawX = rawX;
        downRawY = rawY;
        lastRawX = rawX;
        lastRawY = rawY;
        downPanelWidthPx = (Float.isFinite(panelWidthPx) && panelWidthPx > 0f) ? panelWidthPx : 0f;
        downPanelHeightPx = (Float.isFinite(panelHeightPx) && panelHeightPx > 0f) ? panelHeightPx : 0f;
        downTimeMs = nowMs;
        edgeMask = resolveEdgeMask(localX, localY, panelWidthPx, panelHeightPx);
        state = State.FIRST_DOWN;
    }

    public void onMove(float rawX, float rawY, long nowMs) {
        onMoveInternal(rawX, rawY, Float.NaN, Float.NaN, nowMs, false);
    }

    public void onMove(float rawX, float rawY, float localX, float localY, long nowMs) {
        boolean hasLocal = Float.isFinite(localX) && Float.isFinite(localY);
        onMoveInternal(rawX, rawY, localX, localY, nowMs, hasLocal);
    }

    private void onMoveInternal(
            float rawX,
            float rawY,
            float localX,
            float localY,
            long nowMs,
            boolean hasLocal
    ) {
        if (!Float.isFinite(rawX) || !Float.isFinite(rawY)) {
            return;
        }

        float totalDx = rawX - downRawX;
        float totalDy = rawY - downRawY;
        float stepDx = rawX - lastRawX;
        float stepDy = rawY - lastRawY;
        lastRawX = rawX;
        lastRawY = rawY;

        switch (state) {
            case FIRST_DOWN:
                handleFirstDownMove(totalDx, totalDy, localX, localY, nowMs, hasLocal);
                break;
            case MOVING_POINTER:
                if (stepDx != 0f || stepDy != 0f) {
                    listener.onPointerMove(stepDx, stepDy);
                }
                break;
            case MOVING_POINTER_ABSOLUTE:
                if (hasLocal) {
                    listener.onPointerMoveAbsolute(
                            localX,
                            localY,
                            downPanelWidthPx,
                            downPanelHeightPx
                    );
                }
                break;
            case SECOND_DOWN:
                if (distance(totalDx, totalDy) > tapSlopPx) {
                    state = State.DRAGGING;
                    listener.onDragStart();
                    if (totalDx != 0f || totalDy != 0f) {
                        listener.onDragMove(totalDx, totalDy);
                    }
                }
                break;
            case DRAGGING:
                if (stepDx != 0f || stepDy != 0f) {
                    listener.onDragMove(stepDx, stepDy);
                }
                break;
            case EDGE_TRIGGERED:
            case IDLE:
            case WAITING_DOUBLE_TAP:
            default:
                break;
        }
    }

    public void onUp(float rawX, float rawY, long nowMs) {
        float effectiveX = Float.isFinite(rawX) ? rawX : lastRawX;
        float effectiveY = Float.isFinite(rawY) ? rawY : lastRawY;

        switch (state) {
            case FIRST_DOWN:
                float totalDx = effectiveX - downRawX;
                float totalDy = effectiveY - downRawY;
                if (edgeMask != EDGE_NONE) {
                    EdgeGesture edgeGesture = evaluateEdgeSwipe(edgeMask, totalDx, totalDy);
                    if (edgeGesture != null) {
                        edgeMask = EDGE_NONE;
                        state = State.IDLE;
                        listener.onEdgeGesture(edgeGesture);
                        return;
                    }
                }
                // Toque rápido (<= maxTapDurationMs) y dentro del margen (tapSlopPx) -> clic en la flechita.
                long duration = nowMs - downTimeMs;
                boolean withinSlop = distance(totalDx, totalDy) <= tapSlopPx;
                edgeMask = EDGE_NONE;
                if (duration >= 0L && duration <= maxTapDurationMs && withinSlop) {
                    firstTapUpTimeMs = nowMs;
                    firstTapRawX = effectiveX;
                    firstTapRawY = effectiveY;
                    state = State.WAITING_DOUBLE_TAP;
                    listener.onSchedulePendingClick(doubleTapTimeoutMs);
                } else {
                    state = State.IDLE;
                }
                break;
            case SECOND_DOWN:
                state = State.IDLE;
                edgeMask = EDGE_NONE;
                listener.onSingleClick();
                break;
            case DRAGGING:
                state = State.IDLE;
                edgeMask = EDGE_NONE;
                listener.onDragEnd();
                break;
            case MOVING_POINTER:
            case MOVING_POINTER_ABSOLUTE:
            case EDGE_TRIGGERED:
                state = State.IDLE;
                edgeMask = EDGE_NONE;
                break;
            case IDLE:
            case WAITING_DOUBLE_TAP:
            default:
                break;
        }
    }

    public void onCancel() {
        reset();
    }

    public void onPendingClickTimeout(long nowMs) {
        if (state == State.WAITING_DOUBLE_TAP) {
            state = State.IDLE;
            listener.onSingleClick();
        }
    }

    public void reset() {
        State previous = state;
        state = State.IDLE;
        edgeMask = EDGE_NONE;
        if (previous == State.DRAGGING) {
            listener.onDragCancel();
        } else if (previous == State.WAITING_DOUBLE_TAP) {
            listener.onCancelPendingClick();
        }
    }

    private void handleFirstDownMove(
            float totalDx,
            float totalDy,
            float localX,
            float localY,
            long nowMs,
            boolean hasLocal
    ) {
        if (edgeMask != EDGE_NONE) {
            EdgeGesture edgeGesture = evaluateEdgeSwipe(edgeMask, totalDx, totalDy);
            if (edgeGesture != null) {
                edgeMask = EDGE_NONE;
                state = State.EDGE_TRIGGERED;
                listener.onEdgeGesture(edgeGesture);
                return;
            }
            if (distance(totalDx, totalDy) <= tapSlopPx) {
                return;
            }
            if (isMovingInwardForAnyEdge(edgeMask, totalDx, totalDy)) {
                // Mantiene en espera mientras avanza hacia el interior para no mover la flecha
                // antes de confirmar el gesto de borde.
                return;
            }
            // Se movió fuera de la dirección de borde: degradar suavemente a movimiento de puntero.
            edgeMask = EDGE_NONE;
            startPointerMove(totalDx, totalDy, localX, localY, nowMs, hasLocal);
            return;
        }

        if (distance(totalDx, totalDy) > tapSlopPx) {
            startPointerMove(totalDx, totalDy, localX, localY, nowMs, hasLocal);
        }
    }

    private void startPointerMove(
            float totalDx,
            float totalDy,
            float localX,
            float localY,
            long nowMs,
            boolean hasLocal
    ) {
        if (shouldStartAbsoluteMove(nowMs, hasLocal)) {
            state = State.MOVING_POINTER_ABSOLUTE;
            listener.onPointerMoveAbsolute(localX, localY, downPanelWidthPx, downPanelHeightPx);
        } else {
            state = State.MOVING_POINTER;
            listener.onPointerMove(totalDx, totalDy);
        }
    }

    private boolean shouldStartAbsoluteMove(long nowMs, boolean hasLocal) {
        if (!hasLocal || downPanelWidthPx <= 0f || downPanelHeightPx <= 0f || immediateSwipeMaxMs <= 0L) {
            return false;
        }
        long elapsedSinceDown = nowMs - downTimeMs;
        return elapsedSinceDown >= 0L && elapsedSinceDown < immediateSwipeMaxMs;
    }

    private int resolveEdgeMask(float localX, float localY, float panelWidthPx, float panelHeightPx) {
        if (!Float.isFinite(panelWidthPx) || !Float.isFinite(panelHeightPx)
                || panelWidthPx <= 0f || panelHeightPx <= 0f) {
            return EDGE_NONE;
        }
        float maxAllowed = Math.min(panelWidthPx, panelHeightPx) * MAX_EDGE_RATIO_OF_PANEL;
        float effectiveMargin = Math.min(edgeMarginPx, maxAllowed);
        if (effectiveMargin <= 0f) {
            return EDGE_NONE;
        }
        int mask = EDGE_NONE;
        if (localX <= effectiveMargin) {
            mask |= EDGE_LEFT;
        }
        if (localX >= panelWidthPx - effectiveMargin) {
            mask |= EDGE_RIGHT;
        }
        if (localY <= effectiveMargin) {
            mask |= EDGE_TOP;
        }
        if (localY >= panelHeightPx - effectiveMargin) {
            mask |= EDGE_BOTTOM;
        }
        return mask;
    }

    private EdgeGesture evaluateEdgeSwipe(int mask, float dx, float dy) {
        float absDx = Math.abs(dx);
        float absDy = Math.abs(dy);
        if ((mask & EDGE_LEFT) != 0 && dx >= edgeSwipeMinPx && absDx > absDy) {
            return EdgeGesture.BACK;
        }
        if ((mask & EDGE_RIGHT) != 0 && -dx >= edgeSwipeMinPx && absDx > absDy) {
            return EdgeGesture.BACK;
        }
        if ((mask & EDGE_BOTTOM) != 0 && -dy >= edgeSwipeMinPx && absDy > absDx) {
            return EdgeGesture.HOME;
        }
        if ((mask & EDGE_TOP) != 0 && dy >= edgeSwipeMinPx && absDy > absDx) {
            return EdgeGesture.NOTIFICATIONS;
        }
        return null;
    }

    private boolean isMovingInwardForAnyEdge(int mask, float dx, float dy) {
        float absDx = Math.abs(dx);
        float absDy = Math.abs(dy);
        if ((mask & EDGE_LEFT) != 0 && dx > 0f && dx >= absDy * INWARD_DIRECTION_TOLERANCE) {
            return true;
        }
        if ((mask & EDGE_RIGHT) != 0 && dx < 0f && -dx >= absDy * INWARD_DIRECTION_TOLERANCE) {
            return true;
        }
        if ((mask & EDGE_BOTTOM) != 0 && dy < 0f && -dy >= absDx * INWARD_DIRECTION_TOLERANCE) {
            return true;
        }
        return (mask & EDGE_TOP) != 0 && dy > 0f && dy >= absDx * INWARD_DIRECTION_TOLERANCE;
    }

    private static float distance(float dx, float dy) {
        return (float) Math.hypot(dx, dy);
    }

    public static boolean isPointInRect(
            float x,
            float y,
            float left,
            float top,
            float right,
            float bottom
    ) {
        if (!Float.isFinite(x) || !Float.isFinite(y)
                || !Float.isFinite(left) || !Float.isFinite(top)
                || !Float.isFinite(right) || !Float.isFinite(bottom)) {
            return false;
        }
        if (right < left || bottom < top) {
            return false;
        }
        return x >= left && x <= right && y >= top && y <= bottom;
    }

    /**
     * Comprueba mediante Liang-Barsky si el segmento (x1, y1)-(x2, y2) intersecta el rectángulo
     * [left, top, right, bottom]. Usado para decidir si un clic o arrastre inyectado por
     * Accesibilidad caería sobre el propio panel Trackpad.
     */
    public static boolean doesSegmentIntersectRect(
            float x1,
            float y1,
            float x2,
            float y2,
            float left,
            float top,
            float right,
            float bottom
    ) {
        if (!Float.isFinite(x1) || !Float.isFinite(y1)
                || !Float.isFinite(x2) || !Float.isFinite(y2)
                || !Float.isFinite(left) || !Float.isFinite(top)
                || !Float.isFinite(right) || !Float.isFinite(bottom)) {
            return false;
        }
        if (right < left || bottom < top) {
            return false;
        }
        if (isPointInRect(x1, y1, left, top, right, bottom)
                || isPointInRect(x2, y2, left, top, right, bottom)) {
            return true;
        }

        float dx = x2 - x1;
        float dy = y2 - y1;
        float t0 = 0f;
        float t1 = 1f;
        float[] p = {-dx, dx, -dy, dy};
        float[] q = {x1 - left, right - x1, y1 - top, bottom - y1};

        for (int i = 0; i < 4; i++) {
            if (p[i] == 0f) {
                if (q[i] < 0f) {
                    return false;
                }
            } else {
                float r = q[i] / p[i];
                if (p[i] < 0f) {
                    if (r > t1) {
                        return false;
                    }
                    if (r > t0) {
                        t0 = r;
                    }
                } else {
                    if (r < t0) {
                        return false;
                    }
                    if (r < t1) {
                        t1 = r;
                    }
                }
            }
        }
        return t0 <= t1;
    }

    /**
     * Indica si el tipo de herramienta de un {@code MotionEvent} corresponde a un dedo
     * ({@code MotionEvent.TOOL_TYPE_FINGER}). Usado para que el panel Trackpad en modo WORKING
     * ignore eventos de mouse, stylus, borrador o desconocidos (SUG-107).
     */
    public static boolean isFingerTool(int toolType) {
        return toolType == TOOL_TYPE_FINGER;
    }

    /**
     * Determina si una secuencia no-dedo (mouse/stylus) sobre el panel corresponde a un clic
     * (desplazamiento dentro de {@code touchSlopPx}) o a un arrastre (SUG-107).
     */
    public static boolean isNonFingerTap(
            float startX,
            float startY,
            float endX,
            float endY,
            float touchSlopPx
    ) {
        if (!Float.isFinite(startX) || !Float.isFinite(startY)
                || !Float.isFinite(endX) || !Float.isFinite(endY)) {
            return true;
        }
        float slop = (Float.isFinite(touchSlopPx) && touchSlopPx > 0f) ? touchSlopPx : 0f;
        float dx = endX - startX;
        float dy = endY - startY;
        return (dx * dx + dy * dy) <= (slop * slop);
    }

    private static float safeDensity(float density) {
        return (Float.isFinite(density) && density > 0f) ? Math.max(0.5f, density) : 1f;
    }

    private static float resolveTapSlopPx(float density, float tapSlopPx) {
        if (Float.isFinite(tapSlopPx) && tapSlopPx > 0f) {
            return tapSlopPx;
        }
        return DEFAULT_TAP_SLOP_DP * safeDensity(density);
    }

    private static float sanitizeFinite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }
}
