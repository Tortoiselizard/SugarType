package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LayoutManagerTest {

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

    private KeyboardConfig createDefaultConfig() {
        return new LegacyConfigMigrator().createDefaultConfig();
    }

    @Test
    public void addLayout_createsIndependentLayoutWithUniqueIdAndActivatesOnlyThatOrientation() {
        KeyboardConfig config = createDefaultConfig();
        String originalLandscapeActive = config.getActiveLayoutId(Orientation.LANDSCAPE);

        KeyboardLayoutConfig oneFinger = LayoutManager.addLayout(config, Orientation.PORTRAIT, "  1 dedo ");
        assertNotNull(oneFinger);
        assertEquals("1 dedo", oneFinger.getName());
        assertEquals(Orientation.PORTRAIT, oneFinger.getOrientation());
        assertEquals(1, oneFinger.getButtons().size());
        assertEquals("1", oneFinger.getButtons().get(0).getId());
        assertEquals(ButtonConfig.DEFAULT_WIDTH_DP, oneFinger.getButtons().get(0).getWidthDp());
        assertEquals(ButtonConfig.DEFAULT_HEIGHT_DP, oneFinger.getButtons().get(0).getHeightDp());
        assertEquals(1, oneFinger.getLayers().size());
        assertEquals("Base", oneFinger.getBaseLayer().getName());
        assertEquals(ButtonStyle.defaultTranslucent(), oneFinger.getDefaultStyle());

        assertEquals(oneFinger.getId(), config.getActiveLayoutId(Orientation.PORTRAIT));
        assertEquals(originalLandscapeActive, config.getActiveLayoutId(Orientation.LANDSCAPE));

        KeyboardLayoutConfig duplicateName = LayoutManager.addLayout(config, Orientation.PORTRAIT, "1 dedo");
        assertNotNull(duplicateName);
        assertNotEquals(oneFinger.getId(), duplicateName.getId());
        assertEquals(3, config.getLayoutsForOrientation(Orientation.PORTRAIT).size());
        assertEquals(1, config.getLayoutsForOrientation(Orientation.LANDSCAPE).size());
    }

    @Test
    public void addLayout_rejectsBlankName() {
        KeyboardConfig config = createDefaultConfig();
        assertNull(LayoutManager.addLayout(config, Orientation.PORTRAIT, ""));
        assertNull(LayoutManager.addLayout(config, Orientation.PORTRAIT, "   "));
        assertNull(LayoutManager.addLayout(config, Orientation.PORTRAIT, null));
        assertEquals(1, config.getLayoutsForOrientation(Orientation.PORTRAIT).size());
    }

    @Test
    public void renameLayout_preservesIdButtonsStyleAndLayersAndRejectsEmpty() {
        KeyboardConfig config = createDefaultConfig();
        KeyboardLayoutConfig created = LayoutManager.addLayout(config, Orientation.PORTRAIT, "1 dedo");
        assertNotNull(created);
        created.addButton(new ButtonConfig("2", 50, 250));
        LayerConfig symbols = LayerManager.addLayer(created, "Símbolos");
        assertNotNull(symbols);
        symbols.setAction("1", GestureType.CLICK, KeyAction.text("@"));

        assertFalse(LayoutManager.renameLayout(config, created.getId(), "   "));
        assertEquals("1 dedo", created.getName());

        assertTrue(LayoutManager.renameLayout(config, created.getId(), "Una mano"));
        KeyboardLayoutConfig renamed = config.findLayoutById(created.getId());
        assertNotNull(renamed);
        assertEquals("Una mano", renamed.getName());
        assertEquals(2, renamed.getButtons().size());
        assertEquals(2, renamed.getLayers().size());
        assertEquals("@", renamed.findLayerById(symbols.getId()).getAction("1", GestureType.CLICK).getValue());
    }

    @Test
    public void setActiveLayout_switchesOrientationIndependently() {
        KeyboardConfig config = createDefaultConfig();
        KeyboardLayoutConfig portraitSecond = LayoutManager.addLayout(config, Orientation.PORTRAIT, "2 dedos");
        KeyboardLayoutConfig landscapeSecond = LayoutManager.addLayout(config, Orientation.LANDSCAPE, "Juegos");
        assertNotNull(portraitSecond);
        assertNotNull(landscapeSecond);

        assertTrue(LayoutManager.setActiveLayout(config, Orientation.PORTRAIT, LegacyConfigMigrator.DEFAULT_PORTRAIT_LAYOUT_ID));
        assertEquals(LegacyConfigMigrator.DEFAULT_PORTRAIT_LAYOUT_ID, config.getActiveLayoutId(Orientation.PORTRAIT));
        assertEquals(landscapeSecond.getId(), config.getActiveLayoutId(Orientation.LANDSCAPE));

        // Cannot activate a portrait layout as landscape active layout
        assertFalse(LayoutManager.setActiveLayout(config, Orientation.LANDSCAPE, portraitSecond.getId()));
        assertEquals(landscapeSecond.getId(), config.getActiveLayoutId(Orientation.LANDSCAPE));
    }

    @Test
    public void deleteLayout_blocksLastLayoutPerOrientation() {
        KeyboardConfig config = createDefaultConfig();
        assertFalse(LayoutManager.canDeleteLayout(config, Orientation.PORTRAIT));
        assertFalse(LayoutManager.canDeleteLayout(config, Orientation.LANDSCAPE));

        assertFalse(LayoutManager.deleteLayout(
                config,
                Orientation.PORTRAIT,
                LegacyConfigMigrator.DEFAULT_PORTRAIT_LAYOUT_ID
        ));
        assertEquals(1, config.getLayoutsForOrientation(Orientation.PORTRAIT).size());
    }

    @Test
    public void deleteLayout_reassignsActiveWhenDeletingActiveAndKeepsOtherOrientationUntouched() {
        KeyboardConfig config = createDefaultConfig();
        String landscapeActiveBefore = config.getActiveLayoutId(Orientation.LANDSCAPE);

        KeyboardLayoutConfig secondPortrait = LayoutManager.addLayout(config, Orientation.PORTRAIT, "2 dedos");
        assertNotNull(secondPortrait);
        assertEquals(secondPortrait.getId(), config.getActiveLayoutId(Orientation.PORTRAIT));
        assertTrue(LayoutManager.canDeleteLayout(config, Orientation.PORTRAIT));

        assertTrue(LayoutManager.deleteLayout(config, Orientation.PORTRAIT, secondPortrait.getId()));
        List<KeyboardLayoutConfig> remainingPortrait = config.getLayoutsForOrientation(Orientation.PORTRAIT);
        assertEquals(1, remainingPortrait.size());
        assertEquals(remainingPortrait.get(0).getId(), config.getActiveLayoutId(Orientation.PORTRAIT));
        assertEquals(landscapeActiveBefore, config.getActiveLayoutId(Orientation.LANDSCAPE));
    }

    @Test
    public void repositoryPersistsLayoutOperationsAcrossReloads() {
        SimpleInMemoryStorage storage = new SimpleInMemoryStorage();
        KeyboardConfigRepository repository = new KeyboardConfigRepository(storage);

        KeyboardLayoutConfig oneFinger = repository.addLayout(Orientation.PORTRAIT, "1 dedo");
        KeyboardLayoutConfig landscapeGame = repository.addLayout(Orientation.LANDSCAPE, "Juegos");
        assertNotNull(oneFinger);
        assertNotNull(landscapeGame);
        assertTrue(repository.renameLayout(oneFinger.getId(), "Una mano"));
        assertTrue(repository.setActiveLayout(Orientation.PORTRAIT, oneFinger.getId()));

        KeyboardConfig reloaded = repository.load();
        assertEquals(2, reloaded.getLayoutsForOrientation(Orientation.PORTRAIT).size());
        assertEquals(2, reloaded.getLayoutsForOrientation(Orientation.LANDSCAPE).size());
        assertEquals("Una mano", reloaded.getActiveLayout(Orientation.PORTRAIT).getName());
        assertEquals("Juegos", reloaded.getActiveLayout(Orientation.LANDSCAPE).getName());

        assertTrue(repository.deleteLayout(Orientation.LANDSCAPE, landscapeGame.getId()));
        KeyboardConfig afterDelete = repository.load();
        assertEquals(1, afterDelete.getLayoutsForOrientation(Orientation.LANDSCAPE).size());
        assertEquals("Una mano", afterDelete.getActiveLayout(Orientation.PORTRAIT).getName());
    }
}
