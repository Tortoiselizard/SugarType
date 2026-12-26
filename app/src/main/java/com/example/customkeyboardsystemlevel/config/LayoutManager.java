package com.example.customkeyboardsystemlevel.config;

import java.text.Normalizer;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Lógica de gestión de distribuciones independientes por orientación (Vertical / Horizontal):
 * crear con ID único estable y 1 botón inicial + capa Base, renombrar sin tocar su ID ni datos,
 * activar en una orientación sin afectar la contraria, y eliminar impidiendo borrar la última
 * distribución de una orientación (reasignando la activa si se borra la activa).
 */
public final class LayoutManager {
    public static final int MIN_LAYOUTS_PER_ORIENTATION = 1;
    private static final int DEFAULT_INITIAL_X = 0;
    private static final int DEFAULT_INITIAL_Y = 100;

    private LayoutManager() {
    }

    public static KeyboardLayoutConfig addLayout(
            KeyboardConfig config,
            Orientation orientation,
            String rawName
    ) {
        if (config == null || orientation == null || rawName == null) {
            return null;
        }
        String cleanName = rawName.trim();
        if (cleanName.isEmpty()) {
            return null;
        }

        String uniqueId = generateUniqueLayoutId(config, orientation, cleanName);
        ButtonConfig initialButton = new ButtonConfig(
                "1",
                DEFAULT_INITIAL_X,
                DEFAULT_INITIAL_Y,
                ButtonConfig.DEFAULT_WIDTH_DP,
                ButtonConfig.DEFAULT_HEIGHT_DP,
                null
        );
        LayerConfig baseLayer = new LayerConfig(
                LegacyConfigMigrator.DEFAULT_BASE_LAYER_ID,
                LegacyConfigMigrator.DEFAULT_BASE_LAYER_NAME
        );
        baseLayer.setButtons(Collections.singletonList(initialButton));
        KeyboardLayoutConfig newLayout = new KeyboardLayoutConfig(
                uniqueId,
                cleanName,
                orientation,
                ButtonStyle.defaultTranslucent(),
                Collections.singletonList(initialButton),
                Collections.singletonList(baseLayer),
                LegacyConfigMigrator.DEFAULT_BASE_LAYER_ID
        );

        if (!config.addLayout(newLayout)) {
            return null;
        }
        config.setActiveLayoutId(orientation, uniqueId);
        return config.findLayoutById(uniqueId);
    }

    public static boolean renameLayout(KeyboardConfig config, String layoutId, String rawNewName) {
        if (config == null || layoutId == null || rawNewName == null) {
            return false;
        }
        String cleanName = rawNewName.trim();
        if (cleanName.isEmpty()) {
            return false;
        }
        KeyboardLayoutConfig layout = config.findLayoutById(layoutId);
        if (layout == null) {
            return false;
        }
        layout.setName(cleanName);
        return true;
    }

    public static boolean setActiveLayout(
            KeyboardConfig config,
            Orientation orientation,
            String layoutId
    ) {
        if (config == null || orientation == null || layoutId == null) {
            return false;
        }
        return config.setActiveLayoutId(orientation, layoutId);
    }

    public static boolean canDeleteLayout(KeyboardConfig config, Orientation orientation) {
        return config != null
                && orientation != null
                && config.getLayoutsForOrientation(orientation).size() > MIN_LAYOUTS_PER_ORIENTATION;
    }

    public static boolean deleteLayout(
            KeyboardConfig config,
            Orientation orientation,
            String layoutId
    ) {
        if (config == null || orientation == null || layoutId == null) {
            return false;
        }
        if (!canDeleteLayout(config, orientation)) {
            return false;
        }
        KeyboardLayoutConfig target = config.findLayoutById(layoutId);
        if (target == null || target.getOrientation() != orientation) {
            return false;
        }
        return config.removeLayout(layoutId);
    }

    public static KeyboardLayoutConfig resolveLayout(
            KeyboardConfig config,
            Orientation orientation,
            String preferredLayoutId
    ) {
        if (config == null) {
            return null;
        }
        if (preferredLayoutId != null && !preferredLayoutId.trim().isEmpty()) {
            KeyboardLayoutConfig found = config.findLayoutById(preferredLayoutId.trim());
            if (found != null && (orientation == null || found.getOrientation() == orientation)) {
                return found;
            }
        }
        if (orientation != null) {
            KeyboardLayoutConfig active = config.getActiveLayout(orientation);
            if (active != null) {
                return active;
            }
        }
        return KeyboardConfigRepository.resolveActiveLayout(config, orientation);
    }

    private static String generateUniqueLayoutId(
            KeyboardConfig config,
            Orientation orientation,
            String cleanName
    ) {
        String prefix = orientation == Orientation.LANDSCAPE ? "landscape_" : "portrait_";
        String slug = slugify(cleanName);
        List<KeyboardLayoutConfig> existingForOrientation = config.getLayoutsForOrientation(orientation);
        String baseCandidate = slug.isEmpty()
                ? (prefix + (existingForOrientation.size() + 1))
                : (prefix + slug);

        if (config.findLayoutById(baseCandidate) == null) {
            return baseCandidate;
        }
        int suffix = 2;
        while (config.findLayoutById(baseCandidate + "_" + suffix) != null) {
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
