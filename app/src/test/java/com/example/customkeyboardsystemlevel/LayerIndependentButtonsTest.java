package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.LayerManager;
import com.example.customkeyboardsystemlevel.config.LayerType;
import com.example.customkeyboardsystemlevel.config.Orientation;

import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LayerIndependentButtonsTest {

    private KeyboardLayoutConfig layout;
    private LayerConfig layer1;
    private LayerConfig layer2;

    @Before
    public void setUp() {
        layer1 = new LayerConfig("layer_base", "Capa 1");
        layer1.setButtons(Arrays.asList(
                new ButtonConfig("1", 100, 200, 64, 64, null),
                new ButtonConfig("2", 220, 200, 64, 64, null),
                new ButtonConfig("3", 340, 200, 64, 64, null)
        ));

        layout = new KeyboardLayoutConfig(
                "layout_portrait",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.<ButtonConfig>emptyList(),
                Collections.singletonList(layer1),
                "layer_base"
        );

        layer2 = LayerManager.addLayer(layout, "Capa 2", LayerType.NORMAL, "layer_base");
        assertNotNull(layer2);
    }

    @Test
    public void addMoveResizeDeleteInLayer2LeavesLayer1Intact() {
        // Agregar botón 4 en capa 2
        assertTrue(layer2.addButton(new ButtonConfig("4", 460, 200, 64, 64, null)));

        // Mover botón 1 en capa 2
        FloatingButtonService.upsertButtonPositionInLayer(layer2, "1", 500, 750);

        // Redimensionar y mover botón 2 en capa 2
        FloatingButtonService.upsertButtonSizeAndPositionInLayer(layer2, "2", 96, 300, 400);

        // Eliminar botón 3 en capa 2
        assertTrue(layer2.removeButton("3"));

        // Verificar capa 2
        List<Integer> layer2Ids = FloatingButtonService.extractNormalButtonIds(layout, layer2);
        assertEquals(Arrays.asList(1, 2, 4), layer2Ids);

        ButtonConfig l2Btn1 = FloatingButtonService.findButtonForLayer(layout, layer2.getId(), "1");
        assertNotNull(l2Btn1);
        assertEquals(500, l2Btn1.getX());
        assertEquals(750, l2Btn1.getY());

        ButtonConfig l2Btn2 = FloatingButtonService.findButtonForLayer(layout, layer2.getId(), "2");
        assertNotNull(l2Btn2);
        assertEquals(96, l2Btn2.getSizeDp());
        assertEquals(300, l2Btn2.getX());
        assertEquals(400, l2Btn2.getY());

        assertNull(FloatingButtonService.findButtonForLayer(layout, layer2.getId(), "3"));
        assertNotNull(FloatingButtonService.findButtonForLayer(layout, layer2.getId(), "4"));

        // Verificar que capa 1 conserva intactos sus botones, posiciones y tamaños
        List<Integer> layer1Ids = FloatingButtonService.extractNormalButtonIds(layout, layer1);
        assertEquals(Arrays.asList(1, 2, 3), layer1Ids);

        ButtonConfig l1Btn1 = FloatingButtonService.findButtonForLayer(layout, layer1.getId(), "1");
        assertNotNull(l1Btn1);
        assertEquals(100, l1Btn1.getX());
        assertEquals(200, l1Btn1.getY());
        assertEquals(64, l1Btn1.getSizeDp());

        ButtonConfig l1Btn2 = FloatingButtonService.findButtonForLayer(layout, layer1.getId(), "2");
        assertNotNull(l1Btn2);
        assertEquals(220, l1Btn2.getX());
        assertEquals(200, l1Btn2.getY());
        assertEquals(64, l1Btn2.getSizeDp());

        ButtonConfig l1Btn3 = FloatingButtonService.findButtonForLayer(layout, layer1.getId(), "3");
        assertNotNull(l1Btn3);
        assertEquals(340, l1Btn3.getX());
        assertEquals(200, l1Btn3.getY());
        assertNull(FloatingButtonService.findButtonForLayer(layout, layer1.getId(), "4"));
    }
}
