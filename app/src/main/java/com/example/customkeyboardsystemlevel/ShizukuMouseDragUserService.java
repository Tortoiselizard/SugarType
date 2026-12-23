package com.example.customkeyboardsystemlevel;

import android.annotation.SuppressLint;
import android.hardware.input.InputManager;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.view.Display;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.MotionEvent;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.reflect.Method;

/**
 * Servicio mínimo de Shizuku (UserService) con privilegio acotado exclusivamente a
 * inyectar un arrastre de mouse real ({@link InputDevice#SOURCE_MOUSE}) en tiempo real.
 *
 * Implementa el contrato Binder cerrado en Java puro (sin depender del binario x86 {@code aidl}
 * ausente en ARM64/Termux):
 *  - Solo expone 5 operaciones: {@code startMouseDrag}, {@code moveMouseDrag}, {@code endMouseDrag},
 *    {@code cancelMouseDrag} y {@code destroy}.
 *  - Sin ejecución shell, sin acceso a pantalla/teclado ni escritura de logs.
 *  - Valida coordenadas finitas no negativas y libera el botón primario ante reinicio o cierre.
 */
public final class ShizukuMouseDragUserService extends Binder {

    public static final String DESCRIPTOR =
            "com.example.customkeyboardsystemlevel.IMouseDragInjector";
    public static final int TRANSACTION_startMouseDrag = IBinder.FIRST_CALL_TRANSACTION;
    public static final int TRANSACTION_moveMouseDrag = IBinder.FIRST_CALL_TRANSACTION + 1;
    public static final int TRANSACTION_endMouseDrag = IBinder.FIRST_CALL_TRANSACTION + 2;
    public static final int TRANSACTION_cancelMouseDrag = IBinder.FIRST_CALL_TRANSACTION + 3;
    public static final int TRANSACTION_destroy = IBinder.FIRST_CALL_TRANSACTION + 4;
    private static final int SHIZUKU_TRANSACTION_destroy = 16777115;

    private static final int INJECT_INPUT_EVENT_MODE_ASYNC = 0;

    public static final class Proxy {
        private final IBinder remote;

        public Proxy(@NonNull IBinder remote) {
            this.remote = remote;
        }

        public IBinder asBinder() {
            return remote;
        }

        public boolean startMouseDrag(float x, float y) throws RemoteException {
            return transactBool(TRANSACTION_startMouseDrag, x, y);
        }

        public boolean moveMouseDrag(float x, float y) throws RemoteException {
            return transactBool(TRANSACTION_moveMouseDrag, x, y);
        }

        public boolean endMouseDrag(float x, float y) throws RemoteException {
            return transactBool(TRANSACTION_endMouseDrag, x, y);
        }

        public void cancelMouseDrag() throws RemoteException {
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(DESCRIPTOR);
                remote.transact(TRANSACTION_cancelMouseDrag, data, reply, 0);
                reply.readException();
            } finally {
                reply.recycle();
                data.recycle();
            }
        }

        private boolean transactBool(int code, float x, float y) throws RemoteException {
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(DESCRIPTOR);
                data.writeFloat(x);
                data.writeFloat(y);
                remote.transact(code, data, reply, 0);
                reply.readException();
                return reply.readInt() != 0;
            } finally {
                reply.recycle();
                data.recycle();
            }
        }
    }

    private final Object lock = new Object();
    private final MotionEvent.PointerProperties[] pointerProperties =
            new MotionEvent.PointerProperties[1];
    private final MotionEvent.PointerCoords[] pointerCoords =
            new MotionEvent.PointerCoords[1];

    private Object inputManagerInstance;
    private Method injectInputEventMethod;
    private Method setActionButtonMethod;
    private Method setDisplayIdMethod;
    private boolean reflectionInitialized = false;

    private boolean dragActive = false;
    private boolean buttonPressSent = false;
    private long downTimeMs = 0L;
    private long lastEventTimeMs = 0L;
    private float lastX = 0f;
    private float lastY = 0f;

    public ShizukuMouseDragUserService() {
        attachInterface(null, DESCRIPTOR);

        MotionEvent.PointerProperties props = new MotionEvent.PointerProperties();
        props.id = 0;
        props.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        pointerProperties[0] = props;

        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.size = 1.0f;
        coords.pressure = 1.0f;
        pointerCoords[0] = coords;
    }

    @Override
    protected boolean onTransact(
            int code,
            @NonNull Parcel data,
            @Nullable Parcel reply,
            int flags
    ) throws RemoteException {
        switch (code) {
            case INTERFACE_TRANSACTION:
                if (reply != null) {
                    reply.writeString(DESCRIPTOR);
                }
                return true;
            case TRANSACTION_startMouseDrag: {
                data.enforceInterface(DESCRIPTOR);
                boolean result = startMouseDrag(data.readFloat(), data.readFloat());
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeInt(result ? 1 : 0);
                }
                return true;
            }
            case TRANSACTION_moveMouseDrag: {
                data.enforceInterface(DESCRIPTOR);
                boolean result = moveMouseDrag(data.readFloat(), data.readFloat());
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeInt(result ? 1 : 0);
                }
                return true;
            }
            case TRANSACTION_endMouseDrag: {
                data.enforceInterface(DESCRIPTOR);
                boolean result = endMouseDrag(data.readFloat(), data.readFloat());
                if (reply != null) {
                    reply.writeNoException();
                    reply.writeInt(result ? 1 : 0);
                }
                return true;
            }
            case TRANSACTION_cancelMouseDrag:
                data.enforceInterface(DESCRIPTOR);
                cancelMouseDrag();
                if (reply != null) {
                    reply.writeNoException();
                }
                return true;
            case TRANSACTION_destroy:
                data.enforceInterface(DESCRIPTOR);
                cancelMouseDrag();
                if (reply != null) {
                    reply.writeNoException();
                }
                scheduleProcessExit();
                return true;
            case SHIZUKU_TRANSACTION_destroy:
                cancelMouseDrag();
                if (reply != null) {
                    reply.writeNoException();
                }
                scheduleProcessExit();
                return true;
            default:
                return super.onTransact(code, data, reply, flags);
        }
    }

    public boolean startMouseDrag(float x, float y) {
        if (!isValidCoord(x, y)) {
            return false;
        }
        synchronized (lock) {
            if (!ensureInjectorReady()) {
                return false;
            }
            if (dragActive) {
                releaseDragLocked(lastX, lastY, true);
            }
            long now = SystemClock.uptimeMillis();
            downTimeMs = now;
            lastEventTimeMs = now;
            lastX = x;
            lastY = y;
            buttonPressSent = false;

            if (!injectMouseEventLocked(
                    downTimeMs,
                    now,
                    MotionEvent.ACTION_DOWN,
                    x,
                    y,
                    MotionEvent.BUTTON_PRIMARY,
                    1.0f,
                    0
            )) {
                return false;
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && setActionButtonMethod != null) {
                long pressTime = nextEventTimeLocked();
                boolean pressed = injectMouseEventLocked(
                        downTimeMs,
                        pressTime,
                        MotionEvent.ACTION_BUTTON_PRESS,
                        x,
                        y,
                        MotionEvent.BUTTON_PRIMARY,
                        1.0f,
                        MotionEvent.BUTTON_PRIMARY
                );
                if (!pressed) {
                    long cancelTime = nextEventTimeLocked();
                    injectMouseEventLocked(
                            downTimeMs,
                            cancelTime,
                            MotionEvent.ACTION_CANCEL,
                            x,
                            y,
                            0,
                            0.0f,
                            0
                    );
                    return false;
                }
                buttonPressSent = true;
            }

            dragActive = true;
            return true;
        }
    }

    public boolean moveMouseDrag(float x, float y) {
        if (!isValidCoord(x, y)) {
            return false;
        }
        synchronized (lock) {
            if (!dragActive || !ensureInjectorReady()) {
                return false;
            }
            long now = nextEventTimeLocked();
            boolean ok = injectMouseEventLocked(
                    downTimeMs,
                    now,
                    MotionEvent.ACTION_MOVE,
                    x,
                    y,
                    MotionEvent.BUTTON_PRIMARY,
                    1.0f,
                    0
            );
            if (!ok) {
                releaseDragLocked(lastX, lastY, true);
                return false;
            }
            lastX = x;
            lastY = y;
            return true;
        }
    }

    public boolean endMouseDrag(float x, float y) {
        synchronized (lock) {
            if (!dragActive) {
                return false;
            }
            if (!isValidCoord(x, y)) {
                releaseDragLocked(lastX, lastY, true);
                return false;
            }
            if (!ensureInjectorReady()) {
                dragActive = false;
                buttonPressSent = false;
                return false;
            }
            if (x != lastX || y != lastY) {
                long moveTime = nextEventTimeLocked();
                injectMouseEventLocked(
                        downTimeMs,
                        moveTime,
                        MotionEvent.ACTION_MOVE,
                        x,
                        y,
                        MotionEvent.BUTTON_PRIMARY,
                        1.0f,
                        0
                );
            }
            return releaseDragLocked(x, y, false);
        }
    }

    public void cancelMouseDrag() {
        synchronized (lock) {
            if (!dragActive) {
                return;
            }
            if (!ensureInjectorReady()) {
                dragActive = false;
                buttonPressSent = false;
                return;
            }
            releaseDragLocked(lastX, lastY, true);
        }
    }

    public void destroy() {
        cancelMouseDrag();
        System.exit(0);
    }

    private void scheduleProcessExit() {
        Thread exitThread = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Thread.sleep(30L);
                } catch (InterruptedException ignored) {
                    // Salir igualmente.
                }
                System.exit(0);
            }
        });
        exitThread.setDaemon(true);
        exitThread.start();
    }

    private boolean releaseDragLocked(float x, float y, boolean cancel) {
        boolean ok = true;
        if (buttonPressSent && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && setActionButtonMethod != null) {
            long releaseTime = nextEventTimeLocked();
            ok &= injectMouseEventLocked(
                    downTimeMs,
                    releaseTime,
                    MotionEvent.ACTION_BUTTON_RELEASE,
                    x,
                    y,
                    0,
                    0.0f,
                    MotionEvent.BUTTON_PRIMARY
            );
        }
        long upTime = nextEventTimeLocked();
        int finalAction = cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP;
        ok &= injectMouseEventLocked(
                downTimeMs,
                upTime,
                finalAction,
                x,
                y,
                0,
                0.0f,
                0
        );
        dragActive = false;
        buttonPressSent = false;
        return ok;
    }

    private long nextEventTimeLocked() {
        long now = SystemClock.uptimeMillis();
        if (now < lastEventTimeMs) {
            now = lastEventTimeMs;
        }
        lastEventTimeMs = now;
        return now;
    }

    @SuppressLint("PrivateApi")
    private boolean ensureInjectorReady() {
        if (reflectionInitialized) {
            return inputManagerInstance != null && injectInputEventMethod != null;
        }
        reflectionInitialized = true;
        try {
            Class<?> managerClass;
            try {
                managerClass = Class.forName("android.hardware.input.InputManagerGlobal");
            } catch (ClassNotFoundException e) {
                managerClass = InputManager.class;
            }
            Method getInstance = managerClass.getMethod("getInstance");
            inputManagerInstance = getInstance.invoke(null);
            injectInputEventMethod = managerClass.getMethod(
                    "injectInputEvent",
                    InputEvent.class,
                    int.class
            );
            injectInputEventMethod.setAccessible(true);
        } catch (Throwable ignored) {
            inputManagerInstance = null;
            injectInputEventMethod = null;
            return false;
        }

        try {
            setActionButtonMethod = MotionEvent.class.getMethod("setActionButton", int.class);
            setActionButtonMethod.setAccessible(true);
        } catch (Throwable ignored) {
            setActionButtonMethod = null;
        }

        try {
            setDisplayIdMethod = MotionEvent.class.getMethod("setDisplayId", int.class);
            setDisplayIdMethod.setAccessible(true);
        } catch (Throwable ignored) {
            setDisplayIdMethod = null;
        }
        return inputManagerInstance != null && injectInputEventMethod != null;
    }

    private boolean injectMouseEventLocked(
            long downTime,
            long eventTime,
            int action,
            float x,
            float y,
            int buttonState,
            float pressure,
            int actionButton
    ) {
        if (inputManagerInstance == null || injectInputEventMethod == null) {
            return false;
        }
        pointerCoords[0].x = x;
        pointerCoords[0].y = y;
        pointerCoords[0].pressure = pressure;
        MotionEvent event = MotionEvent.obtain(
                downTime,
                eventTime,
                action,
                1,
                pointerProperties,
                pointerCoords,
                0,
                buttonState,
                1.0f,
                1.0f,
                0,
                0,
                InputDevice.SOURCE_MOUSE,
                0
        );
        if (event == null) {
            return false;
        }
        try {
            if (setDisplayIdMethod != null) {
                try {
                    setDisplayIdMethod.invoke(event, Display.DEFAULT_DISPLAY);
                } catch (Throwable ignored) {
                    // Opcional según versión de Android.
                }
            }
            if (actionButton != 0 && setActionButtonMethod != null) {
                try {
                    setActionButtonMethod.invoke(event, actionButton);
                } catch (Throwable ignored) {
                    return false;
                }
            }
            Object result = injectInputEventMethod.invoke(
                    inputManagerInstance,
                    event,
                    INJECT_INPUT_EVENT_MODE_ASYNC
            );
            return Boolean.TRUE.equals(result);
        } catch (Throwable ignored) {
            return false;
        } finally {
            event.recycle();
        }
    }

    private static boolean isValidCoord(float x, float y) {
        return !Float.isNaN(x)
                && !Float.isInfinite(x)
                && !Float.isNaN(y)
                && !Float.isInfinite(y)
                && x >= 0f
                && y >= 0f;
    }
}
