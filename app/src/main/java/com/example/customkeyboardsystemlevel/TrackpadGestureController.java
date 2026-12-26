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
 *  - Doble toque y deslizar de inmediato (< {@link #DEFAULT_IMMEDIATE_SWIPE_MAX_MS}):
 *    arrastre absoluto continuo en modo mini-pantalla (SUG-111).
 *  - Doble toque manteniendo el dedo y arrastrando (>= {@link #DEFAULT_IMMEDIATE_SWIPE_MAX_MS}):
 *    arrastre relativo continuo (SUG-112).
 *  - Doble toque dejando el dedo quieto (>= {@link #DEFAULT_LONG_PRESS_HOLD_MS}):
 *    pulsación larga continua sobre el elemento hasta soltar o continuar arrastrando (SUG-123).
 *
 * Los antiguos gestos de borde interior de 18 dp fueron reemplazados por la franja exterior
 * configurable (SUG-114).
 */
public final class TrackpadGestureController {

    public static final float DEFAULT_EDGE_MARGIN_DP = 18f;
    public static final float DEFAULT_EDGE_SWIPE_MIN_DP = 36f;
    public static final float DEFAULT_TAP_SLOP_DP = 8f;
    public static final float MIN_TAP_SLOP_DP = 12f;
    public static final float DEFAULT_DOUBLE_TAP_SLOP_DP = 36f;
    public static final long DEFAULT_MAX_TAP_DURATION_MS = 220L;
    public static final long DEFAULT_DOUBLE_TAP_TIMEOUT_MS = 220L;
    public static final long DEFAULT_IMMEDIATE_SWIPE_MAX_MS = 250L;
    public static final long DEFAULT_LONG_PRESS_HOLD_MS = 450L;
    public static final long DEFAULT_EDGE_HOLD_MS = 250L;
    public static final long DEFAULT_BOTTOM_EDGE_HOLD_MS = 350L;
    public static final float DEFAULT_BOTTOM_EDGE_CANCEL_PROGRESS = 0.25f;
    public static final float DEFAULT_BOTTOM_EDGE_LIVE_RANGE_MULTIPLIER = 2.0f;
    public static final long DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS = 12_000L;
    public static final float DEFAULT_EDGE_PEEK_CANCEL_PROGRESS = 0.45f;
    public static final long DEFAULT_EDGE_PEEK_MAX_DURATION_MS = 12_000L;

    /** Coincide con {@code MotionEvent.TOOL_TYPE_FINGER} sin depender de Android. */
    public static final int TOOL_TYPE_FINGER = 1;

    public enum EdgeGesture {
        BACK,
        HOME,
        RECENTS,
        NOTIFICATIONS
    }

    public enum EdgeSide {
        NONE,
        LEFT,
        RIGHT,
        TOP,
        BOTTOM
    }

    public enum BottomEdgeOutcome {
        HOME,
        RECENTS,
        CANCEL
    }

    public interface Listener {
        void onPointerMove(float dx, float dy);

        void onPointerMoveAbsolute(float localX, float localY, float panelWidthPx, float panelHeightPx);

        void onSingleClick();

        void onDragStart();

        void onDragMove(float dx, float dy);

        void onAbsoluteDragStart(float localX, float localY, float panelWidthPx, float panelHeightPx);

        void onAbsoluteDragMove(float localX, float localY, float panelWidthPx, float panelHeightPx);

        void onDragEnd();

        void onDragCancel();

        void onLongPressStart();

        void onLongPressEnd();

        void onLongPressCancel();

        void onEdgeGesture(EdgeGesture gesture);

        void onEdgeBackPeekStart(EdgeSide side);

        void onEdgeBackPeekMove(EdgeSide side, float inwardProgress);

        void onEdgeBackPeekEnd(EdgeSide side, boolean commitBack);

        void onEdgeBottomLiveStart();

        void onEdgeBottomLiveMove(float upwardProgress);

        void onEdgeBottomLiveEnd(BottomEdgeOutcome outcome);

        void onSchedulePendingClick(long delayMs);

        void onCancelPendingClick();

        void onScheduleSecondDownHold(long delayMs);

        void onCancelSecondDownHold();

        void onScheduleEdgeHold(long delayMs);

        void onCancelEdgeHold();
    }

    private enum State {
        IDLE,
        FIRST_DOWN,
        MOVING_POINTER,
        MOVING_POINTER_ABSOLUTE,
        WAITING_DOUBLE_TAP,
        SECOND_DOWN,
        LONG_PRESSING,
        DRAGGING,
        DRAGGING_ABSOLUTE
    }

    private enum EdgeState {
        IDLE,
        EDGE_BACK_PENDING,
        EDGE_BACK_PEEK,
        EDGE_BOTTOM_PENDING,
        EDGE_BOTTOM_LIVE,
        EDGE_IGNORED
    }

    private final Listener listener;
    private final float edgeMarginPx;
    private final float edgeSwipeMinPx;
    private final float tapSlopPx;
    private final float doubleTapSlopPx;
    private final long maxTapDurationMs;
    private final long doubleTapTimeoutMs;
    private final long immediateSwipeMaxMs;
    private final long longPressHoldMs;
    private final long edgeHoldMs;

    private State state = State.IDLE;
    private float downLocalX = 0f;
    private float downLocalY = 0f;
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
    private boolean secondDownHoldScheduled = false;

    private EdgeState edgeState = EdgeState.IDLE;
    private EdgeSide activeEdgeSide = EdgeSide.NONE;
    private float edgeDownRawX = 0f;
    private float edgeDownRawY = 0f;
    private float edgeLastRawX = 0f;
    private float edgeLastRawY = 0f;
    private boolean edgeInwardReached = false;
    private boolean edgeHoldScheduled = false;
    private boolean edgePeekShouldCommit = false;
    private boolean edgePeekAborted = false;
    private float edgePeekPeakInwardPx = 0f;
    private boolean bottomLiveRecentsReady = false;
    private boolean bottomLiveCancelledByReturn = false;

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
        this.longPressHoldMs = DEFAULT_LONG_PRESS_HOLD_MS;
        this.edgeHoldMs = DEFAULT_EDGE_HOLD_MS;
    }

    public boolean isDragging() {
        return state == State.DRAGGING || state == State.DRAGGING_ABSOLUTE;
    }

    public boolean isDraggingRelative() {
        return state == State.DRAGGING;
    }

    public boolean isDraggingAbsolute() {
        return state == State.DRAGGING_ABSOLUTE;
    }

    public boolean isLongPressing() {
        return state == State.LONG_PRESSING;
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

    public long getLongPressHoldMs() {
        return longPressHoldMs;
    }

    public long getEdgeHoldMs() {
        return edgeHoldMs;
    }

    public boolean isEdgeBackPending() {
        return edgeState == EdgeState.EDGE_BACK_PENDING;
    }

    public boolean isEdgeBackPeeking() {
        return edgeState == EdgeState.EDGE_BACK_PEEK;
    }

    public boolean isEdgeBottomPending() {
        return edgeState == EdgeState.EDGE_BOTTOM_PENDING;
    }

    public boolean isEdgeBottomLive() {
        return edgeState == EdgeState.EDGE_BOTTOM_LIVE;
    }

    public boolean isEdgeBottomLiveRecentsReady() {
        return edgeState == EdgeState.EDGE_BOTTOM_LIVE
                && bottomLiveRecentsReady
                && !bottomLiveCancelledByReturn;
    }

    public EdgeSide getActiveEdgeSide() {
        return activeEdgeSide;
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

        if (state == State.DRAGGING || state == State.DRAGGING_ABSOLUTE) {
            state = State.IDLE;
            listener.onDragCancel();
        } else if (state == State.LONG_PRESSING) {
            state = State.IDLE;
            listener.onLongPressCancel();
        } else if (state == State.SECOND_DOWN) {
            cancelSecondDownHoldTimerIfScheduled();
            state = State.IDLE;
        } else if (state == State.WAITING_DOUBLE_TAP) {
            listener.onCancelPendingClick();
            long elapsedSinceFirstUp = nowMs - firstTapUpTimeMs;
            float distFromFirstTap = distance(rawX - firstTapRawX, rawY - firstTapRawY);
            if (elapsedSinceFirstUp >= 0L
                    && elapsedSinceFirstUp <= doubleTapTimeoutMs
                    && distFromFirstTap <= doubleTapSlopPx) {
                downLocalX = localX;
                downLocalY = localY;
                downRawX = rawX;
                downRawY = rawY;
                lastRawX = rawX;
                lastRawY = rawY;
                downPanelWidthPx = (Float.isFinite(panelWidthPx) && panelWidthPx > 0f) ? panelWidthPx : 0f;
                downPanelHeightPx = (Float.isFinite(panelHeightPx) && panelHeightPx > 0f) ? panelHeightPx : 0f;
                downTimeMs = nowMs;
                state = State.SECOND_DOWN;
                secondDownHoldScheduled = true;
                listener.onScheduleSecondDownHold(longPressHoldMs);
                return;
            }
            // El primer toque ya venció o el segundo toque cayó lejos: confirma el primer clic
            // antes de iniciar este nuevo gesto.
            state = State.IDLE;
            listener.onSingleClick();
        }

        downLocalX = localX;
        downLocalY = localY;
        downRawX = rawX;
        downRawY = rawY;
        lastRawX = rawX;
        lastRawY = rawY;
        downPanelWidthPx = (Float.isFinite(panelWidthPx) && panelWidthPx > 0f) ? panelWidthPx : 0f;
        downPanelHeightPx = (Float.isFinite(panelHeightPx) && panelHeightPx > 0f) ? panelHeightPx : 0f;
        downTimeMs = nowMs;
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
                    cancelSecondDownHoldTimerIfScheduled();
                    if (shouldStartAbsoluteMove(nowMs, hasLocal)) {
                        state = State.DRAGGING_ABSOLUTE;
                        listener.onAbsoluteDragStart(
                                downLocalX,
                                downLocalY,
                                downPanelWidthPx,
                                downPanelHeightPx
                        );
                        if (localX != downLocalX || localY != downLocalY) {
                            listener.onAbsoluteDragMove(
                                    localX,
                                    localY,
                                    downPanelWidthPx,
                                    downPanelHeightPx
                            );
                        }
                    } else {
                        state = State.DRAGGING;
                        listener.onDragStart();
                        if (totalDx != 0f || totalDy != 0f) {
                            listener.onDragMove(totalDx, totalDy);
                        }
                    }
                }
                break;
            case LONG_PRESSING:
                if (distance(totalDx, totalDy) > tapSlopPx) {
                    state = State.DRAGGING;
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
            case DRAGGING_ABSOLUTE:
                if (hasLocal) {
                    listener.onAbsoluteDragMove(
                            localX,
                            localY,
                            downPanelWidthPx,
                            downPanelHeightPx
                    );
                }
                break;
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
                // Toque rápido (<= maxTapDurationMs) y dentro del margen (tapSlopPx) -> clic en la flechita.
                long duration = nowMs - downTimeMs;
                boolean withinSlop = distance(totalDx, totalDy) <= tapSlopPx;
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
                cancelSecondDownHoldTimerIfScheduled();
                state = State.IDLE;
                listener.onSingleClick();
                break;
            case LONG_PRESSING:
                state = State.IDLE;
                listener.onLongPressEnd();
                break;
            case DRAGGING:
            case DRAGGING_ABSOLUTE:
                state = State.IDLE;
                listener.onDragEnd();
                break;
            case MOVING_POINTER:
            case MOVING_POINTER_ABSOLUTE:
                state = State.IDLE;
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

    public void onSecondDownHoldTimeout(long nowMs) {
        secondDownHoldScheduled = false;
        if (state == State.SECOND_DOWN) {
            state = State.LONG_PRESSING;
            listener.onLongPressStart();
        }
    }

    public void reset() {
        State previous = state;
        state = State.IDLE;
        cancelSecondDownHoldTimerIfScheduled();
        if (previous == State.DRAGGING || previous == State.DRAGGING_ABSOLUTE) {
            listener.onDragCancel();
        } else if (previous == State.LONG_PRESSING) {
            listener.onLongPressCancel();
        } else if (previous == State.WAITING_DOUBLE_TAP) {
            listener.onCancelPendingClick();
        }
        onEdgeStripCancel();
    }

    private void cancelSecondDownHoldTimerIfScheduled() {
        if (secondDownHoldScheduled) {
            secondDownHoldScheduled = false;
            listener.onCancelSecondDownHold();
        }
    }

    /**
     * Inicia un gesto sobre la franja invisible exterior del panel Trackpad (SUG-115, SUG-116).
     * Procesa las franjas laterales ({@link EdgeSide#LEFT} y {@link EdgeSide#RIGHT}) y la franja
     * inferior ({@link EdgeSide#BOTTOM}); nunca mueve el puntero ni dispara clics sobre el panel
     * (SUG-114).
     */
    public void onEdgeStripDown(EdgeSide side, float rawX, float rawY, long nowMs) {
        if (!Float.isFinite(rawX) || !Float.isFinite(rawY)) {
            return;
        }
        onEdgeStripCancel();
        if (side != EdgeSide.LEFT && side != EdgeSide.RIGHT && side != EdgeSide.BOTTOM) {
            edgeState = EdgeState.IDLE;
            activeEdgeSide = EdgeSide.NONE;
            return;
        }
        activeEdgeSide = side;
        edgeDownRawX = rawX;
        edgeDownRawY = rawY;
        edgeLastRawX = rawX;
        edgeLastRawY = rawY;
        edgeInwardReached = false;
        edgeHoldScheduled = false;
        edgePeekShouldCommit = false;
        edgePeekAborted = false;
        bottomLiveRecentsReady = false;
        bottomLiveCancelledByReturn = false;
        edgeState = (side == EdgeSide.BOTTOM)
                ? EdgeState.EDGE_BOTTOM_PENDING
                : EdgeState.EDGE_BACK_PENDING;
    }

    public void onEdgeStripMove(float rawX, float rawY, long nowMs) {
        if (!Float.isFinite(rawX) || !Float.isFinite(rawY)) {
            return;
        }
        edgeLastRawX = rawX;
        edgeLastRawY = rawY;
        if (edgeState == EdgeState.EDGE_BOTTOM_PENDING) {
            float totalDx = rawX - edgeDownRawX;
            float totalDy = rawY - edgeDownRawY;
            float upwardDy = -totalDy;
            if (upwardDy < -tapSlopPx
                    || (Math.abs(totalDx) > tapSlopPx
                    && Math.abs(totalDx) > Math.max(0f, upwardDy) * 1.5f)) {
                cancelEdgeHoldTimerIfScheduled();
                edgeInwardReached = false;
                edgeState = EdgeState.EDGE_IGNORED;
                return;
            }
            if (upwardDy > tapSlopPx && Math.abs(upwardDy) >= Math.abs(totalDx)) {
                edgeState = EdgeState.EDGE_BOTTOM_LIVE;
                bottomLiveRecentsReady = false;
                bottomLiveCancelledByReturn = false;
                listener.onEdgeBottomLiveStart();
                handleEdgeBottomLiveMove(totalDx, upwardDy);
            }
            return;
        }
        if (edgeState == EdgeState.EDGE_BOTTOM_LIVE) {
            float totalDx = rawX - edgeDownRawX;
            float upwardDy = -(rawY - edgeDownRawY);
            handleEdgeBottomLiveMove(totalDx, upwardDy);
            return;
        }
        if (edgeState != EdgeState.EDGE_BACK_PENDING && edgeState != EdgeState.EDGE_BACK_PEEK) {
            return;
        }
        float totalDx = rawX - edgeDownRawX;
        float totalDy = rawY - edgeDownRawY;
        float inwardDx = (activeEdgeSide == EdgeSide.LEFT) ? totalDx : -totalDx;

        if (edgeState == EdgeState.EDGE_BACK_PENDING) {
            if (inwardDx < -tapSlopPx
                    || (Math.abs(totalDy) > tapSlopPx
                    && Math.abs(totalDy) > Math.max(0f, inwardDx) * 1.5f)) {
                cancelEdgeHoldTimerIfScheduled();
                edgeInwardReached = false;
                edgeState = EdgeState.EDGE_IGNORED;
                return;
            }
            if (inwardDx > tapSlopPx && Math.abs(inwardDx) >= Math.abs(totalDy)) {
                startEdgeBackPeekImmediate(inwardDx);
            }
            return;
        }

        handleEdgeBackPeekMove(inwardDx);
    }

    private void startEdgeBackPeekImmediate(float inwardDx) {
        edgeState = EdgeState.EDGE_BACK_PEEK;
        edgeInwardReached = false;
        edgePeekShouldCommit = false;
        edgePeekAborted = false;
        edgePeekPeakInwardPx = Math.max(0f, inwardDx);
        listener.onEdgeBackPeekStart(activeEdgeSide);
        handleEdgeBackPeekMove(inwardDx);
    }

    private float updateEdgeBackPeekCommitState(float inwardDx) {
        if (inwardDx > edgePeekPeakInwardPx) {
            edgePeekPeakInwardPx = inwardDx;
        }
        float denom = Math.max(edgeSwipeMinPx, edgePeekPeakInwardPx);
        float progress = denom > 0f ? Math.max(0f, Math.min(1f, inwardDx / denom)) : 0f;
        if (inwardDx >= edgeSwipeMinPx && !edgePeekAborted) {
            edgeInwardReached = true;
            edgePeekShouldCommit = true;
        } else if (edgeInwardReached
                && (inwardDx < edgeSwipeMinPx * 0.5f
                || progress <= DEFAULT_EDGE_PEEK_CANCEL_PROGRESS)) {
            edgePeekAborted = true;
            edgePeekShouldCommit = false;
        } else if (!edgeInwardReached) {
            edgePeekShouldCommit = false;
        }
        return progress;
    }

    private void handleEdgeBackPeekMove(float inwardDx) {
        float progress = updateEdgeBackPeekCommitState(inwardDx);
        listener.onEdgeBackPeekMove(activeEdgeSide, progress);
    }

    public void onEdgeHoldTimeout(long nowMs) {
        edgeHoldScheduled = false;
        if (edgeState == EdgeState.EDGE_BOTTOM_LIVE && edgeInwardReached && !bottomLiveCancelledByReturn) {
            bottomLiveRecentsReady = true;
        }
    }

    private void handleEdgeBottomLiveMove(float totalDx, float upwardDy) {
        float liveRangePx = Math.max(
                edgeSwipeMinPx * DEFAULT_BOTTOM_EDGE_LIVE_RANGE_MULTIPLIER,
                tapSlopPx + 1f
        );
        float progress = upwardDy <= 0f ? 0f : Math.min(1f, upwardDy / liveRangePx);
        if (!bottomLiveRecentsReady) {
            if (upwardDy >= edgeSwipeMinPx && Math.abs(upwardDy) >= Math.abs(totalDx)) {
                edgeInwardReached = true;
                bottomLiveCancelledByReturn = false;
                if (!edgeHoldScheduled) {
                    edgeHoldScheduled = true;
                    listener.onScheduleEdgeHold(DEFAULT_BOTTOM_EDGE_HOLD_MS);
                }
            } else if (edgeInwardReached
                    && (progress <= DEFAULT_BOTTOM_EDGE_CANCEL_PROGRESS
                    || upwardDy < edgeSwipeMinPx * 0.5f)) {
                edgeInwardReached = false;
                bottomLiveCancelledByReturn = true;
                cancelEdgeHoldTimerIfScheduled();
            }
        } else if (progress <= DEFAULT_BOTTOM_EDGE_CANCEL_PROGRESS
                || upwardDy < edgeSwipeMinPx * 0.5f) {
            bottomLiveCancelledByReturn = true;
        }
        listener.onEdgeBottomLiveMove(progress);
    }

    public void onEdgeStripUp(float rawX, float rawY, long nowMs) {
        float effectiveX = Float.isFinite(rawX) ? rawX : edgeLastRawX;
        float effectiveY = Float.isFinite(rawY) ? rawY : edgeLastRawY;

        if (edgeState == EdgeState.EDGE_BACK_PENDING) {
            cancelEdgeHoldTimerIfScheduled();
            float totalDx = effectiveX - edgeDownRawX;
            float totalDy = effectiveY - edgeDownRawY;
            float inwardDx = (activeEdgeSide == EdgeSide.LEFT) ? totalDx : -totalDx;
            boolean shouldFireBack = inwardDx >= edgeSwipeMinPx
                    && Math.abs(inwardDx) >= Math.abs(totalDy);
            clearEdgeState();
            if (shouldFireBack) {
                listener.onEdgeGesture(EdgeGesture.BACK);
            }
            return;
        }

        if (edgeState == EdgeState.EDGE_BACK_PEEK) {
            float totalDx = effectiveX - edgeDownRawX;
            float inwardDx = (activeEdgeSide == EdgeSide.LEFT) ? totalDx : -totalDx;
            updateEdgeBackPeekCommitState(inwardDx);
            EdgeSide side = activeEdgeSide;
            boolean commit = edgePeekShouldCommit && !edgePeekAborted;
            clearEdgeState();
            listener.onEdgeBackPeekEnd(side, commit);
            return;
        }

        if (edgeState == EdgeState.EDGE_BOTTOM_PENDING) {
            cancelEdgeHoldTimerIfScheduled();
            clearEdgeState();
            return;
        }

        if (edgeState == EdgeState.EDGE_BOTTOM_LIVE) {
            finishEdgeBottomLive(effectiveX - edgeDownRawX, effectiveY);
            return;
        }

        clearEdgeState();
    }

    /**
     * Actualiza la posición horizontal {@code rawX} de un gesto lateral desde una fuente externa
     * (el lector temporal del kernel {@code /dev/input/eventX} vía Shizuku cuando HyperOS pilfera
     * la vista con {@code ACTION_CANCEL}, SUG-127).
     */
    public void onEdgeBackPeekExternalMove(float rawX, long nowMs) {
        if (!Float.isFinite(rawX)) {
            return;
        }
        if (edgeState == EdgeState.EDGE_BACK_PENDING) {
            edgeLastRawX = rawX;
            float totalDx = rawX - edgeDownRawX;
            float inwardDx = (activeEdgeSide == EdgeSide.LEFT) ? totalDx : -totalDx;
            if (inwardDx > tapSlopPx) {
                startEdgeBackPeekImmediate(inwardDx);
            }
            return;
        }
        if (edgeState == EdgeState.EDGE_BACK_PEEK) {
            edgeLastRawX = rawX;
            float totalDx = rawX - edgeDownRawX;
            float inwardDx = (activeEdgeSide == EdgeSide.LEFT) ? totalDx : -totalDx;
            handleEdgeBackPeekMove(inwardDx);
        }
    }

    /**
     * Finaliza el gesto lateral usando el último {@code rawX} reportado por el lector externo
     * del kernel al levantar el dedo físico (SUG-127).
     */
    public void onEdgeBackPeekExternalUp(float rawX, long nowMs) {
        float effectiveX = Float.isFinite(rawX) ? rawX : edgeLastRawX;
        if (edgeState == EdgeState.EDGE_BACK_PENDING) {
            cancelEdgeHoldTimerIfScheduled();
            clearEdgeState();
            return;
        }
        if (edgeState == EdgeState.EDGE_BACK_PEEK) {
            float totalDx = effectiveX - edgeDownRawX;
            float inwardDx = (activeEdgeSide == EdgeSide.LEFT) ? totalDx : -totalDx;
            updateEdgeBackPeekCommitState(inwardDx);
            EdgeSide side = activeEdgeSide;
            boolean commit = edgePeekShouldCommit && !edgePeekAborted;
            clearEdgeState();
            listener.onEdgeBackPeekEnd(side, commit);
        }
    }

    /**
     * Actualiza la altura {@code rawY} de un gesto inferior desde una fuente externa (el lector
     * temporal del kernel {@code /dev/input/eventX} vía Shizuku cuando HyperOS pilfera la vista
     * con {@code ACTION_CANCEL}, SUG-124).
     */
    public void onEdgeBottomLiveExternalMove(float rawY, long nowMs) {
        if (!Float.isFinite(rawY)) {
            return;
        }
        if (edgeState == EdgeState.EDGE_BOTTOM_PENDING) {
            edgeLastRawY = rawY;
            float upwardDy = -(rawY - edgeDownRawY);
            if (upwardDy > tapSlopPx) {
                edgeState = EdgeState.EDGE_BOTTOM_LIVE;
                bottomLiveRecentsReady = false;
                bottomLiveCancelledByReturn = false;
                listener.onEdgeBottomLiveStart();
                handleEdgeBottomLiveMove(0f, upwardDy);
            }
            return;
        }
        if (edgeState == EdgeState.EDGE_BOTTOM_LIVE) {
            edgeLastRawY = rawY;
            float upwardDy = -(rawY - edgeDownRawY);
            handleEdgeBottomLiveMove(0f, upwardDy);
        }
    }

    /**
     * Finaliza el gesto inferior usando el último {@code rawY} reportado por el lector externo
     * del kernel al levantar el dedo físico (SUG-124).
     */
    public void onEdgeBottomLiveExternalUp(float rawY, long nowMs) {
        float effectiveY = Float.isFinite(rawY) ? rawY : edgeLastRawY;
        if (edgeState == EdgeState.EDGE_BOTTOM_PENDING) {
            cancelEdgeHoldTimerIfScheduled();
            clearEdgeState();
            return;
        }
        if (edgeState == EdgeState.EDGE_BOTTOM_LIVE) {
            finishEdgeBottomLive(0f, effectiveY);
        }
    }

    private void finishEdgeBottomLive(float totalDx, float effectiveY) {
        cancelEdgeHoldTimerIfScheduled();
        float totalDy = effectiveY - edgeDownRawY;
        float upwardDy = -totalDy;
        float liveRangePx = Math.max(
                edgeSwipeMinPx * DEFAULT_BOTTOM_EDGE_LIVE_RANGE_MULTIPLIER,
                tapSlopPx + 1f
        );
        float finalProgress = upwardDy <= 0f ? 0f : Math.min(1f, upwardDy / liveRangePx);
        BottomEdgeOutcome outcome;
        if (bottomLiveCancelledByReturn || finalProgress <= DEFAULT_BOTTOM_EDGE_CANCEL_PROGRESS) {
            outcome = BottomEdgeOutcome.CANCEL;
        } else if (bottomLiveRecentsReady) {
            outcome = BottomEdgeOutcome.RECENTS;
        } else if (upwardDy >= edgeSwipeMinPx && Math.abs(upwardDy) >= Math.abs(totalDx)) {
            outcome = BottomEdgeOutcome.HOME;
        } else {
            outcome = BottomEdgeOutcome.CANCEL;
        }
        clearEdgeState();
        listener.onEdgeBottomLiveEnd(outcome);
    }

    public void onEdgeStripCancel() {
        if (edgeState == EdgeState.EDGE_BACK_PENDING
                || edgeState == EdgeState.EDGE_BOTTOM_PENDING) {
            cancelEdgeHoldTimerIfScheduled();
            clearEdgeState();
            return;
        }
        if (edgeState == EdgeState.EDGE_BOTTOM_LIVE) {
            cancelEdgeHoldTimerIfScheduled();
            clearEdgeState();
            listener.onEdgeBottomLiveEnd(BottomEdgeOutcome.CANCEL);
            return;
        }
        if (edgeState == EdgeState.EDGE_BACK_PEEK) {
            EdgeSide side = activeEdgeSide;
            clearEdgeState();
            listener.onEdgeBackPeekEnd(side, false);
            return;
        }
        clearEdgeState();
    }

    /**
     * Cierra un pellizco lateral cuyo trazo continuo ya concluyó externamente (por ejemplo,
     * cuando el gesto inyectado por Accesibilidad provocó un {@code ACTION_CANCEL} sobre la
     * franja y el soltado del usuario terminó directamente el trazo del sistema).
     * Devuelve {@code true} si estaba en {@code EDGE_BACK_PEEK}.
     */
    public boolean completeEdgeBackPeekExternally() {
        if (edgeState != EdgeState.EDGE_BACK_PEEK) {
            return false;
        }
        clearEdgeState();
        return true;
    }

    /**
     * Cierra un gesto inferior en vivo cuyo trazo continuo ya concluyó externamente.
     * Devuelve {@code true} si estaba en {@code EDGE_BOTTOM_LIVE}.
     */
    public boolean completeEdgeBottomLiveExternally() {
        if (edgeState != EdgeState.EDGE_BOTTOM_LIVE) {
            return false;
        }
        cancelEdgeHoldTimerIfScheduled();
        clearEdgeState();
        return true;
    }

    /**
     * Determina si un {@code ACTION_CANCEL} recibido por la franja corresponde al efecto
     * inmediato de iniciar el trazo sintético de pellizco con {@code dispatchGesture}
     * (ventana corta justo tras {@code startDrag}, solo una vez por pellizco y únicamente para
     * toques de dispositivo virtual/sintético {@code deviceId <= 0}, nunca del panel táctil físico).
     */
    public static boolean isSelfTriggeredPeekCancel(
            boolean peekActive,
            boolean alreadyIgnored,
            long elapsedSincePeekStartMs,
            long windowMs,
            int downDeviceId,
            int cancelDeviceId
    ) {
        return peekActive
                && !alreadyIgnored
                && downDeviceId <= 0
                && cancelDeviceId <= 0
                && windowMs > 0L
                && elapsedSincePeekStartMs >= 0L
                && elapsedSincePeekStartMs <= windowMs;
    }

    /**
     * Tope máximo defensivo de duración del bucle de renovación del pellizco lateral para
     * garantizar que ningún trazo continuo pueda quedar colgado indefinidamente.
     */
    public static boolean isEdgePeekDurationExceeded(long elapsedMs, long maxDurationMs) {
        return maxDurationMs > 0L && elapsedMs >= maxDurationMs;
    }

    /**
     * Tope máximo defensivo de duración del bucle en vivo de la franja inferior para
     * garantizar que ningún trazo continuo pueda quedar colgado indefinidamente (SUG-124).
     */
    public static boolean isBottomEdgeLiveDurationExceeded(long elapsedMs, long maxDurationMs) {
        return maxDurationMs > 0L && elapsedMs >= maxDurationMs;
    }

    private void cancelEdgeHoldTimerIfScheduled() {
        if (edgeHoldScheduled) {
            edgeHoldScheduled = false;
            listener.onCancelEdgeHold();
        }
    }

    private void clearEdgeState() {
        edgeState = EdgeState.IDLE;
        activeEdgeSide = EdgeSide.NONE;
        edgeInwardReached = false;
        edgeHoldScheduled = false;
        edgePeekShouldCommit = false;
        edgePeekAborted = false;
        edgePeekPeakInwardPx = 0f;
        bottomLiveRecentsReady = false;
        bottomLiveCancelledByReturn = false;
    }

    private void handleFirstDownMove(
            float totalDx,
            float totalDy,
            float localX,
            float localY,
            long nowMs,
            boolean hasLocal
    ) {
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
        float minTapSlopPx = MIN_TAP_SLOP_DP * safeDensity(density);
        if (Float.isFinite(tapSlopPx) && tapSlopPx > 0f) {
            return Math.max(tapSlopPx, minTapSlopPx);
        }
        return minTapSlopPx;
    }

    private static float sanitizeFinite(float value, float fallback) {
        return Float.isFinite(value) ? value : fallback;
    }
}
