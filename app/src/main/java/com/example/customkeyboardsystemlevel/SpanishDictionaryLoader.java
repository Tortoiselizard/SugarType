package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;

/**
 * Cargador unico en segundo plano para el diccionario en espanol empacado en assets (SUG-78).
 * No bloquea el hilo principal del teclado ni registra texto escrito por el usuario.
 */
public final class SpanishDictionaryLoader {

    public static final String ASSET_PATH = "es_dictionary.tsv";
    private static final String TAG = "SugarTypeDict";

    public interface DictionarySource {
        InputStream open() throws IOException;
    }

    interface LoadObserver {
        void onLoaded(int wordCount, long durationMs);
        void onError(Exception error);
    }

    private static final SpanishDictionaryLoader INSTANCE = new SpanishDictionaryLoader();

    private final Object lock = new Object();
    private boolean started = false;
    private volatile boolean loading = false;
    private volatile boolean loaded = false;
    private volatile long lastLoadDurationMs = -1L;
    private volatile WordDictionary dictionary = WordDictionary.empty();

    SpanishDictionaryLoader() {
    }

    /**
     * Inicia la carga en segundo plano si aun no ha comenzado en este proceso.
     */
    public static void preloadAsync(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        Context safeContext = appContext != null ? appContext : context;
        INSTANCE.startPreload(
                () -> safeContext.getAssets().open(ASSET_PATH),
                new LoadObserver() {
                    @Override
                    public void onLoaded(int wordCount, long durationMs) {
                        Log.i(TAG, "Loaded " + wordCount + " Spanish words in " + durationMs + " ms");
                    }

                    @Override
                    public void onError(Exception error) {
                        Log.w(TAG, "Could not load Spanish dictionary asset", error);
                    }
                }
        );
    }

    public static WordDictionary getLoaded() {
        return INSTANCE.getDictionary();
    }

    public static boolean isLoaded() {
        return INSTANCE.hasLoaded();
    }

    public static boolean isLoading() {
        return INSTANCE.isCurrentlyLoading();
    }

    public static long getLastLoadDurationMs() {
        return INSTANCE.getLoadDurationMs();
    }

    boolean startPreload(DictionarySource source, LoadObserver observer) {
        if (source == null) {
            return false;
        }
        synchronized (lock) {
            if (started) {
                return false;
            }
            started = true;
            loading = true;
        }
        Thread loaderThread = new Thread(
                () -> loadInternal(source, observer),
                "SugarType-DictLoader"
        );
        loaderThread.setDaemon(true);
        loaderThread.start();
        return true;
    }

    WordDictionary getDictionary() {
        return dictionary;
    }

    boolean hasLoaded() {
        return loaded;
    }

    boolean isCurrentlyLoading() {
        return loading;
    }

    long getLoadDurationMs() {
        return lastLoadDurationMs;
    }

    private void loadInternal(DictionarySource source, LoadObserver observer) {
        long startNs = System.nanoTime();
        try (InputStream stream = source.open()) {
            WordDictionary parsed = WordDictionary.load(stream);
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
            dictionary = parsed;
            lastLoadDurationMs = elapsedMs;
            loaded = true;
            if (observer != null) {
                observer.onLoaded(parsed.size(), elapsedMs);
            }
        } catch (Exception error) {
            lastLoadDurationMs = (System.nanoTime() - startNs) / 1_000_000L;
            if (observer != null) {
                observer.onError(error);
            }
        } finally {
            loading = false;
        }
    }
}
