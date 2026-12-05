package com.example.customkeyboardsystemlevel;

import android.content.res.Configuration;

import com.example.customkeyboardsystemlevel.config.Orientation;

import java.util.Objects;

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

    public enum ShowAction {
        /** Ya hay un montaje en cola para esa misma orientación y distribución: no duplicar. */
        KEEP_PENDING_MOUNT,
        /** Ya están montadas las vistas para esa orientación, distribución y teclas: reutilizar. */
        REUSE_MOUNTED_VIEWS,
        /** Hay que retirar lo anterior y montar la distribución destino. */
        REBUILD_VIEWS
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

    public static Orientation resolveWorkingShowOrientation(
            Orientation deviceOrientation,
            Orientation requestedOrientation
    ) {
        if (deviceOrientation != null) {
            return deviceOrientation;
        }
        return requestedOrientation != null ? requestedOrientation : Orientation.PORTRAIT;
    }

    public static boolean isStaleWorkingShowRequest(
            Orientation deviceOrientation,
            Orientation requestedOrientation
    ) {
        return deviceOrientation != null
                && requestedOrientation != null
                && requestedOrientation != deviceOrientation;
    }

    public static ShowAction resolveShowAction(
            Orientation targetOrientation,
            String targetLayoutId,
            boolean hasTargetItems,
            boolean hasMountedViews,
            Orientation mountedOrientation,
            String mountedLayoutId,
            boolean mountedItemsMatch,
            boolean hasPendingMount,
            Orientation pendingOrientation,
            String pendingLayoutId,
            boolean pendingItemsMatch
    ) {
        if (hasTargetItems
                && hasPendingMount
                && pendingItemsMatch
                && Objects.equals(targetOrientation, pendingOrientation)
                && Objects.equals(targetLayoutId, pendingLayoutId)) {
            return ShowAction.KEEP_PENDING_MOUNT;
        }
        if (hasTargetItems
                && hasMountedViews
                && mountedItemsMatch
                && Objects.equals(targetOrientation, mountedOrientation)
                && Objects.equals(targetLayoutId, mountedLayoutId)) {
            return ShowAction.REUSE_MOUNTED_VIEWS;
        }
        return ShowAction.REBUILD_VIEWS;
    }

    public static boolean shouldDeferMountAfterRemoval(boolean hadVisibleViews) {
        return hadVisibleViews;
    }
}
