package com.example.customkeyboardsystemlevel;

import android.accessibilityservice.AccessibilityService;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class PointerActionControllerTest {

    private static final class FakeBackend implements PointerActionController.ActionBackend {
        boolean active = true;
        int apiLevel = 33;
        int width = 1080;
        int height = 2392;
        boolean nextResult = true;

        int clickCalls = 0;
        int dragCalls = 0;
        int startDragCalls = 0;
        int continueDragCalls = 0;
        int cancelDragCalls = 0;
        int globalCalls = 0;

        float lastX;
        float lastY;
        float lastFromX;
        float lastFromY;
        float lastToX;
        float lastToY;
        long lastDurationMs;
        boolean lastWillContinue;
        int lastGlobalCode = -1;

        @Override
        public boolean isActive() {
            return active;
        }

        @Override
        public int getApiLevel() {
            return apiLevel;
        }

        @Override
        public int getScreenWidth() {
            return width;
        }

        @Override
        public int getScreenHeight() {
            return height;
        }

        @Override
        public boolean dispatchClick(float x, float y, long durationMs) {
            clickCalls++;
            lastX = x;
            lastY = y;
            lastDurationMs = durationMs;
            return nextResult;
        }

        @Override
        public boolean dispatchDrag(
                float startX,
                float startY,
                float endX,
                float endY,
                long durationMs
        ) {
            dragCalls++;
            lastFromX = startX;
            lastFromY = startY;
            lastToX = endX;
            lastToY = endY;
            lastDurationMs = durationMs;
            return nextResult;
        }

        @Override
        public boolean dispatchStartContinuousDrag(float x, float y, long segmentDurationMs) {
            startDragCalls++;
            lastX = x;
            lastY = y;
            lastDurationMs = segmentDurationMs;
            return nextResult;
        }

        @Override
        public boolean dispatchContinueContinuousDrag(
                float fromX,
                float fromY,
                float toX,
                float toY,
                long segmentDurationMs,
                boolean willContinue
        ) {
            continueDragCalls++;
            lastFromX = fromX;
            lastFromY = fromY;
            lastToX = toX;
            lastToY = toY;
            lastDurationMs = segmentDurationMs;
            lastWillContinue = willContinue;
            return nextResult;
        }

        @Override
        public void dispatchCancelContinuousDrag() {
            cancelDragCalls++;
        }

        @Override
        public boolean dispatchGlobalAction(int globalActionCode) {
            globalCalls++;
            lastGlobalCode = globalActionCode;
            return nextResult;
        }
    }

    @Test
    public void rejectsInvalidCoordinatesAndNeverDispatches() {
        FakeBackend backend = new FakeBackend();
        PointerActionController controller = new PointerActionController(backend);

        assertFalse(controller.performClick(-1f, 100f));
        assertFalse(controller.performClick(100f, -0.1f));
        assertFalse(controller.performClick(Float.NaN, 100f));
        assertFalse(controller.performClick(100f, Float.POSITIVE_INFINITY));
        assertFalse(controller.performClick(1080f, 100f));
        assertFalse(controller.performClick(100f, 2392f));

        assertFalse(controller.performDrag(-10f, 100f, 500f, 500f));
        assertFalse(controller.performDrag(100f, 100f, 500f, Float.NEGATIVE_INFINITY));
        assertFalse(controller.performDrag(100f, 100f, 2000f, 500f));

        assertEquals(0, backend.clickCalls);
        assertEquals(0, backend.dragCalls);
    }

    @Test
    public void acceptsValidBoundaryCoordinatesAndClampsSafely() {
        FakeBackend backend = new FakeBackend();
        PointerActionController controller = new PointerActionController(backend);

        assertTrue(controller.performClick(0f, 0f));
        assertEquals(0f, backend.lastX, 0.001f);
        assertEquals(0f, backend.lastY, 0.001f);
        assertEquals(PointerActionController.DEFAULT_CLICK_DURATION_MS, backend.lastDurationMs);

        assertTrue(controller.performClick(1079f, 2391f));
        assertEquals(1079f, backend.lastX, 0.001f);
        assertEquals(2391f, backend.lastY, 0.001f);

        assertEquals(0f, PointerActionController.clampCoordinate(-50f, 1080), 0.001f);
        assertEquals(0f, PointerActionController.clampCoordinate(Float.NaN, 1080), 0.001f);
        assertEquals(1079f, PointerActionController.clampCoordinate(5000f, 1080), 0.001f);
        assertEquals(500f, PointerActionController.clampCoordinate(500f, 0), 0.001f);
    }

    @Test
    public void resolvesDurationsWithinSafeBounds() {
        assertEquals(
                PointerActionController.DEFAULT_CLICK_DURATION_MS,
                PointerActionController.resolveClickDurationMs(0L)
        );
        assertEquals(
                PointerActionController.DEFAULT_CLICK_DURATION_MS,
                PointerActionController.resolveClickDurationMs(-20L)
        );
        assertEquals(
                PointerActionController.MIN_CLICK_DURATION_MS,
                PointerActionController.resolveClickDurationMs(2L)
        );
        assertEquals(
                PointerActionController.MAX_CLICK_DURATION_MS,
                PointerActionController.resolveClickDurationMs(9000L)
        );

        assertEquals(
                PointerActionController.DEFAULT_DRAG_DURATION_MS,
                PointerActionController.resolveDragDurationMs(0L)
        );
        assertEquals(
                PointerActionController.MIN_DRAG_DURATION_MS,
                PointerActionController.resolveDragDurationMs(5L)
        );
        assertEquals(
                PointerActionController.MAX_DRAG_DURATION_MS,
                PointerActionController.resolveDragDurationMs(120000L)
        );

        assertEquals(
                PointerActionController.DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS,
                PointerActionController.resolveSegmentDurationMs(0L)
        );
        assertEquals(
                PointerActionController.MAX_GESTURE_DURATION_MS,
                PointerActionController.resolveSegmentDurationMs(999999L)
        );
    }

    @Test
    public void mapsAllThreeGlobalActionsCorrectly() {
        assertEquals(
                AccessibilityService.GLOBAL_ACTION_BACK,
                PointerActionController.toAndroidGlobalAction(PointerActionController.GlobalAction.BACK)
        );
        assertEquals(
                AccessibilityService.GLOBAL_ACTION_HOME,
                PointerActionController.toAndroidGlobalAction(PointerActionController.GlobalAction.HOME)
        );
        assertEquals(
                AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS,
                PointerActionController.toAndroidGlobalAction(
                        PointerActionController.GlobalAction.NOTIFICATIONS)
        );
        assertEquals(-1, PointerActionController.toAndroidGlobalAction(null));

        assertEquals(
                PointerActionController.GlobalAction.BACK,
                PointerActionController.parseGlobalAction(" BACK ")
        );
        assertEquals(
                PointerActionController.GlobalAction.HOME,
                PointerActionController.parseGlobalAction("home")
        );
        assertEquals(
                PointerActionController.GlobalAction.NOTIFICATIONS,
                PointerActionController.parseGlobalAction("Notifications")
        );
        assertNull(PointerActionController.parseGlobalAction("unknown"));
        assertNull(PointerActionController.parseGlobalAction(null));

        FakeBackend backend = new FakeBackend();
        PointerActionController controller = new PointerActionController(backend);

        assertTrue(controller.performGlobalAction(PointerActionController.GlobalAction.BACK));
        assertEquals(AccessibilityService.GLOBAL_ACTION_BACK, backend.lastGlobalCode);

        assertTrue(controller.performGlobalAction(PointerActionController.GlobalAction.HOME));
        assertEquals(AccessibilityService.GLOBAL_ACTION_HOME, backend.lastGlobalCode);

        assertTrue(controller.performGlobalAction(PointerActionController.GlobalAction.NOTIFICATIONS));
        assertEquals(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS, backend.lastGlobalCode);
        assertEquals(3, backend.globalCalls);
    }

    @Test
    public void failsSafelyWhenServiceIsInactiveOrBackendNull() {
        FakeBackend inactiveBackend = new FakeBackend();
        inactiveBackend.active = false;
        PointerActionController controller = new PointerActionController(inactiveBackend);

        assertFalse(controller.isServiceActive());
        assertFalse(controller.performClick(200f, 300f));
        assertFalse(controller.performDrag(200f, 300f, 400f, 500f));
        assertFalse(controller.startContinuousDrag(200f, 300f));
        assertFalse(controller.continueContinuousDrag(250f, 350f));
        assertFalse(controller.finishContinuousDrag(300f, 400f));
        assertFalse(controller.performGlobalAction(PointerActionController.GlobalAction.BACK));
        assertFalse(controller.performGlobalAction(PointerActionController.GlobalAction.HOME));
        assertFalse(controller.performGlobalAction(PointerActionController.GlobalAction.NOTIFICATIONS));
        assertEquals(0, inactiveBackend.clickCalls);
        assertEquals(0, inactiveBackend.dragCalls);
        assertEquals(0, inactiveBackend.globalCalls);

        PointerActionController nullController = new PointerActionController(null);
        assertFalse(nullController.isServiceActive());
        assertFalse(nullController.performClick(200f, 300f));
        assertFalse(nullController.performGlobalAction(PointerActionController.GlobalAction.BACK));
        nullController.cancelContinuousDrag();
    }

    @Test
    public void staticServiceFacadeFailsSafelyWhenServiceNotConnected() {
        assertFalse(PointerAccessibilityService.isServiceActive());
        assertFalse(PointerAccessibilityService.click(200f, 300f));
        assertFalse(PointerAccessibilityService.drag(200f, 300f, 400f, 500f));
        assertFalse(PointerAccessibilityService.startDrag(200f, 300f));
        assertFalse(PointerAccessibilityService.continueDrag(250f, 350f));
        assertFalse(PointerAccessibilityService.finishDrag(300f, 400f));
        PointerAccessibilityService.cancelDrag();
        assertFalse(PointerAccessibilityService.performBack());
        assertFalse(PointerAccessibilityService.performHome());
        assertFalse(PointerAccessibilityService.performNotifications());
    }

    @Test
    public void guardsApiLevelsForGesturesAndContinuousDrag() {
        FakeBackend api23 = new FakeBackend();
        api23.apiLevel = 23;
        PointerActionController controller23 = new PointerActionController(api23);
        assertFalse(controller23.performClick(100f, 100f));
        assertFalse(controller23.performDrag(100f, 100f, 200f, 200f));
        assertFalse(controller23.startContinuousDrag(100f, 100f));
        assertTrue(controller23.performGlobalAction(PointerActionController.GlobalAction.BACK));

        FakeBackend api25 = new FakeBackend();
        api25.apiLevel = 25;
        PointerActionController controller25 = new PointerActionController(api25);
        assertTrue(controller25.performClick(100f, 100f));
        assertTrue(controller25.performDrag(100f, 100f, 200f, 200f));
        assertFalse(controller25.startContinuousDrag(100f, 100f));
    }

    @Test
    public void managesContinuousDragLifecycleCleanly() {
        FakeBackend backend = new FakeBackend();
        PointerActionController controller = new PointerActionController(backend);

        assertFalse(controller.continueContinuousDrag(150f, 150f));
        assertFalse(controller.finishContinuousDrag(200f, 200f));

        assertTrue(controller.startContinuousDrag(100f, 100f));
        assertTrue(controller.isDragActive());
        assertEquals(1, backend.startDragCalls);

        assertTrue(controller.continueContinuousDrag(150f, 200f));
        assertTrue(controller.isDragActive());
        assertEquals(100f, backend.lastFromX, 0.001f);
        assertEquals(100f, backend.lastFromY, 0.001f);
        assertEquals(150f, backend.lastToX, 0.001f);
        assertEquals(200f, backend.lastToY, 0.001f);
        assertTrue(backend.lastWillContinue);

        assertTrue(controller.finishContinuousDrag(250f, 300f));
        assertFalse(controller.isDragActive());
        assertEquals(150f, backend.lastFromX, 0.001f);
        assertEquals(200f, backend.lastFromY, 0.001f);
        assertEquals(250f, backend.lastToX, 0.001f);
        assertEquals(300f, backend.lastToY, 0.001f);
        assertFalse(backend.lastWillContinue);

        assertTrue(controller.startContinuousDrag(50f, 50f));
        controller.cancelContinuousDrag();
        assertFalse(controller.isDragActive());
        assertEquals(1, backend.cancelDragCalls);
    }

    @Test
    public void mapsAndDispatchesRecentsGlobalAction() {
        assertEquals(
                AccessibilityService.GLOBAL_ACTION_RECENTS,
                PointerActionController.toAndroidGlobalAction(PointerActionController.GlobalAction.RECENTS)
        );
        assertEquals(
                PointerActionController.GlobalAction.RECENTS,
                PointerActionController.parseGlobalAction(" Recents ")
        );

        FakeBackend backend = new FakeBackend();
        PointerActionController controller = new PointerActionController(backend);
        assertTrue(controller.performGlobalAction(PointerActionController.GlobalAction.RECENTS));
        assertEquals(AccessibilityService.GLOBAL_ACTION_RECENTS, backend.lastGlobalCode);

        assertFalse(PointerAccessibilityService.performRecents());
    }

    @Test
    public void performClickDispatchesAtExactPointerCoordinatesWithDefaultDuration() {
        FakeBackend backend = new FakeBackend();
        PointerActionController controller = new PointerActionController(backend);

        assertTrue(controller.performClick(911f, 207f));
        assertEquals(1, backend.clickCalls);
        assertEquals(911f, backend.lastX, 0.001f);
        assertEquals(207f, backend.lastY, 0.001f);
        assertEquals(PointerActionController.DEFAULT_CLICK_DURATION_MS, backend.lastDurationMs);
    }
}
