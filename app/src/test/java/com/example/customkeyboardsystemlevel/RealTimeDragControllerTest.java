package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RealTimeDragControllerTest {

    private static final class FakeLiveBackend implements RealTimeDragController.LiveDragBackend {
        boolean available = true;
        boolean startResult = true;
        boolean moveResult = true;
        boolean endResult = true;
        boolean throwOnMove = false;
        final List<String> events = new ArrayList<>();
        int activeButtons = 0;

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public boolean startDrag(float x, float y) {
            events.add("start:" + x + "," + y);
            if (startResult) {
                activeButtons++;
            }
            return startResult;
        }

        @Override
        public boolean moveDrag(float x, float y) {
            events.add("move:" + x + "," + y);
            if (throwOnMove) {
                throw new RuntimeException("binder died");
            }
            return moveResult;
        }

        @Override
        public boolean endDrag(float x, float y) {
            events.add("end:" + x + "," + y);
            if (endResult && activeButtons > 0) {
                activeButtons--;
            }
            return endResult;
        }

        @Override
        public void cancelDrag() {
            events.add("cancel");
            activeButtons = 0;
        }
    }

    private static final class FakeFallbackBackend implements RealTimeDragController.FallbackDragBackend {
        boolean available = true;
        final List<String> dispatches = new ArrayList<>();

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public void dispatchDrag(float startX, float startY, float endX, float endY, long durationMs) {
            dispatches.add(startX + "," + startY + "->" + endX + "," + endY + "@" + durationMs);
        }
    }

    @Test
    public void shizukuFlowThrottlesMovesAndFlushesExactEndPosition() {
        FakeLiveBackend live = new FakeLiveBackend();
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        RealTimeDragController controller = new RealTimeDragController(
                live, fallback, 10L, 2f, 180L, 600L
        );

        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startDrag(100f, 200f, 1000L));
        assertTrue(controller.isDragging());
        assertEquals("shizuku", controller.getModeDumpValue());

        // Throttled by time (< 10 ms)
        assertTrue(controller.moveDrag(120f, 210f, 1005L));
        // Throttled by min distance (< 2 px)
        assertTrue(controller.moveDrag(100.5f, 200.5f, 1015L));
        // Passes both thresholds
        assertTrue(controller.moveDrag(150f, 250f, 1020L));
        // Pending throttled move right before endDrag
        assertTrue(controller.moveDrag(155f, 255f, 1022L));

        assertTrue(controller.endDrag(160f, 260f, 1030L));
        assertFalse(controller.isDragging());
        assertEquals("shizuku", controller.getModeDumpValue());
        assertEquals(0, live.activeButtons);
        assertTrue(fallback.dispatches.isEmpty());

        assertEquals(4, live.events.size());
        assertEquals("start:100.0,200.0", live.events.get(0));
        assertEquals("move:150.0,250.0", live.events.get(1));
        assertEquals("move:160.0,260.0", live.events.get(2));
        assertEquals("end:160.0,260.0", live.events.get(3));
    }

    @Test
    public void fallsBackToAccessibilityWhenShizukuUnavailableOrStartFails() {
        FakeLiveBackend live = new FakeLiveBackend();
        live.available = false;
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        RealTimeDragController controller = new RealTimeDragController(live, fallback);

        assertEquals(RealTimeDragController.DragMode.ACCESSIBILITY, controller.startDrag(50f, 60f, 100L));
        assertTrue(controller.moveDrag(120f, 140f, 250L));
        assertTrue(controller.endDrag(180f, 220f, 400L));

        assertEquals("a11y", controller.getModeDumpValue());
        assertTrue(live.events.isEmpty());
        assertEquals(1, fallback.dispatches.size());
        assertEquals("50.0,60.0->180.0,220.0@300", fallback.dispatches.get(0));

        // Now Shizuku reports available, but startDrag fails -> clean fallback
        live.available = true;
        live.startResult = false;
        assertEquals(RealTimeDragController.DragMode.ACCESSIBILITY, controller.startDrag(10f, 20f, 500L));
        assertTrue(controller.endDrag(40f, 50f, 550L));
        assertEquals("cancel", live.events.get(1));
        assertEquals("10.0,20.0->40.0,50.0@180", fallback.dispatches.get(1));
    }

    @Test
    public void returnsNoneWithoutCrashWhenNoBackendIsActive() {
        FakeLiveBackend live = new FakeLiveBackend();
        live.available = false;
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        fallback.available = false;
        RealTimeDragController controller = new RealTimeDragController(live, fallback);

        assertEquals(RealTimeDragController.DragMode.NONE, controller.startDrag(10f, 20f, 100L));
        assertFalse(controller.isDragging());
        assertEquals("-", controller.getModeDumpValue());
        assertFalse(controller.moveDrag(30f, 40f, 120L));
        assertFalse(controller.endDrag(30f, 40f, 140L));
        controller.cancelDrag();
    }

    @Test
    public void cleansUpPrimaryButtonWhenShizukuFailsMidDrag() {
        FakeLiveBackend live = new FakeLiveBackend();
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        RealTimeDragController controller = new RealTimeDragController(live, fallback, 0L, 0f, 180L, 600L);

        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startDrag(10f, 10f, 100L));
        live.throwOnMove = true;
        assertFalse(controller.moveDrag(30f, 40f, 120L));
        assertFalse(controller.isDragging());
        assertEquals(0, live.activeButtons);
        assertEquals("cancel", live.events.get(live.events.size() - 1));
        assertFalse(controller.endDrag(50f, 60f, 150L));
    }

    @Test
    public void rejectsInvalidCoordinatesAndProtectsAgainstStuckButton() {
        FakeLiveBackend live = new FakeLiveBackend();
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        RealTimeDragController controller = new RealTimeDragController(live, fallback);

        assertEquals(RealTimeDragController.DragMode.NONE, controller.startDrag(Float.NaN, 10f, 100L));
        assertEquals(RealTimeDragController.DragMode.NONE, controller.startDrag(10f, -1f, 100L));
        assertEquals(RealTimeDragController.DragMode.NONE, controller.startDrag(Float.POSITIVE_INFINITY, 10f, 100L));
        assertTrue(live.events.isEmpty());

        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startDrag(25f, 35f, 100L));
        assertFalse(controller.moveDrag(-5f, 40f, 120L));
        assertFalse(controller.moveDrag(30f, Float.NaN, 120L));
        assertTrue(controller.isDragging());

        // Even if endDrag receives NaN, it must release at last valid coords and not leave button stuck
        assertFalse(controller.endDrag(Float.NaN, 50f, 140L));
        assertFalse(controller.isDragging());
        assertEquals(0, live.activeButtons);
        assertEquals("end:25.0,35.0", live.events.get(live.events.size() - 1));
    }

    @Test
    public void endDragAndCancelDragAreIdempotentAndStartCancelsPreviousDrag() {
        FakeLiveBackend live = new FakeLiveBackend();
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        RealTimeDragController controller = new RealTimeDragController(live, fallback);

        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startDrag(10f, 10f, 100L));
        assertTrue(controller.endDrag(20f, 20f, 150L));
        assertFalse(controller.endDrag(20f, 20f, 160L));
        controller.cancelDrag();
        assertEquals(3, live.events.size());
        assertEquals("start:10.0,10.0", live.events.get(0));
        assertEquals("move:20.0,20.0", live.events.get(1));
        assertEquals("end:20.0,20.0", live.events.get(2));

        // Cancel twice is safe and only sends one cancel
        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startDrag(30f, 30f, 200L));
        controller.cancelDrag();
        controller.cancelDrag();
        assertFalse(controller.endDrag(40f, 40f, 220L));
        assertEquals(0, live.activeButtons);

        // Re-starting while active cancels previous drag first
        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startDrag(50f, 50f, 300L));
        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startDrag(60f, 60f, 320L));
        assertEquals(1, live.activeButtons);
        controller.cancelDrag();
        assertEquals(0, live.activeButtons);
    }

    @Test
    public void longPressWithShizukuPressesLiveMovesAndCancelsCleanly() {
        FakeLiveBackend live = new FakeLiveBackend();
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        RealTimeDragController controller = new RealTimeDragController(live, fallback, 0L, 0f, 180L, 600L);

        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startLongPress(300f, 400f, 1000L));
        assertTrue(controller.isDragging());
        assertTrue(controller.isLongPress());
        assertEquals("shizuku", controller.getModeDumpValue());
        assertEquals(1, live.activeButtons);

        assertTrue(controller.endDrag(300f, 400f, 1250L));
        assertFalse(controller.isDragging());
        assertFalse(controller.isLongPress());
        assertEquals(0, live.activeButtons);
        assertTrue(fallback.dispatches.isEmpty());
        assertEquals("start:300.0,400.0", live.events.get(0));
        assertEquals("end:300.0,400.0", live.events.get(1));

        // Long press seguido de movimiento y cancelación libera el botón primario
        assertEquals(RealTimeDragController.DragMode.SHIZUKU, controller.startLongPress(150f, 250f, 2000L));
        assertTrue(controller.moveDrag(210f, 290f, 2050L));
        assertEquals(1, live.activeButtons);
        controller.cancelDrag();
        assertFalse(controller.isDragging());
        assertFalse(controller.isLongPress());
        assertEquals(0, live.activeButtons);
        assertEquals("cancel", live.events.get(live.events.size() - 1));
    }

    @Test
    public void longPressFallbackUsesMinimumLongPressDurationWithoutCrash() {
        FakeLiveBackend live = new FakeLiveBackend();
        live.available = false;
        FakeFallbackBackend fallback = new FakeFallbackBackend();
        RealTimeDragController controller = new RealTimeDragController(live, fallback, 8L, 1f, 180L, 600L);

        assertEquals(RealTimeDragController.DragMode.ACCESSIBILITY, controller.startLongPress(400f, 800f, 1000L));
        assertTrue(controller.isDragging());
        assertTrue(controller.isLongPress());
        assertEquals("a11y", controller.getModeDumpValue());

        // Incluso soltando apenas 50 ms después de startLongPress, el trazo de respaldo dura >= 600 ms
        assertTrue(controller.endDrag(400f, 800f, 1050L));
        assertFalse(controller.isDragging());
        assertFalse(controller.isLongPress());
        assertEquals(1, fallback.dispatches.size());
        assertEquals(
                "400.0,800.0->400.0,800.0@" + RealTimeDragController.DEFAULT_LONG_PRESS_FALLBACK_DURATION_MS,
                fallback.dispatches.get(0)
        );

        // Un startDrag posterior no hereda el mínimo de 600 ms de pulsación larga
        assertEquals(RealTimeDragController.DragMode.ACCESSIBILITY, controller.startDrag(100f, 200f, 2000L));
        assertFalse(controller.isLongPress());
        assertTrue(controller.endDrag(200f, 300f, 2050L));
        assertEquals("100.0,200.0->200.0,300.0@180", fallback.dispatches.get(1));

        // Con Shizuku disponible pero bloqueado (puntero sobre el panel -> startDrag=false), cae limpio a Accesibilidad
        live.available = true;
        live.startResult = false;
        assertEquals(RealTimeDragController.DragMode.ACCESSIBILITY, controller.startLongPress(500f, 1700f, 3000L));
        assertTrue(controller.endDrag(500f, 1700f, 3100L));
        assertEquals(
                "500.0,1700.0->500.0,1700.0@" + RealTimeDragController.DEFAULT_LONG_PRESS_FALLBACK_DURATION_MS,
                fallback.dispatches.get(2)
        );

        // Sin ningún backend activo devuelve NONE sin crashear
        live.available = false;
        fallback.available = false;
        assertEquals(RealTimeDragController.DragMode.NONE, controller.startLongPress(10f, 20f, 4000L));
        assertFalse(controller.isDragging());
        assertFalse(controller.isLongPress());
    }
}
