package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ConfigImportExportTest {

    private static final class InMemoryConfigStorage implements ConfigStorage {
        private String configJson;
        private int migratedVersion;
        private int saveCount;

        @Override
        public String getConfigJson() {
            return configJson;
        }

        @Override
        public void saveConfigJson(String json) {
            this.configJson = json;
            this.saveCount++;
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
        public int getLegacyButtonX(int buttonNumber, int defaultValue) {
            return defaultValue;
        }

        @Override
        public boolean hasLegacyButtonY(int buttonNumber) {
            return false;
        }

        @Override
        public int getLegacyButtonY(int buttonNumber, int defaultValue) {
            return defaultValue;
        }
    }

    private KeyboardConfig buildRichConfig() {
        ButtonStyle portraitDefaultStyle = new ButtonStyle(0x112233, 180, 0xAABBCC, 220, 2);
        ButtonStyle buttonOverrideStyle = new ButtonStyle(0x445566, 255, 0xFF00AA, 200, 3);
        ButtonStyle landscapeDefaultStyle = new ButtonStyle(0x102030, 150, 0xDDEEFF, 190, 1);

        ButtonConfig pBtn1 = new ButtonConfig("1", 45, 210, 76, 68, buttonOverrideStyle);
        ButtonConfig pBtn2 = new ButtonConfig("2", 180, 210, 60, 60, null);

        LayerConfig pBase = new LayerConfig("base", "Base");
        pBase.setAction("1", GestureType.CLICK, KeyAction.text("hola"));
        pBase.setAction("1", GestureType.HOLD, KeyAction.key("ENTER"));
        pBase.setAction("1", GestureType.LEFT, KeyAction.modifier("SHIFT"));
        pBase.setAction("1", GestureType.RIGHT, KeyAction.layerSwitch("symbols"));
        pBase.setAction("1", GestureType.UP, KeyAction.none());
        pBase.setAction("2", GestureType.DOWN_LEFT, KeyAction.text("!"));
        pBase.setAction("2", GestureType.UP_RIGHT, KeyAction.key("DEL"));

        LayerConfig pSymbols = new LayerConfig("symbols", "Símbolos");
        pSymbols.setAction("1", GestureType.CLICK, KeyAction.text("@"));
        pSymbols.setAction("1", GestureType.DOWN_RIGHT, KeyAction.layerSwitch("base"));

        KeyboardLayoutConfig portraitMain = new KeyboardLayoutConfig(
                "portrait_main",
                "Vertical Principal",
                Orientation.PORTRAIT,
                portraitDefaultStyle,
                Arrays.asList(pBtn1, pBtn2),
                Arrays.asList(pBase, pSymbols),
                "base"
        );

        KeyboardLayoutConfig portraitAlt = new KeyboardLayoutConfig(
                "portrait_alt",
                "Vertical Gaming",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(new ButtonConfig("1", 12, 130, 80, 80, null)),
                Collections.singletonList(new LayerConfig("base", "Base")),
                "base"
        );

        LayerConfig lBase = new LayerConfig("base", "Base");
        lBase.setAction("1", GestureType.CLICK, KeyAction.text("w"));
        lBase.setAction("1", GestureType.UP, KeyAction.modifier("CTRL"));

        KeyboardLayoutConfig landscapeMain = new KeyboardLayoutConfig(
                "landscape_main",
                "Horizontal Principal",
                Orientation.LANDSCAPE,
                landscapeDefaultStyle,
                Collections.singletonList(new ButtonConfig("1", 30, 90, 90, 56, buttonOverrideStyle)),
                Collections.singletonList(lBase),
                "base"
        );

        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "portrait_main");
        activeIds.put(Orientation.LANDSCAPE, "landscape_main");

        return new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Arrays.asList(portraitMain, portraitAlt, landscapeMain),
                activeIds
        );
    }

    @Test
    public void roundTripExportAndImportPreservesFullConfiguration() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();
        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        // Pretty print con saltos de línea y sangría de 2 espacios.
        assertTrue(exportedJson.contains("\n"));
        assertTrue(exportedJson.contains("  \"schemaVersion\""));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);

        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(ConfigImportExport.ErrorCode.NONE, result.getErrorCode());
        assertNull(result.getErrorMessage());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        assertEquals(original, reloaded);

        KeyboardLayoutConfig loadedPortrait = reloaded.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(loadedPortrait);
        assertEquals("portrait_main", loadedPortrait.getId());
        assertEquals(2, loadedPortrait.getButtons().size());
        assertEquals(2, loadedPortrait.getLayers().size());

        ButtonConfig loadedBtn1 = loadedPortrait.findButtonById("1");
        assertNotNull(loadedBtn1);
        assertEquals(45, loadedBtn1.getX());
        assertEquals(210, loadedBtn1.getY());
        assertEquals(76, loadedBtn1.getWidthDp());
        assertEquals(68, loadedBtn1.getHeightDp());
        assertNotNull(loadedBtn1.getStyleOverride());

        LayerConfig loadedBase = loadedPortrait.findLayerById("base");
        assertNotNull(loadedBase);
        assertEquals(KeyAction.text("hola"), loadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.key("ENTER"), loadedBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.modifier("SHIFT"), loadedBase.getAction("1", GestureType.LEFT));
        assertEquals(KeyAction.layerSwitch("symbols"), loadedBase.getAction("1", GestureType.RIGHT));
        assertEquals(KeyAction.none(), loadedBase.getAction("1", GestureType.UP));
        assertEquals(KeyAction.text("!"), loadedBase.getAction("2", GestureType.DOWN_LEFT));
        assertEquals(KeyAction.key("DEL"), loadedBase.getAction("2", GestureType.UP_RIGHT));

        KeyboardLayoutConfig loadedLandscape = reloaded.getActiveLayout(Orientation.LANDSCAPE);
        assertNotNull(loadedLandscape);
        assertEquals("landscape_main", loadedLandscape.getId());
        assertEquals(KeyAction.modifier("CTRL"),
                loadedLandscape.getBaseLayer().getAction("1", GestureType.UP));
    }

    @Test
    public void rejectsInvalidInputsWithoutAlteringSavedConfig() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);
        KeyboardConfig existing = buildRichConfig();
        repo.save(existing);
        String savedJsonBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;

        // 1. Nulo y vacío
        assertRejected(repo, null, ConfigImportExport.ErrorCode.EMPTY_INPUT);
        assertRejected(repo, "", ConfigImportExport.ErrorCode.EMPTY_INPUT);
        assertRejected(repo, "   \n\t  ", ConfigImportExport.ErrorCode.EMPTY_INPUT);

        // 2. JSON mal formado, array raíz y basura al final
        assertRejected(repo, "{mal formado", ConfigImportExport.ErrorCode.INVALID_JSON);
        assertRejected(repo, "[1, 2, 3]", ConfigImportExport.ErrorCode.INVALID_JSON);
        assertRejected(repo, "{\"schemaVersion\": 1} extra", ConfigImportExport.ErrorCode.INVALID_JSON);

        // 3. schemaVersion ausente, cero, negativo, futuro o tipo incorrecto
        assertRejected(repo, "{\"layouts\": []}", ConfigImportExport.ErrorCode.UNSUPPORTED_SCHEMA_VERSION);
        assertRejected(repo, "{\"schemaVersion\": 0, \"layouts\": []}",
                ConfigImportExport.ErrorCode.UNSUPPORTED_SCHEMA_VERSION);
        assertRejected(repo, "{\"schemaVersion\": -1, \"layouts\": []}",
                ConfigImportExport.ErrorCode.UNSUPPORTED_SCHEMA_VERSION);
        assertRejected(repo,
                "{\"schemaVersion\": " + (KeyboardConfig.CURRENT_SCHEMA_VERSION + 1) + ", \"layouts\": []}",
                ConfigImportExport.ErrorCode.UNSUPPORTED_SCHEMA_VERSION);
        assertRejected(repo, "{\"schemaVersion\": \"1\", \"layouts\": []}",
                ConfigImportExport.ErrorCode.UNSUPPORTED_SCHEMA_VERSION);
        assertRejected(repo, "{\"schemaVersion\": 1.5, \"layouts\": []}",
                ConfigImportExport.ErrorCode.UNSUPPORTED_SCHEMA_VERSION);

        // 4. Sin distribuciones válidas
        assertRejected(repo, "{\"schemaVersion\": 1}", ConfigImportExport.ErrorCode.NO_VALID_LAYOUTS);
        assertRejected(repo, "{\"schemaVersion\": 1, \"layouts\": []}",
                ConfigImportExport.ErrorCode.NO_VALID_LAYOUTS);
        assertRejected(repo, "{\"schemaVersion\": 1, \"layouts\": \"invalido\"}",
                ConfigImportExport.ErrorCode.NO_VALID_LAYOUTS);

        // 5. Estructura inválida en distribuciones (sin capas, orientación inválida, IDs duplicados, tipos malos)
        String layoutWithoutLayers = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"p1\", \"orientation\": \"PORTRAIT\", \"buttons\": [], \"layers\": []"
                + "}]}";
        assertRejected(repo, layoutWithoutLayers, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);

        String layoutInvalidOrientation = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"p1\", \"orientation\": \"DIAGONAL\", \"layers\": [{\"id\": \"base\"}]"
                + "}]}";
        assertRejected(repo, layoutInvalidOrientation, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);

        String duplicateLayoutIds = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": ["
                + "  {\"id\": \"dup\", \"orientation\": \"PORTRAIT\", \"layers\": [{\"id\": \"base\"}]},"
                + "  {\"id\": \"dup\", \"orientation\": \"LANDSCAPE\", \"layers\": [{\"id\": \"base\"}]}"
                + "]}";
        assertRejected(repo, duplicateLayoutIds, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);

        String duplicateLayerIds = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + "  \"layers\": [{\"id\": \"base\"}, {\"id\": \"base\"}]"
                + "}]}";
        assertRejected(repo, duplicateLayerIds, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);

        String invalidButtonCoord = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + "  \"buttons\": [{\"id\": \"1\", \"x\": \"no_num\"}],"
                + "  \"layers\": [{\"id\": \"base\"}]"
                + "}]}";
        assertRejected(repo, invalidButtonCoord, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);

        // 6. Archivo mayor a 1 MB (ASCII y multibyte UTF-8)
        StringBuilder oversizedAscii = new StringBuilder(ConfigImportExport.MAX_IMPORT_BYTES + 64);
        oversizedAscii.append("{\"schemaVersion\":1,\"padding\":\"");
        while (oversizedAscii.length() <= ConfigImportExport.MAX_IMPORT_BYTES + 10) {
            oversizedAscii.append('a');
        }
        oversizedAscii.append("\"}");
        assertRejected(repo, oversizedAscii.toString(), ConfigImportExport.ErrorCode.FILE_TOO_LARGE);

        // Caracteres multibyte (3 bytes por carácter en UTF-8): length < 1 MB pero bytes UTF-8 > 1 MB.
        int multiByteChars = (ConfigImportExport.MAX_IMPORT_BYTES / 3) + 100;
        assertTrue(multiByteChars < ConfigImportExport.MAX_IMPORT_BYTES);
        StringBuilder oversizedUtf8 = new StringBuilder(multiByteChars + 64);
        oversizedUtf8.append("{\"schemaVersion\":1,\"padding\":\"");
        for (int i = 0; i < multiByteChars; i++) {
            oversizedUtf8.append('\u20AC'); // '€' = 3 bytes en UTF-8
        }
        oversizedUtf8.append("\"}");
        assertTrue(oversizedUtf8.length() < ConfigImportExport.MAX_IMPORT_BYTES);
        assertTrue(oversizedUtf8.toString().getBytes(StandardCharsets.UTF_8).length
                > ConfigImportExport.MAX_IMPORT_BYTES);
        assertRejected(repo, oversizedUtf8.toString(), ConfigImportExport.ErrorCode.FILE_TOO_LARGE);

        // Confirmar que nunca se tocó el almacenamiento ni se alteró la configuración guardada.
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedJsonBefore, storage.getConfigJson());
        assertEquals(existing, repo.load());
    }

    @Test
    public void normalizesMissingOrientationAndInvalidActiveLayoutIds() {
        // Solo trae una distribución PORTRAIT y activeLayoutIds apunta a un ID inexistente.
        String portraitOnlyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"no_existe\", \"LANDSCAPE\": \"tampoco\"},"
                + "\"layouts\": [{"
                + "  \"id\": \"mi_vertical\","
                + "  \"name\": \"Mi Vertical\","
                + "  \"orientation\": \"PORTRAIT\","
                + "  \"buttons\": [{\"id\": \"1\", \"x\": 10, \"y\": 20}],"
                + "  \"layers\": [{\"id\": \"base\", \"name\": \"Base\"}]"
                + "}]}";

        ConfigImportExport.ImportResult result = ConfigImportExport.parseAndValidate(portraitOnlyJson);
        assertTrue(result.isSuccess());

        KeyboardConfig config = result.getConfig();
        assertNotNull(config);
        assertEquals("mi_vertical", config.getActiveLayoutId(Orientation.PORTRAIT));
        assertNotNull(config.getActiveLayout(Orientation.PORTRAIT));
        assertNotNull(config.getActiveLayout(Orientation.LANDSCAPE));
        assertEquals(Orientation.LANDSCAPE, config.getActiveLayout(Orientation.LANDSCAPE).getOrientation());
        assertEquals(
                config.getActiveLayout(Orientation.LANDSCAPE).getId(),
                config.getActiveLayoutId(Orientation.LANDSCAPE)
        );
    }

    @Test
    public void normalizesMissingPortraitEvenIfDefaultIdCollides() {
        // Solo trae una distribución LANDSCAPE cuyo ID coincide con DEFAULT_PORTRAIT_LAYOUT_ID.
        String landscapeOnlyCollidingId = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"" + LegacyConfigMigrator.DEFAULT_PORTRAIT_LAYOUT_ID + "\","
                + "  \"name\": \"Horizontal Rara\","
                + "  \"orientation\": \"LANDSCAPE\","
                + "  \"buttons\": [{\"id\": \"1\", \"x\": 10, \"y\": 20}],"
                + "  \"layers\": [{\"id\": \"base\", \"name\": \"Base\"}]"
                + "}]}";

        ConfigImportExport.ImportResult result =
                ConfigImportExport.parseAndValidate(landscapeOnlyCollidingId);
        assertTrue(result.isSuccess());

        KeyboardConfig config = result.getConfig();
        assertNotNull(config);
        assertEquals(2, config.getLayouts().size());
        assertNotNull(config.getActiveLayout(Orientation.PORTRAIT));
        assertNotNull(config.getActiveLayout(Orientation.LANDSCAPE));
        assertEquals(
                LegacyConfigMigrator.DEFAULT_PORTRAIT_LAYOUT_ID,
                config.getActiveLayoutId(Orientation.LANDSCAPE)
        );
        assertFalse(LegacyConfigMigrator.DEFAULT_PORTRAIT_LAYOUT_ID.equals(
                config.getActiveLayoutId(Orientation.PORTRAIT)));
    }

    @Test
    public void errorMessagesAndToStringNeverLeakSecretJsonContent() {
        String secret = "MI_TEXTO_CONFIDENCIAL_987654321";

        ConfigImportExport.ImportResult brokenJsonResult =
                ConfigImportExport.parseAndValidate("{\"texto\": \"" + secret + "\"");
        assertFalse(brokenJsonResult.isSuccess());
        assertFalse(brokenJsonResult.getErrorMessage().contains(secret));
        assertFalse(brokenJsonResult.toString().contains(secret));

        String badStructureWithSecret = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"" + secret + "\","
                + "  \"orientation\": \"INVALIDA\","
                + "  \"layers\": [{\"id\": \"base\"}]"
                + "}]}";
        ConfigImportExport.ImportResult badStructureResult =
                ConfigImportExport.parseAndValidate(badStructureWithSecret);
        assertFalse(badStructureResult.isSuccess());
        assertFalse(badStructureResult.getErrorMessage().contains(secret));
        assertFalse(badStructureResult.toString().contains(secret));

        // Incluso en resultado exitoso, toString() nunca expone los textos de las teclas.
        KeyboardConfig config = buildRichConfig();
        String exported = ConfigImportExport.exportConfig(config);
        ConfigImportExport.ImportResult okResult = ConfigImportExport.parseAndValidate(exported);
        assertTrue(okResult.isSuccess());
        assertFalse(okResult.toString().contains("hola"));
    }

    @Test
    public void legacyJsonWithoutAnimationFieldDefaultsToTrueWithoutAlteringLayoutsOrButtons() {
        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"p_legacy\", \"LANDSCAPE\": \"l_legacy\"},"
                + "\"layouts\": ["
                + "  {"
                + "    \"id\": \"p_legacy\","
                + "    \"name\": \"Vertical Vieja\","
                + "    \"orientation\": \"PORTRAIT\","
                + "    \"baseLayerId\": \"base\","
                + "    \"buttons\": [{\"id\": \"1\", \"x\": 25, \"y\": 110, \"widthDp\": 64, \"heightDp\": 64}],"
                + "    \"layers\": [{\"id\": \"base\", \"name\": \"Base\", \"buttonActions\": {\"1\": {\"CLICK\": {\"type\": \"TEXT\", \"value\": \"ok\"}}}}]"
                + "  },"
                + "  {"
                + "    \"id\": \"l_legacy\","
                + "    \"name\": \"Horizontal Vieja\","
                + "    \"orientation\": \"LANDSCAPE\","
                + "    \"baseLayerId\": \"base\","
                + "    \"buttons\": [{\"id\": \"1\", \"x\": 10, \"y\": 40}],"
                + "    \"layers\": [{\"id\": \"base\", \"name\": \"Base\"}]"
                + "  }"
                + "]}";

        KeyboardConfig fromSerializer = KeyboardConfigSerializer.fromJson(legacyJson);
        assertTrue(fromSerializer.isFloatingButtonAnimationEnabled());
        assertEquals(2, fromSerializer.getLayouts().size());
        assertEquals(KeyAction.text("ok"),
                fromSerializer.getActiveLayout(Orientation.PORTRAIT)
                        .getBaseLayer().getAction("1", GestureType.CLICK));

        ConfigImportExport.ImportResult importResult = ConfigImportExport.parseAndValidate(legacyJson);
        assertTrue(importResult.isSuccess());
        KeyboardConfig imported = importResult.getConfig();
        assertNotNull(imported);
        assertTrue(imported.isFloatingButtonAnimationEnabled());
        assertEquals(2, imported.getLayouts().size());
        ButtonConfig btn1 = imported.getActiveLayout(Orientation.PORTRAIT).findButtonById("1");
        assertNotNull(btn1);
        assertEquals(25, btn1.getX());
        assertEquals(110, btn1.getY());
        assertEquals(64, btn1.getWidthDp());
        assertEquals(KeyAction.text("ok"),
                imported.getActiveLayout(Orientation.PORTRAIT)
                        .getBaseLayer().getAction("1", GestureType.CLICK));
    }

    @Test
    public void roundTripExportAndImportPreservesFloatingButtonAnimationFlag() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);

        // 1. Guardar y exportar con animación apagada (false)
        KeyboardConfig disabledConfig = buildRichConfig();
        disabledConfig.setFloatingButtonAnimationEnabled(false);
        sourceRepo.save(disabledConfig);

        String exportedDisabled = sourceRepo.exportConfigJson();
        assertTrue(exportedDisabled.contains("\"floatingButtonAnimationEnabled\": false"));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult disabledResult = targetRepo.importConfigJson(exportedDisabled);
        assertTrue(disabledResult.isSuccess());
        assertFalse(disabledResult.getConfig().isFloatingButtonAnimationEnabled());
        assertFalse(targetRepo.load().isFloatingButtonAnimationEnabled());
        assertEquals(disabledConfig, targetRepo.load());

        // 2. Guardar y exportar con animación encendida (true)
        KeyboardConfig enabledConfig = buildRichConfig();
        enabledConfig.setFloatingButtonAnimationEnabled(true);
        sourceRepo.save(enabledConfig);

        String exportedEnabled = sourceRepo.exportConfigJson();
        assertTrue(exportedEnabled.contains("\"floatingButtonAnimationEnabled\": true"));

        ConfigImportExport.ImportResult enabledResult = targetRepo.importConfigJson(exportedEnabled);
        assertTrue(enabledResult.isSuccess());
        assertTrue(enabledResult.getConfig().isFloatingButtonAnimationEnabled());
        assertTrue(targetRepo.load().isFloatingButtonAnimationEnabled());
        assertEquals(enabledConfig, targetRepo.load());
    }

    @Test
    public void rejectsInvalidFloatingButtonAnimationFieldTypeWithoutLeakingOrAlteringConfig() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);
        KeyboardConfig existing = buildRichConfig();
        existing.setFloatingButtonAnimationEnabled(false);
        repo.save(existing);
        String savedJsonBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;

        String secret = "SECRETO_ANIM_991122";
        String baseLayouts = "\"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\", \"layers\": [{\"id\": \"base\"}]}]";

        String withString = "{\"schemaVersion\": 1, \"floatingButtonAnimationEnabled\": \"" + secret + "\", " + baseLayouts + "}";
        String withNumber = "{\"schemaVersion\": 1, \"floatingButtonAnimationEnabled\": 1, " + baseLayouts + "}";
        String withObject = "{\"schemaVersion\": 1, \"floatingButtonAnimationEnabled\": {}, " + baseLayouts + "}";
        String withArray = "{\"schemaVersion\": 1, \"floatingButtonAnimationEnabled\": [true], " + baseLayouts + "}";

        for (String badInput : new String[]{withString, withNumber, withObject, withArray}) {
            ConfigImportExport.ImportResult result = repo.importConfigJson(badInput);
            assertFalse(result.isSuccess());
            assertEquals(ConfigImportExport.ErrorCode.INVALID_STRUCTURE, result.getErrorCode());
            assertNotNull(result.getErrorMessage());
            assertFalse(result.getErrorMessage().contains(secret));
            assertFalse(result.toString().contains(secret));
            assertNull(result.getConfig());
        }

        // La configuración guardada permanece intacta.
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedJsonBefore, storage.getConfigJson());
        assertEquals(existing, repo.load());

        // Si el campo es null explícito, se trata como ausente y toma el valor por defecto true.
        String withNull = "{\"schemaVersion\": 1, \"floatingButtonAnimationEnabled\": null, " + baseLayouts + "}";
        ConfigImportExport.ImportResult nullResult = ConfigImportExport.parseAndValidate(withNull);
        assertTrue(nullResult.isSuccess());
        assertTrue(nullResult.getConfig().isFloatingButtonAnimationEnabled());
    }

    @Test
    public void legacyJsonWithoutUserWordLearningFieldDefaultsToTrueWithoutAlteringLayoutsOrButtons() {
        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"floatingButtonAnimationEnabled\": false,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"p_legacy\", \"LANDSCAPE\": \"l_legacy\"},"
                + "\"layouts\": ["
                + "  {"
                + "    \"id\": \"p_legacy\","
                + "    \"name\": \"Vertical Vieja\","
                + "    \"orientation\": \"PORTRAIT\","
                + "    \"baseLayerId\": \"base\","
                + "    \"buttons\": [{\"id\": \"1\", \"x\": 25, \"y\": 110, \"widthDp\": 64, \"heightDp\": 64}],"
                + "    \"layers\": [{\"id\": \"base\", \"name\": \"Base\", \"buttonActions\": {\"1\": {\"CLICK\": {\"type\": \"TEXT\", \"value\": \"ok\"}}}}]"
                + "  },"
                + "  {"
                + "    \"id\": \"l_legacy\","
                + "    \"name\": \"Horizontal Vieja\","
                + "    \"orientation\": \"LANDSCAPE\","
                + "    \"baseLayerId\": \"base\","
                + "    \"buttons\": [{\"id\": \"1\", \"x\": 10, \"y\": 40}],"
                + "    \"layers\": [{\"id\": \"base\", \"name\": \"Base\"}]"
                + "  }"
                + "]}";

        KeyboardConfig fromSerializer = KeyboardConfigSerializer.fromJson(legacyJson);
        assertTrue(fromSerializer.isUserWordLearningEnabled());
        assertFalse(fromSerializer.isFloatingButtonAnimationEnabled());
        assertEquals(2, fromSerializer.getLayouts().size());
        assertEquals(KeyAction.text("ok"),
                fromSerializer.getActiveLayout(Orientation.PORTRAIT)
                        .getBaseLayer().getAction("1", GestureType.CLICK));

        ConfigImportExport.ImportResult importResult = ConfigImportExport.parseAndValidate(legacyJson);
        assertTrue(importResult.isSuccess());
        KeyboardConfig imported = importResult.getConfig();
        assertNotNull(imported);
        assertTrue(imported.isUserWordLearningEnabled());
        assertFalse(imported.isFloatingButtonAnimationEnabled());
        assertEquals(2, imported.getLayouts().size());
        ButtonConfig btn1 = imported.getActiveLayout(Orientation.PORTRAIT).findButtonById("1");
        assertNotNull(btn1);
        assertEquals(25, btn1.getX());
        assertEquals(110, btn1.getY());
        assertEquals(64, btn1.getWidthDp());
        assertEquals(KeyAction.text("ok"),
                imported.getActiveLayout(Orientation.PORTRAIT)
                        .getBaseLayer().getAction("1", GestureType.CLICK));
    }

    @Test
    public void roundTripExportAndImportPreservesUserWordLearningFlag() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);

        // 1. Guardar y exportar con aprendizaje apagado (false)
        KeyboardConfig disabledConfig = buildRichConfig();
        disabledConfig.setUserWordLearningEnabled(false);
        sourceRepo.save(disabledConfig);

        String exportedDisabled = sourceRepo.exportConfigJson();
        assertTrue(exportedDisabled.contains("\"userWordLearningEnabled\": false"));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult disabledResult = targetRepo.importConfigJson(exportedDisabled);
        assertTrue(disabledResult.isSuccess());
        assertFalse(disabledResult.getConfig().isUserWordLearningEnabled());
        assertFalse(targetRepo.load().isUserWordLearningEnabled());
        assertEquals(disabledConfig, targetRepo.load());

        // 2. Guardar y exportar con aprendizaje encendido (true)
        KeyboardConfig enabledConfig = buildRichConfig();
        enabledConfig.setUserWordLearningEnabled(true);
        sourceRepo.save(enabledConfig);

        String exportedEnabled = sourceRepo.exportConfigJson();
        assertTrue(exportedEnabled.contains("\"userWordLearningEnabled\": true"));

        ConfigImportExport.ImportResult enabledResult = targetRepo.importConfigJson(exportedEnabled);
        assertTrue(enabledResult.isSuccess());
        assertTrue(enabledResult.getConfig().isUserWordLearningEnabled());
        assertTrue(targetRepo.load().isUserWordLearningEnabled());
        assertEquals(enabledConfig, targetRepo.load());
    }

    @Test
    public void rejectsInvalidUserWordLearningFieldTypeWithoutLeakingOrAlteringConfig() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);
        KeyboardConfig existing = buildRichConfig();
        existing.setUserWordLearningEnabled(false);
        repo.save(existing);
        String savedJsonBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;

        String secret = "SECRETO_LEARN_773311";
        String baseLayouts = "\"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\", \"layers\": [{\"id\": \"base\"}]}]";

        String withString = "{\"schemaVersion\": 1, \"userWordLearningEnabled\": \"" + secret + "\", " + baseLayouts + "}";
        String withNumber = "{\"schemaVersion\": 1, \"userWordLearningEnabled\": 1, " + baseLayouts + "}";
        String withObject = "{\"schemaVersion\": 1, \"userWordLearningEnabled\": {}, " + baseLayouts + "}";
        String withArray = "{\"schemaVersion\": 1, \"userWordLearningEnabled\": [true], " + baseLayouts + "}";

        for (String badInput : new String[]{withString, withNumber, withObject, withArray}) {
            ConfigImportExport.ImportResult result = repo.importConfigJson(badInput);
            assertFalse(result.isSuccess());
            assertEquals(ConfigImportExport.ErrorCode.INVALID_STRUCTURE, result.getErrorCode());
            assertNotNull(result.getErrorMessage());
            assertFalse(result.getErrorMessage().contains(secret));
            assertFalse(result.toString().contains(secret));
            assertNull(result.getConfig());
        }

        // La configuración guardada permanece intacta.
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedJsonBefore, storage.getConfigJson());
        assertEquals(existing, repo.load());

        // Si el campo es null explícito, se trata como ausente y toma el valor por defecto true.
        String withNull = "{\"schemaVersion\": 1, \"userWordLearningEnabled\": null, " + baseLayouts + "}";
        ConfigImportExport.ImportResult nullResult = ConfigImportExport.parseAndValidate(withNull);
        assertTrue(nullResult.isSuccess());
        assertTrue(nullResult.getConfig().isUserWordLearningEnabled());
    }

    @Test
    public void roundTripExportAndImportPreservesHideKeyboardAction() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();

        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);
        baseLayer.setAction("1", GestureType.DOWN, KeyAction.hideKeyboard());
        baseLayer.setAction("2", GestureType.CLICK, KeyAction.hideKeyboard());
        baseLayer.setAction("2", GestureType.HOLD, KeyAction.hideKeyboard());

        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        assertTrue(exportedJson.contains("\"HIDE_KEYBOARD\""));
        assertTrue(exportedJson.contains("\"schemaVersion\": " + KeyboardConfig.CURRENT_SCHEMA_VERSION));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        assertEquals(original, reloaded);
        LayerConfig reloadedBase = reloaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.hideKeyboard(), reloadedBase.getAction("1", GestureType.DOWN));
        assertEquals(KeyAction.hideKeyboard(), reloadedBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.hideKeyboard(), reloadedBase.getAction("2", GestureType.HOLD));
        // Acciones previas en la misma tecla se conservan intactas.
        assertEquals(KeyAction.text("hola"), reloadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.layerSwitch("symbols"), reloadedBase.getAction("1", GestureType.RIGHT));
    }

    @Test
    public void roundTripExportAndImportPreservesRepeatPrimaryInHoldAndNormalizesOtherGestures() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();

        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);
        baseLayer.setAction("1", GestureType.HOLD, KeyAction.repeatPrimary());

        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        assertTrue(exportedJson.contains("\"REPEAT_PRIMARY\""));
        assertTrue(exportedJson.contains("\"schemaVersion\": " + KeyboardConfig.CURRENT_SCHEMA_VERSION));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        LayerConfig reloadedBase = reloaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.repeatPrimary(), reloadedBase.getAction("1", GestureType.HOLD));
        assertEquals(KeyAction.text("hola"), reloadedBase.getAction("1", GestureType.CLICK));

        // Si un JSON externo trajera REPEAT_PRIMARY en un gesto distinto de HOLD, se normaliza a NONE sin fallar.
        baseLayer.setAction("2", GestureType.DOWN_RIGHT, KeyAction.repeatPrimary());
        sourceRepo.save(original);
        String misplacedJson = sourceRepo.exportConfigJson();
        ConfigImportExport.ImportResult misplacedResult = targetRepo.importConfigJson(misplacedJson);
        assertTrue(misplacedResult.isSuccess());
        LayerConfig normalizedBase = misplacedResult.getConfig()
                .getActiveLayout(Orientation.PORTRAIT)
                .getBaseLayer();
        assertEquals(KeyAction.none(), normalizedBase.getAction("2", GestureType.DOWN_RIGHT));
        assertEquals(KeyAction.repeatPrimary(), normalizedBase.getAction("1", GestureType.HOLD));
    }

    @Test
    public void roundTripExportAndImportPreservesSuggestionActionAndHandlesUnknownType() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();

        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);
        baseLayer.setAction("1", GestureType.DOWN, KeyAction.suggestion());
        baseLayer.setAction("2", GestureType.CLICK, KeyAction.suggestion());
        baseLayer.setAction("2", GestureType.HOLD, KeyAction.suggestion());

        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        assertTrue(exportedJson.contains("\"SUGGESTION\""));
        assertTrue(exportedJson.contains("\"schemaVersion\": " + KeyboardConfig.CURRENT_SCHEMA_VERSION));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        assertEquals(original, reloaded);
        LayerConfig reloadedBase = reloaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.suggestion(), reloadedBase.getAction("1", GestureType.DOWN));
        assertEquals(KeyAction.suggestion(), reloadedBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.suggestion(), reloadedBase.getAction("2", GestureType.HOLD));
        // Acciones previas en la misma tecla se conservan intactas.
        assertEquals(KeyAction.text("hola"), reloadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.layerSwitch("symbols"), reloadedBase.getAction("1", GestureType.RIGHT));

        // Un tipo desconocido en JSON importado cae a NONE sin fallar ni alterar el resto.
        String unknownTypeJson = exportedJson.replace("\"SUGGESTION\"", "\"UNKNOWN_FUTURE_ACTION\"");
        ConfigImportExport.ImportResult fallbackResult = targetRepo.importConfigJson(unknownTypeJson);
        assertTrue(fallbackResult.isSuccess());
        LayerConfig fallbackBase = fallbackResult.getConfig()
                .getActiveLayout(Orientation.PORTRAIT)
                .getBaseLayer();
        assertEquals(KeyAction.none(), fallbackBase.getAction("1", GestureType.DOWN));
        assertEquals(KeyAction.none(), fallbackBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.none(), fallbackBase.getAction("2", GestureType.HOLD));
        assertEquals(KeyAction.text("hola"), fallbackBase.getAction("1", GestureType.CLICK));
    }

    @Test
    public void roundTripExportAndImportPreservesSwipeTypingModeActionAndLegacyConfigUnchanged() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();

        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);
        baseLayer.setAction("1", GestureType.DOWN, KeyAction.swipeTypingMode());
        baseLayer.setAction("2", GestureType.CLICK, KeyAction.swipeTypingMode());
        baseLayer.setAction("2", GestureType.HOLD, KeyAction.swipeTypingMode());

        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        assertTrue(exportedJson.contains("\"SWIPE_TYPING_MODE\""));
        assertTrue(exportedJson.contains("\"schemaVersion\": " + KeyboardConfig.CURRENT_SCHEMA_VERSION));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        assertEquals(original, reloaded);
        LayerConfig reloadedBase = reloaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.swipeTypingMode(), reloadedBase.getAction("1", GestureType.DOWN));
        assertEquals(KeyAction.swipeTypingMode(), reloadedBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.swipeTypingMode(), reloadedBase.getAction("2", GestureType.HOLD));
        // Acciones previas en la misma tecla se conservan intactas.
        assertEquals(KeyAction.text("hola"), reloadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.layerSwitch("symbols"), reloadedBase.getAction("1", GestureType.RIGHT));

        // Configuración vieja (sin SWIPE_TYPING_MODE) se lee igual y sin cambios.
        KeyboardConfig legacy = buildRichConfig();
        String legacyJson = KeyboardConfigSerializer.toJson(legacy);
        assertFalse(legacyJson.contains("SWIPE_TYPING_MODE"));
        KeyboardConfig legacyReloaded = KeyboardConfigSerializer.fromJson(legacyJson);
        assertEquals(legacy, legacyReloaded);
    }

    @Test
    public void roundTripExportAndImportPreservesVoiceDictationActionAndLegacyConfigUnchanged() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();

        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);
        baseLayer.setAction("1", GestureType.DOWN, KeyAction.voiceDictation());
        baseLayer.setAction("2", GestureType.CLICK, KeyAction.voiceDictation());
        baseLayer.setAction("2", GestureType.HOLD, KeyAction.voiceDictation());

        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        assertTrue(exportedJson.contains("\"VOICE_DICTATION\""));
        assertTrue(exportedJson.contains("\"schemaVersion\": " + KeyboardConfig.CURRENT_SCHEMA_VERSION));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        assertEquals(original, reloaded);
        LayerConfig reloadedBase = reloaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.voiceDictation(), reloadedBase.getAction("1", GestureType.DOWN));
        assertEquals(KeyAction.voiceDictation(), reloadedBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.voiceDictation(), reloadedBase.getAction("2", GestureType.HOLD));
        // Acciones previas en la misma tecla se conservan intactas.
        assertEquals(KeyAction.text("hola"), reloadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.layerSwitch("symbols"), reloadedBase.getAction("1", GestureType.RIGHT));

        // Configuración vieja (sin VOICE_DICTATION) se lee igual y sin cambios.
        KeyboardConfig legacy = buildRichConfig();
        String legacyJson = KeyboardConfigSerializer.toJson(legacy);
        assertFalse(legacyJson.contains("VOICE_DICTATION"));
        KeyboardConfig legacyReloaded = KeyboardConfigSerializer.fromJson(legacyJson);
        assertEquals(legacy, legacyReloaded);
    }

    @Test
    public void roundTripExportAndImportPreservesClipboardActionAndLegacyConfigUnchanged() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();

        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig baseLayer = portrait.getBaseLayer();
        assertNotNull(baseLayer);
        baseLayer.setAction("1", GestureType.DOWN, KeyAction.clipboard());
        baseLayer.setAction("2", GestureType.CLICK, KeyAction.clipboard());
        baseLayer.setAction("2", GestureType.HOLD, KeyAction.clipboard());

        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        assertTrue(exportedJson.contains("\"CLIPBOARD\""));
        assertTrue(exportedJson.contains("\"schemaVersion\": " + KeyboardConfig.CURRENT_SCHEMA_VERSION));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        assertEquals(original, reloaded);
        LayerConfig reloadedBase = reloaded.getActiveLayout(Orientation.PORTRAIT).getBaseLayer();
        assertEquals(KeyAction.clipboard(), reloadedBase.getAction("1", GestureType.DOWN));
        assertEquals(KeyAction.clipboard(), reloadedBase.getAction("2", GestureType.CLICK));
        assertEquals(KeyAction.clipboard(), reloadedBase.getAction("2", GestureType.HOLD));
        // Acciones previas en la misma tecla se conservan intactas.
        assertEquals(KeyAction.text("hola"), reloadedBase.getAction("1", GestureType.CLICK));
        assertEquals(KeyAction.layerSwitch("symbols"), reloadedBase.getAction("1", GestureType.RIGHT));

        // Configuración vieja (sin CLIPBOARD) se lee igual y sin cambios.
        KeyboardConfig legacy = buildRichConfig();
        String legacyJson = KeyboardConfigSerializer.toJson(legacy);
        assertFalse(legacyJson.contains("CLIPBOARD"));
        KeyboardConfig legacyReloaded = KeyboardConfigSerializer.fromJson(legacyJson);
        assertEquals(legacy, legacyReloaded);
    }

    @Test
    public void roundTripExportAndImportPreservesTrackpadLayerTypePanelAndSwitchButton() {
        InMemoryConfigStorage sourceStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository sourceRepo = new KeyboardConfigRepository(sourceStorage);
        KeyboardConfig original = buildRichConfig();

        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig trackpad = LayerManager.addLayer(portrait, "Trackpad", LayerType.TRACKPAD);
        assertNotNull(trackpad);
        assertTrue(LayerManager.updateTrackpadPanel(portrait, trackpad.getId(), 64, 280, 310, 200));
        assertTrue(LayerManager.updateTrackpadSwitchButton(portrait, trackpad.getId(), 18, 95, 74, 66));

        sourceRepo.save(original);

        String exportedJson = sourceRepo.exportConfigJson();
        assertNotNull(exportedJson);
        assertTrue(exportedJson.contains("\"schemaVersion\": " + KeyboardConfig.CURRENT_SCHEMA_VERSION));
        assertTrue(exportedJson.contains("\"layerType\": \"TRACKPAD\""));
        assertTrue(exportedJson.contains("\"trackpadPanel\""));
        assertTrue(exportedJson.contains("\"trackpadSwitchButton\""));

        InMemoryConfigStorage targetStorage = new InMemoryConfigStorage();
        KeyboardConfigRepository targetRepo = new KeyboardConfigRepository(targetStorage);
        ConfigImportExport.ImportResult result = targetRepo.importConfigJson(exportedJson);
        assertTrue(result.isSuccess());
        assertEquals(original, result.getConfig());

        KeyboardConfig reloaded = targetRepo.load();
        assertEquals(original, reloaded);

        KeyboardLayoutConfig loadedPortrait = reloaded.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(loadedPortrait);
        assertEquals(LayerType.NORMAL, loadedPortrait.findLayerById("base").getType());
        assertEquals(LayerType.NORMAL, loadedPortrait.findLayerById("symbols").getType());

        LayerConfig loadedTrackpad = loadedPortrait.findLayerById(trackpad.getId());
        assertNotNull(loadedTrackpad);
        assertEquals(LayerType.TRACKPAD, loadedTrackpad.getType());
        assertEquals(new TrackpadPanelConfig(64, 280, 310, 200), loadedTrackpad.getTrackpadPanel());
        ButtonConfig loadedSwitch = loadedTrackpad.getTrackpadSwitchButton();
        assertNotNull(loadedSwitch);
        assertEquals(18, loadedSwitch.getX());
        assertEquals(95, loadedSwitch.getY());
        assertEquals(74, loadedSwitch.getWidthDp());
        assertEquals(66, loadedSwitch.getHeightDp());
        assertEquals(
                KeyAction.layerSwitch("base"),
                loadedTrackpad.getAction(loadedSwitch.getId(), GestureType.CLICK)
        );
    }

    @Test
    public void importLegacyJsonWithoutLayerTypeDefaultsAllLayersToNormal() {
        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"activeLayoutIds\": {\"PORTRAIT\": \"p1\", \"LANDSCAPE\": \"l1\"},"
                + "\"layouts\": ["
                + "  {"
                + "    \"id\": \"p1\", \"name\": \"Vertical\", \"orientation\": \"PORTRAIT\", \"baseLayerId\": \"base\","
                + "    \"buttons\": [{\"id\": \"1\", \"x\": 33, \"y\": 144, \"widthDp\": 64, \"heightDp\": 64}],"
                + "    \"layers\": ["
                + "      {\"id\": \"base\", \"name\": \"Base\", \"buttonActions\": {\"1\": {\"CLICK\": {\"type\": \"TEXT\", \"value\": \"ok\"}}}},"
                + "      {\"id\": \"num\", \"name\": \"Números\"}"
                + "    ]"
                + "  },"
                + "  {"
                + "    \"id\": \"l1\", \"name\": \"Horizontal\", \"orientation\": \"LANDSCAPE\", \"baseLayerId\": \"base\","
                + "    \"buttons\": [{\"id\": \"1\", \"x\": 10, \"y\": 20}],"
                + "    \"layers\": [{\"id\": \"base\", \"name\": \"Base\"}]"
                + "  }"
                + "]}";

        ConfigImportExport.ImportResult result = ConfigImportExport.parseAndValidate(legacyJson);
        assertTrue(result.isSuccess());
        KeyboardConfig imported = result.getConfig();
        assertNotNull(imported);

        KeyboardLayoutConfig portrait = imported.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        assertEquals(33, portrait.findButtonById("1").getX());
        assertEquals(144, portrait.findButtonById("1").getY());
        for (LayerConfig layer : portrait.getLayers()) {
            assertEquals(LayerType.NORMAL, layer.getType());
            assertNull(layer.getTrackpadPanel());
            assertNull(layer.getTrackpadSwitchButton());
        }
        assertEquals(KeyAction.text("ok"), portrait.getBaseLayer().getAction("1", GestureType.CLICK));
    }

    @Test
    public void rejectsInvalidTrackpadFieldsWithoutLeakingOrAlteringConfig() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);
        KeyboardConfig existing = buildRichConfig();
        repo.save(existing);
        String savedJsonBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;

        String secret = "SECRETO_TRACKPAD_445566";
        String badLayerTypeUnknown = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"layerType\": \"" + secret + "\"}]}]}";
        String badLayerTypeNumber = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"layerType\": 42}]}]}";
        String badPanelNotObject = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"layerType\": \"TRACKPAD\", \"trackpadPanel\": \"" + secret + "\"}]}]}";
        String badPanelWidthType = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"layerType\": \"TRACKPAD\", \"trackpadPanel\": {\"widthDp\": \"" + secret + "\"}}]}]}";
        String badSwitchNoId = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"layerType\": \"TRACKPAD\", \"trackpadSwitchButton\": {\"x\": 10, \"y\": 20}}]}]}";
        String badSwitchCoordType = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"layerType\": \"TRACKPAD\", \"trackpadSwitchButton\": {\"id\": \"" + secret + "\", \"x\": \"mal\"}}]}]}";

        String[] badInputs = new String[]{
                badLayerTypeUnknown,
                badLayerTypeNumber,
                badPanelNotObject,
                badPanelWidthType,
                badSwitchNoId,
                badSwitchCoordType
        };
        for (String badInput : badInputs) {
            ConfigImportExport.ImportResult result = repo.importConfigJson(badInput);
            assertFalse(result.isSuccess());
            assertEquals(ConfigImportExport.ErrorCode.INVALID_STRUCTURE, result.getErrorCode());
            assertNotNull(result.getErrorMessage());
            assertFalse(result.getErrorMessage().contains(secret));
            assertFalse(result.toString().contains(secret));
            assertNull(result.getConfig());
        }

        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedJsonBefore, storage.getConfigJson());
        assertEquals(existing, repo.load());

        // layerType null se trata como ausente y cae en NORMAL.
        String nullLayerType = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"layerType\": null}]}]}";
        ConfigImportExport.ImportResult nullResult = ConfigImportExport.parseAndValidate(nullLayerType);
        assertTrue(nullResult.isSuccess());
        assertEquals(LayerType.NORMAL,
                nullResult.getConfig().getActiveLayout(Orientation.PORTRAIT).getBaseLayer().getType());
    }

    @Test
    public void exportsAndImportsSuggestionAnchorEdgeWithLegacyFallbackAndValidation() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);

        ButtonConfig leftBtn = new ButtonConfig("1", 40, 200, 60, 60, null, SuggestionAnchorEdge.LEFT);
        ButtonConfig rightBtn = new ButtonConfig("2", 720, 200, 60, 60, null, SuggestionAnchorEdge.RIGHT);
        LayerConfig base = new LayerConfig("base", "Base");
        base.setAction("1", GestureType.CLICK, KeyAction.suggestion());
        base.setAction("2", GestureType.CLICK, KeyAction.suggestion());
        KeyboardLayoutConfig portrait = new KeyboardLayoutConfig(
                "p1",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                Arrays.asList(leftBtn, rightBtn),
                Collections.singletonList(base),
                "base"
        );
        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "p1");
        KeyboardConfig original = new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Collections.singletonList(portrait),
                activeIds
        );

        String exported = ConfigImportExport.exportConfig(original);
        ConfigImportExport.ImportResult imported = repo.importConfigJson(exported);
        assertTrue(imported.isSuccess());
        KeyboardLayoutConfig loadedPortrait = repo.load().getActiveLayout(Orientation.PORTRAIT);
        assertEquals(SuggestionAnchorEdge.LEFT, loadedPortrait.findButtonById("1").getSuggestionAnchorEdge());
        assertEquals(SuggestionAnchorEdge.RIGHT, loadedPortrait.findButtonById("2").getSuggestionAnchorEdge());

        // Archivo viejo sin suggestionAnchorEdge pasa y usa LEFT por defecto
        String legacyJson = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"buttons\": [{\"id\": \"1\", \"x\": 30, \"y\": 120, \"widthDp\": 60, \"heightDp\": 60}],"
                + " \"layers\": [{\"id\": \"base\"}]}]}";
        ConfigImportExport.ImportResult legacyResult = ConfigImportExport.parseAndValidate(legacyJson);
        assertTrue(legacyResult.isSuccess());
        assertEquals(
                SuggestionAnchorEdge.LEFT,
                legacyResult.getConfig().getActiveLayout(Orientation.PORTRAIT)
                        .findButtonById("1")
                        .getSuggestionAnchorEdge()
        );

        // Valores inválidos se rechazan sin alterar lo guardado
        String savedBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;
        String invalidEdgeString = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"buttons\": [{\"id\": \"1\", \"suggestionAnchorEdge\": \"CENTER\"}],"
                + " \"layers\": [{\"id\": \"base\"}]}]}";
        String invalidEdgeNumber = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"buttons\": [{\"id\": \"1\", \"suggestionAnchorEdge\": 123}],"
                + " \"layers\": [{\"id\": \"base\"}]}]}";
        assertRejected(repo, invalidEdgeString, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, invalidEdgeNumber, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedBefore, storage.getConfigJson());
    }

    @Test
    public void roundTripsAndValidatesFloatingBallEnabled() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);

        KeyboardConfig original = buildRichConfig();
        original.setFloatingBallEnabled(true);
        String exported = ConfigImportExport.exportConfig(original);
        ConfigImportExport.ImportResult imported = repo.importConfigJson(exported);
        assertTrue(imported.isSuccess());
        assertTrue(repo.load().isFloatingBallEnabled());

        original.setFloatingBallEnabled(false);
        ConfigImportExport.ImportResult importedOff = repo.importConfigJson(
                ConfigImportExport.exportConfig(original)
        );
        assertTrue(importedOff.isSuccess());
        assertFalse(repo.load().isFloatingBallEnabled());

        // Archivo viejo sin floatingBallEnabled pasa y queda apagado por defecto
        String legacyJson = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"buttons\": [{\"id\": \"1\", \"x\": 30, \"y\": 120, \"widthDp\": 60, \"heightDp\": 60}],"
                + " \"layers\": [{\"id\": \"base\"}]}]}";
        ConfigImportExport.ImportResult legacyResult = ConfigImportExport.parseAndValidate(legacyJson);
        assertTrue(legacyResult.isSuccess());
        assertFalse(legacyResult.getConfig().isFloatingBallEnabled());

        // Tipo inválido se rechaza sin alterar lo guardado
        String savedBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;
        String invalidString = "{\"schemaVersion\": 1, \"floatingBallEnabled\": \"si\","
                + " \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\"}]}]}";
        String invalidNumber = "{\"schemaVersion\": 1, \"floatingBallEnabled\": 1,"
                + " \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\"}]}]}";
        assertRejected(repo, invalidString, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, invalidNumber, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedBefore, storage.getConfigJson());
    }

    @Test
    public void roundTripsAndValidatesTrackpadEdgeStripDp() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);

        KeyboardConfig original = buildRichConfig();
        original.setTrackpadEdgeStripDp(44);
        String exported = ConfigImportExport.exportConfig(original);
        assertTrue(exported.contains("\"trackpadEdgeStripDp\": 44"));
        ConfigImportExport.ImportResult imported = repo.importConfigJson(exported);
        assertTrue(imported.isSuccess());
        assertEquals(44, imported.getConfig().getTrackpadEdgeStripDp());
        assertEquals(44, repo.load().getTrackpadEdgeStripDp());

        // Archivo viejo sin trackpadEdgeStripDp carga con 24 dp
        String legacyJson = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"buttons\": [{\"id\": \"1\", \"x\": 30, \"y\": 120, \"widthDp\": 60, \"heightDp\": 60}],"
                + " \"layers\": [{\"id\": \"base\"}]}]}";
        ConfigImportExport.ImportResult legacyResult = ConfigImportExport.parseAndValidate(legacyJson);
        assertTrue(legacyResult.isSuccess());
        assertEquals(24, legacyResult.getConfig().getTrackpadEdgeStripDp());

        // Valores fuera de rango se recortan a [8, 64]
        String lowJson = "{\"schemaVersion\": 1, \"trackpadEdgeStripDp\": 2,"
                + " \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\", \"layers\": [{\"id\": \"base\"}]}]}";
        ConfigImportExport.ImportResult lowResult = ConfigImportExport.parseAndValidate(lowJson);
        assertTrue(lowResult.isSuccess());
        assertEquals(KeyboardConfig.MIN_TRACKPAD_EDGE_STRIP_DP, lowResult.getConfig().getTrackpadEdgeStripDp());

        String highJson = "{\"schemaVersion\": 1, \"trackpadEdgeStripDp\": 200,"
                + " \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\", \"layers\": [{\"id\": \"base\"}]}]}";
        ConfigImportExport.ImportResult highResult = ConfigImportExport.parseAndValidate(highJson);
        assertTrue(highResult.isSuccess());
        assertEquals(KeyboardConfig.MAX_TRACKPAD_EDGE_STRIP_DP, highResult.getConfig().getTrackpadEdgeStripDp());

        // Tipo inválido se rechaza sin alterar lo guardado
        String savedBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;
        String invalidString = "{\"schemaVersion\": 1, \"trackpadEdgeStripDp\": \"24\","
                + " \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\", \"layers\": [{\"id\": \"base\"}]}]}";
        String invalidBool = "{\"schemaVersion\": 1, \"trackpadEdgeStripDp\": true,"
                + " \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\", \"layers\": [{\"id\": \"base\"}]}]}";
        assertRejected(repo, invalidString, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, invalidBool, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedBefore, storage.getConfigJson());
    }

    @Test
    public void roundTripsAndValidatesTrackpadButtonsAndLegacyTrackpadLayer() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);

        KeyboardConfig original = buildRichConfig();
        KeyboardLayoutConfig portrait = original.getActiveLayout(Orientation.PORTRAIT);
        assertNotNull(portrait);
        LayerConfig trackpad = LayerManager.addLayer(portrait, "Trackpad", LayerType.TRACKPAD);
        assertNotNull(trackpad);
        assertTrue(LayerManager.updateTrackpadButtons(
                portrait,
                trackpad.getId(),
                Arrays.asList(
                        new ButtonConfig("tp_1", 200, 16, 60, 46, null),
                        new ButtonConfig("tp_2", 268, 16, 56, 46, null)
                )
        ));
        trackpad.setAction("tp_1", GestureType.CLICK, KeyAction.text("hola"));
        trackpad.setAction("tp_2", GestureType.CLICK, KeyAction.key("ENTER"));

        String exported = ConfigImportExport.exportConfig(original);
        assertTrue(exported.contains("\"trackpadButtons\""));

        ConfigImportExport.ImportResult imported = repo.importConfigJson(exported);
        assertTrue(imported.isSuccess());
        LayerConfig importedTrackpad = imported.getConfig()
                .getActiveLayout(Orientation.PORTRAIT)
                .findLayerById(trackpad.getId());
        assertNotNull(importedTrackpad);
        assertEquals(2, importedTrackpad.getTrackpadButtons().size());
        assertEquals(200, importedTrackpad.findTrackpadButton("tp_1").getX());
        assertEquals(KeyAction.text("hola"), importedTrackpad.getAction("tp_1", GestureType.CLICK));
        assertEquals(KeyAction.key("ENTER"), importedTrackpad.getAction("tp_2", GestureType.CLICK));
        assertEquals(original, repo.load());

        // Archivo viejo con capa Trackpad sin trackpadButtons importa sin fallar (lista vacía).
        String legacyTrackpadJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"p1\","
                + "  \"orientation\": \"PORTRAIT\","
                + "  \"baseLayerId\": \"base\","
                + "  \"buttons\": [{\"id\": \"1\", \"x\": 30, \"y\": 120}],"
                + "  \"layers\": ["
                + "    {\"id\": \"base\", \"name\": \"Base\"},"
                + "    {\"id\": \"tp\", \"name\": \"Trackpad\", \"layerType\": \"TRACKPAD\"}"
                + "  ]"
                + "}]}";
        ConfigImportExport.ImportResult legacyResult = ConfigImportExport.parseAndValidate(legacyTrackpadJson);
        assertTrue(legacyResult.isSuccess());
        LayerConfig legacyTp = legacyResult.getConfig()
                .getActiveLayout(Orientation.PORTRAIT)
                .findLayerById("tp");
        assertNotNull(legacyTp);
        assertTrue(legacyTp.isTrackpad());
        assertTrue(legacyTp.getTrackpadButtons().isEmpty());

        // Rechaza trackpadButtons mal formado, con id trackpad_switch o repetido, sin alterar lo guardado.
        String savedBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;

        String notAnArray = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"tp\", \"layerType\": \"TRACKPAD\", \"trackpadButtons\": {}}]}]}";
        String switchIdConflict = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"tp\", \"layerType\": \"TRACKPAD\","
                + " \"trackpadButtons\": [{\"id\": \"trackpad_switch\", \"x\": 10, \"y\": 20}]}]}]}";
        String duplicateId = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"tp\", \"layerType\": \"TRACKPAD\","
                + " \"trackpadButtons\": [{\"id\": \"b1\", \"x\": 10, \"y\": 20}, {\"id\": \"b1\", \"x\": 50, \"y\": 60}]}]}]}";
        String invalidItem = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"tp\", \"layerType\": \"TRACKPAD\","
                + " \"trackpadButtons\": [{\"id\": \"b1\", \"x\": \"malo\"}]}]}]}";

        assertRejected(repo, notAnArray, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, switchIdConflict, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, duplicateId, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, invalidItem, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedBefore, storage.getConfigJson());
    }

    @Test
    public void exportsAndImportsIndependentLayerButtonsAndRejectsInvalidLayerButtons() {
        InMemoryConfigStorage storage = new InMemoryConfigStorage();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(storage);

        LayerConfig base = new LayerConfig("base", "Base");
        base.setButtons(Arrays.asList(
                new ButtonConfig("1", 40, 120, 60, 60, null),
                new ButtonConfig("2", 160, 120, 60, 60, null)
        ));
        base.setAction("1", GestureType.CLICK, KeyAction.text("a"));

        LayerConfig symbols = new LayerConfig("symbols", "Símbolos");
        symbols.setButtons(Collections.singletonList(
                new ButtonConfig("1", 90, 300, 76, 54, null)
        ));
        symbols.setAction("1", GestureType.CLICK, KeyAction.text("@"));

        KeyboardLayoutConfig portrait = new KeyboardLayoutConfig(
                "p1",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                base.getButtons(),
                Arrays.asList(base, symbols),
                "base"
        );
        Map<Orientation, String> activeIds = new EnumMap<>(Orientation.class);
        activeIds.put(Orientation.PORTRAIT, "p1");
        KeyboardConfig original = new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                Collections.singletonList(portrait),
                activeIds
        );

        String exported = ConfigImportExport.exportConfig(original);
        ConfigImportExport.ImportResult imported = repo.importConfigJson(exported);
        assertTrue(imported.isSuccess());

        KeyboardLayoutConfig loadedPortrait = repo.load().getActiveLayout(Orientation.PORTRAIT);
        LayerConfig loadedBase = loadedPortrait.findLayerById("base");
        LayerConfig loadedSymbols = loadedPortrait.findLayerById("symbols");
        assertEquals(2, loadedBase.getButtons().size());
        assertEquals(40, loadedBase.findButtonById("1").getX());
        assertEquals(160, loadedBase.findButtonById("2").getX());
        assertEquals(1, loadedSymbols.getButtons().size());
        assertEquals(90, loadedSymbols.findButtonById("1").getX());
        assertEquals(300, loadedSymbols.findButtonById("1").getY());

        // Importar JSON viejo sin buttons en cada capa migra layout.buttons a cada capa normal.
        String legacyJson = "{"
                + "\"schemaVersion\": 1,"
                + "\"layouts\": [{"
                + "  \"id\": \"p1\","
                + "  \"orientation\": \"PORTRAIT\","
                + "  \"baseLayerId\": \"base\","
                + "  \"buttons\": [{\"id\": \"1\", \"x\": 30, \"y\": 120}, {\"id\": \"2\", \"x\": 140, \"y\": 120}],"
                + "  \"layers\": [{\"id\": \"base\", \"name\": \"Base\"}, {\"id\": \"sym\", \"name\": \"Símbolos\"}]"
                + "}]}";
        ConfigImportExport.ImportResult legacyResult = ConfigImportExport.parseAndValidate(legacyJson);
        assertTrue(legacyResult.isSuccess());
        KeyboardLayoutConfig legacyLayout = legacyResult.getConfig().getActiveLayout(Orientation.PORTRAIT);
        assertEquals(2, legacyLayout.findLayerById("base").getButtons().size());
        assertEquals(2, legacyLayout.findLayerById("sym").getButtons().size());

        // Rechaza arreglo buttons inválido dentro de una capa sin alterar lo guardado.
        String savedBefore = storage.getConfigJson();
        int saveCountBefore = storage.saveCount;
        String notArray = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"buttons\": {}}]}]}";
        String duplicateId = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"buttons\": [{\"id\": \"1\", \"x\": 10}, {\"id\": \"1\", \"x\": 20}]}]}]}";
        String badCoord = "{\"schemaVersion\": 1, \"layouts\": [{\"id\": \"p1\", \"orientation\": \"PORTRAIT\","
                + " \"layers\": [{\"id\": \"base\", \"buttons\": [{\"id\": \"1\", \"x\": \"mal\"}]}]}]}";

        assertRejected(repo, notArray, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, duplicateId, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertRejected(repo, badCoord, ConfigImportExport.ErrorCode.INVALID_STRUCTURE);
        assertEquals(saveCountBefore, storage.saveCount);
        assertEquals(savedBefore, storage.getConfigJson());
    }

    private void assertRejected(
            KeyboardConfigRepository repo,
            String input,
            ConfigImportExport.ErrorCode expectedCode
    ) {
        ConfigImportExport.ImportResult result = repo.importConfigJson(input);
        assertFalse(result.isSuccess());
        assertEquals(expectedCode, result.getErrorCode());
        assertNotNull(result.getErrorMessage());
        assertFalse(result.getErrorMessage().trim().isEmpty());
        assertNull(result.getConfig());
    }
}
