package com.example.customkeyboardsystemlevel.config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public final class KeyboardLayoutConfig {
    private final String id;
    private String name;
    private final Orientation orientation;
    private ButtonStyle defaultStyle;
    private final List<ButtonConfig> buttons;
    private final List<LayerConfig> layers;
    private String baseLayerId;

    public KeyboardLayoutConfig(
            String id,
            String name,
            Orientation orientation,
            ButtonStyle defaultStyle,
            List<ButtonConfig> buttons,
            List<LayerConfig> layers,
            String baseLayerId
    ) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("KeyboardLayoutConfig id must not be empty");
        }
        if (orientation == null) {
            throw new IllegalArgumentException("KeyboardLayoutConfig orientation must not be null");
        }
        this.id = id.trim();
        this.name = (name == null || name.trim().isEmpty()) ? this.id : name.trim();
        this.orientation = orientation;
        this.defaultStyle = defaultStyle != null ? defaultStyle.copy() : ButtonStyle.defaultTranslucent();

        this.buttons = new ArrayList<>();
        if (buttons != null) {
            for (ButtonConfig button : buttons) {
                if (button != null) {
                    this.buttons.add(button.copy());
                }
            }
        }

        this.layers = new ArrayList<>();
        if (layers != null) {
            for (LayerConfig layer : layers) {
                if (layer != null) {
                    this.layers.add(layer.copy());
                }
            }
        }

        if (baseLayerId != null && !baseLayerId.trim().isEmpty() && findLayerById(baseLayerId.trim()) != null) {
            this.baseLayerId = baseLayerId.trim();
        } else if (!this.layers.isEmpty()) {
            this.baseLayerId = this.layers.get(0).getId();
        } else {
            this.baseLayerId = "";
        }
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name != null && !name.trim().isEmpty()) {
            this.name = name.trim();
        }
    }

    public Orientation getOrientation() {
        return orientation;
    }

    public ButtonStyle getDefaultStyle() {
        return defaultStyle;
    }

    public void setDefaultStyle(ButtonStyle defaultStyle) {
        this.defaultStyle = defaultStyle != null ? defaultStyle.copy() : ButtonStyle.defaultTranslucent();
    }

    public List<ButtonConfig> getButtons() {
        return Collections.unmodifiableList(buttons);
    }

    public ButtonConfig findButtonById(String buttonId) {
        if (buttonId == null) {
            return null;
        }
        for (ButtonConfig button : buttons) {
            if (buttonId.equals(button.getId())) {
                return button;
            }
        }
        return null;
    }

    public boolean addButton(ButtonConfig button) {
        if (button == null || findButtonById(button.getId()) != null) {
            return false;
        }
        buttons.add(button.copy());
        return true;
    }

    public boolean removeButton(String buttonId) {
        if (buttonId == null) {
            return false;
        }
        for (int i = 0; i < buttons.size(); i++) {
            if (buttonId.equals(buttons.get(i).getId())) {
                buttons.remove(i);
                return true;
            }
        }
        return false;
    }

    public List<LayerConfig> getLayers() {
        return Collections.unmodifiableList(layers);
    }

    public LayerConfig findLayerById(String layerId) {
        if (layerId == null) {
            return null;
        }
        for (LayerConfig layer : layers) {
            if (layerId.equals(layer.getId())) {
                return layer;
            }
        }
        return null;
    }

    public boolean addLayer(LayerConfig layer) {
        if (layer == null || findLayerById(layer.getId()) != null) {
            return false;
        }
        layers.add(layer.copy());
        if (baseLayerId == null || baseLayerId.isEmpty()) {
            baseLayerId = layer.getId();
        }
        return true;
    }

    public boolean removeLayer(String layerId) {
        if (layerId == null || layers.size() <= 1) {
            return false;
        }
        for (int i = 0; i < layers.size(); i++) {
            if (layerId.equals(layers.get(i).getId())) {
                layers.remove(i);
                if (layerId.equals(baseLayerId)) {
                    baseLayerId = layers.isEmpty() ? "" : layers.get(0).getId();
                }
                return true;
            }
        }
        return false;
    }

    public String getBaseLayerId() {
        return baseLayerId;
    }

    public LayerConfig getBaseLayer() {
        LayerConfig base = findLayerById(baseLayerId);
        if (base != null) {
            return base;
        }
        return layers.isEmpty() ? null : layers.get(0);
    }

    public ButtonStyle resolveStyle(ButtonConfig button) {
        return ButtonStyle.resolveEffective(
                defaultStyle,
                button != null ? button.getStyleOverride() : null
        );
    }

    public KeyboardLayoutConfig copy() {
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

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof KeyboardLayoutConfig)) {
            return false;
        }
        KeyboardLayoutConfig that = (KeyboardLayoutConfig) o;
        return Objects.equals(id, that.id)
                && Objects.equals(name, that.name)
                && orientation == that.orientation
                && Objects.equals(defaultStyle, that.defaultStyle)
                && Objects.equals(buttons, that.buttons)
                && Objects.equals(layers, that.layers)
                && Objects.equals(baseLayerId, that.baseLayerId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, name, orientation, defaultStyle, buttons, layers, baseLayerId);
    }
}
