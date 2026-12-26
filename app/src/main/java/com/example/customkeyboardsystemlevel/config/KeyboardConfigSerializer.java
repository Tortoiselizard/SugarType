package com.example.customkeyboardsystemlevel.config;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public final class KeyboardConfigSerializer {
    static final String KEY_SCHEMA_VERSION = "schemaVersion";
    static final String KEY_FLOATING_BUTTON_ANIMATION_ENABLED = "floatingButtonAnimationEnabled";
    static final String KEY_USER_WORD_LEARNING_ENABLED = "userWordLearningEnabled";
    static final String KEY_FLOATING_BALL_ENABLED = "floatingBallEnabled";
    static final String KEY_TRACKPAD_EDGE_STRIP_DP = "trackpadEdgeStripDp";
    static final String KEY_ACTIVE_LAYOUT_IDS = "activeLayoutIds";
    static final String KEY_LAYOUTS = "layouts";

    static final String KEY_ID = "id";
    static final String KEY_NAME = "name";
    static final String KEY_ORIENTATION = "orientation";
    static final String KEY_BASE_LAYER_ID = "baseLayerId";
    static final String KEY_DEFAULT_STYLE = "defaultStyle";
    static final String KEY_BUTTONS = "buttons";
    static final String KEY_LAYERS = "layers";

    private static final String KEY_X = "x";
    private static final String KEY_Y = "y";
    private static final String KEY_WIDTH_DP = "widthDp";
    private static final String KEY_HEIGHT_DP = "heightDp";
    static final String KEY_STYLE_OVERRIDE = "styleOverride";
    static final String KEY_SUGGESTION_ANCHOR_EDGE = "suggestionAnchorEdge";

    private static final String KEY_BG_COLOR = "backgroundColor";
    private static final String KEY_BG_OPACITY = "backgroundOpacity";
    private static final String KEY_BORDER_COLOR = "borderColor";
    private static final String KEY_BORDER_OPACITY = "borderOpacity";
    private static final String KEY_BORDER_WIDTH_DP = "borderWidthDp";

    static final String KEY_BUTTON_ACTIONS = "buttonActions";
    static final String KEY_LAYER_TYPE = "layerType";
    static final String KEY_TRACKPAD_PANEL = "trackpadPanel";
    static final String KEY_TRACKPAD_SWITCH_BUTTON = "trackpadSwitchButton";
    static final String KEY_TRACKPAD_BUTTONS = "trackpadButtons";
    private static final String KEY_TYPE = "type";
    private static final String KEY_VALUE = "value";

    private static final int PRETTY_INDENT_SPACES = 2;

    private KeyboardConfigSerializer() {
    }

    public static String toJson(KeyboardConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("KeyboardConfig must not be null");
        }
        try {
            return toRootJsonObject(config).toString();
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to serialize keyboard configuration", e);
        }
    }

    public static String toPrettyJson(KeyboardConfig config) {
        if (config == null) {
            throw new IllegalArgumentException("KeyboardConfig must not be null");
        }
        try {
            return toRootJsonObject(config).toString(PRETTY_INDENT_SPACES);
        } catch (JSONException e) {
            throw new IllegalStateException("Failed to serialize keyboard configuration", e);
        }
    }

    private static JSONObject toRootJsonObject(KeyboardConfig config) throws JSONException {
        JSONObject root = new JSONObject();
        root.put(KEY_SCHEMA_VERSION, config.getSchemaVersion());
        root.put(KEY_FLOATING_BUTTON_ANIMATION_ENABLED, config.isFloatingButtonAnimationEnabled());
        root.put(KEY_USER_WORD_LEARNING_ENABLED, config.isUserWordLearningEnabled());
        root.put(KEY_FLOATING_BALL_ENABLED, config.isFloatingBallEnabled());
        root.put(KEY_TRACKPAD_EDGE_STRIP_DP, config.getTrackpadEdgeStripDp());

        JSONObject activeIdsObj = new JSONObject();
        for (Map.Entry<Orientation, String> entry : config.getActiveLayoutIds().entrySet()) {
            activeIdsObj.put(entry.getKey().name(), entry.getValue());
        }
        root.put(KEY_ACTIVE_LAYOUT_IDS, activeIdsObj);

        JSONArray layoutsArray = new JSONArray();
        for (KeyboardLayoutConfig layout : config.getLayouts()) {
            layoutsArray.put(layoutToJson(layout));
        }
        root.put(KEY_LAYOUTS, layoutsArray);

        return root;
    }

    public static KeyboardConfig fromJson(String json) {
        if (json == null || json.trim().isEmpty()) {
            throw new IllegalArgumentException("Keyboard configuration JSON must not be empty");
        }
        try {
            JSONObject root = new JSONObject(json);
            int schemaVersion = root.optInt(KEY_SCHEMA_VERSION, KeyboardConfig.CURRENT_SCHEMA_VERSION);
            boolean floatingButtonAnimationEnabled = root.optBoolean(
                    KEY_FLOATING_BUTTON_ANIMATION_ENABLED,
                    KeyboardConfig.DEFAULT_FLOATING_BUTTON_ANIMATION_ENABLED
            );
            boolean userWordLearningEnabled = root.optBoolean(
                    KEY_USER_WORD_LEARNING_ENABLED,
                    KeyboardConfig.DEFAULT_USER_WORD_LEARNING_ENABLED
            );
            boolean floatingBallEnabled = root.optBoolean(
                    KEY_FLOATING_BALL_ENABLED,
                    KeyboardConfig.DEFAULT_FLOATING_BALL_ENABLED
            );
            int trackpadEdgeStripDp = KeyboardConfig.clampTrackpadEdgeStripDp(
                    root.optInt(
                            KEY_TRACKPAD_EDGE_STRIP_DP,
                            KeyboardConfig.DEFAULT_TRACKPAD_EDGE_STRIP_DP
                    )
            );

            Map<Orientation, String> activeLayoutIds = new EnumMap<>(Orientation.class);
            JSONObject activeIdsObj = root.optJSONObject(KEY_ACTIVE_LAYOUT_IDS);
            if (activeIdsObj != null) {
                Iterator<String> keys = activeIdsObj.keys();
                while (keys.hasNext()) {
                    String key = keys.next();
                    Orientation orientation = Orientation.fromName(key, null);
                    String layoutId = activeIdsObj.optString(key, "");
                    if (orientation != null && !layoutId.isEmpty()) {
                        activeLayoutIds.put(orientation, layoutId);
                    }
                }
            }

            List<KeyboardLayoutConfig> layouts = new ArrayList<>();
            JSONArray layoutsArray = root.optJSONArray(KEY_LAYOUTS);
            if (layoutsArray != null) {
                for (int i = 0; i < layoutsArray.length(); i++) {
                    JSONObject layoutObj = layoutsArray.optJSONObject(i);
                    if (layoutObj != null) {
                        layouts.add(layoutFromJson(layoutObj));
                    }
                }
            }

            return new KeyboardConfig(
                    schemaVersion,
                    layouts,
                    activeLayoutIds,
                    floatingButtonAnimationEnabled,
                    userWordLearningEnabled,
                    floatingBallEnabled,
                    trackpadEdgeStripDp
            );
        } catch (JSONException e) {
            throw new IllegalArgumentException("Failed to parse keyboard configuration JSON", e);
        }
    }

    private static JSONObject layoutToJson(KeyboardLayoutConfig layout) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put(KEY_ID, layout.getId());
        obj.put(KEY_NAME, layout.getName());
        obj.put(KEY_ORIENTATION, layout.getOrientation().name());
        obj.put(KEY_BASE_LAYER_ID, layout.getBaseLayerId());
        obj.put(KEY_DEFAULT_STYLE, styleToJson(layout.getDefaultStyle()));

        JSONArray buttonsArray = new JSONArray();
        for (ButtonConfig button : layout.getButtons()) {
            buttonsArray.put(buttonToJson(button));
        }
        obj.put(KEY_BUTTONS, buttonsArray);

        JSONArray layersArray = new JSONArray();
        for (LayerConfig layer : layout.getLayers()) {
            layersArray.put(layerToJson(layer));
        }
        obj.put(KEY_LAYERS, layersArray);

        return obj;
    }

    static KeyboardLayoutConfig layoutFromJson(JSONObject obj) throws JSONException {
        String id = obj.getString(KEY_ID);
        String name = obj.optString(KEY_NAME, id);
        Orientation orientation = Orientation.fromName(
                obj.optString(KEY_ORIENTATION, Orientation.PORTRAIT.name()),
                Orientation.PORTRAIT
        );
        String baseLayerId = obj.optString(KEY_BASE_LAYER_ID, "");

        JSONObject defaultStyleObj = obj.optJSONObject(KEY_DEFAULT_STYLE);
        ButtonStyle defaultStyle = defaultStyleObj != null
                ? styleFromJson(defaultStyleObj)
                : ButtonStyle.defaultTranslucent();

        List<ButtonConfig> buttons = new ArrayList<>();
        JSONArray buttonsArray = obj.optJSONArray(KEY_BUTTONS);
        if (buttonsArray != null) {
            for (int i = 0; i < buttonsArray.length(); i++) {
                JSONObject buttonObj = buttonsArray.optJSONObject(i);
                if (buttonObj != null) {
                    buttons.add(buttonFromJson(buttonObj));
                }
            }
        }

        List<LayerConfig> layers = new ArrayList<>();
        JSONArray layersArray = obj.optJSONArray(KEY_LAYERS);
        if (layersArray != null) {
            for (int i = 0; i < layersArray.length(); i++) {
                JSONObject layerObj = layersArray.optJSONObject(i);
                if (layerObj != null) {
                    LayerConfig layer = layerFromJson(layerObj);
                    boolean hasExplicitButtons = layerObj.has(KEY_BUTTONS) && !layerObj.isNull(KEY_BUTTONS);
                    if (!hasExplicitButtons && !layer.isTrackpad() && !buttons.isEmpty()) {
                        layer.setButtons(buttons);
                    }
                    layers.add(layer);
                }
            }
        }

        return new KeyboardLayoutConfig(
                id,
                name,
                orientation,
                defaultStyle,
                buttons,
                layers,
                baseLayerId
        );
    }

    private static JSONObject buttonToJson(ButtonConfig button) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put(KEY_ID, button.getId());
        obj.put(KEY_X, button.getX());
        obj.put(KEY_Y, button.getY());
        obj.put(KEY_WIDTH_DP, button.getWidthDp());
        obj.put(KEY_HEIGHT_DP, button.getHeightDp());
        if (button.getStyleOverride() != null) {
            obj.put(KEY_STYLE_OVERRIDE, styleToJson(button.getStyleOverride()));
        }
        obj.put(KEY_SUGGESTION_ANCHOR_EDGE, button.getSuggestionAnchorEdge().name());
        return obj;
    }

    private static ButtonConfig buttonFromJson(JSONObject obj) throws JSONException {
        String id = obj.getString(KEY_ID);
        int x = obj.optInt(KEY_X, 0);
        int y = obj.optInt(KEY_Y, 0);
        int widthDp = obj.optInt(KEY_WIDTH_DP, ButtonConfig.DEFAULT_WIDTH_DP);
        int heightDp = obj.optInt(KEY_HEIGHT_DP, ButtonConfig.DEFAULT_HEIGHT_DP);
        JSONObject overrideObj = obj.optJSONObject(KEY_STYLE_OVERRIDE);
        ButtonStyle styleOverride = overrideObj != null ? styleFromJson(overrideObj) : null;
        SuggestionAnchorEdge suggestionAnchorEdge = SuggestionAnchorEdge.fromName(
                obj.optString(
                        KEY_SUGGESTION_ANCHOR_EDGE,
                        ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE.name()
                ),
                ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE
        );
        return new ButtonConfig(id, x, y, widthDp, heightDp, styleOverride, suggestionAnchorEdge);
    }

    private static JSONObject styleToJson(ButtonStyle style) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put(KEY_BG_COLOR, style.getBackgroundColor());
        obj.put(KEY_BG_OPACITY, style.getBackgroundOpacity());
        obj.put(KEY_BORDER_COLOR, style.getBorderColor());
        obj.put(KEY_BORDER_OPACITY, style.getBorderOpacity());
        obj.put(KEY_BORDER_WIDTH_DP, style.getBorderWidthDp());
        return obj;
    }

    private static ButtonStyle styleFromJson(JSONObject obj) {
        int bgColor = obj.optInt(KEY_BG_COLOR, ButtonStyle.DEFAULT_BACKGROUND_COLOR);
        int bgOpacity = obj.optInt(KEY_BG_OPACITY, ButtonStyle.DEFAULT_BACKGROUND_OPACITY);
        int borderColor = obj.optInt(KEY_BORDER_COLOR, ButtonStyle.DEFAULT_BORDER_COLOR);
        int borderOpacity = obj.optInt(KEY_BORDER_OPACITY, ButtonStyle.DEFAULT_BORDER_OPACITY);
        int borderWidthDp = obj.optInt(KEY_BORDER_WIDTH_DP, ButtonStyle.DEFAULT_BORDER_WIDTH_DP);
        return new ButtonStyle(bgColor, bgOpacity, borderColor, borderOpacity, borderWidthDp);
    }

    private static JSONObject trackpadPanelToJson(TrackpadPanelConfig panel) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put(KEY_X, panel.getX());
        obj.put(KEY_Y, panel.getY());
        obj.put(KEY_WIDTH_DP, panel.getWidthDp());
        obj.put(KEY_HEIGHT_DP, panel.getHeightDp());
        return obj;
    }

    private static TrackpadPanelConfig trackpadPanelFromJson(JSONObject obj) {
        int x = obj.optInt(KEY_X, TrackpadPanelConfig.DEFAULT_X);
        int y = obj.optInt(KEY_Y, TrackpadPanelConfig.DEFAULT_Y);
        int widthDp = obj.optInt(KEY_WIDTH_DP, TrackpadPanelConfig.DEFAULT_WIDTH_DP);
        int heightDp = obj.optInt(KEY_HEIGHT_DP, TrackpadPanelConfig.DEFAULT_HEIGHT_DP);
        return new TrackpadPanelConfig(x, y, widthDp, heightDp);
    }

    private static JSONObject layerToJson(LayerConfig layer) throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put(KEY_ID, layer.getId());
        obj.put(KEY_NAME, layer.getName());
        obj.put(KEY_LAYER_TYPE, layer.getType().name());
        if (layer.getTrackpadPanel() != null) {
            obj.put(KEY_TRACKPAD_PANEL, trackpadPanelToJson(layer.getTrackpadPanel()));
        }
        if (layer.getTrackpadSwitchButton() != null) {
            obj.put(KEY_TRACKPAD_SWITCH_BUTTON, buttonToJson(layer.getTrackpadSwitchButton()));
        }
        List<ButtonConfig> buttons = layer.getButtons();
        if (!layer.isTrackpad() || !buttons.isEmpty()) {
            JSONArray buttonsArray = new JSONArray();
            for (ButtonConfig button : buttons) {
                buttonsArray.put(buttonToJson(button));
            }
            obj.put(KEY_BUTTONS, buttonsArray);
        }
        List<ButtonConfig> trackpadButtons = layer.getTrackpadButtons();
        if (!trackpadButtons.isEmpty()) {
            JSONArray trackpadButtonsArray = new JSONArray();
            for (ButtonConfig button : trackpadButtons) {
                trackpadButtonsArray.put(buttonToJson(button));
            }
            obj.put(KEY_TRACKPAD_BUTTONS, trackpadButtonsArray);
        }

        JSONObject actionsObj = new JSONObject();
        for (Map.Entry<String, Map<GestureType, KeyAction>> buttonEntry : layer.getButtonActions().entrySet()) {
            JSONObject gesturesObj = new JSONObject();
            for (Map.Entry<GestureType, KeyAction> gestureEntry : buttonEntry.getValue().entrySet()) {
                KeyAction action = gestureEntry.getValue();
                if (action != null && !action.isNone()) {
                    JSONObject actionObj = new JSONObject();
                    actionObj.put(KEY_TYPE, action.getType().name());
                    actionObj.put(KEY_VALUE, action.getValue());
                    gesturesObj.put(gestureEntry.getKey().name(), actionObj);
                }
            }
            if (gesturesObj.length() > 0) {
                actionsObj.put(buttonEntry.getKey(), gesturesObj);
            }
        }
        obj.put(KEY_BUTTON_ACTIONS, actionsObj);

        return obj;
    }

    private static LayerConfig layerFromJson(JSONObject obj) throws JSONException {
        String id = obj.getString(KEY_ID);
        String name = obj.optString(KEY_NAME, id);
        LayerType layerType = LayerType.fromName(
                obj.optString(KEY_LAYER_TYPE, LayerType.NORMAL.name()),
                LayerType.NORMAL
        );
        JSONObject panelObj = obj.optJSONObject(KEY_TRACKPAD_PANEL);
        TrackpadPanelConfig trackpadPanel = panelObj != null ? trackpadPanelFromJson(panelObj) : null;
        JSONObject switchButtonObj = obj.optJSONObject(KEY_TRACKPAD_SWITCH_BUTTON);
        ButtonConfig trackpadSwitchButton = switchButtonObj != null ? buttonFromJson(switchButtonObj) : null;
        List<ButtonConfig> buttons = new ArrayList<>();
        JSONArray buttonsArray = obj.optJSONArray(KEY_BUTTONS);
        if (buttonsArray != null) {
            for (int i = 0; i < buttonsArray.length(); i++) {
                JSONObject buttonObj = buttonsArray.optJSONObject(i);
                if (buttonObj != null) {
                    buttons.add(buttonFromJson(buttonObj));
                }
            }
        }
        List<ButtonConfig> trackpadButtons = new ArrayList<>();
        JSONArray trackpadButtonsArray = obj.optJSONArray(KEY_TRACKPAD_BUTTONS);
        if (trackpadButtonsArray != null) {
            for (int i = 0; i < trackpadButtonsArray.length(); i++) {
                JSONObject buttonObj = trackpadButtonsArray.optJSONObject(i);
                if (buttonObj != null) {
                    trackpadButtons.add(buttonFromJson(buttonObj));
                }
            }
        }

        LayerConfig layer = new LayerConfig(
                id,
                name,
                null,
                layerType,
                trackpadPanel,
                trackpadSwitchButton,
                trackpadButtons,
                buttons
        );

        JSONObject actionsObj = obj.optJSONObject(KEY_BUTTON_ACTIONS);
        if (actionsObj != null) {
            Iterator<String> buttonIds = actionsObj.keys();
            while (buttonIds.hasNext()) {
                String buttonId = buttonIds.next();
                JSONObject gesturesObj = actionsObj.optJSONObject(buttonId);
                if (gesturesObj == null) {
                    continue;
                }
                Iterator<String> gestureNames = gesturesObj.keys();
                while (gestureNames.hasNext()) {
                    String gestureName = gestureNames.next();
                    GestureType gesture = GestureType.fromName(gestureName);
                    JSONObject actionObj = gesturesObj.optJSONObject(gestureName);
                    if (gesture == null || actionObj == null) {
                        continue;
                    }
                    ActionType type = ActionType.fromName(
                            actionObj.optString(KEY_TYPE, ActionType.NONE.name()),
                            ActionType.NONE
                    );
                    String value = actionObj.optString(KEY_VALUE, "");
                    if (type == ActionType.REPEAT_PRIMARY && gesture != GestureType.HOLD) {
                        layer.setAction(buttonId, gesture, KeyAction.none());
                    } else {
                        layer.setAction(buttonId, gesture, new KeyAction(type, value));
                    }
                }
            }
        }

        return layer;
    }
}
