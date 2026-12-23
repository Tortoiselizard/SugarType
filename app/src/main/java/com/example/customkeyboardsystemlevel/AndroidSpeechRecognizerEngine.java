package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Adaptador nativo sobre {@link SpeechRecognizer} de Android. Ejecuta todo su ciclo de vida
 * en {@link Looper#getMainLooper()}, destruye cualquier instancia previa antes de iniciar
 * una nueva escucha y nunca registra ni guarda audio o texto dictado.
 */
public class AndroidSpeechRecognizerEngine implements VoiceDictationController.VoiceRecognitionEngine {

    private final Context appContext;
    private final Handler mainHandler;
    private final AtomicLong activeOpToken = new AtomicLong(0L);

    @Nullable
    private SpeechRecognizer speechRecognizer;

    public AndroidSpeechRecognizerEngine(@NonNull Context context) {
        Context resolved = context.getApplicationContext();
        this.appContext = resolved != null ? resolved : context;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    @Override
    public boolean isAvailable() {
        try {
            return SpeechRecognizer.isRecognitionAvailable(appContext);
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    public void startListening(@NonNull VoiceDictationController.EngineCallback callback) {
        final long opToken = activeOpToken.incrementAndGet();
        runOnMainThread(() -> startOnMainThread(opToken, callback));
    }

    @Override
    public void stopListening() {
        runOnMainThread(() -> {
            if (speechRecognizer != null) {
                try {
                    speechRecognizer.stopListening();
                } catch (RuntimeException ignored) {
                    // Ignorar si el servicio remoto ya terminó.
                }
            }
        });
    }

    @Override
    public void cancel() {
        activeOpToken.incrementAndGet();
        runOnMainThread(() -> {
            if (speechRecognizer != null) {
                try {
                    speechRecognizer.cancel();
                } catch (RuntimeException ignored) {
                    // Ignorar si el servicio remoto ya terminó.
                }
            }
        });
    }

    @Override
    public void destroy() {
        activeOpToken.incrementAndGet();
        runOnMainThread(this::destroyInternal);
    }

    private void startOnMainThread(
            long opToken,
            @NonNull VoiceDictationController.EngineCallback callback
    ) {
        if (opToken != activeOpToken.get()) {
            return;
        }
        destroyInternal();

        if (!isAvailable()) {
            callback.onError(VoiceDictationController.ErrorCode.SERVICE_UNAVAILABLE);
            return;
        }

        try {
            SpeechRecognizer recognizer = SpeechRecognizer.createSpeechRecognizer(appContext);
            if (recognizer == null) {
                callback.onError(VoiceDictationController.ErrorCode.SERVICE_UNAVAILABLE);
                return;
            }
            speechRecognizer = recognizer;
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    if (opToken == activeOpToken.get()) {
                        callback.onReadyForSpeech();
                    }
                }

                @Override
                public void onBeginningOfSpeech() {
                    if (opToken == activeOpToken.get()) {
                        callback.onBeginningOfSpeech();
                    }
                }

                @Override
                public void onRmsChanged(float rmsdB) {
                    // Sin uso.
                }

                @Override
                public void onBufferReceived(byte[] buffer) {
                    // Nunca almacenar ni registrar audio.
                }

                @Override
                public void onEndOfSpeech() {
                    // El cierre de estado se maneja al recibir onResults o onError.
                }

                @Override
                public void onError(int error) {
                    if (opToken != activeOpToken.get()) {
                        return;
                    }
                    callback.onError(mapAndroidError(error));
                }

                @Override
                public void onResults(Bundle results) {
                    if (opToken != activeOpToken.get()) {
                        return;
                    }
                    callback.onFinalResult(extractBestResult(results));
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    if (opToken != activeOpToken.get()) {
                        return;
                    }
                    String text = extractBestResult(partialResults);
                    if (!text.isEmpty()) {
                        callback.onPartialResult(text);
                    }
                }

                @Override
                public void onEvent(int eventType, Bundle params) {
                    // Sin uso.
                }
            });

            recognizer.startListening(buildRecognitionIntent());
        } catch (RuntimeException e) {
            destroyInternal();
            VoiceDictationController.ErrorCode errorCode = e instanceof SecurityException
                    ? VoiceDictationController.ErrorCode.PERMISSION_DENIED
                    : VoiceDictationController.ErrorCode.UNKNOWN;
            callback.onError(errorCode);
        }
    }

    @NonNull
    private Intent buildRecognitionIntent() {
        Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        intent.putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        );
        intent.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.getPackageName());
        intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);

        String languageTag = resolveLanguageTag(Locale.getDefault());
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag);
        intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag);
        return intent;
    }

    @NonNull
    static String resolveLanguageTag(@Nullable Locale locale) {
        if (locale == null) {
            return "es";
        }
        String tag = locale.toLanguageTag();
        if (tag == null || tag.trim().isEmpty() || "und".equalsIgnoreCase(tag.trim())) {
            return "es";
        }
        return tag.trim();
    }

    @NonNull
    static String extractBestResult(@Nullable Bundle bundle) {
        if (bundle == null) {
            return "";
        }
        List<String> matches = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (matches == null || matches.isEmpty()) {
            return "";
        }
        for (String candidate : matches) {
            if (candidate != null) {
                String trimmed = candidate.trim();
                if (!trimmed.isEmpty()) {
                    return trimmed;
                }
            }
        }
        return "";
    }

    @NonNull
    public static VoiceDictationController.ErrorCode mapAndroidError(int androidError) {
        switch (androidError) {
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return VoiceDictationController.ErrorCode.PERMISSION_DENIED;
            case SpeechRecognizer.ERROR_NO_MATCH:
                return VoiceDictationController.ErrorCode.NO_MATCH;
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return VoiceDictationController.ErrorCode.SPEECH_TIMEOUT;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
            case SpeechRecognizer.ERROR_SERVER:
                return VoiceDictationController.ErrorCode.NETWORK;
            case SpeechRecognizer.ERROR_AUDIO:
                return VoiceDictationController.ErrorCode.AUDIO;
            case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                return VoiceDictationController.ErrorCode.BUSY;
            case SpeechRecognizer.ERROR_CLIENT:
            default:
                return VoiceDictationController.ErrorCode.UNKNOWN;
        }
    }

    private void destroyInternal() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.cancel();
            } catch (RuntimeException ignored) {
                // Ignorar errores del servicio remoto durante la limpieza.
            }
            try {
                speechRecognizer.destroy();
            } catch (RuntimeException ignored) {
                // Ignorar errores del servicio remoto durante la limpieza.
            }
            speechRecognizer = null;
        }
    }

    private void runOnMainThread(@NonNull Runnable action) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
        } else {
            mainHandler.post(action);
        }
    }
}
