package com.example.customkeyboardsystemlevel;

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
