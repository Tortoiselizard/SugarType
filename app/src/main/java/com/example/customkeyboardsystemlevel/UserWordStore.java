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
 * Almacenamiento privado en segundo plano para las palabras aprendidas del usuario (SUG-84).
 *
 * Guarda únicamente {@code user_words.tsv} dentro de {@code getNoBackupFilesDir()}
 * (privado de la app, excluido del Auto Backup de Android y separado de
 * {@code SugarTypeConfigPrefs} y del JSON de exportar).
 * Nunca escribe palabras en {@code Log}.
 */
public final class UserWordStore {

    public static final String FILE_NAME = "user_words.tsv";
    private static final String TEMP_FILE_NAME = "user_words.tsv.tmp";
    private static final int FLUSH_WORD_THRESHOLD = 5;
    private static final long FLUSH_DELAY_MS = 4_000L;

    private static final Object INSTANCE_LOCK = new Object();
    private static UserWordStore instance;

    private final File storageDir;
    private final UserWordDictionary dictionary = new UserWordDictionary();
    private final ScheduledExecutorService ioExecutor;
    private final Object stateLock = new Object();

    private boolean loadScheduled = false;
    private boolean dirty = false;
    private int pendingWords = 0;
    private ScheduledFuture<?> scheduledFlush = null;

    public static UserWordStore getInstance(Context context) {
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
                instance = new UserWordStore(dir);
            }
            return instance;
        }
    }

    UserWordStore(File storageDir) {
        this.storageDir = storageDir;
        this.ioExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "SugarType-UserWords");
            thread.setDaemon(true);
            return thread;
        });
    }

    public UserWordDictionary getDictionary() {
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
     * Registra una palabra terminada en memoria de inmediato y programa
     * el guardado en disco en segundo plano por tandas.
     */
    public boolean recordWord(String rawWord) {
        if (!dictionary.recordWord(rawWord)) {
            return false;
        }
        boolean flushNow = false;
        synchronized (stateLock) {
            dirty = true;
            pendingWords++;
            if (pendingWords >= FLUSH_WORD_THRESHOLD) {
                pendingWords = 0;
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
            pendingWords = 0;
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
            UserWordDictionary loaded = UserWordDictionary.load(in);
            dictionary.mergeFrom(loaded);
        } catch (IOException ignored) {
            // No registrar contenido ni detalles de palabras del usuario
        }
    }

    private void saveToDiskIfDirty() {
        synchronized (stateLock) {
            if (!dirty) {
                return;
            }
            dirty = false;
            pendingWords = 0;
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
