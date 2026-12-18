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
}
