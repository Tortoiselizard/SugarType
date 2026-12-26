package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.ParcelFileDescriptor;
import android.os.RemoteException;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/**
 * Lector temporal de eventos táctiles del kernel ({@code /dev/input/eventX}) vía
 * {@link IShizukuService#newProcess} para conservar el seguimiento del dedo físico durante el
 * deslizamiento inferior del Trackpad aunque HyperOS pilfere la ventana overlay (SUG-124).
 *
 * Seguridad y ciclo de vida:
 *  - Solo se abre durante el gesto inferior en modo WORKING y se cierra de inmediato al soltar,
 *    cancelar, entrar a EDITING, rotar, fallar o destruir el servicio.
 *  - Nunca usa shell ({@code sh -c}); invoca directamente {@code /system/bin/getevent -lp} y
 *    {@code /system/bin/cat /dev/input/eventX} con ruta validada {@code ^/dev/input/event\d{1,3}$}.
 *  - Cero {@code Log.*} de coordenadas ni rutas.
 */
public final class ShizukuTouchEventReader {

    public interface Listener {
        void onLivePosition(long sessionId, float screenX, float screenY);

        void onFingerUp(long sessionId, float lastScreenX, float lastScreenY);

        void onReaderError(long sessionId);
    }

    private static final class SessionToken {
        final long id;
        volatile boolean stoppedByCaller = false;
        volatile boolean terminated = false;

        SessionToken(long id) {
            this.id = id;
        }
    }

    public static final long DEFAULT_MAX_SESSION_DURATION_MS =
            TrackpadGestureController.DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS;

    private static final String CMD_GETEVENT = "/system/bin/getevent";
    private static final String CMD_CAT = "/system/bin/cat";
    private static final int READ_BUFFER_BYTES = 1024;
    private static final int MAX_GETEVENT_BYTES = 256 * 1024;

    private final Context appContext;
    private final Handler callbackHandler;
    private final Object lock = new Object();

    @Nullable
    private EvdevTouchParser.TouchDeviceInfo cachedDeviceInfo = null;
    private long nextSessionId = 1L;
    @Nullable
    private SessionToken activeSession = null;
    @Nullable
    private IRemoteProcess activeProcess = null;
    @Nullable
    private ParcelFileDescriptor activeInputPfd = null;
    @Nullable
    private Runnable activeTimeoutRunnable = null;

    public ShizukuTouchEventReader(@NonNull Context context, @NonNull Handler callbackHandler) {
        this.appContext = context.getApplicationContext();
        this.callbackHandler = callbackHandler;
    }

    public boolean isSessionActive() {
        synchronized (lock) {
            return activeSession != null
                    && !activeSession.stoppedByCaller
                    && !activeSession.terminated;
        }
    }

    public boolean isSessionActive(long sessionId) {
        synchronized (lock) {
            return sessionId != 0L
                    && activeSession != null
                    && activeSession.id == sessionId
                    && !activeSession.stoppedByCaller
                    && !activeSession.terminated;
        }
    }

    @Nullable
    public String getCachedDevicePath() {
        synchronized (lock) {
            return cachedDeviceInfo != null ? cachedDeviceInfo.devicePath : null;
        }
    }

    public void invalidateCache() {
        synchronized (lock) {
            cachedDeviceInfo = null;
        }
    }

    /**
     * Inicia una lectura temporal de {@code /dev/input/eventX} para un toque iniciado en
     * {@code (downScreenX, downScreenY)}. Devuelve el identificador de sesión (> 0) o {@code 0}
     * si Shizuku no está listo.
     */
    public long startSession(
            final float downScreenX,
            final float downScreenY,
            final int screenWidthPx,
            final int screenHeightPx,
            final int displayRotation,
            @NonNull final Listener listener
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !isShizukuReady()) {
            return 0L;
        }
        stopSession();

        final SessionToken token;
        final Runnable timeoutRunnable;
        synchronized (lock) {
            long id = nextSessionId++;
            if (nextSessionId <= 0L) {
                nextSessionId = 1L;
            }
            token = new SessionToken(id);
            activeSession = token;
            timeoutRunnable = new Runnable() {
                @Override
                public void run() {
                    boolean shouldNotify = false;
                    synchronized (lock) {
                        if (activeSession == token && !token.stoppedByCaller && !token.terminated) {
                            activeTimeoutRunnable = null;
                            shouldNotify = true;
                        }
                    }
                    if (!shouldNotify) {
                        return;
                    }
                    stopSession();
                    listener.onReaderError(token.id);
                }
            };
            activeTimeoutRunnable = timeoutRunnable;
        }
        callbackHandler.postDelayed(timeoutRunnable, DEFAULT_MAX_SESSION_DURATION_MS);

        Thread readerThread = new Thread(new Runnable() {
            @Override
            public void run() {
                runSessionLoop(
                        token,
                        downScreenX,
                        downScreenY,
                        screenWidthPx,
                        screenHeightPx,
                        displayRotation,
                        listener
                );
            }
        }, "SugarType-EvdevReader-" + token.id);
        readerThread.setDaemon(true);
        readerThread.start();
        return token.id;
    }

    /**
     * Detiene de inmediato la lectura activa, cerrando el descriptor de archivo y destruyendo
     * el proceso remoto en Shizuku para no dejar ningún {@code cat} ni {@code getevent} colgado.
     */
    public void stopSession() {
        final IRemoteProcess procToKill;
        final ParcelFileDescriptor pfdToClose;
        final Runnable timeoutToCancel;
        synchronized (lock) {
            if (activeSession != null) {
                activeSession.stoppedByCaller = true;
            }
            activeSession = null;
            procToKill = activeProcess;
            pfdToClose = activeInputPfd;
            timeoutToCancel = activeTimeoutRunnable;
            activeProcess = null;
            activeInputPfd = null;
            activeTimeoutRunnable = null;
        }
        if (timeoutToCancel != null) {
            callbackHandler.removeCallbacks(timeoutToCancel);
        }
        closeQuietly(pfdToClose);
        destroyQuietly(procToKill);
    }

    public void release() {
        stopSession();
        invalidateCache();
    }

    /**
     * Descubre y cachea sincrónicamente la ruta del dispositivo táctil mediante
     * {@code /system/bin/getevent -lp}. Pensado para pruebas diagnósticas controladas.
     */
    @Nullable
    public String discoverTouchDeviceSync() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !isShizukuReady()) {
            return null;
        }
        IShizukuService service = getShizukuService();
        if (service == null) {
            return null;
        }
        EvdevTouchParser.TouchDeviceInfo info = queryDeviceInfo(service, null);
        return info != null ? info.devicePath : null;
    }

    private void runSessionLoop(
            @NonNull final SessionToken token,
            float downScreenX,
            float downScreenY,
            int screenWidthPx,
            int screenHeightPx,
            int displayRotation,
            @NonNull final Listener listener
    ) {
        IRemoteProcess catProcess = null;
        ParcelFileDescriptor catPfd = null;
        InputStream catStream = null;
        try {
            IShizukuService service = getShizukuService();
            if (service == null || token.stoppedByCaller) {
                notifyErrorIfNotStopped(token, listener);
                return;
            }

            EvdevTouchParser.TouchDeviceInfo deviceInfo;
            synchronized (lock) {
                deviceInfo = cachedDeviceInfo;
            }
            if (deviceInfo == null) {
                deviceInfo = queryDeviceInfo(service, token);
                if (deviceInfo == null) {
                    notifyErrorIfNotStopped(token, listener);
                    return;
                }
            }

            if (!EvdevTouchParser.isValidDevicePath(deviceInfo.devicePath)
                    || token.stoppedByCaller) {
                notifyErrorIfNotStopped(token, listener);
                return;
            }

            catProcess = service.newProcess(
                    new String[]{CMD_CAT, deviceInfo.devicePath},
                    null,
                    null
            );
            if (catProcess == null) {
                invalidateCache();
                notifyErrorIfNotStopped(token, listener);
                return;
            }

            catPfd = catProcess.getInputStream();
            if (catPfd == null) {
                notifyErrorIfNotStopped(token, listener);
                return;
            }

            synchronized (lock) {
                if (token.stoppedByCaller || activeSession != token) {
                    return;
                }
                activeProcess = catProcess;
                activeInputPfd = catPfd;
            }

            catStream = new ParcelFileDescriptor.AutoCloseInputStream(catPfd);
            final boolean[] fingerUpDelivered = {false};
            EvdevTouchParser parser = new EvdevTouchParser(
                    deviceInfo,
                    downScreenX,
                    downScreenY,
                    screenWidthPx,
                    screenHeightPx,
                    displayRotation,
                    is64BitKernel(),
                    new EvdevTouchParser.Listener() {
                        @Override
                        public void onLivePosition(final float screenX, final float screenY) {
                            if (token.stoppedByCaller) {
                                return;
                            }
                            callbackHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (!token.stoppedByCaller) {
                                        listener.onLivePosition(token.id, screenX, screenY);
                                    }
                                }
                            });
                        }

                        @Override
                        public void onFingerUp(final float lastScreenX, final float lastScreenY) {
                            fingerUpDelivered[0] = true;
                            if (token.stoppedByCaller) {
                                return;
                            }
                            callbackHandler.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (!token.stoppedByCaller) {
                                        listener.onFingerUp(token.id, lastScreenX, lastScreenY);
                                    }
                                }
                            });
                        }
                    }
            );

            byte[] buffer = new byte[READ_BUFFER_BYTES];
            while (!token.stoppedByCaller && !parser.isFinished()) {
                int read = catStream.read(buffer);
                if (read < 0) {
                    break;
                }
                if (read > 0) {
                    parser.feedBytes(buffer, read);
                }
            }

            if (!fingerUpDelivered[0] && !token.stoppedByCaller) {
                notifyErrorIfNotStopped(token, listener);
            }
        } catch (Throwable ignored) {
            if (!token.stoppedByCaller) {
                invalidateCache();
                notifyErrorIfNotStopped(token, listener);
            }
        } finally {
            token.terminated = true;
            final Runnable timeoutToCancel;
            synchronized (lock) {
                if (activeSession == token) {
                    activeSession = null;
                    timeoutToCancel = activeTimeoutRunnable;
                    activeTimeoutRunnable = null;
                } else {
                    timeoutToCancel = null;
                }
                if (activeProcess == catProcess) {
                    activeProcess = null;
                }
                if (activeInputPfd == catPfd) {
                    activeInputPfd = null;
                }
            }
            if (timeoutToCancel != null) {
                callbackHandler.removeCallbacks(timeoutToCancel);
            }
            closeQuietly(catStream);
            closeQuietly(catPfd);
            destroyQuietly(catProcess);
        }
    }

    @Nullable
    private EvdevTouchParser.TouchDeviceInfo queryDeviceInfo(
            @NonNull IShizukuService service,
            @Nullable SessionToken token
    ) {
        IRemoteProcess proc = null;
        ParcelFileDescriptor pfd = null;
        InputStream stream = null;
        try {
            proc = service.newProcess(new String[]{CMD_GETEVENT, "-lp"}, null, null);
            if (proc == null) {
                return null;
            }
            pfd = proc.getInputStream();
            if (pfd == null) {
                return null;
            }
            if (token != null) {
                synchronized (lock) {
                    if (token.stoppedByCaller || activeSession != token) {
                        return null;
                    }
                    activeProcess = proc;
                    activeInputPfd = pfd;
                }
            }
            stream = new ParcelFileDescriptor.AutoCloseInputStream(pfd);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[1024];
            int total = 0;
            int n;
            while ((n = stream.read(buf)) >= 0) {
                if (token != null && token.stoppedByCaller) {
                    return null;
                }
                if (n > 0) {
                    int allowed = Math.min(n, MAX_GETEVENT_BYTES - total);
                    if (allowed > 0) {
                        out.write(buf, 0, allowed);
                        total += allowed;
                    }
                    if (total >= MAX_GETEVENT_BYTES) {
                        break;
                    }
                }
            }
            EvdevTouchParser.TouchDeviceInfo info =
                    EvdevTouchParser.parseGeteventLpBytes(out.toByteArray());
            if (info != null && EvdevTouchParser.isValidDevicePath(info.devicePath)) {
                synchronized (lock) {
                    cachedDeviceInfo = info;
                }
                return info;
            }
            return null;
        } catch (Throwable ignored) {
            return null;
        } finally {
            synchronized (lock) {
                if (activeProcess == proc) {
                    activeProcess = null;
                }
                if (activeInputPfd == pfd) {
                    activeInputPfd = null;
                }
            }
            closeQuietly(stream);
            closeQuietly(pfd);
            destroyQuietly(proc);
        }
    }

    private void notifyErrorIfNotStopped(
            @NonNull final SessionToken token,
            @NonNull final Listener listener
    ) {
        if (token.stoppedByCaller) {
            return;
        }
        callbackHandler.post(new Runnable() {
            @Override
            public void run() {
                if (!token.stoppedByCaller) {
                    listener.onReaderError(token.id);
                }
            }
        });
    }

    private static boolean isShizukuReady() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Nullable
    private static IShizukuService getShizukuService() {
        try {
            IBinder binder = Shizuku.getBinder();
            if (binder == null || !binder.isBinderAlive()) {
                return null;
            }
            return IShizukuService.Stub.asInterface(binder);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean is64BitKernel() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                String machine = android.system.Os.uname().machine;
                if (machine != null) {
                    return machine.contains("64");
                }
            }
        } catch (Throwable ignored) {
            // Fallback por ABIs soportadas.
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            return Build.SUPPORTED_64_BIT_ABIS.length > 0;
        }
        return false;
    }

    private static void closeQuietly(@Nullable InputStream stream) {
        if (stream != null) {
            try {
                stream.close();
            } catch (IOException ignored) {
                // Ignorar al cerrar.
            }
        }
    }

    private static void closeQuietly(@Nullable ParcelFileDescriptor pfd) {
        if (pfd != null) {
            try {
                pfd.close();
            } catch (IOException ignored) {
                // Ignorar al cerrar.
            }
        }
    }

    private static void destroyQuietly(@Nullable IRemoteProcess proc) {
        if (proc != null) {
            try {
                proc.destroy();
            } catch (RemoteException | RuntimeException ignored) {
                // El proceso o el binder ya murió.
            }
        }
    }
}
