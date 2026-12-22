package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

public class KeyboardConfigSerializerTest {

    @Test
    public void roundTripsSuggestionAnchorEdgePerButton() {
        ButtonConfig leftBtn = new ButtonConfig("1", 40, 200, 60, 60, null, SuggestionAnchorEdge.LEFT);
        ButtonConfig rightBtn = new ButtonConfig("2", 620, 200, 60, 60, null, SuggestionAnchorEdge.RIGHT);

        LayerConfig base = new LayerConfig("base", "Base");
        base.setAction("1", GestureType.CLICK, KeyAction.suggestion());
        base.setAction("2", GestureType.CLICK, KeyAction.suggestion());

        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Arrays.asList(leftBtn, rightBtn),
                Collections.singletonList(base),
                "base"
        );
        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "portrait_main");

        KeyboardConfig original = new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Collections.singletonList(layout),
                activeIds
        );

        String json = KeyboardConfigSerializer.toJson(original);
        KeyboardConfig restored = KeyboardConfigSerializer.fromJson(json);

        KeyboardLayoutConfig restoredLayout = restored.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(restoredLayout);
        assertEquals(SuggestionAnchorEdge.LEFT, restoredLayout.findButtonById("1").getSuggestionAnchorEdge());
        assertEquals(SuggestionAnchorEdge.RIGHT, restoredLayout.findButtonById("2").getSuggestionAnchorEdge());
        assertEquals(original, restored);
    }

    @Test
    public void defaultsMissingSuggestionAnchorEdgeToLeftInLegacyJson() {
        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"p1\"},"
                + "\"layouts\": [{"
                + "\"id\": \"p1\","
                + "\"name\": \"Vertical\","
                + "\"orientation\": \"PORTRAIT\","
                + "\"baseLayerId\": \"base\","
                + "\"buttons\": [{\"id\": \"1\", \"x\": 100, \"y\": 200, \"widthDp\": 60, \"heightDp\": 60}],"
                + "\"layers\": [{\"id\": \"base\", \"name\": \"Base\", \"buttonActions\": {\"1\": {\"CLICK\": {\"type\": \"SUGGESTION\", \"value\": \"\"}}}}]"
                + "}]"
                + "}";

        KeyboardConfig restored = KeyboardConfigSerializer.fromJson(legacyJson);
        ButtonConfig btn = restored.getActiveLayout(Orientation.PORTRAIT).findButtonById("1");
        assertNotNull(btn);
        assertEquals(100, btn.getX());
        assertEquals(200, btn.getY());
        assertEquals(SuggestionAnchorEdge.LEFT, btn.getSuggestionAnchorEdge());
        assertFalse(restored.isFloatingBallEnabled());
        assertEquals(KeyboardConfig.DEFAULT_TRACKPAD_EDGE_STRIP_DP, restored.getTrackpadEdgeStripDp());
    }

    @Test
    public void roundTripsFloatingBallEnabledFlag() {
        LayerConfig base = new LayerConfig("base", "Base");
        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(new ButtonConfig("1", 40, 200)),
                Collections.singletonList(base),
                "base"
        );
        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "portrait_main");

        KeyboardConfig enabledConfig = new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Collections.singletonList(layout),
                activeIds,
                true,
                true,
                true
        );
        KeyboardConfig restoredEnabled = KeyboardConfigSerializer.fromJson(
                KeyboardConfigSerializer.toJson(enabledConfig)
        );
        assertTrue(restoredEnabled.isFloatingBallEnabled());
        assertEquals(enabledConfig, restoredEnabled);

        KeyboardConfig disabledConfig = enabledConfig.copy();
        disabledConfig.setFloatingBallEnabled(false);
        KeyboardConfig restoredDisabled = KeyboardConfigSerializer.fromJson(
                KeyboardConfigSerializer.toJson(disabledConfig)
        );
        assertFalse(restoredDisabled.isFloatingBallEnabled());
        assertEquals(disabledConfig, restoredDisabled);
    }

    @Test
    public void roundTripsAndClampsTrackpadEdgeStripDp() {
        LayerConfig base = new LayerConfig("base", "Base");
        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(new ButtonConfig("1", 40, 200)),
                Collections.singletonList(base),
                "base"
        );
        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "portrait_main");

        KeyboardConfig config = new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Collections.singletonList(layout),
                activeIds,
                true,
                true,
                false,
                40
        );
        KeyboardConfig restored = KeyboardConfigSerializer.fromJson(
                KeyboardConfigSerializer.toJson(config)
        );
        assertEquals(40, restored.getTrackpadEdgeStripDp());
        assertEquals(config, restored);

        // Valores fuera de rango al cargar se recortan a [8, 64]
        String tooLowJson = KeyboardConfigSerializer.toJson(config)
                .replace("\"trackpadEdgeStripDp\":40", "\"trackpadEdgeStripDp\":2");
        assertEquals(
                KeyboardConfig.MIN_TRACKPAD_EDGE_STRIP_DP,
                KeyboardConfigSerializer.fromJson(tooLowJson).getTrackpadEdgeStripDp()
        );

        String tooHighJson = KeyboardConfigSerializer.toJson(config)
                .replace("\"trackpadEdgeStripDp\":40", "\"trackpadEdgeStripDp\":120");
        assertEquals(
                KeyboardConfig.MAX_TRACKPAD_EDGE_STRIP_DP,
                KeyboardConfigSerializer.fromJson(tooHighJson).getTrackpadEdgeStripDp()
        );
    }
}
