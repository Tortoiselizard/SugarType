package com.example.customkeyboardsystemlevel;

/**
 * Reglas puras (sin dependencias de Android) para decidir cuándo apagar o
 * sincronizar el modo edición (EDITING) de los botones flotantes al cambiar
 * el ciclo de vida de MainActivity o de la tarea de la app.
 */
public final class EditModeLifecyclePolicy {

    private EditModeLifecyclePolicy() {
    }

    /**
     * Decide si MainActivity.onStop() debe apagar el modo edición.
     * Se apaga al salir de la app (Home, Atrás, cambiar de app, selector externo),
     * pero se conserva cuando la Activity solo se recrea por rotación o cambio de configuración.
     */
    public static boolean shouldStopEditingOnActivityStop(
            boolean isChangingConfigurations,
            boolean isEditingActive
    ) {
        return !isChangingConfigurations && isEditingActive;
    }

    /**
     * Decide si FloatingButtonService.onTaskRemoved() debe limpiar y detener el servicio.
     * Solo aplica cuando el servicio está en modo EDITING; nunca en modo WORKING.
     */
    public static boolean shouldStopEditingOnTaskRemoved(boolean isServiceInEditingState) {
        return isServiceInEditingState;
    }

    /**
     * Decide si una solicitud de salida del modo edición puede detener FloatingButtonService.
     * Protege el teclado normal en modo WORKING para no cortarlo nunca.
     */
    public static boolean shouldStopServiceForEditingExit(boolean isServiceInEditingState) {
        return isServiceInEditingState;
    }

    /**
     * Decide el estado visual del botón Edit al volver a MainActivity (onResume).
     */
    public static boolean shouldSyncEditButtonActive(boolean isServiceEditingActive) {
        return isServiceEditingActive;
    }
}
