package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

public class LayerManagerTest {

    private static final class SimpleInMemoryStorage implements ConfigStorage {
        private String configJson;
        private int migratedVersion;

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
            return "";
        }

        @Override
        public String getLegacyItemText(String keySuffix) {
            return "";
        }

        @Override
        public boolean hasLegacyButtonX(int buttonNumber) {
            return false;
        }

        @Override
        public boolean hasLegacyButtonY(int buttonNumber) {
            return false;
        }

        @Override
        public int getLegacyButtonX(int buttonNumber, int defaultValue) {
            return defaultValue;
        }

        @Override
        public int getLegacyButtonY(int buttonNumber, int defaultValue) {
            return defaultValue;
        }
    }

    private KeyboardLayoutConfig createDefaultLayout() {
        LayerConfig base = new LayerConfig("layer_base", "Base");
        base.setAction("1", GestureType.CLICK, KeyAction.text("a"));
        return new KeyboardLayoutConfig(
                "layout_portrait",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(new ButtonConfig("1", 0, 100)),
                Collections.singletonList(base),
                "layer_base"
        );
    }

    @Test
    public void addLayerGeneratesUniqueIdsAndRejectsBlankName() {
        KeyboardLayoutConfig layout = createDefaultLayout();

        assertNull(LayerManager.addLayer(layout, ""));
        assertNull(LayerManager.addLayer(layout, "   "));
        assertEquals(1, layout.getLayers().size());

        LayerConfig first = LayerManager.addLayer(layout, "Símbolos");
        LayerConfig second = LayerManager.addLayer(layout, "Símbolos");

        assertNotNull(first);
        assertNotNull(second);
        assertEquals("Símbolos", first.getName());
        assertEquals("Símbolos", second.getName());
        assertNotEquals(first.getId(), second.getId());
        assertEquals(3, layout.getLayers().size());
    }

    @Test
    public void actionsAreIsolatedBetweenLayers() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        LayerConfig symbols = LayerManager.addLayer(layout, "Símbolos");
        assertNotNull(symbols);

        symbols.setAction("1", GestureType.CLICK, KeyAction.text("@"));

        LayerConfig base = layout.findLayerById("layer_base");
        assertNotNull(base);
        assertEquals(KeyAction.text("a"), base.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.text("@"), symbols.getAction("1", GestureType.CLICK));
    }

    @Test
    public void renameLayerPreservesIdAndActionsAndRejectsBlank() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        LayerConfig symbols = LayerManager.addLayer(layout, "Símbolos");
        assertNotNull(symbols);
        String originalId = symbols.getId();
        symbols.setAction("1", GestureType.CLICK, KeyAction.text("@"));

        assertFalse(LayerManager.renameLayer(layout, originalId, "   "));
        assertEquals("Símbolos", layout.findLayerById(originalId).getName());

        assertTrue(LayerManager.renameLayer(layout, originalId, "Números"));
        LayerConfig renamed = layout.findLayerById(originalId);
        assertNotNull(renamed);
        assertEquals(originalId, renamed.getId());
        assertEquals("Números", renamed.getName());
        assertEquals(KeyAction.text("@"), renamed.getAction("1", GestureType.CLICK));
    }

    @Test
    public void deleteLayerBlocksDeletingLastRemainingLayer() {
        KeyboardLayoutConfig layout = createDefaultLayout();

        assertFalse(LayerManager.canDeleteLayer(layout));
        assertFalse(LayerManager.deleteLayer(layout, "layer_base"));
        assertEquals(1, layout.getLayers().size());
        assertNotNull(layout.findLayerById("layer_base"));
    }

    @Test
    public void deleteLayerRemovesLayerAndCleansOrphanLayerSwitchReferences() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        LayerConfig symbols = LayerManager.addLayer(layout, "Símbolos");
        LayerConfig numbers = LayerManager.addLayer(layout, "Números");
        assertNotNull(symbols);
        assertNotNull(numbers);

        LayerConfig base = layout.findLayerById("layer_base");
        assertNotNull(base);
        base.setAction("1", GestureType.HOLD, KeyAction.layerSwitch(symbols.getId()));
        base.setAction("1", GestureType.LEFT, KeyAction.layerSwitch(numbers.getId()));
        numbers.setAction("1", GestureType.CLICK, KeyAction.layerSwitch(symbols.getId()));

        assertTrue(LayerManager.canDeleteLayer(layout));
        assertTrue(LayerManager.deleteLayer(layout, symbols.getId()));

        assertNull(layout.findLayerById(symbols.getId()));
        assertEquals(2, layout.getLayers().size());
        assertEquals(KeyAction.none(), base.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.layerSwitch(numbers.getId()), base.getAction("1", GestureType.LEFT));
        assertEquals(KeyAction.text("a"), base.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.none(), numbers.getAction("1", GestureType.CLICK));
    }

    @Test
    public void repositoryPersistsAddRenameAndDeleteAcrossReloads() {
        SimpleInMemoryStorage storage = new SimpleInMemoryStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        LayerConfig created = repository.addLayer(Orientation.PORTRAIT, "Símbolos");
        assertNotNull(created);

        KeyboardConfig reloadedAfterAdd = repository.load();
        KeyboardLayoutConfig layoutAfterAdd = KeyboardConfigRepository.resolveActiveLayout(
                reloadedAfterAdd, Orientation.PORTRAIT
        );
        assertNotNull(layoutAfterAdd);
        assertEquals(2, layoutAfterAdd.getLayers().size());
        layoutAfterAdd.findLayerById(created.getId()).setAction("1", GestureType.CLICK, KeyAction.text("@"));
        repository.save(reloadedAfterAdd);

        assertTrue(repository.renameLayer(Orientation.PORTRAIT, created.getId(), "Números"));
        KeyboardLayoutConfig layoutAfterRename = KeyboardConfigRepository.resolveActiveLayout(
                repository.load(), Orientation.PORTRAIT
        );
        assertEquals("Números", layoutAfterRename.findLayerById(created.getId()).getName());
        assertEquals(
                KeyAction.text("@"),
                layoutAfterRename.findLayerById(created.getId()).getAction("1", GestureType.CLICK)
        );

        assertTrue(repository.deleteLayer(Orientation.PORTRAIT, created.getId()));
        KeyboardLayoutConfig layoutAfterDelete = KeyboardConfigRepository.resolveActiveLayout(
                repository.load(), Orientation.PORTRAIT
        );
        assertEquals(1, layoutAfterDelete.getLayers().size());
        assertFalse(repository.deleteLayer(Orientation.PORTRAIT, layoutAfterDelete.getBaseLayerId()));
    }

    @Test
    public void addTrackpadLayerCreatesDefaultPanelAndSingleLayerSwitchButton() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        int buttonsBefore = layout.getButtons().size();

        LayerConfig trackpad = LayerManager.addLayer(layout, "Trackpad", LayerType.TRACKPAD);
        assertNotNull(trackpad);
        assertEquals(LayerType.TRACKPAD, trackpad.getType());
        assertTrue(trackpad.isTrackpad());
        assertEquals(TrackpadPanelConfig.defaultConfig(), trackpad.getTrackpadPanel());
        assertEquals(LayerConfig.defaultTrackpadSwitchButton(), trackpad.getTrackpadSwitchButton());

        String switchId = trackpad.getTrackpadSwitchButton().getId();
        assertEquals(1, trackpad.getButtonActions().size());
        assertEquals(
                KeyAction.layerSwitch("layer_base"),
                trackpad.getAction(switchId, GestureType.CLICK)
        );
        // Los botones de las capas normales no se alteran.
        assertEquals(buttonsBefore, layout.getButtons().size());
    }

    @Test
    public void deleteTargetLayerReassignsTrackpadSwitchButtonToRemainingBaseLayer() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        LayerConfig symbols = LayerManager.addLayer(layout, "Símbolos");
        LayerConfig trackpad = LayerManager.addLayer(layout, "Mouse", LayerType.TRACKPAD);
        assertNotNull(symbols);
        assertNotNull(trackpad);

        String switchId = trackpad.getTrackpadSwitchButton().getId();
        trackpad.setAction(switchId, GestureType.CLICK, KeyAction.layerSwitch(symbols.getId()));
        trackpad.setAction(switchId, GestureType.HOLD, KeyAction.layerSwitch(symbols.getId()));

        assertTrue(LayerManager.deleteLayer(layout, symbols.getId()));
        assertNull(layout.findLayerById(symbols.getId()));

        // El botón único de la capa trackpad se reasigna a la capa base para no quedar sin salida.
        assertEquals(
                KeyAction.layerSwitch("layer_base"),
                trackpad.getAction(switchId, GestureType.CLICK)
        );
        // Otros gestos huérfanos sí se limpian.
        assertEquals(KeyAction.none(), trackpad.getAction(switchId, GestureType.HOLD));
    }

    @Test
    public void updateTrackpadPanelAndSwitchButtonClampsBoundsAndIgnoresNormalLayers() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        LayerConfig trackpad = LayerManager.addLayer(layout, "Mouse", LayerType.TRACKPAD);
        assertNotNull(trackpad);

        assertFalse(LayerManager.updateTrackpadPanel(layout, "layer_base", 10, 20, 200, 150));
        assertFalse(LayerManager.updateTrackpadSwitchButton(layout, "layer_base", 10, 20, 60, 60));

        assertTrue(LayerManager.updateTrackpadPanel(layout, trackpad.getId(), 85, 310, 50, 999));
        TrackpadPanelConfig panel = trackpad.getTrackpadPanel();
        assertEquals(85, panel.getX());
        assertEquals(310, panel.getY());
        assertEquals(TrackpadPanelConfig.MIN_WIDTH_DP, panel.getWidthDp());
        assertEquals(TrackpadPanelConfig.MAX_HEIGHT_DP, panel.getHeightDp());

        assertTrue(LayerManager.updateTrackpadSwitchButton(layout, trackpad.getId(), 120, 90, 20, 300));
        ButtonConfig switchBtn = trackpad.getTrackpadSwitchButton();
        assertEquals(120, switchBtn.getX());
        assertEquals(90, switchBtn.getY());
        assertEquals(ButtonConfig.MIN_SIZE_DP, switchBtn.getWidthDp());
        assertEquals(ButtonConfig.MAX_SIZE_DP, switchBtn.getHeightDp());
    }

    @Test
    public void repositoryPersistsTrackpadLayerCreationAndGeometryUpdates() {
        SimpleInMemoryStorage storage = new SimpleInMemoryStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        LayerConfig created = repository.addLayer(Orientation.PORTRAIT, "Trackpad", LayerType.TRACKPAD);
        assertNotNull(created);
        assertEquals(LayerType.TRACKPAD, created.getType());

        assertTrue(repository.updateTrackpadPanel(
                Orientation.PORTRAIT, created.getId(), 70, 260, 300, 190
        ));
        assertTrue(repository.updateTrackpadSwitchButton(
                Orientation.PORTRAIT, created.getId(), 30, 110, 68, 64
        ));

        KeyboardLayoutConfig reloaded = KeyboardConfigRepository.resolveActiveLayout(
                repository.load(), Orientation.PORTRAIT
        );
        assertNotNull(reloaded);
        LayerConfig reloadedTrackpad = reloaded.findLayerById(created.getId());
        assertNotNull(reloadedTrackpad);
        assertEquals(LayerType.TRACKPAD, reloadedTrackpad.getType());
        assertEquals(new TrackpadPanelConfig(70, 260, 300, 190), reloadedTrackpad.getTrackpadPanel());
        ButtonConfig reloadedBtn = reloadedTrackpad.getTrackpadSwitchButton();
        assertNotNull(reloadedBtn);
        assertEquals(30, reloadedBtn.getX());
        assertEquals(110, reloadedBtn.getY());
        assertEquals(68, reloadedBtn.getWidthDp());
        assertEquals(64, reloadedBtn.getHeightDp());
        assertEquals(
                KeyAction.layerSwitch(reloaded.getBaseLayerId()),
                reloadedTrackpad.getAction(reloadedBtn.getId(), GestureType.CLICK)
        );
    }

    @Test
    public void layerConfigTrackpadButtonsValidateIdsAndReturnDefensiveCopies() {
        LayerConfig trackpad = new LayerConfig(
                "layer_tp",
                "Trackpad",
                null,
                LayerType.TRACKPAD,
                TrackpadPanelConfig.defaultConfig(),
                LayerConfig.defaultTrackpadSwitchButton()
        );
        assertTrue(trackpad.getTrackpadButtons().isEmpty());
        assertNull(trackpad.findTrackpadButton("tp_1"));

        ButtonConfig btn1 = new ButtonConfig("tp_1", 200, 16, 60, 46, null);
        ButtonConfig btn2 = new ButtonConfig("tp_2", 268, 16, 56, 46, null);
        List<ButtonConfig> source = new ArrayList<>(Arrays.asList(btn1, btn2));
        trackpad.setTrackpadButtons(source);

        // Mutar la lista o el objeto original no altera el estado interno.
        btn1.setX(999);
        source.clear();
        assertEquals(2, trackpad.getTrackpadButtons().size());
        assertEquals(200, trackpad.findTrackpadButton("tp_1").getX());

        // Mutar la copia devuelta por getTrackpadButtons/findTrackpadButton no altera el estado interno.
        trackpad.getTrackpadButtons().get(0).setX(888);
        trackpad.findTrackpadButton("tp_1").setY(777);
        assertEquals(200, trackpad.findTrackpadButton("tp_1").getX());
        assertEquals(16, trackpad.findTrackpadButton("tp_1").getY());

        // Rechaza id trackpad_switch sin alterar la lista actual.
        try {
            trackpad.setTrackpadButtons(Collections.singletonList(
                    new ButtonConfig(LayerConfig.TRACKPAD_SWITCH_BUTTON_ID, 10, 10)
            ));
            fail("Expected IllegalArgumentException for trackpad_switch id");
        } catch (IllegalArgumentException expected) {
            assertEquals(2, trackpad.getTrackpadButtons().size());
        }

        // Rechaza ids duplicados sin alterar la lista actual.
        try {
            trackpad.setTrackpadButtons(Arrays.asList(
                    new ButtonConfig("dup", 10, 10),
                    new ButtonConfig("dup", 20, 20)
            ));
            fail("Expected IllegalArgumentException for duplicate id");
        } catch (IllegalArgumentException expected) {
            assertEquals(2, trackpad.getTrackpadButtons().size());
        }

        // Rechaza elemento null.
        try {
            trackpad.setTrackpadButtons(Collections.singletonList((ButtonConfig) null));
            fail("Expected IllegalArgumentException for null button");
        } catch (IllegalArgumentException expected) {
            assertEquals(2, trackpad.getTrackpadButtons().size());
        }
    }

    @Test
    public void updateTrackpadButtonsAndDeleteLayerRemovesButtons() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        LayerConfig trackpad = LayerManager.addLayer(layout, "Trackpad", LayerType.TRACKPAD);
        assertNotNull(trackpad);

        List<ButtonConfig> validButtons = Arrays.asList(
                new ButtonConfig("tp_copy", 200, 16, 60, 46, null),
                new ButtonConfig("tp_enter", 234, 80, 72, 56, null)
        );
        // En capa normal se rechaza.
        assertFalse(LayerManager.updateTrackpadButtons(layout, "layer_base", validButtons));

        // En capa trackpad se guarda bien.
        assertTrue(LayerManager.updateTrackpadButtons(layout, trackpad.getId(), validButtons));
        assertEquals(2, trackpad.getTrackpadButtons().size());
        assertNotNull(trackpad.findTrackpadButton("tp_copy"));

        // Rechaza trackpad_switch o repetidos sin perder los válidos previos.
        assertFalse(LayerManager.updateTrackpadButtons(
                layout,
                trackpad.getId(),
                Collections.singletonList(new ButtonConfig(LayerConfig.TRACKPAD_SWITCH_BUTTON_ID, 10, 10))
        ));
        assertFalse(LayerManager.updateTrackpadButtons(
                layout,
                trackpad.getId(),
                Arrays.asList(new ButtonConfig("x", 10, 10), new ButtonConfig("x", 30, 30))
        ));
        assertEquals(2, trackpad.getTrackpadButtons().size());

        // Al borrar la capa Trackpad, se borra con todos sus botones.
        assertTrue(LayerManager.deleteLayer(layout, trackpad.getId()));
        assertNull(layout.findLayerById(trackpad.getId()));
    }

    @Test
    public void addNormalLayerCopiesButtonsIndependentlyFromSourceLayer() {
        KeyboardLayoutConfig layout = createDefaultLayout();
        LayerConfig base = layout.findLayerById("layer_base");
        assertNotNull(base);
        base.setButtons(Arrays.asList(
                new ButtonConfig("1", 40, 200, 60, 60, null),
                new ButtonConfig("2", 180, 200, 72, 60, null)
        ));

        LayerConfig extra = LayerManager.addLayer(layout, "Extra");
        assertNotNull(extra);
        assertEquals(2, extra.getButtons().size());
        assertEquals(40, extra.findButtonById("1").getX());
        assertEquals(180, extra.findButtonById("2").getX());
        assertTrue(extra.getButtonActions().isEmpty());

        // Editar o borrar botones en la capa nueva no afecta la capa origen.
        assertTrue(extra.removeButton("2"));
        ButtonConfig edited = extra.findButtonById("1");
        edited.setX(300);
        extra.setButtons(Collections.singletonList(edited));

        assertEquals(2, base.getButtons().size());
        assertEquals(40, base.findButtonById("1").getX());
        assertEquals(180, base.findButtonById("2").getX());

        // Crear desde una capa origen específica copia sus botones, no los de base.
        LayerConfig fromExtra = LayerManager.addLayer(
                layout,
                "Desde Extra",
                LayerType.NORMAL,
                extra.getId()
        );
        assertNotNull(fromExtra);
        assertEquals(1, fromExtra.getButtons().size());
        assertEquals(300, fromExtra.findButtonById("1").getX());

        // Crear capa TRACKPAD no copia botones normales.
        LayerConfig trackpad = LayerManager.addLayer(layout, "Trackpad", LayerType.TRACKPAD);
        assertNotNull(trackpad);
        assertTrue(trackpad.getButtons().isEmpty());
    }

    @Test
    public void layerConfigButtonsValidateAndReturnDefensiveCopies() {
        LayerConfig layer = new LayerConfig("layer_1", "Capa 1");
        assertTrue(layer.getButtons().isEmpty());
        assertNull(layer.findButtonById("1"));

        ButtonConfig btn1 = new ButtonConfig("1", 50, 120, 60, 60, null);
        assertTrue(layer.addButton(btn1));
        assertFalse(layer.addButton(new ButtonConfig("1", 90, 90)));
        btn1.setX(999);
        assertEquals(50, layer.findButtonById("1").getX());

        layer.getButtons().get(0).setY(888);
        assertEquals(120, layer.findButtonById("1").getY());

        try {
            layer.setButtons(Arrays.asList(
                    new ButtonConfig("dup", 10, 10),
                    new ButtonConfig("dup", 20, 20)
            ));
            fail("Expected IllegalArgumentException for duplicate button id");
        } catch (IllegalArgumentException expected) {
            assertEquals(1, layer.getButtons().size());
            assertNotNull(layer.findButtonById("1"));
        }

        LayerConfig copy = layer.copy();
        assertEquals(layer, copy);
        assertTrue(copy.removeButton("1"));
        assertEquals(1, layer.getButtons().size());
        assertTrue(copy.getButtons().isEmpty());
        assertNotEquals(layer, copy);
    }
}
