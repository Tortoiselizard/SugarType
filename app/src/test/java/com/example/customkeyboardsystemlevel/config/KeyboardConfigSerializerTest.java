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

    @Test
    public void roundTripsTrackpadButtonsAndDefaultsEmptyWhenMissing() {
        LayerConfig base = new LayerConfig("base", "Base");
        LayerConfig trackpad = new LayerConfig(
                "tp",
                "Trackpad",
                null,
                LayerType.TRACKPAD,
                TrackpadPanelConfig.defaultConfig(),
                LayerConfig.defaultTrackpadSwitchButton(),
                Arrays.asList(
                        new ButtonConfig("tp_1", 200, 16, 60, 46, null),
                        new ButtonConfig("tp_2", 268, 16, 56, 46, null)
                )
        );
        trackpad.setAction("tp_1", GestureType.CLICK, KeyAction.text("copiar"));

        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(new ButtonConfig("1", 40, 200)),
                Arrays.asList(base, trackpad),
                "base"
        );
        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "portrait_main");
        KeyboardConfig config = new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Collections.singletonList(layout),
                activeIds
        );

        String json = KeyboardConfigSerializer.toJson(config);
        assertTrue(json.contains("\"trackpadButtons\""));

        KeyboardConfig restored = KeyboardConfigSerializer.fromJson(json);
        assertEquals(config, restored);
        LayerConfig restoredTp = restored.getActiveLayout(Orientation.PORTRAIT).findLayerById("tp");
        assertNotNull(restoredTp);
        assertEquals(2, restoredTp.getTrackpadButtons().size());
        assertEquals(200, restoredTp.findTrackpadButton("tp_1").getX());
        assertEquals(KeyAction.text("copiar"), restoredTp.getAction("tp_1", GestureType.CLICK));

        // Sin botones en Trackpad, no escribe la clave y al cargar devuelve lista vacía.
        config.getActiveLayout(Orientation.PORTRAIT)
                .findLayerById("tp")
                .setTrackpadButtons(Collections.<ButtonConfig>emptyList());
        String emptyJson = KeyboardConfigSerializer.toJson(config);
        assertFalse(emptyJson.contains("\"trackpadButtons\""));
        KeyboardConfig restoredEmpty = KeyboardConfigSerializer.fromJson(emptyJson);
        assertTrue(restoredEmpty.getActiveLayout(Orientation.PORTRAIT)
                .findLayerById("tp").getTrackpadButtons().isEmpty());
    }

    @Test
    public void roundTripsVoiceDictationActionAndPreservesLegacyConfigWithoutIt() {
        LayerConfig base = new LayerConfig("base", "Base");
        base.setAction("1", GestureType.CLICK, KeyAction.voiceDictation());
        base.setAction("1", GestureType.HOLD, KeyAction.voiceDictation());
        base.setAction("2", GestureType.UP, KeyAction.voiceDictation());
        base.setAction("2", GestureType.CLICK, KeyAction.text("hola"));

        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Arrays.asList(
                        new ButtonConfig("1", 40, 200),
                        new ButtonConfig("2", 140, 200)
                ),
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
        assertTrue(json.contains("\"VOICE_DICTATION\""));

        KeyboardConfig restored = KeyboardConfigSerializer.fromJson(json);
        assertEquals(original, restored);
        LayerConfig restoredBase = restored.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.voiceDictation(), restoredBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.voiceDictation(), restoredBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.voiceDictation(), restoredBase.getAction("2", GestureType.UP));
        assertEquals(KeyAction.text("hola"), restoredBase.getAction("2", GestureType.CLICK));

        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"p1\"},"
                + "\"layouts\": [{"
                + "\"id\": \"p1\","
                + "\"name\": \"Vertical\","
                + "\"orientation\": \"PORTRAIT\","
                + "\"baseLayerId\": \"base\","
                + "\"buttons\": [{\"id\": \"1\", \"x\": 100, \"y\": 200, \"widthDp\": 60, \"heightDp\": 60}],"
                + "\"layers\": [{\"id\": \"base\", \"name\": \"Base\", \"buttonActions\": {\"1\": {\"CLICK\": {\"type\": \"TEXT\", \"value\": \"a\"}, \"HOLD\": {\"type\": \"REPEAT_PRIMARY\", \"value\": \"\"}}}}]"
                + "}]"
                + "}";
        KeyboardConfig restoredLegacy = KeyboardConfigSerializer.fromJson(legacyJson);
        LayerConfig legacyBase = restoredLegacy.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.text("a"), legacyBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.repeatPrimary(), legacyBase.getAction("1", GestureType.HOLD));
    }

    @Test
    public void roundTripsClipboardActionAndPreservesLegacyConfigWithoutIt() {
        LayerConfig base = new LayerConfig("base", "Base");
        base.setAction("1", GestureType.CLICK, KeyAction.clipboard());
        base.setAction("1", GestureType.HOLD, KeyAction.clipboard());
        base.setAction("2", GestureType.UP, KeyAction.clipboard());
        base.setAction("2", GestureType.CLICK, KeyAction.text("hola"));

        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Arrays.asList(
                        new ButtonConfig("1", 40, 200),
                        new ButtonConfig("2", 140, 200)
                ),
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
        assertTrue(json.contains("\"CLIPBOARD\""));

        KeyboardConfig restored = KeyboardConfigSerializer.fromJson(json);
        assertEquals(original, restored);
        LayerConfig restoredBase = restored.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.clipboard(), restoredBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.clipboard(), restoredBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.clipboard(), restoredBase.getAction("2", GestureType.UP));
        assertEquals(KeyAction.text("hola"), restoredBase.getAction("2", GestureType.CLICK));

        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"p1\"},"
                + "\"layouts\": [{"
                + "\"id\": \"p1\","
                + "\"name\": \"Vertical\","
                + "\"orientation\": \"PORTRAIT\","
                + "\"baseLayerId\": \"base\","
                + "\"buttons\": [{\"id\": \"1\", \"x\": 100, \"y\": 200, \"widthDp\": 60, \"heightDp\": 60}],"
                + "\"layers\": [{\"id\": \"base\", \"name\": \"Base\", \"buttonActions\": {\"1\": {\"CLICK\": {\"type\": \"TEXT\", \"value\": \"a\"}, \"HOLD\": {\"type\": \"REPEAT_PRIMARY\", \"value\": \"\"}}}}]"
                + "}]"
                + "}";
        KeyboardConfig restoredLegacy = KeyboardConfigSerializer.fromJson(legacyJson);
        LayerConfig legacyBase = restoredLegacy.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.text("a"), legacyBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.repeatPrimary(), legacyBase.getAction("1", GestureType.HOLD));
    }

    @Test
    public void roundTripsIndependentButtonsPerNormalLayerAndRespectsExplicitEmptyList() {
        LayerConfig base = new LayerConfig("base", "Base");
        base.setButtons(Arrays.asList(
                new ButtonConfig("1", 40, 200, 60, 60, null),
                new ButtonConfig("2", 180, 200, 72, 60, null)
        ));
        base.setAction("1", GestureType.CLICK, KeyAction.text("a"));

        LayerConfig symbols = new LayerConfig("symbols", "Símbolos");
        symbols.setButtons(Collections.singletonList(
                new ButtonConfig("1", 90, 340, 80, 56, null)
        ));
        symbols.setAction("1", GestureType.CLICK, KeyAction.text("@"));

        LayerConfig empty = new LayerConfig("empty", "Vacía");

        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                base.getButtons(),
                Arrays.asList(base, symbols, empty),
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
        assertEquals(original, restored);

        KeyboardLayoutConfig restoredLayout = restored.getActiveLayout(Orientation.PORTRAIT);
        LayerConfig restoredBase = restoredLayout.findLayerById("base");
        LayerConfig restoredSymbols = restoredLayout.findLayerById("symbols");
        LayerConfig restoredEmpty = restoredLayout.findLayerById("empty");

        assertEquals(2, restoredBase.getButtons().size());
        assertEquals(40, restoredBase.findButtonById("1").getX());
        assertEquals(180, restoredBase.findButtonById("2").getX());

        assertEquals(1, restoredSymbols.getButtons().size());
        assertEquals(90, restoredSymbols.findButtonById("1").getX());
        assertEquals(340, restoredSymbols.findButtonById("1").getY());

        assertTrue(restoredEmpty.getButtons().isEmpty());
    }

    @Test
    public void migratesLegacyLayoutButtonsToEveryNormalLayerWithoutTouchingTrackpadOrActions() {
        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"p1\"},"
                + "\"layouts\": [{"
                + "\"id\": \"p1\","
                + "\"name\": \"Vertical\","
                + "\"orientation\": \"PORTRAIT\","
                + "\"baseLayerId\": \"base\","
                + "\"buttons\": ["
                + "  {\"id\": \"1\", \"x\": 100, \"y\": 200, \"widthDp\": 60, \"heightDp\": 60},"
                + "  {\"id\": \"2\", \"x\": 220, \"y\": 260, \"widthDp\": 70, \"heightDp\": 60}"
                + "],"
                + "\"layers\": ["
                + "  {\"id\": \"base\", \"name\": \"Base\", \"buttonActions\": {\"1\": {\"CLICK\": {\"type\": \"TEXT\", \"value\": \"a\"}}}},"
                + "  {\"id\": \"symbols\", \"name\": \"Símbolos\", \"buttonActions\": {\"2\": {\"CLICK\": {\"type\": \"TEXT\", \"value\": \"@\"}}}},"
                + "  {\"id\": \"tp\", \"name\": \"Trackpad\", \"layerType\": \"TRACKPAD\"}"
                + "]"
                + "}]"
                + "}";

        KeyboardConfig restored = KeyboardConfigSerializer.fromJson(legacyJson);
        KeyboardLayoutConfig layout = restored.getActiveLayout(Orientation.PORTRAIT);
        LayerConfig base = layout.findLayerById("base");
        LayerConfig symbols = layout.findLayerById("symbols");
        LayerConfig tp = layout.findLayerById("tp");

        assertEquals(2, base.getButtons().size());
        assertEquals(2, symbols.getButtons().size());
        assertEquals(100, base.findButtonById("1").getX());
        assertEquals(220, symbols.findButtonById("2").getX());
        assertEquals(KeyAction.text("a"), base.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.text("@"), symbols.getAction("2", GestureType.CLICK));
        assertTrue(tp.getButtons().isEmpty());

        // Editar los botones de base no afecta a symbols (copias independientes).
        base.removeButton("2");
        assertEquals(1, base.getButtons().size());
        assertEquals(2, symbols.getButtons().size());
    }
}
