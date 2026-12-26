package com.example.customkeyboardsystemlevel;

import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Pruebas unitarias puras para {@link TrackpadGestureController} (SUG-101).
 */
public class TrackpadGestureControllerTest {

    private static final float DENSITY = 2f; // 18 dp = 36 px, 36 dp = 72 px, 8 dp = 16 px
    private static final float PANEL_W = 520f;
    private static final float PANEL_H = 340f;

    private static final class RecordingListener implements TrackpadGestureController.Listener {
        final List<String> events = new ArrayList<>();
        final List<float[]> absoluteMoves = new ArrayList<>();
        final List<float[]> absoluteDragStarts = new ArrayList<>();
        final List<float[]> absoluteDragMoves = new ArrayList<>();
        float totalMoveDx = 0f;
        float totalMoveDy = 0f;
        float totalDragDx = 0f;
        float totalDragDy = 0f;
        int singleClicks = 0;
        int dragStarts = 0;
        int dragEnds = 0;
        int dragCancels = 0;
        int longPressStarts = 0;
        int longPressEnds = 0;
        int longPressCancels = 0;
        int pendingClickSchedules = 0;
        int pendingClickCancels = 0;
        long lastScheduledDelayMs = -1L;
        int secondDownHoldSchedules = 0;
        int secondDownHoldCancels = 0;
        long lastSecondDownHoldDelayMs = -1L;
        int edgeHoldSchedules = 0;
        int edgeHoldCancels = 0;
        long lastEdgeHoldDelayMs = -1L;
        final List<TrackpadGestureController.EdgeGesture> edgeGestures = new ArrayList<>();
        final List<TrackpadGestureController.EdgeSide> peekStarts = new ArrayList<>();
        final List<Float> peekMoves = new ArrayList<>();
        final List<String> peekEnds = new ArrayList<>();
        int bottomLiveStarts = 0;
        final List<Float> bottomLiveMoves = new ArrayList<>();
        final List<TrackpadGestureController.BottomEdgeOutcome> bottomLiveOutcomes = new ArrayList<>();

        @Override
        public void onPointerMove(float dx, float dy) {
            totalMoveDx += dx;
            totalMoveDy += dy;
            events.add("move");
        }

        @Override
        public void onPointerMoveAbsolute(
                float localX,
                float localY,
                float panelWidthPx,
                float panelHeightPx
        ) {
            absoluteMoves.add(new float[]{localX, localY, panelWidthPx, panelHeightPx});
            events.add("move_abs");
        }

        @Override
        public void onSingleClick() {
            singleClicks++;
            events.add("click");
        }

        @Override
        public void onDragStart() {
            dragStarts++;
            events.add("drag_start");
        }

        @Override
        public void onDragMove(float dx, float dy) {
            totalDragDx += dx;
            totalDragDy += dy;
            events.add("drag_move");
        }

        @Override
        public void onAbsoluteDragStart(
                float localX,
                float localY,
                float panelWidthPx,
                float panelHeightPx
        ) {
            absoluteDragStarts.add(new float[]{localX, localY, panelWidthPx, panelHeightPx});
            events.add("drag_abs_start");
        }

        @Override
        public void onAbsoluteDragMove(
                float localX,
                float localY,
                float panelWidthPx,
                float panelHeightPx
        ) {
            absoluteDragMoves.add(new float[]{localX, localY, panelWidthPx, panelHeightPx});
            events.add("drag_abs_move");
        }

        @Override
        public void onDragEnd() {
            dragEnds++;
            events.add("drag_end");
        }

        @Override
        public void onDragCancel() {
            dragCancels++;
            events.add("drag_cancel");
        }

        @Override
        public void onLongPressStart() {
            longPressStarts++;
            events.add("long_press_start");
        }

        @Override
        public void onLongPressEnd() {
            longPressEnds++;
            events.add("long_press_end");
        }

        @Override
        public void onLongPressCancel() {
            longPressCancels++;
            events.add("long_press_cancel");
        }

        @Override
        public void onEdgeGesture(TrackpadGestureController.EdgeGesture gesture) {
            edgeGestures.add(gesture);
            events.add("edge_" + gesture.name());
        }

        @Override
        public void onEdgeBackPeekStart(TrackpadGestureController.EdgeSide side) {
            peekStarts.add(side);
            events.add("peek_start_" + side.name());
        }

        @Override
        public void onEdgeBackPeekMove(
                TrackpadGestureController.EdgeSide side,
                float inwardProgress
        ) {
            peekMoves.add(inwardProgress);
            events.add("peek_move_" + side.name());
        }

        @Override
        public void onEdgeBackPeekEnd(TrackpadGestureController.EdgeSide side, boolean commitBack) {
            peekEnds.add(side.name() + ":" + commitBack);
            events.add("peek_end_" + side.name() + ":" + commitBack);
        }

        @Override
        public void onEdgeBottomLiveStart() {
            bottomLiveStarts++;
            events.add("bottom_live_start");
        }

        @Override
        public void onEdgeBottomLiveMove(float upwardProgress) {
            bottomLiveMoves.add(upwardProgress);
            events.add("bottom_live_move");
        }

        @Override
        public void onEdgeBottomLiveEnd(TrackpadGestureController.BottomEdgeOutcome outcome) {
            bottomLiveOutcomes.add(outcome);
            events.add("bottom_live_end_" + outcome.name());
        }

        @Override
        public void onSchedulePendingClick(long delayMs) {
            pendingClickSchedules++;
            lastScheduledDelayMs = delayMs;
            events.add("schedule_click");
        }

        @Override
        public void onCancelPendingClick() {
            pendingClickCancels++;
            events.add("cancel_click");
        }

        @Override
        public void onScheduleSecondDownHold(long delayMs) {
            secondDownHoldSchedules++;
            lastSecondDownHoldDelayMs = delayMs;
            events.add("schedule_second_down_hold");
        }

        @Override
        public void onCancelSecondDownHold() {
            secondDownHoldCancels++;
            events.add("cancel_second_down_hold");
        }

        @Override
        public void onScheduleEdgeHold(long delayMs) {
            edgeHoldSchedules++;
            lastEdgeHoldDelayMs = delayMs;
            events.add("schedule_edge_hold");
        }

        @Override
        public void onCancelEdgeHold() {
            edgeHoldCancels++;
            events.add("cancel_edge_hold");
        }
    }

    private RecordingListener listener;
    private TrackpadGestureController controller;

    @Before
    public void setUp() {
        listener = new RecordingListener();
        controller = new TrackpadGestureController(DENSITY, listener);
    }

    @Test
    public void shortTapSchedulesAndFiresSingleClickOnTimeout() {
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(304f, 503f, 1030L);
        controller.onUp(304f, 503f, 1080L);

        assertTrue(controller.isWaitingDoubleTap());
        assertEquals(1, listener.pendingClickSchedules);
        assertEquals(TrackpadGestureController.DEFAULT_DOUBLE_TAP_TIMEOUT_MS, listener.lastScheduledDelayMs);
        assertEquals(0, listener.singleClicks);

        controller.onPendingClickTimeout(1300L);

        assertFalse(controller.isWaitingDoubleTap());
        assertEquals(1, listener.singleClicks);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void longStationaryPressDoesNotFireClick() {
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1450L);

        assertFalse(controller.isWaitingDoubleTap());
        assertEquals(0, listener.pendingClickSchedules);
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void interiorSlideMovesPointerAndNeverTriggersEdgeGesture() {
        // Inicia claramente dentro del panel (fuera de los 36 px de margen) y cruza hacia todos los lados
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(350f, 500f, 1020L);
        controller.onMove(480f, 520f, 1040L);
        controller.onMove(120f, 360f, 1060L);
        controller.onUp(120f, 360f, 1080L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(0, listener.singleClicks);
        assertEquals(-180f, listener.totalMoveDx, 0.001f);
        assertEquals(-140f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void doubleTapAndDragCancelsPendingClickAndEmitsContinuousDrag() {
        // Primer toque corto
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1060L);
        assertTrue(controller.isWaitingDoubleTap());
        assertEquals(0, listener.singleClicks);

        // Segundo toque dentro de la ventana de doble toque + arrastre
        controller.onDown(265f, 175f, 305f, 505f, PANEL_W, PANEL_H, 1150L);
        assertEquals(1, listener.pendingClickCancels);
        assertEquals(0, listener.singleClicks);

        controller.onMove(340f, 505f, 1180L);
        assertTrue(controller.isDragging());
        assertEquals(1, listener.dragStarts);

        controller.onMove(390f, 545f, 1220L);
        controller.onUp(390f, 545f, 1260L);

        assertFalse(controller.isDragging());
        assertEquals(1, listener.dragEnds);
        assertEquals(0, listener.dragCancels);
        assertEquals(0, listener.singleClicks);
        assertEquals(85f, listener.totalDragDx, 0.001f);
        assertEquals(40f, listener.totalDragDy, 0.001f);
    }

    @Test
    public void cancelDuringDragEmitsDragCancel() {
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);

        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1120L);
        controller.onMove(350f, 500f, 1160L);
        assertTrue(controller.isDragging());

        controller.onCancel();

        assertFalse(controller.isDragging());
        assertEquals(1, listener.dragCancels);
        assertEquals(0, listener.dragEnds);
    }

    @Test
    public void doubleTapWithoutMovementFiresSingleClickWithoutDrag() {
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);

        controller.onDown(262f, 171f, 302f, 501f, PANEL_W, PANEL_H, 1120L);
        controller.onUp(302f, 501f, 1160L);

        assertEquals(1, listener.pendingClickCancels);
        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.dragStarts);
    }

    @Test
    public void secondTapFarAwayConfirmsFirstClickAndStartsFreshGesture() {
        controller.onDown(100f, 170f, 140f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(140f, 500f, 1050L);

        // Segundo toque a 200 px de distancia (> doubleTapSlopPx = 72 px)
        controller.onDown(300f, 170f, 340f, 500f, PANEL_W, PANEL_H, 1120L);
        assertEquals(1, listener.singleClicks);

        controller.onMove(420f, 500f, 1160L);
        controller.onUp(420f, 500f, 1200L);

        assertEquals(0, listener.dragStarts);
        assertEquals(80f, listener.totalMoveDx, 0.001f);
    }

    @Test
    public void leftEdgeInwardSwipeMovesPointerWithoutLegacyEdgeGesture() {
        controller.onDown(12f, 170f, 52f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(140f, 505f, 1050L);
        controller.onUp(140f, 505f, 1080L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(88f, listener.totalMoveDx, 0.001f);
        assertEquals(5f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void rightEdgeInwardSwipeMovesPointerWithoutLegacyEdgeGesture() {
        controller.onDown(PANEL_W - 10f, 170f, 550f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(460f, 495f, 1050L);
        controller.onUp(460f, 495f, 1080L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(-90f, listener.totalMoveDx, 0.001f);
    }

    @Test
    public void bottomEdgeUpwardSwipeMovesPointerWithoutLegacyEdgeGesture() {
        controller.onDown(260f, PANEL_H - 12f, 300f, 668f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(305f, 570f, 1050L);
        controller.onUp(305f, 570f, 1080L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(-98f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void topEdgeDownwardSwipeMovesPointerWithoutLegacyEdgeGesture() {
        controller.onDown(260f, 10f, 300f, 350f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(295f, 440f, 1050L);
        controller.onUp(295f, 440f, 1080L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(90f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void edgeTapWithoutInwardSwipeFiresSingleClick() {
        controller.onDown(10f, 170f, 50f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(52f, 500f, 1060L);
        controller.onPendingClickTimeout(1300L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.singleClicks);
    }

    @Test
    public void edgeParallelSwipeMovesPointerWithoutEdgeGesture() {
        // Toca cerca del borde izquierdo y desliza hacia abajo
        controller.onDown(12f, 100f, 52f, 430f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(54f, 520f, 1050L);
        controller.onUp(54f, 520f, 1090L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(90f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void topLeftCornerSwipesMovePointerWithoutLegacyEdgeGesture() {
        controller.onDown(10f, 10f, 50f, 350f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(140f, 355f, 1050L);
        controller.onUp(140f, 355f, 1080L);

        controller.onDown(10f, 10f, 50f, 350f, PANEL_W, PANEL_H, 2000L);
        controller.onMove(55f, 440f, 2050L);
        controller.onUp(55f, 440f, 2080L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(95f, listener.totalMoveDx, 0.001f);
        assertEquals(95f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void resetCancelsPendingClickAndPreventsLateTimeout() {
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);
        assertTrue(controller.isWaitingDoubleTap());

        controller.reset();
        assertFalse(controller.isWaitingDoubleTap());
        assertEquals(1, listener.pendingClickCancels);

        controller.onPendingClickTimeout(1300L);
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void isPointInRectDetectsInteriorBorderOutsideAndInvalidValues() {
        assertTrue(TrackpadGestureController.isPointInRect(540f, 1900f, 180f, 1672f, 911f, 2150f));
        assertTrue(TrackpadGestureController.isPointInRect(180f, 1672f, 180f, 1672f, 911f, 2150f));
        assertFalse(TrackpadGestureController.isPointInRect(912f, 208f, 180f, 1672f, 911f, 2150f));
        assertFalse(TrackpadGestureController.isPointInRect(Float.NaN, 1900f, 180f, 1672f, 911f, 2150f));
        assertFalse(TrackpadGestureController.isPointInRect(540f, 1900f, 911f, 1672f, 180f, 2150f));
    }

    @Test
    public void doesSegmentIntersectRectCoversClicksDragsCrossingAndOutside() {
        // Clic dentro y fuera del panel
        assertTrue(TrackpadGestureController.doesSegmentIntersectRect(
                544f, 1912f, 544f, 1912f, 180f, 1672f, 911f, 2150f));
        assertFalse(TrackpadGestureController.doesSegmentIntersectRect(
                911f, 207f, 911f, 207f, 180f, 1672f, 911f, 2150f));

        // Arrastre que empieza en el panel y sale hacia arriba (Hallazgo 2a)
        assertTrue(TrackpadGestureController.doesSegmentIntersectRect(
                544f, 1910f, 544f, 1600f, 180f, 1672f, 911f, 2150f));

        // Arrastre en el borde izquierdo del panel hacia adentro (Hallazgo 2b)
        assertTrue(TrackpadGestureController.doesSegmentIntersectRect(
                193f, 1899f, 417f, 1899f, 180f, 1672f, 911f, 2150f));

        // Arrastre que empieza afuera y cruza el panel de lado a lado
        assertTrue(TrackpadGestureController.doesSegmentIntersectRect(
                50f, 1900f, 1020f, 1900f, 180f, 1672f, 911f, 2150f));

        // Arrastre completamente por encima del panel
        assertFalse(TrackpadGestureController.doesSegmentIntersectRect(
                540f, 1551f, 540f, 1119f, 180f, 1672f, 911f, 2150f));

        // Valores no finitos
        assertFalse(TrackpadGestureController.doesSegmentIntersectRect(
                Float.NaN, 1900f, 540f, 1900f, 180f, 1672f, 911f, 2150f));
    }

    @Test
    public void isFingerToolOnlyAcceptsFinger() {
        // MotionEvent.TOOL_TYPE_FINGER == 1
        assertTrue(TrackpadGestureController.isFingerTool(TrackpadGestureController.TOOL_TYPE_FINGER));
        assertTrue(TrackpadGestureController.isFingerTool(1));

        // UNKNOWN (0), STYLUS (2), MOUSE (3), ERASER (4) y valores fuera de rango
        assertFalse(TrackpadGestureController.isFingerTool(0));
        assertFalse(TrackpadGestureController.isFingerTool(2));
        assertFalse(TrackpadGestureController.isFingerTool(3));
        assertFalse(TrackpadGestureController.isFingerTool(4));
        assertFalse(TrackpadGestureController.isFingerTool(-1));
        assertFalse(TrackpadGestureController.isFingerTool(99));
    }

    @Test
    public void isNonFingerTapClassifiesClickVsDrag() {
        // Mismo punto o desplazamiento dentro de touchSlop -> clic
        assertTrue(TrackpadGestureController.isNonFingerTap(500f, 300f, 500f, 300f, 24f));
        assertTrue(TrackpadGestureController.isNonFingerTap(500f, 300f, 515f, 315f, 24f));
        assertTrue(TrackpadGestureController.isNonFingerTap(500f, 300f, 524f, 300f, 24f));

        // Desplazamiento mayor que touchSlop -> arrastre
        assertFalse(TrackpadGestureController.isNonFingerTap(500f, 300f, 525f, 300f, 24f));
        assertFalse(TrackpadGestureController.isNonFingerTap(500f, 300f, 380f, 300f, 24f));

        // Valores no finitos se degradan a clic de forma segura
        assertTrue(TrackpadGestureController.isNonFingerTap(Float.NaN, 300f, 500f, 300f, 24f));
    }

    @Test
    public void immediateSwipeBeforeThresholdEmitsAbsoluteMoves() {
        // Inicia dentro del panel y desliza enseguida (80 ms < 250 ms)
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(330f, 500f, 290f, 170f, 1080L);
        // Sigue moviendo incluso después de pasar 250 ms desde el down: se mantiene en absoluto hasta soltar
        controller.onMove(40f, 330f, 0f, 0f, 1320L);
        controller.onMove(560f, 670f, PANEL_W, PANEL_H, 1380L);
        controller.onUp(560f, 670f, 1400L);

        assertEquals(3, listener.absoluteMoves.size());
        assertEquals(290f, listener.absoluteMoves.get(0)[0], 0.001f);
        assertEquals(170f, listener.absoluteMoves.get(0)[1], 0.001f);
        assertEquals(PANEL_W, listener.absoluteMoves.get(0)[2], 0.001f);
        assertEquals(PANEL_H, listener.absoluteMoves.get(0)[3], 0.001f);
        assertEquals(0f, listener.absoluteMoves.get(1)[0], 0.001f);
        assertEquals(0f, listener.absoluteMoves.get(1)[1], 0.001f);
        assertEquals(PANEL_W, listener.absoluteMoves.get(2)[0], 0.001f);
        assertEquals(PANEL_H, listener.absoluteMoves.get(2)[1], 0.001f);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.singleClicks);
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void delayedSwipeAfterThresholdUsesRelativeMove() {
        // Espera más de 250 ms antes de superar tapSlop -> movimiento relativo clásico
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(302f, 501f, 262f, 171f, 1100L); // dentro de tapSlop
        controller.onMove(360f, 520f, 320f, 190f, 1300L); // > 250 ms
        controller.onMove(410f, 550f, 370f, 220f, 1340L);
        controller.onUp(410f, 550f, 1380L);

        assertEquals(0, listener.absoluteMoves.size());
        assertEquals(110f, listener.totalMoveDx, 0.001f);
        assertEquals(50f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void edgeParallelSwipeDegradedImmediatelyUsesAbsoluteMove() {
        // Toca en el borde izquierdo y desliza paralelo hacia abajo antes de 250 ms
        controller.onDown(12f, 100f, 52f, 430f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(54f, 520f, 14f, 190f, 1060L);
        controller.onUp(54f, 520f, 1100L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.absoluteMoves.size());
        assertEquals(14f, listener.absoluteMoves.get(0)[0], 0.001f);
        assertEquals(190f, listener.absoluteMoves.get(0)[1], 0.001f);
        assertEquals(0f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void shortTapAndBorderSwipeWorkWithFiveArgOnMove() {
        // Toque corto con onMove de 5 args
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(304f, 503f, 264f, 173f, 1030L);
        controller.onUp(304f, 503f, 1080L);
        controller.onPendingClickTimeout(1300L);

        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.absoluteMoves.size());

        // Deslizar desde cerca del borde izquierdo con onMove de 5 args mueve en modo absoluto
        controller.onDown(12f, 170f, 52f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onMove(140f, 505f, 100f, 175f, 2050L);
        controller.onUp(140f, 505f, 2080L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.absoluteMoves.size());
    }

    @Test
    public void holdAtExactThresholdUsesRelativeMoveWithoutJump() {
        // Mantener exactamente el umbral (250 ms) y luego arrastrar -> modo relativo sin salto (SUG-110)
        long threshold = TrackpadGestureController.DEFAULT_IMMEDIATE_SWIPE_MAX_MS;
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(350f, 530f, 310f, 200f, 1000L + threshold);
        controller.onMove(390f, 550f, 350f, 220f, 1000L + threshold + 40L);
        controller.onUp(390f, 550f, 1000L + threshold + 80L);

        assertEquals(0, listener.absoluteMoves.size());
        assertEquals(90f, listener.totalMoveDx, 0.001f);
        assertEquals(50f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void distinguishesQuickTapImmediateAbsoluteAndHoldRelative() {
        // 1) Toque rápido sin deslizar -> clic en la flechita
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1070L);
        controller.onPendingClickTimeout(1300L);

        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.absoluteMoves.size());
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0f, listener.totalMoveDy, 0.001f);

        // 2) Deslizar de inmediato (< 250 ms) -> modo absoluto
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onMove(360f, 520f, 360f, 190f, 2060L);
        controller.onUp(360f, 520f, 2100L);

        assertEquals(1, listener.singleClicks);
        assertEquals(1, listener.absoluteMoves.size());
        assertEquals(360f, listener.absoluteMoves.get(0)[0], 0.001f);
        assertEquals(190f, listener.absoluteMoves.get(0)[1], 0.001f);
        assertEquals(0f, listener.totalMoveDx, 0.001f);

        // 3) Mantener quieto (~500 ms) y luego arrastrar -> modo relativo sin salto
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3000L);
        controller.onMove(302f, 502f, 262f, 172f, 3250L);
        controller.onMove(340f, 530f, 300f, 200f, 3500L);
        controller.onMove(370f, 545f, 330f, 215f, 3540L);
        controller.onUp(370f, 545f, 3580L);

        assertEquals(1, listener.singleClicks);
        assertEquals(1, listener.absoluteMoves.size());
        assertEquals(70f, listener.totalMoveDx, 0.001f);
        assertEquals(45f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void smallDriftWithinSystemTouchSlopCountsAsTap() {
        // Simula ViewConfiguration.getScaledTouchSlop() = 24 px (mayor que el 8 dp = 16 px por defecto)
        TrackpadGestureController custom = new TrackpadGestureController(DENSITY, 24f, listener);
        assertEquals(24f, custom.getTapSlopPx(), 0.001f);

        // Deslizamiento de 20 px (<= 24 px) sigue contando como toque -> clic
        custom.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        custom.onMove(316f, 512f, 276f, 182f, 1040L); // hypot(16, 12) = 20 px <= 24 px
        custom.onUp(316f, 512f, 1090L);
        custom.onPendingClickTimeout(1320L);

        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.absoluteMoves.size());
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0f, listener.totalMoveDy, 0.001f);

        // Deslizamiento de 26 px (> 24 px) sí inicia movimiento
        custom.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        custom.onMove(326f, 500f, 286f, 170f, 2050L);
        custom.onUp(326f, 500f, 2090L);

        assertEquals(1, listener.singleClicks);
        assertEquals(1, listener.absoluteMoves.size());
    }

    @Test
    public void customSystemTouchSlopPreservesBorderMoveAndDoubleTapDrag() {
        TrackpadGestureController custom = new TrackpadGestureController(DENSITY, 24f, listener);

        // Deslizar cerca del borde izquierdo -> mueve puntero sin disparar gesto de borde
        custom.onDown(12f, 170f, 52f, 500f, PANEL_W, PANEL_H, 1000L);
        custom.onMove(140f, 505f, 100f, 175f, 1060L);
        custom.onUp(140f, 505f, 1090L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.absoluteMoves.size());

        // Doble toque con arrastre inmediato (40 ms < 250 ms) entra en arrastre absoluto (SUG-111)
        custom.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        custom.onUp(300f, 500f, 2050L);
        custom.onDown(262f, 172f, 302f, 502f, PANEL_W, PANEL_H, 2120L);
        custom.onMove(360f, 540f, 320f, 210f, 2160L);
        custom.onUp(360f, 540f, 2200L);

        assertEquals(1, listener.absoluteDragStarts.size());
        assertEquals(1, listener.absoluteDragMoves.size());
        assertEquals(0, listener.dragStarts);
        assertEquals(1, listener.dragEnds);
        assertEquals(0, listener.singleClicks);

        // Doble toque esperando >= 250 ms sigue emitiendo drag relativo continuo
        custom.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3000L);
        custom.onUp(300f, 500f, 3050L);
        custom.onDown(262f, 172f, 302f, 502f, PANEL_W, PANEL_H, 3120L);
        custom.onMove(360f, 540f, 320f, 210f, 3400L);
        custom.onUp(360f, 540f, 3440L);

        assertEquals(1, listener.dragStarts);
        assertEquals(2, listener.dragEnds);
        assertEquals(58f, listener.totalDragDx, 0.001f);
        assertEquals(38f, listener.totalDragDy, 0.001f);
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void invalidSystemTouchSlopFallsBackToDefault() {
        TrackpadGestureController zero = new TrackpadGestureController(DENSITY, 0f, listener);
        TrackpadGestureController negative = new TrackpadGestureController(DENSITY, -10f, listener);
        TrackpadGestureController nan = new TrackpadGestureController(DENSITY, Float.NaN, listener);

        float expectedDefault = TrackpadGestureController.MIN_TAP_SLOP_DP * DENSITY;
        assertEquals(expectedDefault, zero.getTapSlopPx(), 0.001f);
        assertEquals(expectedDefault, negative.getTapSlopPx(), 0.001f);
        assertEquals(expectedDefault, nan.getTapSlopPx(), 0.001f);
    }

    @Test
    public void swipeStartingNearPanelBorderMovesPointerInsteadOfLegacyEdgeGesture() {
        // SUG-114: la franja interior de 18 dp se eliminó; deslizar desde el borde del panel
        // mueve el puntero normalmente y no dispara EdgeGesture.
        controller.onDown(10f, 170f, 50f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(140f, 505f, 100f, 175f, 1060L);
        controller.onUp(140f, 505f, 1090L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.absoluteMoves.size());
        assertEquals(100f, listener.absoluteMoves.get(0)[0], 0.001f);
        assertEquals(175f, listener.absoluteMoves.get(0)[1], 0.001f);
    }

    @Test
    public void leftEdgeStripInwardSwipeAndReleaseCommitsPeekBackOnUp() {
        // Franja izquierda: deslizar hacia adentro arranca la vista previa continua de inmediato
        // sin esperar pausa y confirma Atrás al soltar si superó el umbral (dx = +90 >= 72 px).
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        assertTrue(controller.isEdgeBackPending());
        assertFalse(controller.isEdgeBackPeeking());

        controller.onEdgeStripMove(190f, 1505f, 1080L);
        assertFalse(controller.isEdgeBackPending());
        assertTrue(controller.isEdgeBackPeeking());
        assertEquals(0, listener.edgeHoldSchedules);
        assertEquals(1, listener.peekStarts.size());
        assertEquals(TrackpadGestureController.EdgeSide.LEFT, listener.peekStarts.get(0));
        assertEquals(0, listener.edgeGestures.size());

        controller.onEdgeStripUp(190f, 1505f, 1120L);
        assertFalse(controller.isEdgeBackPending());
        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekEnds.size());
        assertEquals("LEFT:true", listener.peekEnds.get(0));
        assertEquals(0, listener.edgeGestures.size());
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0, listener.absoluteMoves.size());
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void rightEdgeStripInwardSwipeAndReleaseCommitsPeekBackOnUp() {
        // Franja derecha: deslizar hacia adentro (dx = -95 <= -72 px) confirma Atrás al soltar.
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.RIGHT, 920f, 1500f, 1000L);
        controller.onEdgeStripMove(825f, 1495f, 1090L);
        assertTrue(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekStarts.size());
        assertEquals(TrackpadGestureController.EdgeSide.RIGHT, listener.peekStarts.get(0));

        controller.onEdgeStripUp(825f, 1495f, 1140L);
        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekEnds.size());
        assertEquals("RIGHT:true", listener.peekEnds.get(0));
        assertEquals(0, listener.edgeGestures.size());
        assertEquals(0f, listener.totalMoveDx, 0.001f);
    }

    @Test
    public void edgeStripSwipeBelowThresholdCancelsOnReleaseWithoutBack() {
        // Recorrido menor a 36 dp (72 px) -> no confirma Atrás al soltar ni mueve puntero.
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        controller.onEdgeStripMove(145f, 1500f, 1060L);
        assertTrue(controller.isEdgeBackPeeking());
        controller.onEdgeStripUp(145f, 1500f, 1100L);

        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.peekStarts.size());
        assertEquals(1, listener.peekEnds.size());
        assertEquals("LEFT:false", listener.peekEnds.get(0));
        assertEquals(0, listener.edgeHoldSchedules);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
    }

    @Test
    public void edgeStripImmediatePeekCommitsOnReleaseWithoutDoubleBack() {
        // Deslizar hacia adentro entra de inmediato a estado pellizco y confirma al soltar.
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        controller.onEdgeStripMove(200f, 1502f, 1080L);
        assertFalse(controller.isEdgeBackPending());
        assertTrue(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekStarts.size());
        assertEquals(TrackpadGestureController.EdgeSide.LEFT, listener.peekStarts.get(0));
        assertEquals(0, listener.edgeGestures.size());

        // Soltar tras pellizco -> onEdgeBackPeekEnd(LEFT, true) y NO dispara onEdgeGesture(BACK).
        controller.onEdgeStripUp(200f, 1502f, 1500L);
        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekEnds.size());
        assertEquals("LEFT:true", listener.peekEnds.get(0));
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void edgeStripRightPeekAndCancelEndsPeekWithoutBack() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.RIGHT, 920f, 1500f, 1000L);
        controller.onEdgeStripMove(810f, 1500f, 1080L);
        assertTrue(controller.isEdgeBackPeeking());
        assertEquals(TrackpadGestureController.EdgeSide.RIGHT, listener.peekStarts.get(0));

        controller.onEdgeStripCancel();
        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekEnds.size());
        assertEquals("RIGHT:false", listener.peekEnds.get(0));
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void edgeStripPeekReturnedToBorderEndsWithoutCommit() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        controller.onEdgeStripMove(200f, 1500f, 1080L);
        assertTrue(controller.isEdgeBackPeeking());

        // Usuario devuelve el dedo cerca del borde antes de soltar -> cancela Atrás.
        controller.onEdgeStripMove(110f, 1500f, 1450L);
        controller.onEdgeStripUp(110f, 1500f, 1500L);

        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekEnds.size());
        assertEquals("LEFT:false", listener.peekEnds.get(0));
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void edgeStripOutOfDirectionOrVerticalSwipeIsIgnoredWithoutMovingPointer() {
        // Deslizar hacia afuera desde franja izquierda
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        controller.onEdgeStripMove(60f, 1500f, 1060L);
        controller.onEdgeStripMove(220f, 1500f, 1120L);
        controller.onEdgeStripUp(220f, 1500f, 1160L);

        // Deslizar verticalmente desde franja derecha
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.RIGHT, 920f, 1500f, 2000L);
        controller.onEdgeStripMove(915f, 1650f, 2080L);
        controller.onEdgeStripUp(915f, 1650f, 2120L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(0, listener.peekStarts.size());
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.absoluteMoves.size());
    }

    @Test
    public void edgeStripTopAndBottomSidesAreNotHandledAsLateralBack() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 2000f, 1000L);
        assertFalse(controller.isEdgeBackPending());
        controller.onEdgeStripMove(500f, 1800f, 1080L);
        controller.onEdgeStripUp(500f, 1800f, 1120L);

        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.TOP, 500f, 1200f, 2000L);
        assertFalse(controller.isEdgeBackPending());
        controller.onEdgeStripMove(500f, 1400f, 2080L);
        controller.onEdgeStripUp(500f, 1400f, 2120L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.bottomLiveStarts);
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.HOME,
                listener.bottomLiveOutcomes.get(0)
        );
        assertEquals(0, listener.peekStarts.size());
    }

    @Test
    public void edgeStripPeekMoveReportsDecreasingProgressWhenReturningToBorder() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        controller.onEdgeStripMove(300f, 1500f, 1080L); // entra directo a peek con 1.00
        assertTrue(controller.isEdgeBackPeeking());

        controller.onEdgeStripMove(240f, 1500f, 1380L); // 140 / 200 = 0.70
        controller.onEdgeStripMove(160f, 1500f, 1420L); // 60 / 200 = 0.30
        controller.onEdgeStripMove(100f, 1500f, 1460L); // 0 / 200 = 0.00
        controller.onEdgeStripUp(100f, 1500f, 1500L);

        assertEquals(4, listener.peekMoves.size());
        assertEquals(1.00f, listener.peekMoves.get(0), 0.01f);
        assertEquals(0.70f, listener.peekMoves.get(1), 0.01f);
        assertEquals(0.30f, listener.peekMoves.get(2), 0.01f);
        assertEquals(0.00f, listener.peekMoves.get(3), 0.01f);
        assertEquals(1, listener.peekEnds.size());
        assertEquals("LEFT:false", listener.peekEnds.get(0));
    }

    @Test
    public void edgeStripPeekIntermediateReturnCancelsWithoutCommit() {
        // Rango intermedio: 18 dp (36 px) < inwardDx <= 0.45 * peak (0.45 * 200 = 90 px).
        // Al cruzar progress <= 0.45, el pellizco se marca abortado y soltar NO debe hacer commit.
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        controller.onEdgeStripMove(300f, 1500f, 1080L); // peak = 200 px
        assertTrue(controller.isEdgeBackPeeking());

        // Devuelve el dedo a inwardDx = 60 px (> 36 px / 18 dp, pero progress = 0.30 <= 0.45).
        controller.onEdgeStripMove(160f, 1500f, 1400L);
        controller.onEdgeStripUp(160f, 1500f, 1450L);

        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekEnds.size());
        assertEquals("LEFT:false", listener.peekEnds.get(0));
        assertEquals(0, listener.edgeGestures.size());

        // Incluso si tras cruzar <= 0.45 vuelve a empujar hacia adentro antes de soltar,
        // el pellizco ya abortado permanece cancelado y nunca cae en commit/fallback.
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.RIGHT, 900f, 1500f, 2000L);
        controller.onEdgeStripMove(700f, 1500f, 2080L); // peak = 200 px
        controller.onEdgeStripMove(840f, 1500f, 2400L); // inwardDx = 60 px (progress = 0.30 <= 0.45)
        controller.onEdgeStripMove(720f, 1500f, 2440L); // vuelve a 180 px
        controller.onEdgeStripUp(720f, 1500f, 2480L);

        assertEquals(2, listener.peekEnds.size());
        assertEquals("RIGHT:false", listener.peekEnds.get(1));
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void edgeBackPeekExternalMoveAndUpCommitAndCancelOnReturn() {
        // Lector externo en franja izquierda: supera umbral y suelta -> commitBack = true
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 20f, 1500f, 1000L);
        controller.onEdgeBackPeekExternalMove(60f, 1040L); // +40 px (> tapSlopPx, < 72 px)
        assertTrue(controller.isEdgeBackPeeking());
        controller.onEdgeBackPeekExternalMove(180f, 1080L); // +160 px (>= 72 px)
        controller.onEdgeBackPeekExternalUp(180f, 1120L);

        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(1, listener.peekStarts.size());
        assertEquals(TrackpadGestureController.EdgeSide.LEFT, listener.peekStarts.get(0));
        assertEquals(1, listener.peekEnds.size());
        assertEquals("LEFT:true", listener.peekEnds.get(0));

        // Lector externo en franja derecha: desliza hacia adentro y devuelve al borde -> commitBack = false
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.RIGHT, 1060f, 1500f, 2000L);
        controller.onEdgeBackPeekExternalMove(860f, 2060L); // -200 px
        controller.onEdgeBackPeekExternalMove(1040f, 2120L); // devuelve cerca del borde (-20 px)
        controller.onEdgeBackPeekExternalUp(1040f, 2160L);

        assertFalse(controller.isEdgeBackPeeking());
        assertEquals(2, listener.peekStarts.size());
        assertEquals(TrackpadGestureController.EdgeSide.RIGHT, listener.peekStarts.get(1));
        assertEquals(2, listener.peekEnds.size());
        assertEquals("RIGHT:false", listener.peekEnds.get(1));
    }

    @Test
    public void edgeStripPeekExternalCompletionAndSelfCancelWindow() {
        // Solo dispositivos virtuales/sintéticos (deviceId <= 0) pueden ser ignorados en la ventana.
        assertTrue(TrackpadGestureController.isSelfTriggeredPeekCancel(true, false, 0L, 150L, -1, -1));
        assertTrue(TrackpadGestureController.isSelfTriggeredPeekCancel(true, false, 150L, 150L, 0, -1));
        assertFalse(TrackpadGestureController.isSelfTriggeredPeekCancel(true, false, 151L, 150L, -1, -1));
        assertFalse(TrackpadGestureController.isSelfTriggeredPeekCancel(true, true, 10L, 150L, -1, -1));
        assertFalse(TrackpadGestureController.isSelfTriggeredPeekCancel(false, false, 10L, 150L, -1, -1));
        // Panel táctil físico (deviceId > 0): jamás se ignora un ACTION_CANCEL real.
        assertFalse(TrackpadGestureController.isSelfTriggeredPeekCancel(true, false, 10L, 150L, 3, 3));
        assertFalse(TrackpadGestureController.isSelfTriggeredPeekCancel(true, false, 10L, 150L, 3, -1));
        assertFalse(TrackpadGestureController.isSelfTriggeredPeekCancel(true, false, 10L, 150L, -1, 3));

        // Tope defensivo de duración máxima del bucle de renovación del pellizco.
        assertFalse(TrackpadGestureController.isEdgePeekDurationExceeded(
                TrackpadGestureController.DEFAULT_EDGE_PEEK_MAX_DURATION_MS - 1L,
                TrackpadGestureController.DEFAULT_EDGE_PEEK_MAX_DURATION_MS
        ));
        assertTrue(TrackpadGestureController.isEdgePeekDurationExceeded(
                TrackpadGestureController.DEFAULT_EDGE_PEEK_MAX_DURATION_MS,
                TrackpadGestureController.DEFAULT_EDGE_PEEK_MAX_DURATION_MS
        ));

        assertFalse(controller.completeEdgeBackPeekExternally());
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.LEFT, 100f, 1500f, 1000L);
        controller.onEdgeStripMove(220f, 1500f, 1080L);
        controller.onEdgeHoldTimeout(1330L);
        assertTrue(controller.isEdgeBackPeeking());

        assertTrue(controller.completeEdgeBackPeekExternally());
        assertFalse(controller.isEdgeBackPeeking());
        assertFalse(controller.completeEdgeBackPeekExternally());
        // No dispara onEdgeBackPeekEnd ni onEdgeGesture(BACK) al cerrarse externamente.
        assertEquals(0, listener.peekEnds.size());
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void edgeStripBottomQuickSwipeUpFiresHome() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        assertTrue(controller.isEdgeBottomPending());
        assertFalse(controller.isEdgeBottomLive());

        controller.onEdgeStripMove(500f, 1400f, 1060L); // sube 100 px (>= 72 px)
        assertTrue(controller.isEdgeBottomLive());
        assertEquals(1, listener.bottomLiveStarts);
        assertEquals(1, listener.bottomLiveMoves.size());
        assertTrue(listener.bottomLiveMoves.get(0) > 0.5f);
        assertEquals(1, listener.edgeHoldSchedules);
        assertEquals(
                TrackpadGestureController.DEFAULT_BOTTOM_EDGE_HOLD_MS,
                listener.lastEdgeHoldDelayMs
        );

        controller.onEdgeStripUp(500f, 1380f, 1120L);
        assertFalse(controller.isEdgeBottomLive());
        assertEquals(1, listener.edgeHoldCancels);
        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.HOME,
                listener.bottomLiveOutcomes.get(0)
        );
    }

    @Test
    public void edgeStripBottomSwipeUpAndHoldFiresRecentsOnceAndNotHomeOnRelease() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(505f, 1400f, 1060L); // sube 100 px
        assertTrue(controller.isEdgeBottomLive());
        assertEquals(1, listener.edgeHoldSchedules);

        controller.onEdgeHoldTimeout(1410L);
        assertTrue(controller.isEdgeBottomLiveRecentsReady());
        assertEquals(0, listener.bottomLiveOutcomes.size());

        // Movimientos adicionales y soltar devuelven RECENTS una sola vez (no HOME).
        controller.onEdgeStripMove(505f, 1370f, 1500L);
        controller.onEdgeStripUp(505f, 1370f, 1550L);
        assertFalse(controller.isEdgeBottomLive());
        assertFalse(controller.isEdgeBottomLiveRecentsReady());
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.RECENTS,
                listener.bottomLiveOutcomes.get(0)
        );

        // Cancelación del sistema tras timeout devuelve CANCEL sin lanzar RECENTS/HOME.
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 2000L);
        controller.onEdgeStripMove(500f, 1400f, 2060L);
        controller.onEdgeHoldTimeout(2410L);
        controller.onEdgeStripCancel();
        assertEquals(2, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.CANCEL,
                listener.bottomLiveOutcomes.get(1)
        );
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void edgeStripBottomLiveTracksProgressAndDistinguishesQuickHomeFromHoldRecents() {
        // liveRangePx = 72 px * 2 = 144 px (tapSlopPx = 16 px)
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(500f, 1488f, 1020L); // 12 px <= 16 px -> sigue en pending
        assertTrue(controller.isEdgeBottomPending());
        assertEquals(0, listener.bottomLiveStarts);

        controller.onEdgeStripMove(500f, 1464f, 1040L); // 36 px -> progreso 0.25 (en vivo, < 72 px)
        assertTrue(controller.isEdgeBottomLive());
        assertEquals(1, listener.bottomLiveStarts);
        assertEquals(0, listener.edgeHoldSchedules);

        controller.onEdgeStripMove(500f, 1428f, 1060L); // 72 px -> progreso 0.50, agenda hold
        assertEquals(1, listener.edgeHoldSchedules);

        controller.onEdgeStripMove(500f, 1392f, 1080L); // 108 px -> progreso 0.75
        assertEquals(3, listener.bottomLiveMoves.size());
        assertEquals(0.25f, listener.bottomLiveMoves.get(0), 0.01f);
        assertEquals(0.50f, listener.bottomLiveMoves.get(1), 0.01f);
        assertEquals(0.75f, listener.bottomLiveMoves.get(2), 0.01f);

        controller.onEdgeStripUp(500f, 1392f, 1120L);
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.HOME,
                listener.bottomLiveOutcomes.get(0)
        );
    }

    @Test
    public void edgeStripBottomLiveReturnBelowCancelThresholdCancelsHoldAndReturnsCancel() {
        // Caso 1: antes del timeout (sube >= 72 px, devuelve abajo <= 0.25 -> cancela timer y CANCEL).
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(500f, 1400f, 1060L); // 100 px -> agenda hold
        assertEquals(1, listener.edgeHoldSchedules);

        controller.onEdgeStripMove(500f, 1475f, 1150L); // 25 px -> progreso 0.17 <= 0.25
        assertEquals(1, listener.edgeHoldCancels);
        controller.onEdgeHoldTimeout(1450L); // timeout tardío ya no debe activar recents
        assertFalse(controller.isEdgeBottomLiveRecentsReady());

        controller.onEdgeStripUp(500f, 1475f, 1500L);
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.CANCEL,
                listener.bottomLiveOutcomes.get(0)
        );

        // Caso 2: después de activar Recents (hold >= 350 ms), devolver abajo cancela sin salir.
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 2000L);
        controller.onEdgeStripMove(500f, 1380f, 2060L); // 120 px
        controller.onEdgeHoldTimeout(2410L);
        assertTrue(controller.isEdgeBottomLiveRecentsReady());

        controller.onEdgeStripMove(500f, 1480f, 2500L); // 20 px -> progreso 0.14 <= 0.25
        assertFalse(controller.isEdgeBottomLiveRecentsReady());
        // Aunque vuelva a subir ligeramente antes de soltar, ya quedó abortado en este gesto.
        controller.onEdgeStripMove(500f, 1440f, 2540L);
        controller.onEdgeStripUp(500f, 1440f, 2580L);

        assertEquals(2, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.CANCEL,
                listener.bottomLiveOutcomes.get(1)
        );
    }

    @Test
    public void edgeStripBottomLiveShortSwipeBelowEdgeMinCancelsOnRelease() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(500f, 1450f, 1050L); // 50 px (> 16 px tapSlop, < 72 px edgeMin)
        assertTrue(controller.isEdgeBottomLive());
        assertEquals(1, listener.bottomLiveStarts);
        assertEquals(0, listener.edgeHoldSchedules);

        controller.onEdgeStripUp(500f, 1450f, 1100L);
        assertFalse(controller.isEdgeBottomLive());
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.CANCEL,
                listener.bottomLiveOutcomes.get(0)
        );
    }

    @Test
    public void edgeStripBottomLiveResetExternalCompletionAndMaxDurationLimit() {
        assertFalse(TrackpadGestureController.isBottomEdgeLiveDurationExceeded(
                TrackpadGestureController.DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS - 1L,
                TrackpadGestureController.DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS
        ));
        assertTrue(TrackpadGestureController.isBottomEdgeLiveDurationExceeded(
                TrackpadGestureController.DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS,
                TrackpadGestureController.DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS
        ));

        assertFalse(controller.completeEdgeBottomLiveExternally());
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(500f, 1400f, 1060L);
        assertTrue(controller.isEdgeBottomLive());

        controller.reset();
        assertFalse(controller.isEdgeBottomLive());
        assertEquals(1, listener.edgeHoldCancels);
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.CANCEL,
                listener.bottomLiveOutcomes.get(0)
        );

        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 2000L);
        controller.onEdgeStripMove(500f, 1400f, 2060L);
        assertTrue(controller.completeEdgeBottomLiveExternally());
        assertFalse(controller.isEdgeBottomLive());
        assertFalse(controller.completeEdgeBottomLiveExternally());
        assertEquals(2, listener.edgeHoldCancels);
        // Al cerrarse externamente no dispara un outcome extra.
        assertEquals(1, listener.bottomLiveOutcomes.size());
    }

    @Test
    public void edgeStripBottomLiveExternalKernelStreamCompletesHomeRecentsAndCancel() {
        // 1) Inicia por vista, HyperOS pilfera (vista deja de reportar), lector externo completa HOME
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(500f, 1464f, 1040L); // entra a EDGE_BOTTOM_LIVE
        assertTrue(controller.isEdgeBottomLive());
        controller.onEdgeBottomLiveExternalMove(1400f, 1080L); // sube 100 px -> agenda hold
        assertEquals(1, listener.edgeHoldSchedules);
        controller.onEdgeBottomLiveExternalUp(1360f, 1130L);
        assertFalse(controller.isEdgeBottomLive());
        assertEquals(1, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.HOME,
                listener.bottomLiveOutcomes.get(0)
        );

        // 2) Lector externo sostiene >= 350 ms -> RECENTS
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 2000L);
        controller.onEdgeStripMove(500f, 1464f, 2040L);
        controller.onEdgeBottomLiveExternalMove(1390f, 2080L);
        controller.onEdgeHoldTimeout(2430L);
        assertTrue(controller.isEdgeBottomLiveRecentsReady());
        controller.onEdgeBottomLiveExternalUp(1390f, 2500L);
        assertEquals(2, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.RECENTS,
                listener.bottomLiveOutcomes.get(1)
        );

        // 3) Lector externo devuelve el dedo abajo -> CANCEL sin salir de la app
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 3000L);
        controller.onEdgeStripMove(500f, 1464f, 3040L);
        controller.onEdgeBottomLiveExternalMove(1380f, 3080L);
        controller.onEdgeHoldTimeout(3430L);
        controller.onEdgeBottomLiveExternalMove(1480f, 3500L); // vuelve abajo (progreso <= 0.25)
        controller.onEdgeBottomLiveExternalUp(1480f, 3540L);
        assertEquals(3, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.CANCEL,
                listener.bottomLiveOutcomes.get(2)
        );

        // 4) Eventos externos mientras está IDLE son seguros (no-op) y desde PENDING transicionan
        controller.onEdgeBottomLiveExternalMove(1400f, 4000L);
        controller.onEdgeBottomLiveExternalUp(1400f, 4010L);
        assertEquals(3, listener.bottomLiveOutcomes.size());

        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 5000L);
        assertTrue(controller.isEdgeBottomPending());
        controller.onEdgeBottomLiveExternalMove(1400f, 5040L);
        assertTrue(controller.isEdgeBottomLive());
        controller.onEdgeBottomLiveExternalUp(1400f, 5080L);
        assertEquals(4, listener.bottomLiveOutcomes.size());
        assertEquals(
                TrackpadGestureController.BottomEdgeOutcome.HOME,
                listener.bottomLiveOutcomes.get(3)
        );
    }

    @Test
    public void edgeStripBottomHoldWithoutSwipingUpFiresNothing() {
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(502f, 1495f, 1200L); // apenas 5 px
        controller.onEdgeHoldTimeout(1550L);
        controller.onEdgeStripUp(502f, 1495f, 1600L);

        assertEquals(0, listener.edgeHoldSchedules);
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void edgeStripBottomDownwardOrHorizontalSwipeFiresNothing() {
        // Deslizar hacia abajo en franja inferior
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 1000L);
        controller.onEdgeStripMove(500f, 1540f, 1050L);
        controller.onEdgeStripMove(500f, 1400f, 1100L);
        controller.onEdgeStripUp(500f, 1400f, 1150L);
        assertEquals(0, listener.edgeGestures.size());

        // Deslizar horizontal en franja inferior
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.BOTTOM, 500f, 1500f, 2000L);
        controller.onEdgeStripMove(560f, 1500f, 2050L);
        controller.onEdgeStripMove(560f, 1400f, 2100L);
        controller.onEdgeStripUp(560f, 1400f, 2150L);
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void swipeInsidePanelOrTopEdgeDoesNotFireHomeOrRecents() {
        // Dentro del panel (onDown/onMove/onUp) nunca dispara HOME ni RECENTS
        controller.onDown(200f, 380f, 200f, 380f, 500f, 400f, 1000L);
        controller.onMove(200f, 240f, 1040L);
        controller.onUp(200f, 240f, 1080L);
        assertEquals(0, listener.edgeGestures.size());

        // Franja superior tampoco dispara HOME ni RECENTS
        controller.onEdgeStripDown(TrackpadGestureController.EdgeSide.TOP, 500f, 950f, 2000L);
        controller.onEdgeStripMove(500f, 850f, 2050L);
        controller.onEdgeHoldTimeout(2400L);
        controller.onEdgeStripUp(500f, 850f, 2450L);
        assertEquals(0, listener.edgeGestures.size());
    }

    @Test
    public void doubleTapImmediateSwipeEntersAbsoluteDragWithScaledCoordinates() {
        // Primer toque corto
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1060L);
        assertTrue(controller.isWaitingDoubleTap());

        // Segundo toque dentro de ventana + movimiento inmediato (< 250 ms)
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1140L);
        assertEquals(1, listener.pendingClickCancels);

        // Supera tapSlop a los 40 ms -> estado DRAGGING_ABSOLUTE
        controller.onMove(340f, 500f, 300f, 170f, 1180L);
        assertTrue(controller.isDragging());
        assertTrue(controller.isDraggingAbsolute());
        assertEquals(1, listener.absoluteDragStarts.size());
        assertEquals(1, listener.absoluteDragMoves.size());
        assertEquals(0, listener.dragStarts);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.absoluteMoves.size());

        // Sigue moviendo incluso después de pasar 250 ms desde el segundo onDown (esquina sup-izq y esquina inf-der)
        controller.onMove(40f, 330f, 0f, 0f, 1420L);
        controller.onMove(560f, 670f, PANEL_W, PANEL_H, 1500L);
        controller.onUp(560f, 670f, 1540L);

        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingAbsolute());
        assertEquals(1, listener.dragEnds);
        assertEquals(0, listener.dragCancels);
        assertEquals(0, listener.singleClicks);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.absoluteMoves.size());

        // Verifica coordenadas de inicio y movimientos + mapeo proporcional a pantalla 1080x2392
        float[] startArgs = listener.absoluteDragStarts.get(0);
        assertEquals(260f, startArgs[0], 0.001f);
        assertEquals(170f, startArgs[1], 0.001f);
        assertEquals(PANEL_W, startArgs[2], 0.001f);
        assertEquals(PANEL_H, startArgs[3], 0.001f);

        float[] mappedStart = TrackpadPointerController.mapPanelToScreen(
                startArgs[0], startArgs[1], startArgs[2], startArgs[3], 1080, 2392);
        assertEquals(539.5f, mappedStart[0], 0.5f);
        assertEquals(1195.5f, mappedStart[1], 0.5f);

        assertEquals(3, listener.absoluteDragMoves.size());
        float[] moveCornerTopLeft = listener.absoluteDragMoves.get(1);
        float[] mappedTopLeft = TrackpadPointerController.mapPanelToScreen(
                moveCornerTopLeft[0], moveCornerTopLeft[1], moveCornerTopLeft[2], moveCornerTopLeft[3],
                1080, 2392);
        assertEquals(0f, mappedTopLeft[0], 0.001f);
        assertEquals(0f, mappedTopLeft[1], 0.001f);

        float[] moveCornerBottomRight = listener.absoluteDragMoves.get(2);
        float[] mappedBottomRight = TrackpadPointerController.mapPanelToScreen(
                moveCornerBottomRight[0], moveCornerBottomRight[1],
                moveCornerBottomRight[2], moveCornerBottomRight[3],
                1080, 2392);
        assertEquals(1079f, mappedBottomRight[0], 0.001f);
        assertEquals(2391f, mappedBottomRight[1], 0.001f);
    }

    @Test
    public void doubleTapDelayedSwipeAfterThresholdStaysRelativeDrag() {
        long threshold = TrackpadGestureController.DEFAULT_IMMEDIATE_SWIPE_MAX_MS;
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1060L);

        controller.onDown(262f, 172f, 302f, 502f, PANEL_W, PANEL_H, 1140L);
        // Micro-movimiento dentro de tapSlop antes del umbral
        controller.onMove(305f, 504f, 265f, 174f, 1250L);
        assertFalse(controller.isDragging());

        // Supera tapSlop exactamente al alcanzar el umbral (250 ms) -> sigue arrastre relativo
        controller.onMove(362f, 542f, 322f, 212f, 1140L + threshold);
        assertTrue(controller.isDragging());
        assertTrue(controller.isDraggingRelative());
        assertFalse(controller.isDraggingAbsolute());
        assertEquals(1, listener.dragStarts);
        assertEquals(0, listener.absoluteDragStarts.size());
        assertEquals(0, listener.absoluteDragMoves.size());

        controller.onMove(402f, 562f, 362f, 232f, 1140L + threshold + 40L);
        controller.onUp(402f, 562f, 1140L + threshold + 80L);

        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingRelative());
        assertEquals(1, listener.dragEnds);
        assertEquals(100f, listener.totalDragDx, 0.001f);
        assertEquals(60f, listener.totalDragDy, 0.001f);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0, listener.absoluteMoves.size());
    }

    @Test
    public void doubleTapHoldAndMoveEntersRelativeDragWithoutJumpingPointer() {
        // SUG-112: doble toque + mantener >= hold (>= 250 ms) + mover -> estado arrastre relativo
        // que desplaza la flechita relativo a donde estaba (sin saltar al mapeo del panel).
        TrackpadPointerController pointer = new TrackpadPointerController(1080, 2392);
        pointer.setPosition(200f, 300f);

        // El dedo toca en la esquina inferior derecha del panel (lejos de (200, 300)).
        controller.onDown(480f, 310f, 660f, 2040f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(660f, 2040f, 1060L);
        assertTrue(controller.isWaitingDoubleTap());

        // Segundo toque dentro de la ventana de doble toque (<= 220 ms)
        controller.onDown(482f, 312f, 662f, 2042f, PANEL_W, PANEL_H, 1140L);
        assertEquals(1, listener.pendingClickCancels);
        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingRelative());

        // Mantiene quieto (pequeño temblor dentro de tapSlop) durante 350 ms (>= 250 ms)
        controller.onMove(665f, 2044f, 485f, 314f, 1300L);
        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingRelative());
        assertEquals(0, listener.dragStarts);

        // Al mover tras 350 ms entra en estado arrastre relativo (DRAGGING)
        controller.onMove(712f, 2072f, 532f, 342f, 1490L); // totalDx=+50, totalDy=+30
        assertTrue(controller.isDragging());
        assertTrue(controller.isDraggingRelative());
        assertFalse(controller.isDraggingAbsolute());
        assertEquals(1, listener.dragStarts);
        assertEquals(0, listener.absoluteDragStarts.size());
        assertEquals(0, listener.absoluteDragMoves.size());

        // Segundo tramo relativo sin soltar
        controller.onMove(742f, 2092f, 562f, 362f, 1530L); // stepDx=+30, stepDy=+20
        controller.onUp(742f, 2092f, 1570L);

        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingRelative());
        assertEquals(1, listener.dragEnds);
        assertEquals(0, listener.dragCancels);
        assertEquals(0, listener.singleClicks);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0, listener.absoluteMoves.size());
        assertEquals(80f, listener.totalDragDx, 0.001f);
        assertEquals(50f, listener.totalDragDy, 0.001f);

        // Aplicando los deltas acumulados a TrackpadPointerController desde (200, 300),
        // la flechita avanza en relativo (+80*1.6, +50*1.6) sin saltar hacia la esquina del panel.
        pointer.moveBy(listener.totalDragDx, listener.totalDragDy);
        assertEquals(200f + 80f * TrackpadPointerController.DEFAULT_SENSITIVITY, pointer.getPointerX(), 0.01f);
        assertEquals(300f + 50f * TrackpadPointerController.DEFAULT_SENSITIVITY, pointer.getPointerY(), 0.01f);
    }

    @Test
    public void doubleTapMoveBeforeHoldThresholdEntersAbsoluteDragPerTroyDecision() {
        // SUG-112 (comprobación): doble toque + mover 1 ms antes del umbral (249 ms < 250 ms)
        // entra en arrastre absoluto (SUG-111), nunca en arrastre relativo.
        long justBeforeHold = TrackpadGestureController.DEFAULT_IMMEDIATE_SWIPE_MAX_MS - 1L;
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1060L);

        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1140L);
        controller.onMove(360f, 520f, 320f, 190f, 1140L + justBeforeHold);

        assertTrue(controller.isDragging());
        assertTrue(controller.isDraggingAbsolute());
        assertFalse(controller.isDraggingRelative());
        assertEquals(1, listener.absoluteDragStarts.size());
        assertEquals(1, listener.absoluteDragMoves.size());
        assertEquals(0, listener.dragStarts);

        controller.onUp(360f, 520f, 1140L + justBeforeHold + 30L);
        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingAbsolute());
        assertEquals(1, listener.dragEnds);
    }

    @Test
    public void doubleTapReleaseWithoutMovingStillFiresClickEvenAfterHold() {
        // SUG-112: un doble toque sin deslizar (rápido o manteniendo quieto dentro de tapSlop)
        // sigue disparando clic sin entrar en arrastre relativo ni absoluto.
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);

        controller.onDown(262f, 172f, 302f, 502f, PANEL_W, PANEL_H, 1120L);
        controller.onMove(306f, 505f, 266f, 175f, 1160L); // dentro de tapSlop
        controller.onUp(306f, 505f, 1180L);

        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.dragStarts);
        assertEquals(0, listener.absoluteDragStarts.size());
        assertFalse(controller.isDragging());

        // Incluso manteniendo >= 250 ms y soltando sin superar tapSlop, no arrastra.
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onUp(300f, 500f, 2050L);

        controller.onDown(261f, 171f, 301f, 501f, PANEL_W, PANEL_H, 2120L);
        controller.onMove(304f, 503f, 264f, 173f, 2450L); // 330 ms quieto dentro de tapSlop
        controller.onUp(304f, 503f, 2500L);

        assertEquals(2, listener.singleClicks);
        assertEquals(0, listener.dragStarts);
        assertEquals(0, listener.absoluteDragStarts.size());
        assertFalse(controller.isDragging());
    }

    @Test
    public void doubleTapHoldDoesNotCollideWithDoubleTapTimeoutOrSlowTap() {
        // 1) Primer toque largo (> 220 ms) NO inicia ventana de doble toque: el siguiente toque
        //    con hold mueve el puntero normal y NO entra en arrastre.
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1300L); // 300 ms > 220 ms
        assertFalse(controller.isWaitingDoubleTap());

        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1380L);
        controller.onMove(360f, 500f, 320f, 170f, 1700L); // 320 ms hold
        controller.onUp(360f, 500f, 1740L);
        assertEquals(0, listener.dragStarts);
        assertEquals(60f, listener.totalMoveDx, 0.001f);

        // 2) Primer toque corto + pausa > 220 ms antes del segundo toque: confirma primer clic
        //    y el segundo toque con hold mueve el puntero normal (NO arrastra).
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3000L);
        controller.onUp(300f, 500f, 3060L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3350L); // 290 ms > 220 ms
        assertEquals(1, listener.singleClicks);
        controller.onMove(360f, 500f, 320f, 170f, 3650L);
        controller.onUp(360f, 500f, 3700L);
        assertEquals(0, listener.dragStarts);

        // 3) Primer toque corto + segundo toque rápido (<= 220 ms) + mantener largo (600 ms,
        //    mucho mayor que 220 ms y 250 ms) + mover -> SÍ entra en arrastre relativo.
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 5000L);
        controller.onUp(300f, 500f, 5060L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 5180L); // 120 ms <= 220 ms
        controller.onMove(370f, 540f, 330f, 210f, 5780L); // 600 ms en SECOND_DOWN
        assertTrue(controller.isDragging());
        assertTrue(controller.isDraggingRelative());
        assertFalse(controller.isDraggingAbsolute());
        assertEquals(1, listener.dragStarts);
        controller.onUp(370f, 540f, 5820L);
        assertEquals(1, listener.dragEnds);
        assertEquals(70f, listener.totalDragDx, 0.001f);
        assertEquals(40f, listener.totalDragDy, 0.001f);
    }

    @Test
    public void cancelResetAndNewDownDuringRelativeDragEmitDragCancel() {
        long hold = TrackpadGestureController.DEFAULT_IMMEDIATE_SWIPE_MAX_MS + 100L;

        // 1) reset() durante arrastre relativo
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1120L);
        controller.onMove(350f, 500f, 310f, 170f, 1120L + hold);
        assertTrue(controller.isDraggingRelative());

        controller.reset();
        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingRelative());
        assertEquals(1, listener.dragCancels);
        assertEquals(0, listener.dragEnds);

        // 2) Nuevo onDown inesperado durante arrastre relativo
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onUp(300f, 500f, 2050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2120L);
        controller.onMove(350f, 500f, 310f, 170f, 2120L + hold);
        assertTrue(controller.isDraggingRelative());

        controller.onDown(100f, 100f, 140f, 430f, PANEL_W, PANEL_H, 2600L);
        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingRelative());
        assertEquals(2, listener.dragCancels);
        assertEquals(0, listener.dragEnds);
    }

    @Test
    public void cancelResetAndNewDownDuringAbsoluteDragEmitDragCancel() {
        // 1) onCancel durante arrastre absoluto
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1120L);
        controller.onMove(350f, 500f, 310f, 170f, 1160L);
        assertTrue(controller.isDragging());
        assertTrue(controller.isDraggingAbsolute());

        controller.onCancel();
        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingAbsolute());
        assertEquals(1, listener.dragCancels);
        assertEquals(0, listener.dragEnds);

        // 2) Nuevo onDown inesperado durante arrastre absoluto cancela el arrastre previo
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onUp(300f, 500f, 2050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2120L);
        controller.onMove(350f, 500f, 310f, 170f, 2160L);
        assertTrue(controller.isDraggingAbsolute());

        controller.onDown(100f, 100f, 140f, 430f, PANEL_W, PANEL_H, 2220L);
        assertFalse(controller.isDragging());
        assertFalse(controller.isDraggingAbsolute());
        assertEquals(2, listener.dragCancels);
        assertEquals(0, listener.dragEnds);
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0, listener.absoluteMoves.size());
    }

    @Test
    public void doubleTapHoldStationaryTriggersLongPressAndReleasesWithoutExtraClick() {
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1060L);
        assertTrue(controller.isWaitingDoubleTap());

        controller.onDown(262f, 172f, 302f, 502f, PANEL_W, PANEL_H, 1140L);
        assertEquals(1, listener.pendingClickCancels);
        assertEquals(1, listener.secondDownHoldSchedules);
        assertEquals(
                TrackpadGestureController.DEFAULT_LONG_PRESS_HOLD_MS,
                listener.lastSecondDownHoldDelayMs
        );
        assertFalse(controller.isLongPressing());

        // Pequeño temblor dentro de tapSlop mientras espera no cancela el hold ni mueve
        controller.onMove(306f, 505f, 266f, 175f, 1380L);
        assertFalse(controller.isLongPressing());
        assertFalse(controller.isDragging());
        assertEquals(0, listener.secondDownHoldCancels);

        // Al cumplirse los 450 ms entra en LONG_PRESSING
        controller.onSecondDownHoldTimeout(1590L);
        assertTrue(controller.isLongPressing());
        assertFalse(controller.isDragging());
        assertEquals(1, listener.longPressStarts);
        assertEquals(0, listener.dragStarts);
        assertEquals(0, listener.singleClicks);

        // Micro-movimiento dentro de tapSlop durante LONG_PRESSING se ignora sin arrastrar
        controller.onMove(308f, 506f, 268f, 176f, 1700L);
        assertTrue(controller.isLongPressing());
        assertFalse(controller.isDragging());
        assertEquals(0f, listener.totalDragDx, 0.001f);

        // Al soltar termina la pulsación larga sin disparar un clic corto extra
        controller.onUp(308f, 506f, 1900L);
        assertFalse(controller.isLongPressing());
        assertFalse(controller.isDragging());
        assertEquals(1, listener.longPressEnds);
        assertEquals(0, listener.longPressCancels);
        assertEquals(0, listener.singleClicks);
        assertEquals(0, listener.dragStarts);
        assertEquals(0, listener.dragEnds);
    }

    @Test
    public void doubleTapQuickReleaseOrEarlyMoveCancelsHoldTimerAndPreservesExistingGestures() {
        // 1) Doble toque rápido (< 450 ms) cancela temporizador y dispara clic normal
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1120L);
        assertEquals(1, listener.secondDownHoldSchedules);
        controller.onUp(300f, 500f, 1200L);
        controller.onSecondDownHoldTimeout(1600L); // timeout tardío ignorado

        assertEquals(1, listener.secondDownHoldCancels);
        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.longPressStarts);

        // 2) Doble toque + deslizar inmediato (< 250 ms) cancela hold y entra en arrastre absoluto
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onUp(300f, 500f, 2050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2120L);
        controller.onMove(350f, 500f, 310f, 170f, 2180L);
        controller.onUp(350f, 500f, 2220L);

        assertEquals(2, listener.secondDownHoldCancels);
        assertEquals(1, listener.absoluteDragStarts.size());
        assertEquals(1, listener.dragEnds);
        assertEquals(0, listener.longPressStarts);

        // 3) Doble toque + esperar 250..449 ms + deslizar cancela hold y entra en arrastre relativo
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3000L);
        controller.onUp(300f, 500f, 3050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3120L);
        controller.onMove(360f, 530f, 320f, 200f, 3420L); // 300 ms en SECOND_DOWN
        controller.onUp(360f, 530f, 3460L);

        assertEquals(3, listener.secondDownHoldCancels);
        assertEquals(1, listener.dragStarts);
        assertEquals(2, listener.dragEnds);
        assertEquals(0, listener.longPressStarts);

        // 4) Mantener 1 dedo + deslizar sigue moviendo el cursor en relativo
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 4000L);
        controller.onMove(360f, 540f, 320f, 210f, 4500L);
        controller.onUp(360f, 540f, 4550L);
        assertEquals(60f, listener.totalMoveDx, 0.001f);
        assertEquals(40f, listener.totalMoveDy, 0.001f);
        assertEquals(0, listener.longPressStarts);
    }

    @Test
    public void moveAfterLongPressTransitionsToRelativeDragWithoutReEmittingDragStart() {
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1120L);
        controller.onSecondDownHoldTimeout(1570L);
        assertTrue(controller.isLongPressing());
        assertEquals(1, listener.longPressStarts);

        // Mueve más allá de tapSlop después de entrar en LONG_PRESSING
        controller.onMove(360f, 540f, 320f, 210f, 1650L);
        assertFalse(controller.isLongPressing());
        assertTrue(controller.isDragging());
        assertTrue(controller.isDraggingRelative());
        assertEquals(0, listener.dragStarts);
        assertEquals(0, listener.longPressEnds);
        assertEquals(0, listener.longPressCancels);
        assertEquals(60f, listener.totalDragDx, 0.001f);
        assertEquals(40f, listener.totalDragDy, 0.001f);

        // Continúa arrastrando y suelta
        controller.onMove(390f, 560f, 350f, 230f, 1700L);
        controller.onUp(390f, 560f, 1750L);

        assertFalse(controller.isDragging());
        assertEquals(1, listener.dragEnds);
        assertEquals(0, listener.longPressEnds);
        assertEquals(0, listener.singleClicks);
        assertEquals(90f, listener.totalDragDx, 0.001f);
        assertEquals(60f, listener.totalDragDy, 0.001f);
    }

    @Test
    public void cancelResetAndNewDownDuringLongPressOrSecondDownCleanUpSafely() {
        // 1) onCancel durante LONG_PRESSING emite onLongPressCancel
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(300f, 500f, 1050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1120L);
        controller.onSecondDownHoldTimeout(1570L);
        assertTrue(controller.isLongPressing());

        controller.onCancel();
        assertFalse(controller.isLongPressing());
        assertEquals(1, listener.longPressCancels);
        assertEquals(0, listener.longPressEnds);

        // 2) reset() durante LONG_PRESSING emite onLongPressCancel
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onUp(300f, 500f, 2050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 2120L);
        controller.onSecondDownHoldTimeout(2570L);
        assertTrue(controller.isLongPressing());

        controller.reset();
        assertFalse(controller.isLongPressing());
        assertEquals(2, listener.longPressCancels);

        // 3) Nuevo onDown inesperado durante LONG_PRESSING emite onLongPressCancel
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3000L);
        controller.onUp(300f, 500f, 3050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 3120L);
        controller.onSecondDownHoldTimeout(3570L);
        assertTrue(controller.isLongPressing());

        controller.onDown(120f, 120f, 160f, 450f, PANEL_W, PANEL_H, 3700L);
        assertFalse(controller.isLongPressing());
        assertEquals(3, listener.longPressCancels);

        // 4) onCancel durante SECOND_DOWN cancela temporizador e ignora timeout tardío
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 4000L);
        controller.onUp(300f, 500f, 4050L);
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 4120L);
        controller.onCancel();
        controller.onSecondDownHoldTimeout(4570L);

        assertFalse(controller.isLongPressing());
        assertEquals(1, listener.secondDownHoldCancels);
        assertEquals(3, listener.longPressStarts);
    }

    @Test
    public void quickTapWithRealisticFingerDriftWithinTrackpadSlopFiresSingleClick() {
        // Simula ViewConfiguration.getScaledTouchSlop() = 8 dp (16 px con DENSITY = 2f):
        // TrackpadGestureController debe aplicar el piso mínimo de 12 dp (24 px) para absorber
        // el micro-desplazamiento del dedo al tocar rápido (SUG-126).
        TrackpadGestureController trackpad = new TrackpadGestureController(DENSITY, 8f * DENSITY, listener);

        trackpad.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        trackpad.onMove(315f, 514f, 275f, 184f, 1045L); // hypot(15, 14) = 20.5 px (entre 8 dp y 12 dp)
        trackpad.onUp(315f, 514f, 1090L);

        assertTrue(trackpad.isWaitingDoubleTap());
        assertEquals(1, listener.pendingClickSchedules);
        assertEquals(0, listener.absoluteMoves.size());
        assertEquals(0, listener.singleClicks);

        trackpad.onPendingClickTimeout(1310L);

        assertFalse(trackpad.isWaitingDoubleTap());
        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.absoluteMoves.size());
    }
}
