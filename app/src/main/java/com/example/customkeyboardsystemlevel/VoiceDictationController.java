package com.example.customkeyboardsystemlevel;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Objects;

/**
 * Controlador de la máquina de estados para el dictado por voz ({@link State#IDLE},
 * {@link State#LISTENING}, {@link State#ERROR}). Descarta callbacks tardíos de sesiones
 * cerradas o canceladas, libera siempre el motor al terminar y nunca conserva ni registra
 * el texto dictado.
 */
public class VoiceDictationController {

    public enum State {
        IDLE,
        LISTENING,
        ERROR
    }

    public enum ErrorCode {
        PERMISSION_DENIED,
        SERVICE_UNAVAILABLE,
        NO_MATCH,
        SPEECH_TIMEOUT,
        NETWORK,
        AUDIO,
        BUSY,
        UNKNOWN
    }

    public interface PermissionChecker {
        boolean hasRecordAudioPermission();
    }

    public interface EngineCallback {
        void onReadyForSpeech();

        void onBeginningOfSpeech();

        void onPartialResult(@NonNull String partialText);

        void onFinalResult(@NonNull String finalText);

        void onError(@NonNull ErrorCode errorCode);
    }

    public interface VoiceRecognitionEngine {
        boolean isAvailable();

        void startListening(@NonNull EngineCallback callback);

        void stopListening();

        void cancel();

        void destroy();
    }

    public interface Listener {
        void onStateChanged(@NonNull State state);

        void onPartialResult(@NonNull String partialText);

        void onFinalResult(@NonNull String finalText);

        void onError(@NonNull ErrorCode errorCode);
    }

    private final VoiceRecognitionEngine engine;
    private final PermissionChecker permissionChecker;
    @Nullable
    private Listener listener;

    private State state = State.IDLE;
    @Nullable
    private ErrorCode lastError;
    private long sessionCounter = 0L;
    private long activeSessionId = 0L;
    private boolean released = false;

    public VoiceDictationController(
            @NonNull VoiceRecognitionEngine engine,
            @NonNull PermissionChecker permissionChecker,
            @Nullable Listener listener
    ) {
        this.engine = Objects.requireNonNull(engine, "engine");
        this.permissionChecker = Objects.requireNonNull(permissionChecker, "permissionChecker");
        this.listener = listener;
    }

    public void setListener(@Nullable Listener listener) {
        this.listener = listener;
    }

    @NonNull
    public State getState() {
        return state;
    }

    @Nullable
    public ErrorCode getLastError() {
        return lastError;
    }

    public boolean isListening() {
        return state == State.LISTENING;
    }

    public boolean startListening() {
        if (released || state == State.LISTENING) {
            return false;
        }

        if (!hasPermissionSafely()) {
            failBeforeListening(ErrorCode.PERMISSION_DENIED);
            return false;
        }

        if (!isEngineAvailableSafely()) {
            failBeforeListening(ErrorCode.SERVICE_UNAVAILABLE);
            return false;
        }

        long sessionId = ++sessionCounter;
        activeSessionId = sessionId;
        lastError = null;
        transitionTo(State.LISTENING);

        if (released || activeSessionId != sessionId) {
            return false;
        }

        try {
            engine.startListening(new SessionCallback(sessionId));
            return state == State.LISTENING && activeSessionId == sessionId;
        } catch (RuntimeException e) {
            if (activeSessionId == sessionId) {
                activeSessionId = 0L;
                destroyEngineQuietly();
                ErrorCode errorCode = e instanceof SecurityException
                        ? ErrorCode.PERMISSION_DENIED
                        : ErrorCode.UNKNOWN;
                lastError = errorCode;
                transitionTo(State.ERROR);
                notifyError(errorCode);
            }
            return false;
        }
    }

    public void stop() {
        if (released) {
            return;
        }
        if (state == State.LISTENING) {
            activeSessionId = 0L;
            try {
                engine.stopListening();
            } catch (RuntimeException ignored) {
                // El controlador garantiza liberar el motor aunque falle stopListening().
            }
            destroyEngineQuietly();
            lastError = null;
            transitionTo(State.IDLE);
        } else if (state == State.ERROR) {
            activeSessionId = 0L;
            lastError = null;
            transitionTo(State.IDLE);
        }
    }

    public void cancel() {
        if (released) {
            return;
        }
        if (state == State.LISTENING) {
            activeSessionId = 0L;
            try {
                engine.cancel();
            } catch (RuntimeException ignored) {
                // El controlador garantiza liberar el motor aunque falle cancel().
            }
            destroyEngineQuietly();
            lastError = null;
            transitionTo(State.IDLE);
        } else if (state == State.ERROR) {
            activeSessionId = 0L;
            lastError = null;
            transitionTo(State.IDLE);
        }
    }

    public void release() {
        if (released) {
            return;
        }
        released = true;
        activeSessionId = 0L;
        try {
            engine.cancel();
        } catch (RuntimeException ignored) {
            // Ignorar al liberar recursos.
        }
        destroyEngineQuietly();
        lastError = null;
        if (state != State.IDLE) {
            transitionTo(State.IDLE);
        }
    }

    private boolean hasPermissionSafely() {
        try {
            return permissionChecker.hasRecordAudioPermission();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean isEngineAvailableSafely() {
        try {
            return engine.isAvailable();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void failBeforeListening(@NonNull ErrorCode errorCode) {
        activeSessionId = 0L;
        lastError = errorCode;
        transitionTo(State.ERROR);
        notifyError(errorCode);
    }

    private void destroyEngineQuietly() {
        try {
            engine.destroy();
        } catch (RuntimeException ignored) {
            // Evitar que un fallo del motor remoto rompa la liberación de estado.
        }
    }

    private void transitionTo(@NonNull State nextState) {
        if (this.state == nextState) {
            return;
        }
        this.state = nextState;
        Listener currentListener = this.listener;
        if (currentListener != null) {
            currentListener.onStateChanged(nextState);
        }
    }

    private void notifyPartialResult(@NonNull String partialText) {
        Listener currentListener = this.listener;
        if (currentListener != null) {
            currentListener.onPartialResult(partialText);
        }
    }

    private void notifyFinalResult(@NonNull String finalText) {
        Listener currentListener = this.listener;
        if (currentListener != null) {
            currentListener.onFinalResult(finalText);
        }
    }

    private void notifyError(@NonNull ErrorCode errorCode) {
        Listener currentListener = this.listener;
        if (currentListener != null) {
            currentListener.onError(errorCode);
        }
    }

    private final class SessionCallback implements EngineCallback {
        private final long sessionId;

        SessionCallback(long sessionId) {
            this.sessionId = sessionId;
        }

        private boolean isCurrentSession() {
            return !released && activeSessionId == sessionId && state == State.LISTENING;
        }

        @Override
        public void onReadyForSpeech() {
            // Reservado para futuros avisos visuales de inicio de escucha.
        }

        @Override
        public void onBeginningOfSpeech() {
            // Reservado para futuros avisos visuales de voz detectada.
        }

        @Override
        public void onPartialResult(@NonNull String partialText) {
            if (!isCurrentSession() || partialText == null) {
                return;
            }
            String normalized = partialText.trim();
            if (normalized.isEmpty()) {
                return;
            }
            notifyPartialResult(normalized);
        }

        @Override
        public void onFinalResult(@NonNull String finalText) {
            if (!isCurrentSession()) {
                return;
            }
            activeSessionId = 0L;
            destroyEngineQuietly();
            lastError = null;

            String normalized = finalText == null ? "" : finalText.trim();
            transitionTo(State.IDLE);
            if (!normalized.isEmpty()) {
                notifyFinalResult(normalized);
            }
        }

        @Override
        public void onError(@NonNull ErrorCode errorCode) {
            if (!isCurrentSession()) {
                return;
            }
            activeSessionId = 0L;
            destroyEngineQuietly();
            ErrorCode resolved = errorCode != null ? errorCode : ErrorCode.UNKNOWN;
            lastError = resolved;
            transitionTo(State.ERROR);
            notifyError(resolved);
        }
    }
}
