package com.example.customkeyboardsystemlevel;

import android.speech.SpeechRecognizer;

import com.example.customkeyboardsystemlevel.VoiceDictationController.EngineCallback;
import com.example.customkeyboardsystemlevel.VoiceDictationController.ErrorCode;
import com.example.customkeyboardsystemlevel.VoiceDictationController.Listener;
import com.example.customkeyboardsystemlevel.VoiceDictationController.PermissionChecker;
import com.example.customkeyboardsystemlevel.VoiceDictationController.State;
import com.example.customkeyboardsystemlevel.VoiceDictationController.VoiceRecognitionEngine;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class VoiceDictationControllerTest {

    private static final class FakeEngine implements VoiceRecognitionEngine {
        boolean available = true;
        RuntimeException throwOnStart = null;
        ErrorCode syncErrorOnStart = null;
        int startCount = 0;
        int stopCount = 0;
        int cancelCount = 0;
        int destroyCount = 0;
        EngineCallback lastCallback = null;
        final List<EngineCallback> allCallbacks = new ArrayList<>();

        @Override
        public boolean isAvailable() {
            return available;
        }

        @Override
        public void startListening(EngineCallback callback) {
            startCount++;
            if (throwOnStart != null) {
                throw throwOnStart;
            }
            lastCallback = callback;
            allCallbacks.add(callback);
            if (syncErrorOnStart != null) {
                callback.onError(syncErrorOnStart);
            }
        }

        @Override
        public void stopListening() {
            stopCount++;
        }

        @Override
        public void cancel() {
            cancelCount++;
        }

        @Override
        public void destroy() {
            destroyCount++;
        }
    }

    private static final class RecordingListener implements Listener {
        final List<State> states = new ArrayList<>();
        final List<String> partials = new ArrayList<>();
        final List<String> finals = new ArrayList<>();
        final List<ErrorCode> errors = new ArrayList<>();

        @Override
        public void onStateChanged(State state) {
            states.add(state);
        }

        @Override
        public void onPartialResult(String partialText) {
            partials.add(partialText);
        }

        @Override
        public void onFinalResult(String finalText) {
            finals.add(finalText);
        }

        @Override
        public void onError(ErrorCode errorCode) {
            errors.add(errorCode);
        }
    }

    @Test
    public void fullDictationFlowTransitionsToListeningDeliversResultsAndReturnsToIdle() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertEquals(State.IDLE, controller.getState());
        assertFalse(controller.isListening());

        assertTrue(controller.startListening());
        assertEquals(State.LISTENING, controller.getState());
        assertTrue(controller.isListening());
        assertEquals(1, engine.startCount);

        engine.lastCallback.onReadyForSpeech();
        engine.lastCallback.onBeginningOfSpeech();
        engine.lastCallback.onPartialResult("   ");
        engine.lastCallback.onPartialResult(" hola ");
        engine.lastCallback.onFinalResult(" hola mundo ");

        assertEquals(State.IDLE, controller.getState());
        assertFalse(controller.isListening());
        assertNull(controller.getLastError());
        assertEquals(1, engine.destroyCount);
        assertEquals(Arrays.asList(State.LISTENING, State.IDLE), listener.states);
        assertEquals(Collections.singletonList("hola"), listener.partials);
        assertEquals(Collections.singletonList("hola mundo"), listener.finals);
        assertTrue(listener.errors.isEmpty());

        // Callbacks tardíos tras finalizar no deben reentrar ni disparar eventos.
        engine.lastCallback.onPartialResult("tardío");
        engine.lastCallback.onFinalResult("tardío final");
        engine.lastCallback.onError(ErrorCode.NO_MATCH);
        assertEquals(State.IDLE, controller.getState());
        assertEquals(Collections.singletonList("hola"), listener.partials);
        assertEquals(Collections.singletonList("hola mundo"), listener.finals);
        assertTrue(listener.errors.isEmpty());
    }

    @Test
    public void startWhileAlreadyListeningIsIgnoredWithoutBreakingActiveSession() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertTrue(controller.startListening());
        assertFalse(controller.startListening());
        assertEquals(1, engine.startCount);
        assertEquals(State.LISTENING, controller.getState());
    }

    @Test
    public void stopAndCancelReleaseEngineAndIgnoreLateCallbacks() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertTrue(controller.startListening());
        EngineCallback firstSession = engine.lastCallback;
        controller.stop();

        assertEquals(State.IDLE, controller.getState());
        assertEquals(1, engine.stopCount);
        assertEquals(1, engine.destroyCount);

        firstSession.onPartialResult("tarde");
        firstSession.onFinalResult("tarde");
        firstSession.onError(ErrorCode.AUDIO);
        assertTrue(listener.partials.isEmpty());
        assertTrue(listener.finals.isEmpty());
        assertTrue(listener.errors.isEmpty());

        assertTrue(controller.startListening());
        EngineCallback secondSession = engine.lastCallback;
        controller.cancel();

        assertEquals(State.IDLE, controller.getState());
        assertEquals(1, engine.cancelCount);
        assertEquals(2, engine.destroyCount);

        secondSession.onFinalResult("descartado");
        secondSession.onError(ErrorCode.NETWORK);
        assertTrue(listener.finals.isEmpty());
        assertTrue(listener.errors.isEmpty());
    }

    @Test
    public void releasePreventsFutureSessionsAndDiscardsCallbacks() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertTrue(controller.startListening());
        EngineCallback callback = engine.lastCallback;
        controller.release();

        assertEquals(State.IDLE, controller.getState());
        assertEquals(1, engine.cancelCount);
        assertEquals(1, engine.destroyCount);

        callback.onFinalResult("tardío");
        assertTrue(listener.finals.isEmpty());
        assertFalse(controller.startListening());
        assertEquals(1, engine.startCount);
    }

    @Test
    public void missingPermissionReportsErrorWithoutStartingEngine() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        PermissionChecker denied = () -> false;
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                denied,
                listener
        );

        assertFalse(controller.startListening());
        assertEquals(State.ERROR, controller.getState());
        assertEquals(ErrorCode.PERMISSION_DENIED, controller.getLastError());
        assertEquals(0, engine.startCount);
        assertEquals(Collections.singletonList(State.ERROR), listener.states);
        assertEquals(Collections.singletonList(ErrorCode.PERMISSION_DENIED), listener.errors);
    }

    @Test
    public void unavailableServiceReportsErrorWithoutStartingEngine() {
        FakeEngine engine = new FakeEngine();
        engine.available = false;
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertFalse(controller.startListening());
        assertEquals(State.ERROR, controller.getState());
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, controller.getLastError());
        assertEquals(0, engine.startCount);
        assertEquals(Collections.singletonList(ErrorCode.SERVICE_UNAVAILABLE), listener.errors);
    }

    @Test
    public void engineErrorsTransitionToErrorReleaseMicrophoneAndAllowRetry() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        ErrorCode[] codes = {
                ErrorCode.NO_MATCH,
                ErrorCode.SPEECH_TIMEOUT,
                ErrorCode.NETWORK,
                ErrorCode.AUDIO,
                ErrorCode.BUSY
        };

        for (int i = 0; i < codes.length; i++) {
            assertTrue(controller.startListening());
            EngineCallback current = engine.lastCallback;
            current.onError(codes[i]);

            assertEquals(State.ERROR, controller.getState());
            assertFalse(controller.isListening());
            assertEquals(codes[i], controller.getLastError());
            assertEquals(i + 1, engine.destroyCount);

            // Callback tardío sobre la sesión ya fallida no altera estado ni errores.
            current.onFinalResult("no debe pasar");
            assertEquals(i + 1, listener.errors.size());
        }

        // Debe poder recuperarse de ERROR e iniciar una escucha exitosa.
        assertTrue(controller.startListening());
        assertEquals(State.LISTENING, controller.getState());
        engine.lastCallback.onFinalResult("recuperado");
        assertEquals(State.IDLE, controller.getState());
        assertEquals(Collections.singletonList("recuperado"), listener.finals);
    }

    @Test
    public void runtimeExceptionOnEngineStartTransitionsCleanlyToError() {
        FakeEngine engine = new FakeEngine();
        engine.throwOnStart = new SecurityException("Sin permiso");
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertFalse(controller.startListening());
        assertEquals(State.ERROR, controller.getState());
        assertEquals(ErrorCode.PERMISSION_DENIED, controller.getLastError());
        assertEquals(1, engine.destroyCount);

        engine.throwOnStart = new IllegalStateException("Fallo remoto");
        assertFalse(controller.startListening());
        assertEquals(State.ERROR, controller.getState());
        assertEquals(ErrorCode.UNKNOWN, controller.getLastError());
        assertEquals(2, engine.destroyCount);
    }

    @Test
    public void synchronousErrorDuringEngineStartReturnsFalseTransitionsToErrorAndDestroysOnce() {
        FakeEngine engine = new FakeEngine();
        engine.syncErrorOnStart = ErrorCode.SERVICE_UNAVAILABLE;
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertFalse(controller.startListening());
        assertEquals(State.ERROR, controller.getState());
        assertFalse(controller.isListening());
        assertEquals(ErrorCode.SERVICE_UNAVAILABLE, controller.getLastError());
        assertEquals(1, engine.startCount);
        assertEquals(1, engine.destroyCount);
        assertEquals(Arrays.asList(State.LISTENING, State.ERROR), listener.states);
        assertEquals(Collections.singletonList(ErrorCode.SERVICE_UNAVAILABLE), listener.errors);
    }

    @Test
    public void synchronousCancelInsideOnStateChangedPreventsEngineStartAndReturnsFalse() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        final VoiceDictationController[] holder = new VoiceDictationController[1];
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                new Listener() {
                    @Override
                    public void onStateChanged(State state) {
                        listener.onStateChanged(state);
                        if (state == State.LISTENING && holder[0] != null) {
                            holder[0].cancel();
                        }
                    }

                    @Override
                    public void onPartialResult(String partialText) {
                        listener.onPartialResult(partialText);
                    }

                    @Override
                    public void onFinalResult(String finalText) {
                        listener.onFinalResult(finalText);
                    }

                    @Override
                    public void onError(ErrorCode errorCode) {
                        listener.onError(errorCode);
                    }
                }
        );
        holder[0] = controller;

        assertFalse(controller.startListening());
        assertEquals(State.IDLE, controller.getState());
        assertEquals(0, engine.startCount);
        assertEquals(1, engine.cancelCount);
        assertEquals(1, engine.destroyCount);
    }

    @Test
    public void blankFinalResultIsDiscardedAndReturnsToIdle() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertTrue(controller.startListening());
        engine.lastCallback.onFinalResult("   ");

        assertEquals(State.IDLE, controller.getState());
        assertEquals(1, engine.destroyCount);
        assertTrue(listener.finals.isEmpty());
        assertTrue(listener.errors.isEmpty());
    }

    @Test
    public void staleCallbackFromPreviousSessionCannotAffectNewSession() {
        FakeEngine engine = new FakeEngine();
        RecordingListener listener = new RecordingListener();
        VoiceDictationController controller = new VoiceDictationController(
                engine,
                () -> true,
                listener
        );

        assertTrue(controller.startListening());
        EngineCallback stale = engine.lastCallback;
        controller.cancel();

        assertTrue(controller.startListening());
        EngineCallback current = engine.lastCallback;

        stale.onFinalResult("viejo");
        stale.onError(ErrorCode.NETWORK);
        assertEquals(State.LISTENING, controller.getState());
        assertTrue(listener.finals.isEmpty());
        assertTrue(listener.errors.isEmpty());

        current.onFinalResult("nuevo");
        assertEquals(State.IDLE, controller.getState());
        assertEquals(Collections.singletonList("nuevo"), listener.finals);
    }

    @Test
    public void androidErrorMappingCoversAllStandardCodes() {
        assertEquals(
                ErrorCode.PERMISSION_DENIED,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS)
        );
        assertEquals(
                ErrorCode.NO_MATCH,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_NO_MATCH)
        );
        assertEquals(
                ErrorCode.SPEECH_TIMEOUT,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        );
        assertEquals(
                ErrorCode.NETWORK,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_NETWORK)
        );
        assertEquals(
                ErrorCode.NETWORK,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_NETWORK_TIMEOUT)
        );
        assertEquals(
                ErrorCode.NETWORK,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_SERVER)
        );
        assertEquals(
                ErrorCode.AUDIO,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_AUDIO)
        );
        assertEquals(
                ErrorCode.BUSY,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
        );
        assertEquals(
                ErrorCode.UNKNOWN,
                AndroidSpeechRecognizerEngine.mapAndroidError(SpeechRecognizer.ERROR_CLIENT)
        );
    }

    @Test
    public void languageTagResolutionFallsBackToSpanishWhenEmptyOrUndefined() {
        assertEquals("es", AndroidSpeechRecognizerEngine.resolveLanguageTag(null));
        assertEquals("es", AndroidSpeechRecognizerEngine.resolveLanguageTag(Locale.ROOT));
        assertEquals("es-VE", AndroidSpeechRecognizerEngine.resolveLanguageTag(new Locale("es", "VE")));
    }

    @Test
    public void permanentDenialDetectionHandlesFirstAndRepeatedDenials() {
        assertFalse(VoicePermissionActivity.isPermanentlyDeniedAfterResult(true, false, false, true));
        assertFalse(VoicePermissionActivity.isPermanentlyDeniedAfterResult(false, false, true, false));
        assertFalse(VoicePermissionActivity.isPermanentlyDeniedAfterResult(false, false, false, false));
        assertTrue(VoicePermissionActivity.isPermanentlyDeniedAfterResult(false, true, false, true));
        assertTrue(VoicePermissionActivity.isPermanentlyDeniedAfterResult(false, false, false, true));
    }
}
