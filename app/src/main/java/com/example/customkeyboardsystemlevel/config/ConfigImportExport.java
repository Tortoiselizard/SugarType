package com.example.customkeyboardsystemlevel.config;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Lógica pura y validada para exportar e importar la configuración completa de SugarType en JSON.
 * Nunca registra ni expone el contenido del JSON ni textos de teclas en logs o mensajes de error.
 */
public final class ConfigImportExport {
    public static final int MAX_IMPORT_BYTES = 1024 * 1024; // 1 MB en UTF-8

    private static final String MSG_EMPTY_INPUT =
            "El archivo está vacío.";
    private static final String MSG_FILE_TOO_LARGE =
            "El archivo supera el tamaño máximo permitido (1 MB).";
    private static final String MSG_INVALID_JSON =
            "El archivo no contiene un formato JSON válido.";
    private static final String MSG_UNSUPPORTED_VERSION =
            "La versión de configuración del archivo no es compatible con esta versión de SugarType.";
    private static final String MSG_NO_VALID_LAYOUTS =
            "El archivo no contiene distribuciones de teclado válidas.";
    private static final String MSG_INVALID_STRUCTURE =
            "La estructura de la configuración en el archivo no es válida.";

    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String KEY_WIDTH_DP = "widthDp";
    private static final String KEY_HEIGHT_DP = "heightDp";
    private static final String KEY_BG_COLOR = "backgroundColor";
    private static final String KEY_BG_OPACITY = "backgroundOpacity";
    private static final String KEY_BORDER_COLOR = "borderColor";
    private static final String KEY_BORDER_OPACITY = "borderOpacity";
    private static final String KEY_BORDER_WIDTH_DP = "borderWidthDp";

    public enum ErrorCode {
        NONE,
        EMPTY_INPUT,
        FILE_TOO_LARGE,
        INVALID_JSON,
        UNSUPPORTED_SCHEMA_VERSION,
        NO_VALID_LAYOUTS,
        INVALID_STRUCTURE
    }

    public static final class ImportResult {
        private final boolean success;
        private final ErrorCode errorCode;
        private final String errorMessage;
        private final KeyboardConfig config;

        private ImportResult(
                boolean success,
                ErrorCode errorCode,
                String errorMessage,
                KeyboardConfig config
        ) {
            this.success = success;
            this.errorCode = errorCode;
            this.errorMessage = errorMessage;
            this.config = config;
        }

        public static ImportResult ok(KeyboardConfig config) {
            if (config == null) {
                throw new IllegalArgumentException("KeyboardConfig must not be null");
            }
            return new ImportResult(true, ErrorCode.NONE, null, config.copy());
        }

        public static ImportResult error(ErrorCode errorCode, String errorMessage) {
            ErrorCode safeCode = errorCode != null ? errorCode : ErrorCode.INVALID_STRUCTURE;
            String safeMessage = errorMessage != null ? errorMessage : MSG_INVALID_STRUCTURE;
            return new ImportResult(false, safeCode, safeMessage, null);
        }

        public boolean isSuccess() {
            return success;
        }

        public ErrorCode getErrorCode() {
            return errorCode;
        }

        public String getErrorMessage() {
            return errorMessage;
        }

        public KeyboardConfig getConfig() {
            return config != null ? config.copy() : null;
        }

        @Override
        public String toString() {
            return "ImportResult{success=" + success + ", errorCode=" + errorCode + "}";
        }
    }

    private ConfigImportExport() {
    }

    public static String exportConfig(KeyboardConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("KeyboardConfig must not be null");
        }
        return KeyboardConfigSerializer.toPrettyJson(config);
    }

    public static ImportResult parseAndValidate(String json) {
        if (json == null || json.trim().isEmpty()) {
            return ImportResult.error(ErrorCode.EMPTY_INPUT, MSG_EMPTY_INPUT);
        }

        // En UTF-8 cada carácter ocupa al menos 1 byte; comprobar length() antes evita reservar un byte[] enorme.
        if (json.length() > MAX_IMPORT_BYTES
                || json.getBytes(StandardCharsets.UTF_8).length > MAX_IMPORT_BYTES) {
            return ImportResult.error(ErrorCode.FILE_TOO_LARGE, MSG_FILE_TOO_LARGE);
        }

        JSONObject root;
        try {
            JSONTokener tokener = new JSONTokener(json);
            Object parsed = tokener.nextValue();
            if (!(parsed instanceof JSONObject) || tokener.nextClean() != 0) {
                return ImportResult.error(ErrorCode.INVALID_JSON, MSG_INVALID_JSON);
            }
            root = (JSONObject) parsed;
        } catch (JSONException e) {
            return ImportResult.error(ErrorCode.INVALID_JSON, MSG_INVALID_JSON);
        }

        if (!root.has(KeyboardConfigSerializer.KEY_SCHEMA_VERSION)
                || root.isNull(KeyboardConfigSerializer.KEY_SCHEMA_VERSION)) {
            return ImportResult.error(ErrorCode.UNSUPPORTED_SCHEMA_VERSION, MSG_UNSUPPORTED_VERSION);
        }
        Object rawSchemaVersion = root.opt(KeyboardConfigSerializer.KEY_SCHEMA_VERSION);
        if (!(rawSchemaVersion instanceof Integer)) {
            return ImportResult.error(ErrorCode.UNSUPPORTED_SCHEMA_VERSION, MSG_UNSUPPORTED_VERSION);
        }
        int schemaVersion = (Integer) rawSchemaVersion;
        if (schemaVersion < 1 || schemaVersion > KeyboardConfig.CURRENT_SCHEMA_VERSION) {
            return ImportResult.error(ErrorCode.UNSUPPORTED_SCHEMA_VERSION, MSG_UNSUPPORTED_VERSION);
        }

        if (!isValidOptionalBoolean(root, KeyboardConfigSerializer.KEY_FLOATING_BUTTON_ANIMATION_ENABLED)) {
            return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
        }
        boolean floatingButtonAnimationEnabled = root.optBoolean(
                KeyboardConfigSerializer.KEY_FLOATING_BUTTON_ANIMATION_ENABLED,
                KeyboardConfig.DEFAULT_FLOATING_BUTTON_ANIMATION_ENABLED
        );

        if (!isValidOptionalBoolean(root, KeyboardConfigSerializer.KEY_USER_WORD_LEARNING_ENABLED)) {
            return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
        }
        boolean userWordLearningEnabled = root.optBoolean(
                KeyboardConfigSerializer.KEY_USER_WORD_LEARNING_ENABLED,
                KeyboardConfig.DEFAULT_USER_WORD_LEARNING_ENABLED
        );

        if (!isValidOptionalBoolean(root, KeyboardConfigSerializer.KEY_FLOATING_BALL_ENABLED)) {
            return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
        }
        boolean floatingBallEnabled = root.optBoolean(
                KeyboardConfigSerializer.KEY_FLOATING_BALL_ENABLED,
                KeyboardConfig.DEFAULT_FLOATING_BALL_ENABLED
        );

        if (!isValidOptionalInt(root, KeyboardConfigSerializer.KEY_TRACKPAD_EDGE_STRIP_DP)) {
            return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
        }
        int trackpadEdgeStripDp = KeyboardConfig.clampTrackpadEdgeStripDp(
                root.optInt(
                        KeyboardConfigSerializer.KEY_TRACKPAD_EDGE_STRIP_DP,
                        KeyboardConfig.DEFAULT_TRACKPAD_EDGE_STRIP_DP
                )
        );

        Object rawLayouts = root.opt(KeyboardConfigSerializer.KEY_LAYOUTS);
        if (!(rawLayouts instanceof JSONArray)) {
            return ImportResult.error(ErrorCode.NO_VALID_LAYOUTS, MSG_NO_VALID_LAYOUTS);
        }
        JSONArray layoutsArray = (JSONArray) rawLayouts;
        if (layoutsArray.length() == 0) {
            return ImportResult.error(ErrorCode.NO_VALID_LAYOUTS, MSG_NO_VALID_LAYOUTS);
        }

        List<KeyboardLayoutConfig> layouts = new ArrayList<>();
        Set<String> seenLayoutIds = new HashSet<>();

        for (int i = 0; i < layoutsArray.length(); i++) {
            Object rawLayout = layoutsArray.opt(i);
            if (!(rawLayout instanceof JSONObject)) {
                return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
            }
            JSONObject layoutObj = (JSONObject) rawLayout;
            if (!isValidLayoutObject(layoutObj, seenLayoutIds)) {
                return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
            }
            try {
                KeyboardLayoutConfig layout = KeyboardConfigSerializer.layoutFromJson(layoutObj);
                if (layout.getLayers().isEmpty()) {
                    return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
                }
                layouts.add(layout);
            } catch (JSONException | IllegalArgumentException e) {
                return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
            }
        }

        Map<Orientation, String> rawActiveIds = new EnumMap<>(Orientation.class);
        if (root.has(KeyboardConfigSerializer.KEY_ACTIVE_LAYOUT_IDS)
                && !root.isNull(KeyboardConfigSerializer.KEY_ACTIVE_LAYOUT_IDS)) {
            Object rawActiveObj = root.opt(KeyboardConfigSerializer.KEY_ACTIVE_LAYOUT_IDS);
            if (!(rawActiveObj instanceof JSONObject)) {
                return ImportResult.error(ErrorCode.INVALID_STRUCTURE, MSG_INVALID_STRUCTURE);
            }
            JSONObject activeObj = (JSONObject) rawActiveObj;
            Iterator<String> keys = activeObj.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                Orientation orientation = Orientation.fromName(key, null);
                Object val = activeObj.opt(key);
                if (orientation != null && val instanceof String) {
                    String cleanId = ((String) val).trim();
                    if (!cleanId.isEmpty()) {
                        rawActiveIds.put(orientation, cleanId);
                    }
                }
            }
        }

        KeyboardConfig normalized = normalizeConfig(
                schemaVersion,
                layouts,
                seenLayoutIds,
                rawActiveIds,
                floatingButtonAnimationEnabled,
                userWordLearningEnabled,
                floatingBallEnabled,
                trackpadEdgeStripDp
        );
        return ImportResult.ok(normalized);
    }

    private static boolean isValidLayoutObject(JSONObject layoutObj, Set<String> seenLayoutIds) {
        String id = getRequiredNonEmptyString(layoutObj, KeyboardConfigSerializer.KEY_ID);
        if (id == null || !seenLayoutIds.add(id)) {
            return false;
        }
        if (!isValidOptionalString(layoutObj, KeyboardConfigSerializer.KEY_NAME)) {
            return false;
        }
        if (!isValidOptionalString(layoutObj, KeyboardConfigSerializer.KEY_BASE_LAYER_ID)) {
            return false;
        }

        Object rawOrientation = layoutObj.opt(KeyboardConfigSerializer.KEY_ORIENTATION);
        if (!(rawOrientation instanceof String)
                || Orientation.fromName((String) rawOrientation, null) == null) {
            return false;
        }

        if (layoutObj.has(KeyboardConfigSerializer.KEY_DEFAULT_STYLE)
                && !layoutObj.isNull(KeyboardConfigSerializer.KEY_DEFAULT_STYLE)) {
            Object rawStyle = layoutObj.opt(KeyboardConfigSerializer.KEY_DEFAULT_STYLE);
            if (!(rawStyle instanceof JSONObject) || !isValidStyleObject((JSONObject) rawStyle)) {
                return false;
            }
        }

        if (layoutObj.has(KeyboardConfigSerializer.KEY_BUTTONS)
                && !layoutObj.isNull(KeyboardConfigSerializer.KEY_BUTTONS)) {
            Object rawButtons = layoutObj.opt(KeyboardConfigSerializer.KEY_BUTTONS);
            if (!(rawButtons instanceof JSONArray) || !isValidButtonsArray((JSONArray) rawButtons)) {
                return false;
            }
        }

        Object rawLayers = layoutObj.opt(KeyboardConfigSerializer.KEY_LAYERS);
        if (!(rawLayers instanceof JSONArray)) {
            return false;
        }
        JSONArray layersArray = (JSONArray) rawLayers;
        if (layersArray.length() == 0) {
            return false;
        }
        return isValidLayersArray(layersArray);
    }

    private static boolean isValidButtonsArray(JSONArray buttonsArray) {
        return isValidButtonsArray(buttonsArray, null);
    }

    private static boolean isValidButtonsArray(JSONArray buttonsArray, String forbiddenId) {
        Set<String> seenButtonIds = new HashSet<>();
        for (int i = 0; i < buttonsArray.length(); i++) {
            Object rawButton = buttonsArray.opt(i);
            if (!(rawButton instanceof JSONObject)) {
                return false;
            }
            JSONObject buttonObj = (JSONObject) rawButton;
            if (!isValidButtonObject(buttonObj)) {
                return false;
            }
            String buttonId = getRequiredNonEmptyString(buttonObj, KeyboardConfigSerializer.KEY_ID);
            if (buttonId == null || !seenButtonIds.add(buttonId)) {
                return false;
            }
            if (forbiddenId != null && forbiddenId.equals(buttonId)) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidButtonObject(JSONObject buttonObj) {
        String buttonId = getRequiredNonEmptyString(buttonObj, KeyboardConfigSerializer.KEY_ID);
        if (buttonId == null) {
            return false;
        }
        if (!isValidOptionalInt(buttonObj, KEY_X)
                || !isValidOptionalInt(buttonObj, KEY_Y)
                || !isValidOptionalInt(buttonObj, KEY_WIDTH_DP)
                || !isValidOptionalInt(buttonObj, KEY_HEIGHT_DP)) {
            return false;
        }
        if (buttonObj.has(KeyboardConfigSerializer.KEY_STYLE_OVERRIDE)
                && !buttonObj.isNull(KeyboardConfigSerializer.KEY_STYLE_OVERRIDE)) {
            Object rawOverride = buttonObj.opt(KeyboardConfigSerializer.KEY_STYLE_OVERRIDE);
            if (!(rawOverride instanceof JSONObject)
                    || !isValidStyleObject((JSONObject) rawOverride)) {
                return false;
            }
        }
        if (buttonObj.has(KeyboardConfigSerializer.KEY_SUGGESTION_ANCHOR_EDGE)
                && !buttonObj.isNull(KeyboardConfigSerializer.KEY_SUGGESTION_ANCHOR_EDGE)) {
            Object rawAnchorEdge = buttonObj.opt(KeyboardConfigSerializer.KEY_SUGGESTION_ANCHOR_EDGE);
            if (!(rawAnchorEdge instanceof String)
                    || SuggestionAnchorEdge.fromName((String) rawAnchorEdge, null) == null) {
                return false;
            }
        }
        return true;
    }

    private static boolean isValidTrackpadPanelObject(JSONObject panelObj) {
        return isValidOptionalInt(panelObj, KEY_X)
                && isValidOptionalInt(panelObj, KEY_Y)
                && isValidOptionalInt(panelObj, KEY_WIDTH_DP)
                && isValidOptionalInt(panelObj, KEY_HEIGHT_DP);
    }

    private static boolean isValidStyleObject(JSONObject styleObj) {
        return isValidOptionalInt(styleObj, KEY_BG_COLOR)
                && isValidOptionalInt(styleObj, KEY_BG_OPACITY)
                && isValidOptionalInt(styleObj, KEY_BORDER_COLOR)
                && isValidOptionalInt(styleObj, KEY_BORDER_OPACITY)
                && isValidOptionalInt(styleObj, KEY_BORDER_WIDTH_DP);
    }

    private static boolean isValidLayersArray(JSONArray layersArray) {
        Set<String> seenLayerIds = new HashSet<>();
        for (int i = 0; i < layersArray.length(); i++) {
            Object rawLayer = layersArray.opt(i);
            if (!(rawLayer instanceof JSONObject)) {
                return false;
            }
            JSONObject layerObj = (JSONObject) rawLayer;
            String layerId = getRequiredNonEmptyString(layerObj, KeyboardConfigSerializer.KEY_ID);
            if (layerId == null || !seenLayerIds.add(layerId)) {
                return false;
            }
            if (!isValidOptionalString(layerObj, KeyboardConfigSerializer.KEY_NAME)) {
                return false;
            }
            if (layerObj.has(KeyboardConfigSerializer.KEY_LAYER_TYPE)
                    && !layerObj.isNull(KeyboardConfigSerializer.KEY_LAYER_TYPE)) {
                Object rawLayerType = layerObj.opt(KeyboardConfigSerializer.KEY_LAYER_TYPE);
                if (!(rawLayerType instanceof String)
                        || LayerType.fromName((String) rawLayerType, null) == null) {
                    return false;
                }
            }
            if (layerObj.has(KeyboardConfigSerializer.KEY_TRACKPAD_PANEL)
                    && !layerObj.isNull(KeyboardConfigSerializer.KEY_TRACKPAD_PANEL)) {
                Object rawPanel = layerObj.opt(KeyboardConfigSerializer.KEY_TRACKPAD_PANEL);
                if (!(rawPanel instanceof JSONObject)
                        || !isValidTrackpadPanelObject((JSONObject) rawPanel)) {
                    return false;
                }
            }
            if (layerObj.has(KeyboardConfigSerializer.KEY_TRACKPAD_SWITCH_BUTTON)
                    && !layerObj.isNull(KeyboardConfigSerializer.KEY_TRACKPAD_SWITCH_BUTTON)) {
                Object rawSwitchButton = layerObj.opt(KeyboardConfigSerializer.KEY_TRACKPAD_SWITCH_BUTTON);
                if (!(rawSwitchButton instanceof JSONObject)
                        || !isValidButtonObject((JSONObject) rawSwitchButton)) {
                    return false;
                }
            }
            if (layerObj.has(KeyboardConfigSerializer.KEY_BUTTONS)
                    && !layerObj.isNull(KeyboardConfigSerializer.KEY_BUTTONS)) {
                Object rawLayerButtons = layerObj.opt(KeyboardConfigSerializer.KEY_BUTTONS);
                if (!(rawLayerButtons instanceof JSONArray)
                        || !isValidButtonsArray((JSONArray) rawLayerButtons)) {
                    return false;
                }
            }
            if (layerObj.has(KeyboardConfigSerializer.KEY_TRACKPAD_BUTTONS)
                    && !layerObj.isNull(KeyboardConfigSerializer.KEY_TRACKPAD_BUTTONS)) {
                Object rawTrackpadButtons = layerObj.opt(KeyboardConfigSerializer.KEY_TRACKPAD_BUTTONS);
                if (!(rawTrackpadButtons instanceof JSONArray)
                        || !isValidButtonsArray(
                        (JSONArray) rawTrackpadButtons,
                        LayerConfig.TRACKPAD_SWITCH_BUTTON_ID
                )) {
                    return false;
                }
            }
            if (layerObj.has(KeyboardConfigSerializer.KEY_BUTTON_ACTIONS)
                    && !layerObj.isNull(KeyboardConfigSerializer.KEY_BUTTON_ACTIONS)) {
                Object rawActions = layerObj.opt(KeyboardConfigSerializer.KEY_BUTTON_ACTIONS);
                if (!(rawActions instanceof JSONObject)
                        || !isValidButtonActionsObject((JSONObject) rawActions)) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isValidButtonActionsObject(JSONObject actionsObj) {
        Iterator<String> buttonIds = actionsObj.keys();
        while (buttonIds.hasNext()) {
            String buttonId = buttonIds.next();
            Object rawGestures = actionsObj.opt(buttonId);
            if (!(rawGestures instanceof JSONObject)) {
                return false;
            }
            JSONObject gesturesObj = (JSONObject) rawGestures;
            Iterator<String> gestureNames = gesturesObj.keys();
            while (gestureNames.hasNext()) {
                String gestureName = gestureNames.next();
                Object rawAction = gesturesObj.opt(gestureName);
                if (!(rawAction instanceof JSONObject)) {
                    return false;
                }
                JSONObject actionObj = (JSONObject) rawAction;
                if (!isValidOptionalString(actionObj, "type")
                        || !isValidOptionalString(actionObj, "value")) {
                    return false;
                }
            }
        }
        return true;
    }

    private static KeyboardConfig normalizeConfig(
            int schemaVersion,
            List<KeyboardLayoutConfig> layouts,
            Set<String> seenLayoutIds,
            Map<Orientation, String> rawActiveIds,
            boolean floatingButtonAnimationEnabled,
            boolean userWordLearningEnabled,
            boolean floatingBallEnabled,
            int trackpadEdgeStripDp
    ) {
        LegacyConfigMigrator migrator = new LegacyConfigMigrator();
        KeyboardConfig defaults = null;

        for (Orientation orientation : Orientation.values()) {
            if (!hasLayoutForOrientation(layouts, orientation)) {
                if (defaults == null) {
                    defaults = migrator.createDefaultConfig();
                }
                KeyboardLayoutConfig fallback = defaults.getActiveLayout(orientation);
                if (fallback != null) {
                    KeyboardLayoutConfig uniqueFallback = ensureUniqueLayoutId(fallback, seenLayoutIds);
                    layouts.add(uniqueFallback);
                    seenLayoutIds.add(uniqueFallback.getId());
                }
            }
        }

        Map<Orientation, String> normalizedActiveIds = new EnumMap<>(Orientation.class);
        for (Orientation orientation : Orientation.values()) {
            String candidateId = rawActiveIds.get(orientation);
            KeyboardLayoutConfig candidate = findLayoutByIdAndOrientation(layouts, candidateId, orientation);
            if (candidate != null) {
                normalizedActiveIds.put(orientation, candidate.getId());
            } else {
                KeyboardLayoutConfig first = findFirstLayoutForOrientation(layouts, orientation);
                if (first != null) {
                    normalizedActiveIds.put(orientation, first.getId());
                }
            }
        }

        return new KeyboardConfig(
                schemaVersion,
                layouts,
                normalizedActiveIds,
                floatingButtonAnimationEnabled,
                userWordLearningEnabled,
                floatingBallEnabled,
                trackpadEdgeStripDp
        );
    }

    private static boolean hasLayoutForOrientation(
            List<KeyboardLayoutConfig> layouts,
            Orientation orientation
    ) {
        return findFirstLayoutForOrientation(layouts, orientation) != null;
    }

    private static KeyboardLayoutConfig findFirstLayoutForOrientation(
            List<KeyboardLayoutConfig> layouts,
            Orientation orientation
    ) {
        for (KeyboardLayoutConfig layout : layouts) {
            if (layout.getOrientation() == orientation) {
                return layout;
            }
        }
        return null;
    }

    private static KeyboardLayoutConfig findLayoutByIdAndOrientation(
            List<KeyboardLayoutConfig> layouts,
            String layoutId,
            Orientation orientation
    ) {
        if (layoutId == null) {
            return null;
        }
        for (KeyboardLayoutConfig layout : layouts) {
            if (layoutId.equals(layout.getId()) && layout.getOrientation() == orientation) {
                return layout;
            }
        }
        return null;
    }

    private static KeyboardLayoutConfig ensureUniqueLayoutId(
            KeyboardLayoutConfig layout,
            Set<String> seenLayoutIds
    ) {
        if (!seenLayoutIds.contains(layout.getId())) {
            return layout;
        }
        int suffix = 2;
        String candidate = layout.getId() + "_" + suffix;
        while (seenLayoutIds.contains(candidate)) {
            suffix++;
            candidate = layout.getId() + "_" + suffix;
        }
        return new KeyboardLayoutConfig(
                candidate,
                layout.getName(),
                layout.getOrientation(),
                layout.getDefaultStyle(),
                layout.getButtons(),
                layout.getLayers(),
                layout.getBaseLayerId()
        );
    }

    private static String getRequiredNonEmptyString(JSONObject obj, String key) {
        Object raw = obj.opt(key);
        if (!(raw instanceof String)) {
            return null;
        }
        String trimmed = ((String) raw).trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean isValidOptionalString(JSONObject obj, String key) {
        if (!obj.has(key) || obj.isNull(key)) {
            return true;
        }
        return obj.opt(key) instanceof String;
    }

    private static boolean isValidOptionalInt(JSONObject obj, String key) {
        if (!obj.has(key) || obj.isNull(key)) {
            return true;
        }
        return obj.opt(key) instanceof Integer;
    }

    private static boolean isValidOptionalBoolean(JSONObject obj, String key) {
        if (!obj.has(key) || obj.isNull(key)) {
            return true;
        }
        return obj.opt(key) instanceof Boolean;
    }
}
