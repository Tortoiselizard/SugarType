package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class KeyboardConfigRepositoryTest {

    private static final class InMemoryConfigStorage implements ConfigStorage {
        private String configJson;
        private int migratedVersion;
        private String legacyDataList;
        private final Map<String, String> legacyTexts = new HashMap<>();
        private final Map<Integer, Integer> legacyX = new HashMap<>();
        private final Map<Integer, Integer> legacyY = new HashMap<>();

        @Override
        public String getConfigJson() {
            return configJson;
        }

        @Override
        public void saveConfigJson(String json) {
            this.configJson = json;
        }

        @Override
        public int getMigratedVersion() {
            return migratedVersion;
        }

        @Override
        public void setMigratedVersion(int version) {
            this.migratedVersion = version;
        }

        @Override
        public String getLegacyDataList() {
            return legacyDataList != null ? legacyDataList : "";
        }

        @Override
        public String getLegacyItemText(String keySuffix) {
            String value = legacyTexts.get(keySuffix);
            return value != null ? value : "";
        }

        @Override
        public boolean hasLegacyButtonX(int buttonNumber) {
            return legacyX.containsKey(buttonNumber);
        }

        @Override
        public int getLegacyButtonX(int buttonNumber, int defaultValue) {
            Integer val = legacyX.get(buttonNumber);
            return val != null ? val : defaultValue;
        }

        @Override
        public boolean hasLegacyButtonY(int buttonNumber) {
            return legacyY.containsKey(buttonNumber);
        }

        @Override
        public int getLegacyButtonY(int buttonNumber, int defaultValue) {
            Integer val = legacyY.get(buttonNumber);
            return val != null ? val : defaultValue;
        }
    }

    @Test
    public void migratesLegacyDataWithoutDeletingOldKeys() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        storage.legacyDataList = "1, 2, invalido, 1";
        storage.legacyTexts.put("1", "a");
        storage.legacyTexts.put("1.LEFT", "b");
        storage.legacyTexts.put("1.UP_RIGHT", "c");
        storage.legacyTexts.put("2", "x");
        storage.legacyX.put(1, 120);
        storage.legacyY.put(1, 340);

        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);
        KeyboardConfig config = repository.load();

        assertTrue(repository.isMigrated());
        assertEquals(KeyboardConfig.CURRENT_SCHEMA_VERSION, config.getSchemaVersion());
        assertNotNull(storage.getConfigJson());

        KeyboardLayoutConfig portrait = config.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        assertEquals(ButtonStyle.defaultTranslucent(), portrait.getDefaultStyle());
        assertEquals(2, portrait.getButtons().size());

        ButtonConfig btn1 = portrait.findButtonById("1");
        assertNotNull(btn1);
        assertEquals(120, btn1.getX());
        assertEquals(340, btn1.getY());
        assertEquals(ButtonConfig.DEFAULT_WIDTH_DP, btn1.getWidthDp());
        assertEquals(ButtonConfig.DEFAULT_HEIGHT_DP, btn1.getHeightDp());
        assertNull(btn1.getStyleOverride());

        ButtonConfig btn2 = portrait.findButtonById("2");
        assertNotNull(btn2);
        assertEquals(0, btn2.getX());
        assertEquals(100, btn2.getY());

        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);
        assertEquals(KeyAction.text("a"), baseLayer.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.text("b"), baseLayer.getAction("1", GestureType.LEFT));
        assertEquals(KeyAction.text("c"), baseLayer.getAction("1", GestureType.UP_RIGHT));
        assertEquals(KeyAction.none(), baseLayer.getAction("1", GestureType.RIGHT));
        assertEquals(KeyAction.text("x"), baseLayer.getAction("2", GestureType.CLICK));

        KeyboardLayoutConfig landscape = config.getActiveLayout(Orientation.LANDSCAPE);
        assertNotNull(landscape);
        assertFalse(landscape.getButtons().isEmpty());
        assertNotNull(landscape.getBaseLayer());

        // Las claves viejas siguen exactamente intactas.
        assertEquals("1, 2, invalido, 1", storage.getLegacyDataList());
        assertEquals("a", storage.getLegacyItemText("1"));
        assertEquals("b", storage.getLegacyItemText("1.LEFT"));
        assertEquals(120, storage.getLegacyButtonX(1, -1));
        assertEquals(340, storage.getLegacyButtonY(1, -1));
    }

    @Test
    public void createsDefaultPortraitAndLandscapeWhenNoPreviousDataExists() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        KeyboardConfig config = repository.load();

        assertTrue(repository.isMigrated());
        assertEquals(KeyboardConfig.CURRENT_SCHEMA_VERSION, config.getSchemaVersion());

        KeyboardLayoutConfig portrait = config.getActiveLayout(Orientation.PORTRAIT);
        KeyboardLayoutConfig landscape = config.getActiveLayout(Orientation.LANDSCAPE);
        assertNotNull(portrait);
        assertNotNull(landscape);

        assertEquals(Orientation.PORTRAIT, portrait.getOrientation());
        assertEquals(Orientation.LANDSCAPE, landscape.getOrientation());
        assertTrue(portrait.getButtons().size() >= 1);
        assertTrue(landscape.getButtons().size() >= 1);
        assertNotNull(portrait.getBaseLayer());
        assertNotNull(landscape.getBaseLayer());
        assertEquals(ButtonStyle.defaultTranslucent(), portrait.getDefaultStyle());
        assertEquals(ButtonStyle.defaultTranslucent(), landscape.getDefaultStyle());
    }

    @Test
    public void roundTripSaveAndLoadPreservesAllLayoutsLayersActionsAndStyles() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        ButtonStyle generalStyle = new ButtonStyle(0x112233, 180, 0xAABBCC, 220, 2);
        ButtonStyle overrideStyle = new ButtonStyle(0x445566, 255, 0xFF0000, 200, 3);

        ButtonConfig btn1 = new ButtonConfig("1", 50, 200, 72, 64, overrideStyle);
        ButtonConfig btn2 = new ButtonConfig("2", 180, 200, 60, 60, null);

        LayerConfig baseLayer = new LayerConfig("base", "Base");
        baseLayer.setAction("1", GestureType.CLICK, KeyAction.text("hola"));
        baseLayer.setAction("1", GestureType.HOLD, KeyAction.key("ENTER"));
        baseLayer.setAction("1", GestureType.LEFT, KeyAction.modifier("SHIFT"));
        baseLayer.setAction("1", GestureType.RIGHT, KeyAction.layerSwitch("symbols"));
        baseLayer.setAction("1", GestureType.UP, KeyAction.none());
        baseLayer.setAction("2", GestureType.DOWN_LEFT, KeyAction.text("!"));

        LayerConfig symbolsLayer = new LayerConfig("symbols", "Símbolos");
        symbolsLayer.setAction("1", GestureType.CLICK, KeyAction.text("@"));
        symbolsLayer.setAction("1", GestureType.DOWN_RIGHT, KeyAction.layerSwitch("base"));

        KeyboardLayoutConfig portraitMain = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical Principal",
                Orientation.PORTRAIT,
                generalStyle,
                Arrays.asList(btn1, btn2),
                Arrays.asList(baseLayer, symbolsLayer),
                "base"
        );

        KeyboardLayoutConfig portraitAlt = new KeyboardLayoutConfig(
                "portrait_alt",
                "Vertical Alterna",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(new ButtonConfig("1", 10, 120)),
                Collections.singletonList(new LayerConfig("base", "Base")),
                "base"
        );

        KeyboardLayoutConfig landscapeMain = new KeyboardLayoutConfig(
                "landscape_main",
                "Horizontal",
                Orientation.LANDSCAPE,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(new ButtonConfig("1", 40, 80, 80, 56, null)),
                Collections.singletonList(new LayerConfig("base", "Base")),
                "base"
        );

        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "portrait_main");
        activeIds.put(Orientation.LANDSCAPE, "landscape_main");

        KeyboardConfig original = new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Arrays.asList(portraitMain, portraitAlt, landscapeMain),
                activeIds
        );

        repository.save(original);
        KeyboardConfig reloaded = repository.load();

        assertEquals(original, reloaded);

        KeyboardLayoutConfig loadedPortrait = reloaded.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(loadedPortrait);
        assertEquals(overrideStyle, loadedPortrait.resolveStyle(loadedPortrait.findButtonById("1")));
        assertEquals(generalStyle, loadedPortrait.resolveStyle(loadedPortrait.findButtonById("2")));

        LayerConfig loadedBase = loadedPortrait.findLayerById("base");
        assertNotNull(loadedBase);
        assertEquals(KeyAction.text("hola"), loadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.key("ENTER"), loadedBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.modifier("SHIFT"), loadedBase.getAction("1", GestureType.LEFT));
        assertEquals(KeyAction.layerSwitch("symbols"), loadedBase.getAction("1", GestureType.RIGHT));
        assertEquals(KeyAction.none(), loadedBase.getAction("1", GestureType.UP));
        assertEquals(KeyAction.text("!"), loadedBase.getAction("2", GestureType.DOWN_LEFT));

        // Verificar que toString() nunca expone el texto configurado.
        assertFalse(KeyAction.text("secreto123").toString().contains("secreto123"));
    }

    @Test
    public void addRemoveEditTextAndMoveButtonPersistWithoutTouchingLegacyKeys() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        storage.legacyDataList = "1,2";
        storage.legacyTexts.put("1", "viejo1");
        storage.legacyTexts.put("1.LEFT", "viejoIzq");
        storage.legacyX.put(1, 50);
        storage.legacyY.put(1, 100);
        storage.legacyX.put(2, 150);
        storage.legacyY.put(2, 250);

        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        // 1. Primera carga migra desde las claves viejas.
        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig portrait = KeyboardConfigRepository.resolveActiveLayout(config, Orientation.PORTRAIT);
        assertNotNull(portrait);
        assertEquals(2, portrait.getButtons().size());

        // 2. Agregar botón 3 y guardar.
        assertTrue(portrait.addButton(new ButtonConfig("3", 0, 400)));
        assertFalse(portrait.addButton(new ButtonConfig("3", 99, 99)));
        repository.save(config);

        // 3. Editar texto de toque (CLICK) y deslizamiento (LEFT) del botón 1 y moverlo.
        KeyboardConfig reloadedAfterAdd = repository.load();
        KeyboardLayoutConfig layoutAfterAdd = KeyboardConfigRepository.resolveActiveLayout(reloadedAfterAdd, Orientation.PORTRAIT);
        assertNotNull(layoutAfterAdd);
        assertEquals(3, layoutAfterAdd.getButtons().size());
        assertNotNull(layoutAfterAdd.findButtonById("3"));

        LayerConfig baseLayer = layoutAfterAdd.getBaseLayer();
        assertNotNull(baseLayer);
        baseLayer.setAction("1", GestureType.CLICK, KeyAction.text("nuevo1"));
        baseLayer.setAction("1", GestureType.LEFT, KeyAction.text("nuevoIzq"));
        ButtonConfig movedBtn1 = layoutAfterAdd.findButtonById("1");
        assertNotNull(movedBtn1);
        movedBtn1.setX(320);
        movedBtn1.setY(480);
        repository.save(reloadedAfterAdd);

        // 4. Quitar botón 3 y guardar.
        KeyboardConfig reloadedAfterEdit = repository.load();
        KeyboardLayoutConfig layoutAfterEdit = KeyboardConfigRepository.resolveActiveLayout(reloadedAfterEdit, Orientation.PORTRAIT);
        assertNotNull(layoutAfterEdit);
        assertTrue(layoutAfterEdit.removeButton("3"));
        assertFalse(layoutAfterEdit.removeButton("99"));
        repository.save(reloadedAfterEdit);

        // 5. Recargar y comprobar que todo persistió en el repositorio.
        KeyboardConfig finalConfig = repository.load();
        KeyboardLayoutConfig finalLayout = KeyboardConfigRepository.resolveActiveLayout(finalConfig, Orientation.PORTRAIT);
        assertNotNull(finalLayout);
        assertEquals(2, finalLayout.getButtons().size());
        assertNull(finalLayout.findButtonById("3"));

        ButtonConfig finalBtn1 = finalLayout.findButtonById("1");
        assertNotNull(finalBtn1);
        assertEquals(320, finalBtn1.getX());
        assertEquals(480, finalBtn1.getY());

        LayerConfig finalBaseLayer = finalLayout.getBaseLayer();
        assertNotNull(finalBaseLayer);
        assertEquals(KeyAction.text("nuevo1"), finalBaseLayer.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.text("nuevoIzq"), finalBaseLayer.getAction("1", GestureType.LEFT));

        // 6. Las claves viejas siguen intactas (no modificadas ni borradas).
        assertEquals("1,2", storage.getLegacyDataList());
        assertEquals("viejo1", storage.getLegacyItemText("1"));
        assertEquals("viejoIzq", storage.getLegacyItemText("1.LEFT"));
        assertEquals(50, storage.getLegacyButtonX(1, -1));
        assertEquals(100, storage.getLegacyButtonY(1, -1));
    }

    @Test
    public void roundTripSaveAndLoadPreservesFloatingButtonAnimationPreference() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        KeyboardConfig initial = repository.load();
        assertTrue(initial.isFloatingButtonAnimationEnabled());

        initial.setFloatingButtonAnimationEnabled(false);
        repository.save(initial);

        KeyboardConfig reloadedDisabled = repository.load();
        assertFalse(reloadedDisabled.isFloatingButtonAnimationEnabled());
        assertEquals(initial, reloadedDisabled);

        reloadedDisabled.setFloatingButtonAnimationEnabled(true);
        repository.save(reloadedDisabled);

        KeyboardConfig reloadedEnabled = repository.load();
        assertTrue(reloadedEnabled.isFloatingButtonAnimationEnabled());
        assertEquals(reloadedDisabled, reloadedEnabled);

        // Simular un JSON guardado antes de SUG-63 (sin la clave floatingButtonAnimationEnabled).
        String legacySavedJson = storage.getConfigJson()
                .replace("\"floatingButtonAnimationEnabled\":true,", "")
                .replace(",\"floatingButtonAnimationEnabled\":true", "");
        assertFalse(legacySavedJson.contains("floatingButtonAnimationEnabled"));
        storage.saveConfigJson(legacySavedJson);

        KeyboardConfig reloadedLegacy = repository.load();
        assertTrue(reloadedLegacy.isFloatingButtonAnimationEnabled());
        assertEquals(reloadedEnabled.getLayouts(), reloadedLegacy.getLayouts());
    }

    @Test
    public void roundTripSaveAndLoadPreservesUserWordLearningPreference() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        KeyboardConfig initial = repository.load();
        assertTrue(initial.isUserWordLearningEnabled());

        initial.setUserWordLearningEnabled(false);
        repository.save(initial);

        KeyboardConfig reloadedDisabled = repository.load();
        assertFalse(reloadedDisabled.isUserWordLearningEnabled());
        assertEquals(initial, reloadedDisabled);

        reloadedDisabled.setUserWordLearningEnabled(true);
        repository.save(reloadedDisabled);

        KeyboardConfig reloadedEnabled = repository.load();
        assertTrue(reloadedEnabled.isUserWordLearningEnabled());
        assertEquals(reloadedDisabled, reloadedEnabled);

        // Simular un JSON guardado antes de SUG-85 (sin la clave userWordLearningEnabled).
        String legacySavedJson = storage.getConfigJson()
                .replace("\"userWordLearningEnabled\":true,", "")
                .replace(",\"userWordLearningEnabled\":true", "");
        assertFalse(legacySavedJson.contains("userWordLearningEnabled"));
        storage.saveConfigJson(legacySavedJson);

        KeyboardConfig reloadedLegacy = repository.load();
        assertTrue(reloadedLegacy.isUserWordLearningEnabled());
        assertEquals(reloadedEnabled.getLayouts(), reloadedLegacy.getLayouts());
    }

    @Test
    public void roundTripSaveAndLoadPreservesSuggestionActionAndLegacyConfigs() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig portrait = config.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);

        baseLayer.setAction("1", GestureType.CLICK, KeyAction.suggestion());
        baseLayer.setAction("1", GestureType.HOLD, KeyAction.suggestion());
        baseLayer.setAction("1", GestureType.UP, KeyAction.suggestion());
        baseLayer.setAction("2", GestureType.CLICK, KeyAction.text("a"));
        baseLayer.setAction("2", GestureType.DOWN, KeyAction.hideKeyboard());

        repository.save(config);
        String savedJson = storage.getConfigJson();
        assertNotNull(savedJson);
        assertTrue(savedJson.contains("\"SUGGESTION\""));

        KeyboardConfig reloaded = repository.load();
        assertEquals(config, reloaded);
        LayerConfig reloadedBase = reloaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.suggestion(), reloadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.suggestion(), reloadedBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.suggestion(), reloadedBase.getAction("1", GestureType.UP));
        assertEquals(KeyAction.text("a"), reloadedBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.hideKeyboard(), reloadedBase.getAction("2", GestureType.DOWN));

        // Configuración vieja sin SUGGESTION se lee sin cambios.
        String legacyJson = "{"
                + "\"schemaVersion\":1,"
                + "\"activeLayoutIds\":{\"PORTRAIT\":\"p1\",\"LANDSCAPE\":\"l1\"},"
                + "\"layouts\":["
                + "  {"
                + "    \"id\":\"p1\",\"name\":\"Vertical\",\"orientation\":\"PORTRAIT\",\"baseLayerId\":\"base\","
                + "    \"buttons\":[{\"id\":\"1\",\"x\":10,\"y\":20},{\"id\":\"2\",\"x\":90,\"y\":20}],"
                + "    \"layers\":[{\"id\":\"base\",\"name\":\"Base\",\"buttonActions\":{"
                + "      \"1\":{\"CLICK\":{\"type\":\"TEXT\",\"value\":\"hola\"},\"HOLD\":{\"type\":\"REPEAT_PRIMARY\",\"value\":\"\"}},"
                + "      \"2\":{\"CLICK\":{\"type\":\"HIDE_KEYBOARD\",\"value\":\"\"}}"
                + "    }}]"
                + "  },"
                + "  {"
                + "    \"id\":\"l1\",\"name\":\"Horizontal\",\"orientation\":\"LANDSCAPE\",\"baseLayerId\":\"base\","
                + "    \"buttons\":[{\"id\":\"1\",\"x\":15,\"y\":25}],"
                + "    \"layers\":[{\"id\":\"base\",\"name\":\"Base\"}]"
                + "  }"
                + "]}";
        storage.saveConfigJson(legacyJson);
        KeyboardConfig legacyLoaded = repository.load();
        LayerConfig legacyBase = legacyLoaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.text("hola"), legacyBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.repeatPrimary(), legacyBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.hideKeyboard(), legacyBase.getAction("2", GestureType.CLICK));

        // Tipo desconocido (compatibilidad hacia atrás/adelante) cae en NONE sin romper nada.
        String unknownTypeJson = savedJson.replace("\"SUGGESTION\"", "\"FUTURE_UNKNOWN_ACTION\"");
        storage.saveConfigJson(unknownTypeJson);
        KeyboardConfig fallbackLoaded = repository.load();
        LayerConfig fallbackBase = fallbackLoaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.none(), fallbackBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.none(), fallbackBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.none(), fallbackBase.getAction("1", GestureType.UP));
        assertEquals(KeyAction.text("a"), fallbackBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.hideKeyboard(), fallbackBase.getAction("2", GestureType.DOWN));
    }

    @Test
    public void legacyConfigWithoutLayerTypeLoadsAllLayersAsNormalPreservingButtonsAndPositions() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        String legacyJson = "{"
                + "\"schemaVersion\":1,"
                + "\"activeLayoutIds\":{\"PORTRAIT\":\"p1\",\"LANDSCAPE\":\"l1\"},"
                + "\"layouts\":["
                + "  {"
                + "    \"id\":\"p1\",\"name\":\"Vertical\",\"orientation\":\"PORTRAIT\",\"baseLayerId\":\"base\","
                + "    \"buttons\":["
                + "      {\"id\":\"1\",\"x\":42,\"y\":135,\"widthDp\":70,\"heightDp\":62},"
                + "      {\"id\":\"2\",\"x\":190,\"y\":240,\"widthDp\":60,\"heightDp\":60}"
                + "    ],"
                + "    \"layers\":["
                + "      {\"id\":\"base\",\"name\":\"Base\",\"buttonActions\":{"
                + "        \"1\":{\"CLICK\":{\"type\":\"TEXT\",\"value\":\"a\"}},"
                + "        \"2\":{\"RIGHT\":{\"type\":\"LAYER_SWITCH\",\"value\":\"sym\"}}"
                + "      }},"
                + "      {\"id\":\"sym\",\"name\":\"Símbolos\",\"buttonActions\":{"
                + "        \"1\":{\"CLICK\":{\"type\":\"TEXT\",\"value\":\"@\"}}"
                + "      }}"
                + "    ]"
                + "  },"
                + "  {"
                + "    \"id\":\"l1\",\"name\":\"Horizontal\",\"orientation\":\"LANDSCAPE\",\"baseLayerId\":\"base\","
                + "    \"buttons\":[{\"id\":\"1\",\"x\":15,\"y\":25}],"
                + "    \"layers\":[{\"id\":\"base\",\"name\":\"Base\"}]"
                + "  }"
                + "]}";
        storage.saveConfigJson(legacyJson);

        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);
        KeyboardConfig loaded = repository.load();

        KeyboardLayoutConfig portrait = loaded.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        assertEquals(2, portrait.getButtons().size());
        assertEquals(42, portrait.findButtonById("1").getX());
        assertEquals(135, portrait.findButtonById("1").getY());
        assertEquals(70, portrait.findButtonById("1").getWidthDp());
        assertEquals(190, portrait.findButtonById("2").getX());
        assertEquals(240, portrait.findButtonById("2").getY());

        for (LayerConfig layer : portrait.getLayers()) {
            assertEquals(LayerType.NORMAL, layer.getType());
            assertFalse(layer.isTrackpad());
            assertNull(layer.getTrackpadPanel());
            assertNull(layer.getTrackpadSwitchButton());
        }
        assertEquals(KeyAction.text("a"), portrait.findLayerById("base").getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.text("@"), portrait.findLayerById("sym").getAction("1", GestureType.CLICK));

        KeyboardLayoutConfig landscape = loaded.getActiveLayout(Orientation.LANDSCAPE);
        assertNotNull(landscape);
        assertEquals(LayerType.NORMAL, landscape.getBaseLayer().getType());
    }

    @Test
    public void roundTripSaveAndLoadPreservesTrackpadLayerTypePanelAndSwitchButton() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig portrait = config.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);

        LayerConfig trackpad = LayerManager.addLayer(portrait, "Panel táctil", LayerType.TRACKPAD);
        assertNotNull(trackpad);
        assertTrue(LayerManager.updateTrackpadPanel(portrait, trackpad.getId(), 55, 290, 320, 210));
        assertTrue(LayerManager.updateTrackpadSwitchButton(portrait, trackpad.getId(), 24, 96, 72, 58));

        repository.save(config);
        String savedJson = storage.getConfigJson();
        assertNotNull(savedJson);
        assertTrue(savedJson.contains("\"schemaVersion\":1"));
        assertTrue(savedJson.contains("\"layerType\":\"TRACKPAD\""));

        KeyboardConfig reloaded = repository.load();
        assertEquals(config, reloaded);

        KeyboardLayoutConfig reloadedPortrait = reloaded.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(reloadedPortrait);
        assertEquals(LayerType.NORMAL, reloadedPortrait.getBaseLayer().getType());

        LayerConfig reloadedTrackpad = reloadedPortrait.findLayerById(trackpad.getId());
        assertNotNull(reloadedTrackpad);
        assertEquals(LayerType.TRACKPAD, reloadedTrackpad.getType());
        assertEquals(new TrackpadPanelConfig(55, 290, 320, 210), reloadedTrackpad.getTrackpadPanel());
        ButtonConfig switchBtn = reloadedTrackpad.getTrackpadSwitchButton();
        assertNotNull(switchBtn);
        assertEquals(24, switchBtn.getX());
        assertEquals(96, switchBtn.getY());
        assertEquals(72, switchBtn.getWidthDp());
        assertEquals(58, switchBtn.getHeightDp());
        assertEquals(
                KeyAction.layerSwitch(reloadedPortrait.getBaseLayerId()),
                reloadedTrackpad.getAction(switchBtn.getId(), GestureType.CLICK)
        );
    }

    @Test
    public void roundTripSaveAndLoadPreservesTrackpadButtonsAndRejectsInvalidUpdates() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        LayerConfig created = repository.addLayer(Orientation.PORTRAIT, "Trackpad", LayerType.TRACKPAD);
        assertNotNull(created);

        ButtonStyle customStyle = new ButtonStyle(0xFF123456, 85, 0xFFABCDEF, 90, 3);
        List<ButtonConfig> extraButtons = Arrays.asList(
                new ButtonConfig("tp_copy", 200, 16, 60, 46, customStyle),
                new ButtonConfig("tp_enter", 234, 80, 72, 56, null)
        );
        assertTrue(repository.updateTrackpadButtons(Orientation.PORTRAIT, created.getId(), extraButtons));

        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig portrait = config.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig trackpad = portrait.findLayerById(created.getId());
        assertNotNull(trackpad);
        trackpad.setAction("tp_copy", GestureType.CLICK, KeyAction.text("copiar"));
        trackpad.setAction("tp_enter", GestureType.CLICK, KeyAction.key("ENTER"));
        repository.save(config);

        // Actualizaciones inválidas no sobrescriben lo guardado.
        assertFalse(repository.updateTrackpadButtons(
                Orientation.PORTRAIT,
                created.getId(),
                Collections.singletonList(new ButtonConfig(LayerConfig.TRACKPAD_SWITCH_BUTTON_ID, 0, 0))
        ));
        assertFalse(repository.updateTrackpadButtons(
                Orientation.PORTRAIT,
                created.getId(),
                Arrays.asList(new ButtonConfig("dup", 0, 0), new ButtonConfig("dup", 10, 10))
        ));

        KeyboardConfig reloaded = repository.load();
        LayerConfig reloadedTrackpad = reloaded
                .getActiveLayout(Orientation.PORTRAIT)
                .findLayerById(created.getId());
        assertNotNull(reloadedTrackpad);
        assertEquals(2, reloadedTrackpad.getTrackpadButtons().size());
        ButtonConfig reloadedCopy = reloadedTrackpad.findTrackpadButton("tp_copy");
        assertNotNull(reloadedCopy);
        assertEquals(200, reloadedCopy.getX());
        assertEquals(16, reloadedCopy.getY());
        assertEquals(60, reloadedCopy.getWidthDp());
        assertEquals(46, reloadedCopy.getHeightDp());
        assertEquals(customStyle, reloadedCopy.getStyleOverride());
        assertEquals(KeyAction.text("copiar"), reloadedTrackpad.getAction("tp_copy", GestureType.CLICK));
        assertEquals(KeyAction.key("ENTER"), reloadedTrackpad.getAction("tp_enter", GestureType.CLICK));
    }

    @Test
    public void editTrackpadButtonsPreservesSwitchButtonAndNormalLayoutButtons() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        KeyboardConfig initial = repository.load();
        KeyboardLayoutConfig initialPortrait = initial.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(initialPortrait);
        int normalButtonsBefore = initialPortrait.getButtons().size();

        LayerConfig created = repository.addLayer(Orientation.PORTRAIT, "Mouse", LayerType.TRACKPAD);
        assertNotNull(created);
        ButtonConfig initialSwitch = created.getTrackpadSwitchButton();
        assertNotNull(initialSwitch);

        // 1. Añadir botones y asignar acciones + anclaje de sugerencia
        ButtonStyle style = new ButtonStyle(0xFF223344, 90, 0xFFFFFFFF, 100, 2);
        ButtonConfig btn1 = new ButtonConfig("1", 40, 280, 56, 56, style);
        ButtonConfig btn2 = new ButtonConfig("2", 220, 310, 64, 64, null);
        btn2.setSuggestionAnchorEdge(SuggestionAnchorEdge.RIGHT);
        assertTrue(repository.updateTrackpadButtons(
                Orientation.PORTRAIT,
                created.getId(),
                Arrays.asList(btn1, btn2)
        ));

        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig portrait = config.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig trackpad = portrait.findLayerById(created.getId());
        assertNotNull(trackpad);
        trackpad.setAction("1", GestureType.CLICK, KeyAction.text("hola"));
        trackpad.setAction("2", GestureType.CLICK, KeyAction.suggestion());
        repository.save(config);

        // 2. Actualizar posición y tamaño de un botón Trackpad (simulando fin de arrastre/resize)
        KeyboardConfig beforeMove = repository.load();
        KeyboardLayoutConfig layoutMove = beforeMove.getActiveLayout(Orientation.PORTRAIT);
        LayerConfig tpMove = layoutMove.findLayerById(created.getId());
        List<ButtonConfig> moved = new java.util.ArrayList<>();
        for (ButtonConfig b : tpMove.getTrackpadButtons()) {
            if ("1".equals(b.getId())) {
                b.setX(120);
                b.setY(340);
                b.setSizeDp(72);
            }
            moved.add(b);
        }
        assertTrue(LayerManager.updateTrackpadButtons(layoutMove, created.getId(), moved));
        repository.save(beforeMove);

        // 3. Recargar y verificar todo intacto
        KeyboardConfig reloaded = repository.load();
        KeyboardLayoutConfig reloadedPortrait = reloaded.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(reloadedPortrait);
        assertEquals(normalButtonsBefore, reloadedPortrait.getButtons().size());

        LayerConfig reloadedTrackpad = reloadedPortrait.findLayerById(created.getId());
        assertNotNull(reloadedTrackpad);
        assertEquals(2, reloadedTrackpad.getTrackpadButtons().size());

        ButtonConfig reloaded1 = reloadedTrackpad.findTrackpadButton("1");
        assertNotNull(reloaded1);
        assertEquals(120, reloaded1.getX());
        assertEquals(340, reloaded1.getY());
        assertEquals(72, reloaded1.getSizeDp());
        assertEquals(style, reloaded1.getStyleOverride());
        assertEquals(KeyAction.text("hola"), reloadedTrackpad.getAction("1", GestureType.CLICK));

        ButtonConfig reloaded2 = reloadedTrackpad.findTrackpadButton("2");
        assertNotNull(reloaded2);
        assertEquals(SuggestionAnchorEdge.RIGHT, reloaded2.getSuggestionAnchorEdge());
        assertEquals(KeyAction.suggestion(), reloadedTrackpad.getAction("2", GestureType.CLICK));

        ButtonConfig reloadedSwitch = reloadedTrackpad.getTrackpadSwitchButton();
        assertNotNull(reloadedSwitch);
        assertEquals(LayerConfig.TRACKPAD_SWITCH_BUTTON_ID, reloadedSwitch.getId());
        assertEquals(initialSwitch.getX(), reloadedSwitch.getX());
        assertEquals(initialSwitch.getY(), reloadedSwitch.getY());
        assertEquals(
                KeyAction.layerSwitch(reloadedPortrait.getBaseLayerId()),
                reloadedTrackpad.getAction(LayerConfig.TRACKPAD_SWITCH_BUTTON_ID, GestureType.CLICK)
        );
    }

    @Test
    public void legacyMigrationAndNewLayoutAssignButtonsToBaseLayerAndAddLayerCopiesFromSource() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        storage.legacyDataList = "1,2";
        storage.legacyTexts.put("1", "hola");
        storage.legacyX.put(1, 55);
        storage.legacyY.put(1, 180);

        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);
        KeyboardConfig initial = repository.load();
        KeyboardLayoutConfig portrait = initial.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig base = portrait.getBaseLayer();
        assertNotNull(base);
        assertEquals(2, base.getButtons().size());
        assertEquals(55, base.findButtonById("1").getX());
        assertEquals(180, base.findButtonById("1").getY());
        assertEquals(KeyAction.text("hola"), base.getAction("1", GestureType.CLICK));

        // Agregar nueva distribución asigna su botón inicial a su capa Base.
        KeyboardLayoutConfig addedLayout = repository.addLayout(Orientation.PORTRAIT, "Trabajo");
        assertNotNull(addedLayout);
        assertEquals(1, addedLayout.getBaseLayer().getButtons().size());
        assertEquals("1", addedLayout.getBaseLayer().getButtons().get(0).getId());

        // Crear nueva capa desde la capa Base copia los botones de forma independiente.
        LayerConfig symbols = repository.addLayer(
                Orientation.PORTRAIT,
                portrait.getId(),
                "Símbolos",
                LayerType.NORMAL,
                base.getId()
        );
        assertNotNull(symbols);
        assertEquals(2, symbols.getButtons().size());

        KeyboardConfig beforeEdit = repository.load();
        LayerConfig loadedSymbols = beforeEdit.findLayoutById(portrait.getId()).findLayerById(symbols.getId());
        assertTrue(loadedSymbols.removeButton("2"));
        repository.save(beforeEdit);

        KeyboardConfig reloaded = repository.load();
        KeyboardLayoutConfig reloadedPortrait = reloaded.findLayoutById(portrait.getId());
        assertEquals(2, reloadedPortrait.getBaseLayer().getButtons().size());
        assertEquals(1, reloadedPortrait.findLayerById(symbols.getId()).getButtons().size());
    }
}
