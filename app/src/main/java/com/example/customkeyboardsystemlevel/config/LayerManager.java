package com.example.customkeyboardsystemlevel.config;

import java.text.Normalizer;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Lógica de gestión de capas dentro de una distribución:
 * crear con ID único estable, renombrar conservando el ID,
 * resolver capa seleccionada y eliminar impidiendo borrar la última capa
 * y limpiando referencias LAYER_SWITCH huérfanas.
 */
public final class LayerManager {
    public static final int MIN_LAYERS = 1;
    private static final String LAYER_ID_PREFIX = "layer_";

    private LayerManager() {
    }

    public static LayerConfig addLayer(KeyboardLayoutConfig layout, String rawName) {
        return addLayer(layout, rawName, LayerType.NORMAL, null);
    }

    public static LayerConfig addLayer(KeyboardLayoutConfig layout, String rawName, LayerType type) {
        return addLayer(layout, rawName, type, null);
    }

    public static LayerConfig addLayer(
            KeyboardLayoutConfig layout,
            String rawName,
            LayerType type,
            String sourceLayerId
    ) {
        if (layout == null || rawName == null) {
            return null;
        }
        String cleanName = rawName.trim();
        if (cleanName.isEmpty()) {
            return null;
        }
        LayerType resolvedType = type != null ? type : LayerType.NORMAL;
        String uniqueId = generateUniqueLayerId(layout, cleanName);
        LayerConfig newLayer;
        if (resolvedType == LayerType.TRACKPAD) {
            ButtonConfig switchButton = LayerConfig.defaultTrackpadSwitchButton();
            newLayer = new LayerConfig(
                    uniqueId,
                    cleanName,
                    null,
                    LayerType.TRACKPAD,
                    TrackpadPanelConfig.defaultConfig(),
                    switchButton
            );
            String targetLayerId = findFallbackTargetLayerId(layout, uniqueId);
            if (targetLayerId != null) {
                newLayer.setAction(
                        switchButton.getId(),
                        GestureType.CLICK,
                        KeyAction.layerSwitch(targetLayerId)
                );
            }
        } else {
            newLayer = new LayerConfig(uniqueId, cleanName);
            List<ButtonConfig> copiedButtons = resolveSourceButtonsForNewNormalLayer(layout, sourceLayerId);
            newLayer.setButtons(copiedButtons);
        }
        if (!layout.addLayer(newLayer)) {
            return null;
        }
        return layout.findLayerById(uniqueId);
    }

    private static List<ButtonConfig> resolveSourceButtonsForNewNormalLayer(
            KeyboardLayoutConfig layout,
            String sourceLayerId
    ) {
        LayerConfig sourceLayer = null;
        if (sourceLayerId != null && !sourceLayerId.trim().isEmpty()) {
            LayerConfig candidate = layout.findLayerById(sourceLayerId.trim());
            if (candidate != null && !candidate.isTrackpad()) {
                sourceLayer = candidate;
            }
        }
        if (sourceLayer == null) {
            LayerConfig baseLayer = layout.getBaseLayer();
            if (baseLayer != null && !baseLayer.isTrackpad()) {
                sourceLayer = baseLayer;
            }
        }
        if (sourceLayer == null) {
            for (LayerConfig candidate : layout.getLayers()) {
                if (!candidate.isTrackpad()) {
                    sourceLayer = candidate;
                    break;
                }
            }
        }
        if (sourceLayer != null) {
            return sourceLayer.getButtons();
        }
        List<ButtonConfig> layoutButtons = layout.getButtons();
        return layoutButtons != null ? layoutButtons : Collections.<ButtonConfig>emptyList();
    }

    public static boolean updateTrackpadPanel(
            KeyboardLayoutConfig layout,
            String layerId,
            int x,
            int y,
            int widthDp,
            int heightDp
    ) {
        if (layout == null || layerId == null) {
            return false;
        }
        LayerConfig layer = layout.findLayerById(layerId);
        if (layer == null || !layer.isTrackpad()) {
            return false;
        }
        layer.setTrackpadPanel(new TrackpadPanelConfig(x, y, widthDp, heightDp));
        return true;
    }

    public static boolean updateTrackpadSwitchButton(
            KeyboardLayoutConfig layout,
            String layerId,
            int x,
            int y,
            int widthDp,
            int heightDp
    ) {
        if (layout == null || layerId == null) {
            return false;
        }
        LayerConfig layer = layout.findLayerById(layerId);
        if (layer == null || !layer.isTrackpad()) {
            return false;
        }
        ButtonConfig current = layer.getTrackpadSwitchButton();
        String buttonId = current != null ? current.getId() : LayerConfig.TRACKPAD_SWITCH_BUTTON_ID;
        ButtonStyle styleOverride = current != null ? current.getStyleOverride() : null;
        layer.setTrackpadSwitchButton(
                new ButtonConfig(buttonId, x, y, widthDp, heightDp, styleOverride)
        );
        return true;
    }

    public static boolean updateTrackpadButtons(
            KeyboardLayoutConfig layout,
            String layerId,
            List<ButtonConfig> buttons
    ) {
        if (layout == null || layerId == null) {
            return false;
        }
        LayerConfig layer = layout.findLayerById(layerId);
        if (layer == null || !layer.isTrackpad()) {
            return false;
        }
        try {
            layer.setTrackpadButtons(buttons);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    public static boolean renameLayer(KeyboardLayoutConfig layout, String layerId, String rawNewName) {
        if (layout == null || layerId == null || rawNewName == null) {
            return false;
        }
        String cleanName = rawNewName.trim();
        if (cleanName.isEmpty()) {
            return false;
        }
        LayerConfig layer = layout.findLayerById(layerId);
        if (layer == null) {
            return false;
        }
        layer.setName(cleanName);
        return true;
    }

    public static boolean canDeleteLayer(KeyboardLayoutConfig layout) {
        return layout != null && layout.getLayers().size() > MIN_LAYERS;
    }

    public static boolean deleteLayer(KeyboardLayoutConfig layout, String layerId) {
        if (layout == null || layerId == null || !canDeleteLayer(layout)) {
            return false;
        }
        if (layout.findLayerById(layerId) == null) {
            return false;
        }
        boolean removed = layout.removeLayer(layerId);
        if (!removed) {
            return false;
        }
        clearLayerSwitchReferences(layout, layerId);
        return true;
    }

    public static LayerConfig resolveLayer(KeyboardLayoutConfig layout, String selectedLayerId) {
        if (layout == null) {
            return null;
        }
        if (selectedLayerId != null && !selectedLayerId.trim().isEmpty()) {
            LayerConfig found = layout.findLayerById(selectedLayerId.trim());
            if (found != null) {
                return found;
            }
        }
        return layout.getBaseLayer();
    }

    private static void clearLayerSwitchReferences(KeyboardLayoutConfig layout, String deletedLayerId) {
        for (LayerConfig remainingLayer : layout.getLayers()) {
            String switchButtonId = (remainingLayer.isTrackpad()
                    && remainingLayer.getTrackpadSwitchButton() != null)
                    ? remainingLayer.getTrackpadSwitchButton().getId()
                    : null;
            boolean needsTrackpadSwitchReassign = false;

            Map<String, Map<GestureType, KeyAction>> allActions = remainingLayer.getButtonActions();
            for (Map.Entry<String, Map<GestureType, KeyAction>> buttonEntry : allActions.entrySet()) {
                String buttonId = buttonEntry.getKey();
                Map<GestureType, KeyAction> gestureMap = buttonEntry.getValue();
                if (gestureMap == null) {
                    continue;
                }
                for (Map.Entry<GestureType, KeyAction> gestureEntry : gestureMap.entrySet()) {
                    KeyAction action = gestureEntry.getValue();
                    if (action != null
                            && action.getType() == ActionType.LAYER_SWITCH
                            && deletedLayerId.equals(action.getValue())) {
                        if (remainingLayer.isTrackpad()
                                && gestureEntry.getKey() == GestureType.CLICK
                                && buttonId.equals(switchButtonId)) {
                            needsTrackpadSwitchReassign = true;
                        } else {
                            remainingLayer.setAction(buttonId, gestureEntry.getKey(), KeyAction.none());
                        }
                    }
                }
            }

            if (needsTrackpadSwitchReassign && switchButtonId != null) {
                String fallbackTargetId = findFallbackTargetLayerId(layout, remainingLayer.getId());
                if (fallbackTargetId != null) {
                    remainingLayer.setAction(
                            switchButtonId,
                            GestureType.CLICK,
                            KeyAction.layerSwitch(fallbackTargetId)
                    );
                } else {
                    remainingLayer.setAction(switchButtonId, GestureType.CLICK, KeyAction.none());
                }
            }
        }
    }

    private static String findFallbackTargetLayerId(KeyboardLayoutConfig layout, String excludedLayerId) {
        if (layout == null) {
            return null;
        }
        LayerConfig baseLayer = layout.getBaseLayer();
        if (baseLayer != null && !baseLayer.getId().equals(excludedLayerId)) {
            return baseLayer.getId();
        }
        for (LayerConfig candidate : layout.getLayers()) {
            if (!candidate.getId().equals(excludedLayerId)) {
                return candidate.getId();
            }
        }
        return null;
    }

    private static String generateUniqueLayerId(KeyboardLayoutConfig layout, String cleanName) {
        String slug = slugify(cleanName);
        String baseCandidate = slug.isEmpty()
                ? (LAYER_ID_PREFIX + (layout.getLayers().size() + 1))
                : (LAYER_ID_PREFIX + slug);

        if (layout.findLayerById(baseCandidate) == null) {
            return baseCandidate;
        }
        int suffix = 2;
        while (layout.findLayerById(baseCandidate + "_" + suffix) != null) {
            suffix++;
        }
        return baseCandidate + "_" + suffix;
    }

    private static String slugify(String input) {
        if (input == null) {
            return "";
        }
        String normalized = Normalizer.normalize(input, Normalizer.Form.NFD);
        StringBuilder sb = new StringBuilder();
        boolean lastWasUnderscore = false;
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (Character.getType(c) == Character.NON_SPACING_MARK) {
                continue;
            }
            char lower = Character.toLowerCase(c);
            if ((lower >= 'a' && lower <= 'z') || (lower >= '0' && lower <= '9')) {
                sb.append(lower);
                lastWasUnderscore = false;
            } else if (!lastWasUnderscore && sb.length() > 0) {
                sb.append('_');
                lastWasUnderscore = true;
            }
        }
        int end = sb.length();
        while (end > 0 && sb.charAt(end - 1) == '_') {
            end--;
        }
        return sb.substring(0, end).toLowerCase(Locale.ROOT);
    }
}
