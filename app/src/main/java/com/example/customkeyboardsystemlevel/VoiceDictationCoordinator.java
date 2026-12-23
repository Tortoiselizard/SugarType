package com.example.customkeyboardsystemlevel;

import androidx.annotation.NonNull;

import java.util.Objects;

/**
 * Orquesta el flujo de dictado por voz entre el botón del teclado, el filtro de contraseñas
 * ({@link VoiceDictationPolicy}) y {@link VoiceDictationController}.
 *
 * ZONA SENSIBLE: nunca registra ni guarda el texto dictado, valida el campo antes de iniciar
 * y vuelve a validarlo justo antes de escribir por si el foco cambió a una contraseña.
 */
public class VoiceDictationCoordinator {

    public enum Notice {
        PERMISSION_REQUIRED,
        SERVICE_UNAVAILABLE,
        PASSWORD_BLOCKED,
        DICTATION_FAILED
    }

    public interface Host {
        @NonNull
        VoiceDictationPolicy.FieldStatus getFieldStatus();

        void setListeningIndicator(boolean listening);

        void commitDictatedText(@NonNull String text);

        void requestRecordAudioPermission();

        void notifyUser(@NonNull Notice notice);

        default boolean isEditingActive() {
            return false;
        }
    }

    private final VoiceDictationController controller;
    private final Host host;
    private boolean released = false;

    public VoiceDictationCoordinator(
            @NonNull VoiceDictationController.VoiceRecognitionEngine engine,
            @NonNull VoiceDictationController.PermissionChecker permissionChecker,
            @NonNull Host host
    ) {
        this(new VoiceDictationController(engine, permissionChecker, null), host);
    }

    public VoiceDictationCoordinator(
            @NonNull VoiceDictationController controller,
            @NonNull Host host
    ) {
        this.controller = Objects.requireNonNull(controller, "controller");
        this.host = Objects.requireNonNull(host, "host");
        this.controller.setListener(new ControllerListener());
    }

    public boolean isListening() {
        return !released && controller.isListening();
    }

    public void onTriggerDictation() {
        if (released) {
            return;
        }
        if (host.isEditingActive()) {
            cancelSession();
            return;
        }
        if (controller.isListening()) {
            cancelSession();
            return;
        }

        VoiceDictationPolicy.FieldStatus fieldStatus = safeFieldStatus();
        if (fieldStatus == VoiceDictationPolicy.FieldStatus.PASSWORD_BLOCKED) {
            host.setListeningIndicator(false);
            host.notifyUser(Notice.PASSWORD_BLOCKED);
            return;
        }
        if (fieldStatus != VoiceDictationPolicy.FieldStatus.ALLOWED) {
            host.setListeningIndicator(false);
            return;
        }

        boolean started = controller.startListening();
        if (!started && !controller.isListening()) {
            host.setListeningIndicator(false);
        }
    }

    public void cancelSession() {
        if (released) {
            return;
        }
        controller.cancel();
        host.setListeningIndicator(false);
    }

    public void onButtonStateChanged(boolean isEditing) {
        if (VoiceDictationPolicy.shouldCancelOnButtonState(isEditing)) {
            cancelSession();
        }
    }

    public void release() {
        if (released) {
            return;
        }
        released = true;
        controller.release();
        host.setListeningIndicator(false);
    }

    @NonNull
    private VoiceDictationPolicy.FieldStatus safeFieldStatus() {
        VoiceDictationPolicy.FieldStatus status = host.getFieldStatus();
        return status != null ? status : VoiceDictationPolicy.FieldStatus.UNAVAILABLE;
    }

    private final class ControllerListener implements VoiceDictationController.Listener {

        @Override
        public void onStateChanged(@NonNull VoiceDictationController.State state) {
            if (released) {
                return;
            }
            host.setListeningIndicator(state == VoiceDictationController.State.LISTENING);
        }

        @Override
        public void onPartialResult(@NonNull String partialText) {
            // No se escriben ni registran resultados parciales.
        }

        @Override
        public void onFinalResult(@NonNull String finalText) {
            if (released) {
                return;
            }
            host.setListeningIndicator(false);
            if (finalText == null || finalText.trim().isEmpty()) {
                return;
            }
            if (safeFieldStatus() != VoiceDictationPolicy.FieldStatus.ALLOWED) {
                return;
            }
            host.commitDictatedText(finalText);
        }

        @Override
        public void onError(@NonNull VoiceDictationController.ErrorCode errorCode) {
            if (released) {
                return;
            }
            host.setListeningIndicator(false);
            if (errorCode == VoiceDictationController.ErrorCode.PERMISSION_DENIED) {
                host.notifyUser(Notice.PERMISSION_REQUIRED);
                host.requestRecordAudioPermission();
            } else if (errorCode == VoiceDictationController.ErrorCode.SERVICE_UNAVAILABLE) {
                host.notifyUser(Notice.SERVICE_UNAVAILABLE);
            } else if (errorCode == VoiceDictationController.ErrorCode.AUDIO
                    || errorCode == VoiceDictationController.ErrorCode.NETWORK
                    || errorCode == VoiceDictationController.ErrorCode.BUSY
                    || errorCode == VoiceDictationController.ErrorCode.UNKNOWN) {
                host.notifyUser(Notice.DICTATION_FAILED);
            }
        }
    }
}
