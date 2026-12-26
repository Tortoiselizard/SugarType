package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

/**
 * Reglas puras (sin dependencias de Android) para decidir qué capa desplegar
 * al tocar la bola flotante en estado activado (SUG-103) y cuándo conservar
 * el panel abierto manualmente sin campo de texto.
 */
public final class FloatingBallLaunchPolicy {

    /** Equivale a android.text.InputType.TYPE_NULL sin acoplar tests JVM a Android. */
    public static final int INPUT_TYPE_NULL = InputVisibilityPolicy.INPUT_TYPE_NULL;

    private FloatingBallLaunchPolicy() {
    }

    /**
     * Determina si realmente existe un campo de texto editable activo.
     * Ignora avisos vacíos del sistema (TYPE_NULL o sin InputConnection) donde no se puede escribir.
     */
    public static boolean hasActiveTextInput(
            boolean hasEditorInfo,
            int inputType,
            boolean hasInputConnection
    ) {
        return hasEditorInfo && hasInputConnection && inputType != INPUT_TYPE_NULL;
    }

    /**
     * Busca el id de la primera capa tipo TRACKPAD definida en la distribución actual.
     * Devuelve cadena vacía si la distribución es nula o no contiene ninguna capa Trackpad.
     */
    public static String findFirstTrackpadLayerId(KeyboardLayoutConfig layout) {
        if (layout == null) {
            return "";
        }
        for (LayerConfig layer : layout.getLayers()) {
            if (layer != null && layer.isTrackpad()) {
                return layer.getId();
            }
        }
        return "";
    }

    /**
     * Resuelve qué capa abrir al tocar la bola flotante activada:
     * - Con campo de texto activo: prioriza la capa base de botones normales.
     * - Sin campo de texto activo: prioriza la primera capa Trackpad si existe;
     *   en caso contrario, cae a la capa base de botones normales.
     */
    public static String resolveTargetLayerId(
            KeyboardLayoutConfig layout,
            boolean hasActiveInput
    ) {
        if (layout == null) {
            return "";
        }
        if (!hasActiveInput) {
            String trackpadLayerId = findFirstTrackpadLayerId(layout);
            if (!trackpadLayerId.isEmpty()) {
                return trackpadLayerId;
            }
        }
        LayerConfig baseLayer = layout.getBaseLayer();
        return baseLayer != null ? baseLayer.getId() : "";
    }

    /**
     * Indica si el toque sobre la bola flotante activada puede desplegar SugarType.
     * Mientras el modo edición (Edit ON) está activo, tocar la bola solo la comprime
     * y no debe sobreescribir ni desincronizar las vistas de edición.
     */
    public static boolean canLaunchFromFloatingBall(boolean isEditingActive) {
        return !isEditingActive;
    }

    /**
     * Cuando SugarType fue desplegado manualmente desde la bola sin campo de texto,
     * evita que cambios de ventana sin input real oculten el Trackpad o los botones.
     */
    public static boolean shouldKeepManualOverlayWithoutInput(
            boolean openedManuallyWithoutInput,
            boolean hasEditorInfo,
            int inputType,
            boolean hasInputConnection
    ) {
        return openedManuallyWithoutInput
                && !hasActiveTextInput(hasEditorInfo, inputType, hasInputConnection);
    }
}
