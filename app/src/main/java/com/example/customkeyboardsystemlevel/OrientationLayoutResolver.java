package com.example.customkeyboardsystemlevel;

import android.content.res.Configuration;

import com.example.customkeyboardsystemlevel.config.Orientation;

/**
 * Traduce la orientación física de Android y decide qué acción tomar cuando
 * llega onConfigurationChanged en el servicio de teclas flotantes (SUG-52).
 */
public final class OrientationLayoutResolver {

    public enum Action {
        /** La orientación no cambió: solo recalcular umbrales de gestos. */
        NO_OP,
        /** Cambió la orientación con teclas ocultas: descartar caché sin mostrar nada. */
        DISCARD_HIDDEN_CACHE,
        /** Cambió la orientación con teclas visibles en WORKING: recargar distribución activa en capa base. */
        RELOAD_WORKING_LAYOUT,
        /** Cambió la orientación con teclas visibles en EDITING: conservar distribución de edición. */
        PRESERVE_EDITING_LAYOUT
    }

    private OrientationLayoutResolver() {
    }

    public static Orientation resolveOrientation(Configuration config) {
        if (config == null) {
            return Orientation.PORTRAIT;
        }
        return resolveOrientation(config.orientation);
    }

    public static Orientation resolveOrientation(int configOrientation) {
        if (configOrientation == Configuration.ORIENTATION_LANDSCAPE) {
            return Orientation.LANDSCAPE;
        }
        return Orientation.PORTRAIT;
    }

    public static Action resolveChange(
            Orientation previousOrientation,
            Orientation newOrientation,
            boolean buttonsVisible,
            StatefulButtonView.State buttonState
    ) {
        Orientation safeNew = newOrientation != null ? newOrientation : Orientation.PORTRAIT;
        if (previousOrientation == safeNew) {
            return Action.NO_OP;
        }
        if (!buttonsVisible) {
            return Action.DISCARD_HIDDEN_CACHE;
        }
        if (buttonState == StatefulButtonView.State.EDITING) {
            return Action.PRESERVE_EDITING_LAYOUT;
        }
        return Action.RELOAD_WORKING_LAYOUT;
    }
}
