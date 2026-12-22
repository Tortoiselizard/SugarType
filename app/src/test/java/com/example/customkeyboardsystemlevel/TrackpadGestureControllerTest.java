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
        float totalMoveDx = 0f;
        float totalMoveDy = 0f;
        float totalDragDx = 0f;
        float totalDragDy = 0f;
        int singleClicks = 0;
        int dragStarts = 0;
        int dragEnds = 0;
        int dragCancels = 0;
        int pendingClickSchedules = 0;
        int pendingClickCancels = 0;
        long lastScheduledDelayMs = -1L;
        final List<TrackpadGestureController.EdgeGesture> edgeGestures = new ArrayList<>();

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
        public void onEdgeGesture(TrackpadGestureController.EdgeGesture gesture) {
            edgeGestures.add(gesture);
            events.add("edge_" + gesture.name());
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
    public void leftEdgeInwardSwipeTriggersBack() {
        controller.onDown(12f, 170f, 52f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(140f, 505f, 1050L);
        controller.onUp(140f, 505f, 1080L);

        assertEquals(1, listener.edgeGestures.size());
        assertEquals(TrackpadGestureController.EdgeGesture.BACK, listener.edgeGestures.get(0));
        assertEquals(0f, listener.totalMoveDx, 0.001f);
        assertEquals(0, listener.singleClicks);
    }

    @Test
    public void rightEdgeInwardSwipeTriggersBack() {
        controller.onDown(PANEL_W - 10f, 170f, 550f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(460f, 495f, 1050L);
        controller.onUp(460f, 495f, 1080L);

        assertEquals(1, listener.edgeGestures.size());
        assertEquals(TrackpadGestureController.EdgeGesture.BACK, listener.edgeGestures.get(0));
        assertEquals(0f, listener.totalMoveDx, 0.001f);
    }

    @Test
    public void bottomEdgeUpwardSwipeTriggersHome() {
        controller.onDown(260f, PANEL_H - 12f, 300f, 668f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(305f, 570f, 1050L);
        controller.onUp(305f, 570f, 1080L);

        assertEquals(1, listener.edgeGestures.size());
        assertEquals(TrackpadGestureController.EdgeGesture.HOME, listener.edgeGestures.get(0));
        assertEquals(0f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void topEdgeDownwardSwipeTriggersNotifications() {
        controller.onDown(260f, 10f, 300f, 350f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(295f, 440f, 1050L);
        controller.onUp(295f, 440f, 1080L);

        assertEquals(1, listener.edgeGestures.size());
        assertEquals(TrackpadGestureController.EdgeGesture.NOTIFICATIONS, listener.edgeGestures.get(0));
        assertEquals(0f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void edgeTapWithoutInwardSwipeDoesNotTriggerEdgeGesture() {
        controller.onDown(10f, 170f, 50f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onUp(52f, 500f, 1060L);
        controller.onPendingClickTimeout(1300L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(1, listener.singleClicks);
    }

    @Test
    public void edgeParallelSwipeDegradesToPointerMoveWithoutEdgeGesture() {
        // Toca en el borde izquierdo pero desliza hacia abajo (paralelo al borde, no hacia adentro)
        controller.onDown(12f, 100f, 52f, 430f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(54f, 520f, 1050L);
        controller.onUp(54f, 520f, 1090L);

        assertEquals(0, listener.edgeGestures.size());
        assertEquals(90f, listener.totalMoveDy, 0.001f);
    }

    @Test
    public void topLeftCornerDisambiguatesBySwipeDirection() {
        // Esquina superior izquierda -> deslizar a la derecha = BACK
        controller.onDown(10f, 10f, 50f, 350f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(140f, 355f, 1050L);
        controller.onUp(140f, 355f, 1080L);

        // Esquina superior izquierda -> deslizar hacia abajo = NOTIFICATIONS
        controller.onDown(10f, 10f, 50f, 350f, PANEL_W, PANEL_H, 2000L);
        controller.onMove(55f, 440f, 2050L);
        controller.onUp(55f, 440f, 2080L);

        assertEquals(2, listener.edgeGestures.size());
        assertEquals(TrackpadGestureController.EdgeGesture.BACK, listener.edgeGestures.get(0));
        assertEquals(TrackpadGestureController.EdgeGesture.NOTIFICATIONS, listener.edgeGestures.get(1));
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
    public void shortTapAndEdgeGestureUnchangedWithNewOnMove() {
        // Toque corto con onMove de 5 args
        controller.onDown(260f, 170f, 300f, 500f, PANEL_W, PANEL_H, 1000L);
        controller.onMove(304f, 503f, 264f, 173f, 1030L);
        controller.onUp(304f, 503f, 1080L);
        controller.onPendingClickTimeout(1300L);

        assertEquals(1, listener.singleClicks);
        assertEquals(0, listener.absoluteMoves.size());

        // Gesto de borde izquierdo hacia adentro con onMove de 5 args
        controller.onDown(12f, 170f, 52f, 500f, PANEL_W, PANEL_H, 2000L);
        controller.onMove(140f, 505f, 100f, 175f, 2050L);
        controller.onUp(140f, 505f, 2080L);

        assertEquals(1, listener.edgeGestures.size());
        assertEquals(TrackpadGestureController.EdgeGesture.BACK, listener.edgeGestures.get(0));
        assertEquals(0, listener.absoluteMoves.size());
    }
}
