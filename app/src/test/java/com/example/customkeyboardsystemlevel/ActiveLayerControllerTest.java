package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.Orientation;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ActiveLayerControllerTest {

    private KeyboardLayoutConfig layout;
    private ActiveLayerController controller;

    @Before
    public void setUp() {
        LayerConfig base = new LayerConfig("layer_base", "Base");
        base.setAction("1", GestureType.CLICK, KeyAction.text("a"));
        base.setAction("1", GestureType.HOLD, KeyAction.text("A"));
        base.setAction("1", GestureType.LEFT, KeyAction.text("z"));
        base.setAction("1", GestureType.RIGHT, KeyAction.text("b"));
        base.setAction("1", GestureType.UP, KeyAction.text("u"));
        base.setAction("1", GestureType.DOWN, KeyAction.text("d"));
        base.setAction("1", GestureType.UP_LEFT, KeyAction.text("ul"));
        base.setAction("1", GestureType.UP_RIGHT, KeyAction.text("ur"));
        base.setAction("1", GestureType.DOWN_LEFT, KeyAction.text("dl"));
        base.setAction("1", GestureType.DOWN_RIGHT, KeyAction.text("dr"));
        base.setAction("3", GestureType.CLICK, KeyAction.layerSwitch("layer_symbols"));

        LayerConfig symbols = new LayerConfig("layer_symbols", "Símbolos");
        symbols.setAction("1", GestureType.CLICK, KeyAction.text("@"));
        symbols.setAction("1", GestureType.HOLD, KeyAction.key("KEYCODE_ESCAPE"));
        symbols.setAction("1", GestureType.LEFT, KeyAction.text("/"));
        symbols.setAction("1", GestureType.RIGHT, KeyAction.text("\\"));
        symbols.setAction("1", GestureType.UP, KeyAction.text("^"));
        symbols.setAction("1", GestureType.DOWN, KeyAction.text("_"));
        symbols.setAction("1", GestureType.UP_LEFT, KeyAction.text("["));
        symbols.setAction("1", GestureType.UP_RIGHT, KeyAction.text("]"));
        symbols.setAction("1", GestureType.DOWN_LEFT, KeyAction.text("{"));
        symbols.setAction("1", GestureType.DOWN_RIGHT, KeyAction.text("}"));
        symbols.setAction("3", GestureType.CLICK, KeyAction.layerSwitch("layer_base"));

        layout = new KeyboardLayoutConfig(
                "layout_portrait",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Arrays.asList(
                        new ButtonConfig("1", 0, 100),
                        new ButtonConfig("2", 0, 250),
                        new ButtonConfig("3", 0, 400)
                ),
                Arrays.asList(base, symbols),
                "layer_base"
        );

        controller = new ActiveLayerController();
        controller.loadLayout(layout);
    }

    @Test
    public void startsOnBaseLayerAfterLoadingLayout() {
        assertEquals("layer_base", controller.getActiveLayerId());
        assertEquals("Base", controller.getActiveLayer().getName());
        assertEquals(KeyAction.text("a"), controller.resolveAction("1", GestureType.CLICK));
        assertEquals(KeyAction.layerSwitch("layer_symbols"), controller.resolveAction("3", GestureType.CLICK));
    }

    @Test
    public void switchesToExistingLayerAndBackToBase() {
        assertTrue(controller.switchToLayer("layer_symbols"));
        assertEquals("layer_symbols", controller.getActiveLayerId());
        assertEquals("Símbolos", controller.getActiveLayer().getName());
        assertEquals(KeyAction.text("@"), controller.resolveAction("1", GestureType.CLICK));
        assertEquals(KeyAction.layerSwitch("layer_base"), controller.resolveAction("3", GestureType.CLICK));

        assertTrue(controller.switchToLayer("layer_base"));
        assertEquals("layer_base", controller.getActiveLayerId());
        assertEquals(KeyAction.text("a"), controller.resolveAction("1", GestureType.CLICK));
    }

    @Test
    public void resolvesAllTenGesturesOnActiveLayer() {
        // En Capa Base
        assertEquals(KeyAction.text("a"), controller.resolveAction("1", GestureType.CLICK));
        assertEquals(KeyAction.text("A"), controller.resolveAction("1", GestureType.HOLD));
        assertEquals(KeyAction.text("z"), controller.resolveAction("1", GestureType.LEFT));
        assertEquals(KeyAction.text("b"), controller.resolveAction("1", GestureType.RIGHT));
        assertEquals(KeyAction.text("u"), controller.resolveAction("1", GestureType.UP));
        assertEquals(KeyAction.text("d"), controller.resolveAction("1", GestureType.DOWN));
        assertEquals(KeyAction.text("ul"), controller.resolveAction("1", GestureType.UP_LEFT));
        assertEquals(KeyAction.text("ur"), controller.resolveAction("1", GestureType.UP_RIGHT));
        assertEquals(KeyAction.text("dl"), controller.resolveAction("1", GestureType.DOWN_LEFT));
        assertEquals(KeyAction.text("dr"), controller.resolveAction("1", GestureType.DOWN_RIGHT));

        // Al cambiar a Símbolos, los 10 gestos cambian a los de la nueva capa
        assertTrue(controller.switchToLayer("layer_symbols"));
        assertEquals(KeyAction.text("@"), controller.resolveAction("1", GestureType.CLICK));
        assertEquals(KeyAction.key("KEYCODE_ESCAPE"), controller.resolveAction("1", GestureType.HOLD));
        assertEquals(KeyAction.text("/"), controller.resolveAction("1", GestureType.LEFT));
        assertEquals(KeyAction.text("\\"), controller.resolveAction("1", GestureType.RIGHT));
        assertEquals(KeyAction.text("^"), controller.resolveAction("1", GestureType.UP));
        assertEquals(KeyAction.text("_"), controller.resolveAction("1", GestureType.DOWN));
        assertEquals(KeyAction.text("["), controller.resolveAction("1", GestureType.UP_LEFT));
        assertEquals(KeyAction.text("]"), controller.resolveAction("1", GestureType.UP_RIGHT));
        assertEquals(KeyAction.text("{"), controller.resolveAction("1", GestureType.DOWN_LEFT));
        assertEquals(KeyAction.text("}"), controller.resolveAction("1", GestureType.DOWN_RIGHT));
    }

    @Test
    public void ignoresDeletedOrInvalidTargetLayerWithoutCrashing() {
        assertTrue(controller.switchToLayer("layer_symbols"));
        assertEquals("layer_symbols", controller.getActiveLayerId());

        assertFalse(controller.switchToLayer("layer_deleted"));
        assertFalse(controller.switchToLayer(null));
        assertFalse(controller.switchToLayer(""));
        assertFalse(controller.switchToLayer("   "));

        // Mantiene la capa que estaba activa sin crashear
        assertEquals("layer_symbols", controller.getActiveLayerId());
        assertEquals(KeyAction.text("@"), controller.resolveAction("1", GestureType.CLICK));
    }

    @Test
    public void resetToBaseReturnsToBaseLayerOnHideAndReopen() {
        assertTrue(controller.switchToLayer("layer_symbols"));
        assertEquals("layer_symbols", controller.getActiveLayerId());

        // Simula ocultar/reabrir teclado (Opción A)
        String resetId = controller.resetToBase();
        assertEquals("layer_base", resetId);
        assertEquals("layer_base", controller.getActiveLayerId());
        assertEquals(KeyAction.text("a"), controller.resolveAction("1", GestureType.CLICK));
    }

    @Test
    public void fallsBackToBaseWhenReloadedLayoutRemovedActiveLayer() {
        assertTrue(controller.switchToLayer("layer_symbols"));
        assertEquals("layer_symbols", controller.getActiveLayerId());

        KeyboardLayoutConfig layoutWithoutSymbols = layout.copy();
        assertTrue(layoutWithoutSymbols.removeLayer("layer_symbols"));

        controller.loadLayout(layoutWithoutSymbols);
        assertEquals("layer_base", controller.getActiveLayerId());
        assertEquals(KeyAction.text("a"), controller.resolveAction("1", GestureType.CLICK));
    }

    @Test
    public void handlesClearedOrNullLayoutSafely() {
        controller.clear();
        assertEquals("", controller.getActiveLayerId());
        assertNull(controller.getActiveLayer());
        assertFalse(controller.switchToLayer("layer_base"));
        assertEquals("", controller.resetToBase());
        assertEquals(KeyAction.none(), controller.resolveAction("1", GestureType.CLICK));
        assertEquals(KeyAction.none(), controller.resolveAction(null, null));

        KeyboardLayoutConfig empty = new KeyboardLayoutConfig(
                "empty",
                "Empty",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.emptyList(),
                Collections.emptyList(),
                ""
        );
        controller.loadLayout(empty);
        assertEquals("", controller.getActiveLayerId());
        assertEquals(KeyAction.none(), controller.resolveAction("1", GestureType.CLICK));
    }
}
