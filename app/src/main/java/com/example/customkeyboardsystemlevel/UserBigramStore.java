package com.example.customkeyboardsystemlevel;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Almacenamiento privado en segundo plano para los pares de palabras aprendidos del usuario (SUG-86).
 *
 * Guarda únicamente {@code user_bigrams.tsv} dentro de {@code getNoBackupFilesDir()}
 * (privado de la app, excluido del Auto Backup de Android y separado de
 * {@code SugarTypeConfigPrefs} y del JSON de exportar).
 * Nunca escribe palabras ni pares en {@code Log}.
 */
public final class UserBigramStore {

    public static final String FILE_NAME = "user_bigrams.tsv";
    private static final String TEMP_FILE_NAME = "user_bigrams.tsv.tmp";
    private static final int FLUSH_BIGRAM_THRESHOLD = 5;
    private static final long FLUSH_DELAY_MS = 4_000L;

    private static final Object INSTANCE_LOCK = new Object();
    private static UserBigramStore instance;

    private final File storageDir;
    private final UserBigramDictionary dictionary = new UserBigramDictionary();
    private final ScheduledExecutorService ioExecutor;
    private final Object stateLock = new Object();

    private boolean loadScheduled = false;
    private boolean dirty = false;
    private int pendingBigrams = 0;
    private ScheduledFuture<?> scheduledFlush = null;

    public static UserBigramStore getInstance(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("context must not be null");
        }
        synchronized (INSTANCE_LOCK) {
            if (instance == null) {
                Context appContext = context.getApplicationContext();
                Context safeContext = appContext != null ? appContext : context;
                File dir = safeContext.getNoBackupFilesDir();
                if (dir == null) {
                    dir = safeContext.getFilesDir();
                }
                instance = new UserBigramStore(dir);
            }
            return instance;
        }
    }

    UserBigramStore(File storageDir) {
        this.storageDir = storageDir;
        this.ioExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "SugarType-UserBigrams");
            thread.setDaemon(true);
            return thread;
        });
    }

    public UserBigramDictionary getDictionary() {
        return dictionary;
    }

    public File getStorageFile() {
        return storageDir != null ? new File(storageDir, FILE_NAME) : null;
    }

    /**
     * Dispara la carga inicial desde disco una sola vez en segundo plano.
     */
    public void loadAsync() {
        synchronized (stateLock) {
            if (loadScheduled) {
                return;
            }
            loadScheduled = true;
        }
        ioExecutor.execute(this::loadFromDiskInternal);
    }

    /**
     * Registra un par consecutivo en memoria de inmediato y programa
     * el guardado en disco en segundo plano por tandas.
     */
    public boolean recordBigram(String firstWord, String secondWord) {
        if (!dictionary.recordBigram(firstWord, secondWord)) {
            return false;
        }
        boolean flushNow = false;
        synchronized (stateLock) {
            dirty = true;
            pendingBigrams++;
            if (pendingBigrams >= FLUSH_BIGRAM_THRESHOLD) {
                pendingBigrams = 0;
                cancelScheduledFlushLocked();
                flushNow = true;
            } else if (scheduledFlush == null || scheduledFlush.isDone()) {
                scheduledFlush = ioExecutor.schedule(
                        this::saveToDiskIfDirty,
                        FLUSH_DELAY_MS,
                        TimeUnit.MILLISECONDS
                );
            }
        }
        if (flushNow) {
            ioExecutor.execute(this::saveToDiskIfDirty);
        }
        return true;
    }

    /**
     * Programa un guardado inmediato en segundo plano si hay cambios pendientes.
     */
    public void flushAsync() {
        boolean shouldFlush;
        synchronized (stateLock) {
            shouldFlush = dirty;
            pendingBigrams = 0;
            cancelScheduledFlushLocked();
        }
        if (shouldFlush) {
            ioExecutor.execute(this::saveToDiskIfDirty);
        }
    }

    private void cancelScheduledFlushLocked() {
        if (scheduledFlush != null) {
            scheduledFlush.cancel(false);
            scheduledFlush = null;
        }
    }

    private void loadFromDiskInternal() {
        File target = getStorageFile();
        if (target == null || !target.isFile()) {
            return;
        }
        try (FileInputStream in = new FileInputStream(target)) {
            UserBigramDictionary loaded = UserBigramDictionary.load(in);
            dictionary.mergeFrom(loaded);
        } catch (IOException ignored) {
            // No registrar contenido ni detalles de pares del usuario
        }
    }

    private void saveToDiskIfDirty() {
        synchronized (stateLock) {
            if (!dirty) {
                return;
            }
            dirty = false;
            pendingBigrams = 0;
            scheduledFlush = null;
        }
        if (storageDir == null) {
            return;
        }
        if (!storageDir.exists() && !storageDir.mkdirs()) {
            markDirtyAfterFailure();
            return;
        }

        File target = new File(storageDir, FILE_NAME);
        File temp = new File(storageDir, TEMP_FILE_NAME);
        try {
            try (FileOutputStream out = new FileOutputStream(temp, false)) {
                dictionary.save(out);
                out.getFD().sync();
            }
            if (!temp.renameTo(target)) {
                if (target.exists() && !target.delete()) {
                    deleteQuietly(temp);
                    markDirtyAfterFailure();
                    return;
                }
                if (!temp.renameTo(target)) {
                    deleteQuietly(temp);
                    markDirtyAfterFailure();
                }
            }
        } catch (IOException ignored) {
            deleteQuietly(temp);
            markDirtyAfterFailure();
        }
    }

    private void markDirtyAfterFailure() {
        synchronized (stateLock) {
            dirty = true;
        }
    }

    private static void deleteQuietly(File file) {
        if (file != null && file.exists()) {
            //noinspection ResultOfMethodCallIgnored
            file.delete();
        }
    }
}
