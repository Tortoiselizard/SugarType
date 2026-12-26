package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TrackpadPointerControllerTest {

    @Test
    public void constructorCentersPointerWithinScreenBounds() {
        TrackpadPointerController controller = new TrackpadPointerController(1080, 2400);

        assertTrue(controller.isInitialized());
        assertEquals(540, controller.getPointerXInt());
        assertEquals(1200, controller.getPointerYInt());
    }

    @Test
    public void defaultConstructorCentersOnFirstSetScreenBounds() {
        TrackpadPointerController controller = new TrackpadPointerController();
        assertFalse(controller.isInitialized());

        controller.setScreenBounds(1000, 2000);

        assertTrue(controller.isInitialized());
        assertEquals(500, controller.getPointerXInt());
        assertEquals(1000, controller.getPointerYInt());
    }

    @Test
    public void moveByAppliesSensitivitySmoothly() {
        TrackpadPointerController controller = new TrackpadPointerController(1000, 1000);
        controller.setSensitivity(1.5f);
        controller.setPosition(100f, 200f);

        boolean moved = controller.moveBy(10f, -20f);

        assertTrue(moved);
        assertEquals(115f, controller.getPointerX(), 0.01f);
        assertEquals(170f, controller.getPointerY(), 0.01f);
        assertEquals(115, controller.getPointerXInt());
        assertEquals(170, controller.getPointerYInt());
    }

    @Test
    public void moveByClampsToAllScreenEdges() {
        TrackpadPointerController controller = new TrackpadPointerController(1080, 2400);

        controller.moveBy(-5000f, -5000f);
        assertEquals(0, controller.getPointerXInt());
        assertEquals(0, controller.getPointerYInt());
        // Mover aún más allá del borde no cambia la posición
        assertFalse(controller.moveBy(-10f, -10f));

        controller.moveBy(10000f, 10000f);
        assertEquals(1079, controller.getPointerXInt());
        assertEquals(2399, controller.getPointerYInt());
        assertFalse(controller.moveBy(5f, 5f));
    }

    @Test
    public void moveByIgnoresNonFiniteDeltas() {
        TrackpadPointerController controller = new TrackpadPointerController(1080, 2400);
        controller.setPosition(300f, 400f);

        assertFalse(controller.moveBy(Float.NaN, 10f));
        assertFalse(controller.moveBy(10f, Float.POSITIVE_INFINITY));
        assertEquals(300, controller.getPointerXInt());
        assertEquals(400, controller.getPointerYInt());
    }

    @Test
    public void setScreenBoundsRescalesProportionallyOnRotation() {
        TrackpadPointerController controller = new TrackpadPointerController(1001, 2001);
        controller.setPosition(500f, 1000f); // exactamente al centro (0.5, 0.5)

        // Simular rotación a horizontal (2001 x 1001)
        controller.setScreenBounds(2001, 1001);

        assertEquals(1000, controller.getPointerXInt());
        assertEquals(500, controller.getPointerYInt());
    }

    @Test
    public void clampViewPositionPreventsOffscreenPanelOrSwitchButton() {
        // Coordenadas negativas se acotan a 0
        assertEquals(0, TrackpadPointerController.clampViewPosition(-120, 480, 1080));
        // Coordenadas por encima del borde derecho/inferior se acotan a screen - viewSize
        assertEquals(600, TrackpadPointerController.clampViewPosition(2000, 480, 1080));
        // Coordenadas válidas se conservan intactas
        assertEquals(240, TrackpadPointerController.clampViewPosition(240, 480, 1080));
        // Si la vista es más grande que la pantalla, se acota a 0
        assertEquals(0, TrackpadPointerController.clampViewPosition(500, 1200, 1080));
    }

    @Test
    public void moveBackFromBottomRightEdgeRespondsImmediately() {
        TrackpadPointerController controller = new TrackpadPointerController(1080, 2392);
        controller.moveBy(10000f, 10000f);
        assertEquals(1079, controller.getPointerXInt());
        assertEquals(2391, controller.getPointerYInt());

        assertTrue(controller.moveBy(-20f, -30f));
        assertTrue(controller.getPointerXInt() < 1079);
        assertTrue(controller.getPointerYInt() < 2391);
    }

    @Test
    public void resolveTrackpadSwitchTargetFallsBackToBaseWhenPointingToSelf() {
        com.example.customkeyboardsystemlevel.config.LayerConfig base =
                new com.example.customkeyboardsystemlevel.config.LayerConfig("base", "Capa Base");
        com.example.customkeyboardsystemlevel.config.LayerConfig tp =
                new com.example.customkeyboardsystemlevel.config.LayerConfig(
                        "tp_1",
                        "Trackpad",
                        null,
                        com.example.customkeyboardsystemlevel.config.LayerType.TRACKPAD,
                        null,
                        null
                );
        tp.setAction(
                com.example.customkeyboardsystemlevel.config.LayerConfig.TRACKPAD_SWITCH_BUTTON_ID,
                com.example.customkeyboardsystemlevel.config.GestureType.CLICK,
                com.example.customkeyboardsystemlevel.config.KeyAction.layerSwitch("tp_1")
        );
        com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig layout =
                new com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig(
                        "layout_1",
                        "Principal",
                        com.example.customkeyboardsystemlevel.config.Orientation.PORTRAIT,
                        null,
                        null,
                        java.util.Arrays.asList(base, tp),
                        "base"
                );

        ActiveLayerController activeController = new ActiveLayerController();
        activeController.loadLayout(layout);
        assertTrue(activeController.switchToLayer("tp_1"));
        assertEquals("base", activeController.resolveTrackpadSwitchTargetLayerId());
    }

    @Test
    public void mapPanelToScreenMapsCornersAndCenter() {
        float panelW = 520f;
        float panelH = 340f;
        int screenW = 1080;
        int screenH = 2400;

        float[] topLeft = TrackpadPointerController.mapPanelToScreen(0f, 0f, panelW, panelH, screenW, screenH);
        assertEquals(0f, topLeft[0], 0.01f);
        assertEquals(0f, topLeft[1], 0.01f);

        float[] topRight = TrackpadPointerController.mapPanelToScreen(panelW, 0f, panelW, panelH, screenW, screenH);
        assertEquals(1079f, topRight[0], 0.01f);
        assertEquals(0f, topRight[1], 0.01f);

        float[] bottomLeft = TrackpadPointerController.mapPanelToScreen(0f, panelH, panelW, panelH, screenW, screenH);
        assertEquals(0f, bottomLeft[0], 0.01f);
        assertEquals(2399f, bottomLeft[1], 0.01f);

        float[] bottomRight = TrackpadPointerController.mapPanelToScreen(panelW, panelH, panelW, panelH, screenW, screenH);
        assertEquals(1079f, bottomRight[0], 0.01f);
        assertEquals(2399f, bottomRight[1], 0.01f);

        float[] center = TrackpadPointerController.mapPanelToScreen(panelW / 2f, panelH / 2f, panelW, panelH, screenW, screenH);
        assertEquals(1079f / 2f, center[0], 0.01f);
        assertEquals(2399f / 2f, center[1], 0.01f);
    }

    @Test
    public void mapPanelToScreenWorksWithAnyPanelSizeAndOrientation() {
        // Panel pequeño al 25% y 75%
        float[] small = TrackpadPointerController.mapPanelToScreen(50f, 75f, 200f, 100f, 1001, 2001);
        assertEquals(250f, small[0], 0.01f);
        assertEquals(1500f, small[1], 0.01f);

        // Panel grande en pantalla horizontal al 50% y 20%
        float[] landscape = TrackpadPointerController.mapPanelToScreen(450f, 120f, 900f, 600f, 2401, 1081);
        assertEquals(1200f, landscape[0], 0.01f);
        assertEquals(216f, landscape[1], 0.01f);
    }

    @Test
    public void mapPanelToScreenClampsOutOfBoundsAndInvalidValues() {
        int screenW = 1080;
        int screenH = 2400;

        float[] negative = TrackpadPointerController.mapPanelToScreen(-120f, -80f, 500f, 300f, screenW, screenH);
        assertEquals(0f, negative[0], 0.01f);
        assertEquals(0f, negative[1], 0.01f);

        float[] overflow = TrackpadPointerController.mapPanelToScreen(900f, 700f, 500f, 300f, screenW, screenH);
        assertEquals(1079f, overflow[0], 0.01f);
        assertEquals(2399f, overflow[1], 0.01f);

        float[] nonFinite = TrackpadPointerController.mapPanelToScreen(Float.NaN, Float.POSITIVE_INFINITY, 500f, 300f, screenW, screenH);
        assertTrue(nonFinite[0] >= 0f && nonFinite[0] <= 1079f);
        assertTrue(nonFinite[1] >= 0f && nonFinite[1] <= 2399f);

        float[] invalidPanel = TrackpadPointerController.mapPanelToScreen(50f, 50f, 0f, -10f, screenW, screenH);
        assertTrue(invalidPanel[0] >= 0f && invalidPanel[0] <= 1079f);
        assertTrue(invalidPanel[1] >= 0f && invalidPanel[1] <= 2399f);
    }

    @Test
    public void computeEdgeStripBoundsSurroundsCenteredPanel() {
        int[] bounds = TrackpadPointerController.computeEdgeStripBounds(
                200, 1000, 500, 300, 60, 1080, 2400
        );
        assertEquals(140, bounds[0]);
        assertEquals(940, bounds[1]);
        assertEquals(620, bounds[2]);
        assertEquals(420, bounds[3]);
    }

    @Test
    public void computeEdgeStripBoundsClampsToScreenEdgesWithoutNegatives() {
        // Pegado al borde superior izquierdo (0, 0)
        int[] topLeft = TrackpadPointerController.computeEdgeStripBounds(
                0, 0, 500, 300, 80, 1080, 2400
        );
        assertEquals(0, topLeft[0]);
        assertEquals(0, topLeft[1]);
        assertEquals(580, topLeft[2]);
        assertEquals(380, topLeft[3]);

        // Pegado al borde inferior derecho
        int[] bottomRight = TrackpadPointerController.computeEdgeStripBounds(
                580, 2100, 500, 300, 80, 1080, 2400
        );
        assertEquals(500, bottomRight[0]);
        assertEquals(2020, bottomRight[1]);
        assertEquals(580, bottomRight[2]);
        assertEquals(380, bottomRight[3]);

        // Franja más grande que toda la pantalla
        int[] oversized = TrackpadPointerController.computeEdgeStripBounds(
                100, 100, 900, 2200, 500, 1080, 2400
        );
        assertEquals(0, oversized[0]);
        assertEquals(0, oversized[1]);
        assertEquals(1080, oversized[2]);
        assertEquals(2400, oversized[3]);

        // Valores negativos o cero no producen dimensiones negativas
        int[] safeNegative = TrackpadPointerController.computeEdgeStripBounds(
                -50, -50, 200, 200, -20, 1080, 2400
        );
        assertTrue(safeNegative[0] >= 0);
        assertTrue(safeNegative[1] >= 0);
        assertTrue(safeNegative[2] >= 0);
        assertTrue(safeNegative[3] >= 0);
    }

    @Test
    public void classifyEdgeStripSideDetectsAllSidesCornersAndInterior() {
        // Panel en [200, 1000]..[700, 1400]
        assertEquals(
                TrackpadGestureController.EdgeSide.LEFT,
                TrackpadPointerController.classifyEdgeStripSide(160f, 1200f, 200f, 1000f, 700f, 1400f)
        );
        assertEquals(
                TrackpadGestureController.EdgeSide.RIGHT,
                TrackpadPointerController.classifyEdgeStripSide(740f, 1200f, 200f, 1000f, 700f, 1400f)
        );
        assertEquals(
                TrackpadGestureController.EdgeSide.TOP,
                TrackpadPointerController.classifyEdgeStripSide(450f, 960f, 200f, 1000f, 700f, 1400f)
        );
        assertEquals(
                TrackpadGestureController.EdgeSide.BOTTOM,
                TrackpadPointerController.classifyEdgeStripSide(450f, 1450f, 200f, 1000f, 700f, 1400f)
        );
        // Interior del panel -> NONE
        assertEquals(
                TrackpadGestureController.EdgeSide.NONE,
                TrackpadPointerController.classifyEdgeStripSide(450f, 1200f, 200f, 1000f, 700f, 1400f)
        );
        // Esquina inferior izquierda más desplazada a la izquierda -> LEFT
        assertEquals(
                TrackpadGestureController.EdgeSide.LEFT,
                TrackpadPointerController.classifyEdgeStripSide(140f, 1420f, 200f, 1000f, 700f, 1400f)
        );
        // Esquina inferior izquierda más desplazada hacia abajo -> BOTTOM
        assertEquals(
                TrackpadGestureController.EdgeSide.BOTTOM,
                TrackpadPointerController.classifyEdgeStripSide(185f, 1460f, 200f, 1000f, 700f, 1400f)
        );
        // Valores inválidos -> NONE
        assertEquals(
                TrackpadGestureController.EdgeSide.NONE,
                TrackpadPointerController.classifyEdgeStripSide(Float.NaN, 1200f, 200f, 1000f, 700f, 1400f)
        );
    }

    @Test
    public void computeEdgeBackPeekCoordinatesStartsAtPhysicalBorderAndClampsY() {
        float[] left = TrackpadPointerController.computeEdgeBackPeekCoordinates(
                true, 1600f, 1080, 2392, 2.75f
        );
        assertEquals(0f, left[0], 0.01f);
        assertEquals(220f, left[1], 0.01f);
        assertEquals(1600f, left[2], 0.01f);

        float[] right = TrackpadPointerController.computeEdgeBackPeekCoordinates(
                false, 1600f, 1080, 2392, 2.75f
        );
        assertEquals(1079f, right[0], 0.01f);
        assertEquals(859f, right[1], 0.01f);
        assertEquals(1600f, right[2], 0.01f);

        // Y muy arriba o muy abajo se acota a [22%, 82%]
        float[] clampedTop = TrackpadPointerController.computeEdgeBackPeekCoordinates(
                true, 50f, 1080, 2392, 2.75f
        );
        assertTrue(clampedTop[2] >= 2391f * 0.22f - 0.1f);

        float[] clampedBottom = TrackpadPointerController.computeEdgeBackPeekCoordinates(
                false, 2350f, 1080, 2392, 2.75f
        );
        assertTrue(clampedBottom[2] <= 2391f * 0.82f + 0.1f);
    }

    @Test
    public void computeEdgeBottomGestureCoordinatesComputesHomeAndRecents() {
        float[] home = TrackpadPointerController.computeEdgeBottomGestureCoordinates(
                false, 1080, 2392
        );
        assertEquals(1079f * 0.5f, home[0], 0.01f);
        assertEquals(2391f, home[1], 0.01f);
        assertEquals(2391f * 0.40f, home[2], 0.01f);

        float[] recents = TrackpadPointerController.computeEdgeBottomGestureCoordinates(
                true, 1080, 2392
        );
        assertEquals(1079f * 0.5f, recents[0], 0.01f);
        assertEquals(2391f, recents[1], 0.01f);
        assertEquals(2391f * 0.58f, recents[2], 0.01f);
    }

    @Test
    public void shouldUseGestureNavigationRequiresMode2AndApi24() {
        assertTrue(TrackpadPointerController.shouldUseGestureNavigation(2, 24));
        assertTrue(TrackpadPointerController.shouldUseGestureNavigation(2, 33));
        assertFalse(TrackpadPointerController.shouldUseGestureNavigation(2, 23));
        assertFalse(TrackpadPointerController.shouldUseGestureNavigation(0, 33));
        assertFalse(TrackpadPointerController.shouldUseGestureNavigation(1, 33));
        assertFalse(TrackpadPointerController.shouldUseGestureNavigation(-1, 33));
    }

    @Test
    public void computeEdgeBottomLiveYMapsProgressFromBottomEdgeToHomeAndRecents() {
        int h = 2392;
        float maxY = h - 1f;
        assertEquals(maxY, TrackpadPointerController.computeEdgeBottomLiveY(0f, h), 0.01f);
        assertEquals(maxY, TrackpadPointerController.computeEdgeBottomLiveY(-0.5f, h), 0.01f);
        assertEquals(maxY, TrackpadPointerController.computeEdgeBottomLiveY(Float.NaN, h), 0.01f);
        assertEquals(maxY * 0.70f, TrackpadPointerController.computeEdgeBottomLiveY(0.5f, h), 0.01f);
        assertEquals(
                maxY * TrackpadPointerController.EDGE_BOTTOM_RECENTS_RATIO,
                TrackpadPointerController.computeEdgeBottomLiveY(
                        TrackpadPointerController.EDGE_BOTTOM_LIVE_RECENTS_PROGRESS,
                        h
                ),
                0.01f
        );
        assertEquals(
                maxY * TrackpadPointerController.EDGE_BOTTOM_HOME_RATIO,
                TrackpadPointerController.computeEdgeBottomLiveY(1f, h),
                0.01f
        );
        assertEquals(
                maxY * TrackpadPointerController.EDGE_BOTTOM_HOME_RATIO,
                TrackpadPointerController.computeEdgeBottomLiveY(1.8f, h),
                0.01f
        );
        assertEquals(0f, TrackpadPointerController.computeEdgeBottomLiveY(0.5f, 1), 0.01f);
        assertEquals(0f, TrackpadPointerController.computeEdgeBottomLiveY(0.5f, 0), 0.01f);
    }

    @Test
    public void computeEdgeBottomCancelOvershootYReturnsBottomMargin() {
        assertEquals(2386f, TrackpadPointerController.computeEdgeBottomCancelOvershootY(2392), 0.01f);
        assertEquals(0f, TrackpadPointerController.computeEdgeBottomCancelOvershootY(1), 0.01f);
        assertEquals(0f, TrackpadPointerController.computeEdgeBottomCancelOvershootY(0), 0.01f);
    }

    @Test
    public void shouldUseLiveBottomEdgeGestureRequiresMode2Api23ShizukuPhysicalDeviceAndActiveReader() {
        assertTrue(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 23, true, 6, true));
        assertTrue(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 33, true, 1, true));
        // Dispositivo sintético (DeviceId <= 0) o lector evdev inactivo deben caer al respaldo SUG-115
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 33, true, -1, true));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 33, true, 0, true));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 33, true, 6, false));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 33, true, -1, false));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 22, true, 6, true));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(2, 33, false, 6, true));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(0, 33, true, 6, true));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(1, 33, true, 6, true));
        assertFalse(TrackpadPointerController.shouldUseLiveBottomEdgeGesture(-1, 33, true, 6, true));
    }

    @Test
    public void computeEdgeBackLiveXMapsProgressForLeftAndRightBorders() {
        int w = 1080;
        float maxX = w - 1f;
        float density = 3.0f; // 80 * 3 = 240 px (< 0.28 * 1079 = 302.12 px)
        assertEquals(0f, TrackpadPointerController.computeEdgeBackLiveX(true, 0f, w, density), 0.01f);
        assertEquals(0f, TrackpadPointerController.computeEdgeBackLiveX(true, -0.5f, w, density), 0.01f);
        assertEquals(120f, TrackpadPointerController.computeEdgeBackLiveX(true, 0.5f, w, density), 0.01f);
        assertEquals(240f, TrackpadPointerController.computeEdgeBackLiveX(true, 1.0f, w, density), 0.01f);
        assertEquals(240f, TrackpadPointerController.computeEdgeBackLiveX(true, 1.5f, w, density), 0.01f);

        assertEquals(maxX, TrackpadPointerController.computeEdgeBackLiveX(false, 0f, w, density), 0.01f);
        assertEquals(maxX - 120f, TrackpadPointerController.computeEdgeBackLiveX(false, 0.5f, w, density), 0.01f);
        assertEquals(maxX - 240f, TrackpadPointerController.computeEdgeBackLiveX(false, 1.0f, w, density), 0.01f);
        assertEquals(0f, TrackpadPointerController.computeEdgeBackLiveX(true, 0.5f, 1, density), 0.01f);
    }

    @Test
    public void computeEdgeBackCancelXReturnsPhysicalEdgeCoordinate() {
        assertEquals(0f, TrackpadPointerController.computeEdgeBackCancelX(true, 1080), 0.01f);
        assertEquals(1079f, TrackpadPointerController.computeEdgeBackCancelX(false, 1080), 0.01f);
        assertEquals(0f, TrackpadPointerController.computeEdgeBackCancelX(false, 1), 0.01f);
    }

    @Test
    public void shouldUseLiveEdgeBackGestureRequiresMode2Api23ShizukuPhysicalDeviceAndActiveReader() {
        assertTrue(TrackpadPointerController.shouldUseLiveEdgeBackGesture(2, 23, true, 6, true));
        assertTrue(TrackpadPointerController.shouldUseLiveEdgeBackGesture(2, 33, true, 1, true));
        assertFalse(TrackpadPointerController.shouldUseLiveEdgeBackGesture(2, 33, true, -1, true));
        assertFalse(TrackpadPointerController.shouldUseLiveEdgeBackGesture(2, 33, true, 0, true));
        assertFalse(TrackpadPointerController.shouldUseLiveEdgeBackGesture(2, 33, true, 6, false));
        assertFalse(TrackpadPointerController.shouldUseLiveEdgeBackGesture(2, 22, true, 6, true));
        assertFalse(TrackpadPointerController.shouldUseLiveEdgeBackGesture(2, 33, false, 6, true));
        assertFalse(TrackpadPointerController.shouldUseLiveEdgeBackGesture(1, 33, true, 6, true));
    }
}
