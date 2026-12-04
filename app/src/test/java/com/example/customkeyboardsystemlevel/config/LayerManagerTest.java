package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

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
}
