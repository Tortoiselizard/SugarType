package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

/**
 * Controla en memoria la capa activa del teclado (SUG-50).
 * Resuelve acciones de todos los gestos sobre la capa activa, cambia de capa
 * cuando el destino existe, vuelve a la capa base al ocultar/reabrir (Opción A)
 * e ignora de forma segura cualquier capa eliminada sin crashear.
 */
public final class ActiveLayerController {

    private KeyboardLayoutConfig activeLayout;
    private String activeLayerId = "";

    public void loadLayout(KeyboardLayoutConfig layout) {
        this.activeLayout = layout;
        if (layout == null) {
            this.activeLayerId = "";
            return;
        }
        if (activeLayerId == null || activeLayerId.isEmpty() || layout.findLayerById(activeLayerId) == null) {
            this.activeLayerId = safeBaseLayerId(layout);
        }
    }

    public void clear() {
        this.activeLayout = null;
        this.activeLayerId = "";
    }

    public String getActiveLayerId() {
        if (activeLayout == null) {
            return "";
        }
        if (activeLayerId != null && !activeLayerId.isEmpty() && activeLayout.findLayerById(activeLayerId) != null) {
            return activeLayerId;
        }
        return safeBaseLayerId(activeLayout);
    }

    public LayerConfig getActiveLayer() {
        if (activeLayout == null) {
            return null;
        }
        LayerConfig active = activeLayout.findLayerById(activeLayerId);
        if (active != null) {
            return active;
        }
        return activeLayout.getBaseLayer();
    }

    public boolean isActiveLayerTrackpad() {
        LayerConfig active = getActiveLayer();
        return active != null && active.isTrackpad();
    }

    /**
     * Resuelve el id de la capa destino del botón único de salida de una capa Trackpad.
     * Si el botón tiene una acción LAYER_SWITCH apuntando a una capa existente, usa esa;
     * de lo contrario cae en la capa base para que el usuario nunca quede atrapado.
     */
    public String resolveTrackpadSwitchTargetLayerId() {
        if (activeLayout == null) {
            return "";
        }
        LayerConfig active = getActiveLayer();
        if (active != null) {
            KeyAction action = active.getAction(LayerConfig.TRACKPAD_SWITCH_BUTTON_ID, GestureType.CLICK);
            if (action != null && action.getType() == ActionType.LAYER_SWITCH) {
                String targetId = action.getValue();
                if (targetId != null && !targetId.trim().isEmpty()
                        && !targetId.trim().equals(active.getId())
                        && activeLayout.findLayerById(targetId.trim()) != null) {
                    return targetId.trim();
                }
            }
        }
        return safeBaseLayerId(activeLayout);
    }

    /**
     * Cambia desde la capa Trackpad hacia su capa destino (o capa base como respaldo).
     */
    public boolean switchFromTrackpadToTarget() {
        String targetId = resolveTrackpadSwitchTargetLayerId();
        if (targetId == null || targetId.isEmpty()) {
            return false;
        }
        return switchToLayer(targetId);
    }

    /**
     * Cambia la capa activa si la capa destino existe en la distribución actual.
     * Si la capa destino fue borrada o es inválida, la ignora sin cambiar el estado.
     *
     * @return true si el destino existe y quedó activo; false si se ignoró.
     */
    public boolean switchToLayer(String targetLayerId) {
        if (activeLayout == null || targetLayerId == null || targetLayerId.trim().isEmpty()) {
            return false;
        }
        String normalizedId = targetLayerId.trim();
        if (activeLayout.findLayerById(normalizedId) == null) {
            return false;
        }
        this.activeLayerId = normalizedId;
        return true;
    }

    /**
     * Vuelve siempre a la capa base de la distribución activa (Opción A).
     *
     * @return el id de la capa base resultante (o cadena vacía si no hay distribución).
     */
    public String resetToBase() {
        if (activeLayout == null) {
            this.activeLayerId = "";
            return "";
        }
        this.activeLayerId = safeBaseLayerId(activeLayout);
        return this.activeLayerId;
    }

    /**
     * Resuelve la acción de un botón y gesto (CLICK, HOLD o cualquiera de las 8 direcciones)
     * sobre la capa actualmente activa.
     */
    public KeyAction resolveAction(String buttonId, GestureType gesture) {
        if (buttonId == null || gesture == null) {
            return KeyAction.none();
        }
        LayerConfig layer = getActiveLayer();
        if (layer == null) {
            return KeyAction.none();
        }
        return layer.getAction(buttonId, gesture);
    }

    private static String safeBaseLayerId(KeyboardLayoutConfig layout) {
        if (layout == null) {
            return "";
        }
        LayerConfig base = layout.getBaseLayer();
        return base != null ? base.getId() : "";
    }
}
