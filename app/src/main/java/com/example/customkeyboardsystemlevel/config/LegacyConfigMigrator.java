package com.example.customkeyboardsystemlevel.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LegacyConfigMigrator {
    public static final String DEFAULT_PORTRAIT_LAYOUT_ID = "portrait_default";
    public static final String DEFAULT_PORTRAIT_LAYOUT_NAME = "Vertical";
    public static final String DEFAULT_LANDSCAPE_LAYOUT_ID = "landscape_default";
    public static final String DEFAULT_LANDSCAPE_LAYOUT_NAME = "Horizontal";
    public static final String DEFAULT_BASE_LAYER_ID = "base";
    public static final String DEFAULT_BASE_LAYER_NAME = "Base";

    private static final int DEFAULT_INITIAL_X = 0;
    private static final int DEFAULT_INITIAL_Y_OFFSET = 100;
    private static final int OFFSET_INCREMENT = 150;

    public KeyboardConfig migrateOrCreateDefault(ConfigStorage storage) {
        if (storage == null) {
            return createDefaultConfig();
        }
        List<Integer> legacyButtons = parseLegacyButtonNumbers(storage.getLegacyDataList());
        if (legacyButtons.isEmpty()) {
            return createDefaultConfig();
        }

        KeyboardLayoutConfig portraitLayout = migratePortraitLayout(storage, legacyButtons);
        KeyboardLayoutConfig landscapeLayout = createDefaultLayout(
                DEFAULT_LANDSCAPE_LAYOUT_ID,
                DEFAULT_LANDSCAPE_LAYOUT_NAME,
                Orientation.LANDSCAPE
        );

        return buildConfig(portraitLayout, landscapeLayout);
    }

    public KeyboardConfig createDefaultConfig() {
        KeyboardLayoutConfig portraitLayout = createDefaultLayout(
                DEFAULT_PORTRAIT_LAYOUT_ID,
                DEFAULT_PORTRAIT_LAYOUT_NAME,
                Orientation.PORTRAIT
        );
        KeyboardLayoutConfig landscapeLayout = createDefaultLayout(
                DEFAULT_LANDSCAPE_LAYOUT_ID,
                DEFAULT_LANDSCAPE_LAYOUT_NAME,
                Orientation.LANDSCAPE
        );
        return buildConfig(portraitLayout, landscapeLayout);
    }

    private KeyboardLayoutConfig migratePortraitLayout(ConfigStorage storage, List<Integer> itemNumbers) {
        List<ButtonConfig> buttons = new ArrayList<>();
        LayerConfig baseLayer = new LayerConfig(DEFAULT_BASE_LAYER_ID, DEFAULT_BASE_LAYER_NAME);
        int verticalOffset = 0;

        for (Integer itemNumber : itemNumbers) {
            String buttonId = String.valueOf(itemNumber);

            int x = storage.hasLegacyButtonX(itemNumber)
                    ? storage.getLegacyButtonX(itemNumber, DEFAULT_INITIAL_X)
                    : DEFAULT_INITIAL_X;

            int defaultY = DEFAULT_INITIAL_Y_OFFSET + verticalOffset;
            boolean hasY = storage.hasLegacyButtonY(itemNumber);
            int y = hasY ? storage.getLegacyButtonY(itemNumber, defaultY) : defaultY;
            if (!hasY || y == defaultY) {
                verticalOffset += OFFSET_INCREMENT;
            }

            buttons.add(new ButtonConfig(
                    buttonId,
                    x,
                    y,
                    ButtonConfig.DEFAULT_WIDTH_DP,
                    ButtonConfig.DEFAULT_HEIGHT_DP,
                    null
            ));

            String clickText = storage.getLegacyItemText(buttonId);
            if (clickText != null && !clickText.isEmpty()) {
                baseLayer.setAction(buttonId, GestureType.CLICK, KeyAction.text(clickText));
            }

            for (GestureType direction : GestureType.DIRECTIONS) {
                String dirText = storage.getLegacyItemText(buttonId + "." + direction.name());
                if (dirText != null && !dirText.isEmpty()) {
                    baseLayer.setAction(buttonId, direction, KeyAction.text(dirText));
                }
            }
        }

        baseLayer.setButtons(buttons);
        return new KeyboardLayoutConfig(
                DEFAULT_PORTRAIT_LAYOUT_ID,
                DEFAULT_PORTRAIT_LAYOUT_NAME,
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                buttons,
                Collections.singletonList(baseLayer),
                DEFAULT_BASE_LAYER_ID
        );
    }

    private KeyboardLayoutConfig createDefaultLayout(String id, String name, Orientation orientation) {
        ButtonConfig defaultButton = new ButtonConfig(
                "1",
                DEFAULT_INITIAL_X,
                DEFAULT_INITIAL_Y_OFFSET,
                ButtonConfig.DEFAULT_WIDTH_DP,
                ButtonConfig.DEFAULT_HEIGHT_DP,
                null
        );
        LayerConfig baseLayer = new LayerConfig(DEFAULT_BASE_LAYER_ID, DEFAULT_BASE_LAYER_NAME);
        baseLayer.setButtons(Collections.singletonList(defaultButton));
        return new KeyboardLayoutConfig(
                id,
                name,
                orientation,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(defaultButton),
                Collections.singletonList(baseLayer),
                DEFAULT_BASE_LAYER_ID
        );
    }

    private KeyboardConfig buildConfig(
            KeyboardLayoutConfig portraitLayout,
            KeyboardLayoutConfig landscapeLayout
    ) {
        List<KeyboardLayoutConfig> layouts = new ArrayList<>();
        layouts.add(portraitLayout);
        layouts.add(landscapeLayout);

        Map<Orientation, String> activeLayoutIds = new EnumMap<>(Orientation.class);
        activeLayoutIds.put(Orientation.PORTRAIT, portraitLayout.getId());
        activeLayoutIds.put(Orientation.LANDSCAPE, landscapeLayout.getId());

        return new KeyboardConfig(
                KeyboardConfig.CURRENT_SCHEMA_VERSION,
                layouts,
                activeLayoutIds
        );
    }

    static List<Integer> parseLegacyButtonNumbers(String rawDataList) {
        if (rawDataList == null || rawDataList.trim().isEmpty()) {
            return Collections.emptyList();
        }
        Set<Integer> unique = new LinkedHashSet<>();
        String[] parts = rawDataList.split(",");
        for (String part : parts) {
            if (part == null) {
                continue;
            }
            String trimmed = part.trim();
            if (trimmed.isEmpty()) {
                continue;
            }
            try {
                unique.add(Integer.parseInt(trimmed));
            } catch (NumberFormatException ignored) {
                // Ignorar entradas mal formadas para no romper la migración.
            }
        }
        return new ArrayList<>(unique);
    }
}
