package com.example.customkeyboardsystemlevel;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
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
import androidx.annotation.RequiresApi;

import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;
import rikka.shizuku.ShizukuBinderWrapper;
import rikka.shizuku.ShizukuProvider;
import rikka.shizuku.SystemServiceHelper;

/**
 * Cliente seguro de Shizuku para arrastres en tiempo real por canal {@code SOURCE_MOUSE}.
 *
 * Encapsula la comunicación privilegiada usando {@link ShizukuBinderWrapper} sobre el servicio
 * del sistema {@code input} ({@code IInputManager.injectInputEvent}), evitando {@code UserService}
 * (que falla en HyperOS/Android 16 por un NPE interno en {@code LoadedApk.makeApplicationInner}).
 */
public final class ShizukuDragClient implements RealTimeDragController.LiveDragBackend {

    public enum Status {
        NOT_INSTALLED_OR_STOPPED,
        PERMISSION_REQUIRED,
        READY
    }

    private static final String INPUT_SERVICE_NAME = "input";
    private static final String INPUT_MANAGER_DESCRIPTOR = "android.hardware.input.IInputManager";
    private static final String INPUT_MANAGER_STUB_CLASS = "android.hardware.input.IInputManager$Stub";
    private static final int INJECT_INPUT_EVENT_MODE_ASYNC = 0;

    private final Context appContext;
    private final Object lock = new Object();
    private final MotionEvent.PointerProperties[] pointerProperties =
            new MotionEvent.PointerProperties[1];
    private final MotionEvent.PointerCoords[] pointerCoords =
            new MotionEvent.PointerCoords[1];
    private final MotionEvent.PointerProperties[] touchPointerProperties =
            new MotionEvent.PointerProperties[1];
    private final MotionEvent.PointerCoords[] touchPointerCoords =
            new MotionEvent.PointerCoords[1];

    private boolean listenersRegistered = false;
    private boolean dragActive = false;
    private boolean buttonPressSent = false;
    private long downTimeMs = 0L;
    private long lastEventTimeMs = 0L;
    private float lastX = 0f;
    private float lastY = 0f;

    private boolean touchSwipeActive = false;
    private long touchDownTimeMs = 0L;
    private long touchLastEventTimeMs = 0L;
    private float touchLastX = 0f;
    private float touchLastY = 0f;

    @Nullable
    private IBinder wrappedInputBinder = null;
    @Nullable
    private Object inputManagerProxy = null;
    @Nullable
    private Method injectInputEventProxyMethod = null;
    @Nullable
    private Integer injectTransactionCode = null;
    @Nullable
    private Method setActionButtonMethod = null;
    @Nullable
    private Method setDisplayIdMethod = null;
    private boolean reflectionChecked = false;

    @Nullable
    private Object binderReceivedListener = null;
    @Nullable
    private Object binderDeadListener = null;

    public ShizukuDragClient(@NonNull Context context) {
        this.appContext = context.getApplicationContext();

        MotionEvent.PointerProperties props = new MotionEvent.PointerProperties();
        props.id = 0;
        props.toolType = MotionEvent.TOOL_TYPE_MOUSE;
        pointerProperties[0] = props;

        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.size = 1.0f;
        coords.pressure = 1.0f;
        pointerCoords[0] = coords;

        MotionEvent.PointerProperties touchProps = new MotionEvent.PointerProperties();
        touchProps.id = 0;
        touchProps.toolType = MotionEvent.TOOL_TYPE_FINGER;
        touchPointerProperties[0] = touchProps;

        MotionEvent.PointerCoords touchCoords = new MotionEvent.PointerCoords();
        touchCoords.size = 1.0f;
        touchCoords.pressure = 1.0f;
        touchPointerCoords[0] = touchCoords;
    }

    public static Status queryStatus(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return Status.NOT_INSTALLED_OR_STOPPED;
        }
        return Api23Helper.queryStatus();
    }

    public static boolean isShizukuAppInstalled(@NonNull Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        try {
            PackageManager pm = context.getPackageManager();
            if (pm == null) {
                return false;
            }
            pm.getPackageInfo(ShizukuProvider.MANAGER_APPLICATION_ID, 0);
            return true;
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return false;
        }
    }

    public static boolean requestPermission(int requestCode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        return Api23Helper.requestPermission(requestCode);
    }

    public void prepare() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        ensureListenersRegistered();
        ensureBound();
    }

    public void ensureBound() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        if (queryStatus(appContext) != Status.READY) {
            clearConnectionState();
            return;
        }
        synchronized (lock) {
            ensureInputBinderLocked();
        }
    }

    public boolean isLiveReady() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        if (queryStatus(appContext) != Status.READY) {
            return false;
        }
        synchronized (lock) {
            return ensureInputBinderLocked();
        }
    }

    @Override
    public boolean isAvailable() {
        return isLiveReady();
    }

    @Override
    public boolean startDrag(float x, float y) {
        if (!isValidCoord(x, y) || !isLiveReady()) {
            return false;
        }
        synchronized (lock) {
            if (!ensureInputBinderLocked()) {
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

    @Override
    public boolean moveDrag(float x, float y) {
        if (!isValidCoord(x, y)) {
            return false;
        }
        synchronized (lock) {
            if (!dragActive || !ensureInputBinderLocked()) {
                dragActive = false;
                buttonPressSent = false;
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

    @Override
    public boolean endDrag(float x, float y) {
        synchronized (lock) {
            if (!dragActive) {
                return false;
            }
            if (!isValidCoord(x, y)) {
                releaseDragLocked(lastX, lastY, true);
                return false;
            }
            if (!ensureInputBinderLocked()) {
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

    @Override
    public void cancelDrag() {
        synchronized (lock) {
            if (!dragActive) {
                return;
            }
            if (!ensureInputBinderLocked()) {
                dragActive = false;
                buttonPressSent = false;
                return;
            }
            releaseDragLocked(lastX, lastY, true);
        }
    }

    public boolean isTouchSwipeActive() {
        synchronized (lock) {
            return touchSwipeActive;
        }
    }

    public boolean startTouchSwipe(float x, float y) {
        if (!isValidCoord(x, y) || !isLiveReady()) {
            return false;
        }
        synchronized (lock) {
            if (!ensureInputBinderLocked()) {
                return false;
            }
            if (touchSwipeActive) {
                releaseTouchSwipeLocked(touchLastX, touchLastY, true);
            }
            long now = SystemClock.uptimeMillis();
            touchDownTimeMs = now;
            touchLastEventTimeMs = now;
            touchLastX = x;
            touchLastY = y;

            if (!injectTouchEventLocked(
                    touchDownTimeMs,
                    now,
                    MotionEvent.ACTION_DOWN,
                    x,
                    y,
                    1.0f
            )) {
                return false;
            }
            touchSwipeActive = true;
            return true;
        }
    }

    public boolean moveTouchSwipe(float x, float y) {
        if (!isValidCoord(x, y)) {
            return false;
        }
        synchronized (lock) {
            if (!touchSwipeActive || !ensureInputBinderLocked()) {
                touchSwipeActive = false;
                return false;
            }
            long now = nextTouchEventTimeLocked();
            boolean ok = injectTouchEventLocked(
                    touchDownTimeMs,
                    now,
                    MotionEvent.ACTION_MOVE,
                    x,
                    y,
                    1.0f
            );
            if (!ok) {
                releaseTouchSwipeLocked(touchLastX, touchLastY, true);
                return false;
            }
            touchLastX = x;
            touchLastY = y;
            return true;
        }
    }

    public boolean endTouchSwipe(float x, float y) {
        synchronized (lock) {
            if (!touchSwipeActive) {
                return false;
            }
            if (!isValidCoord(x, y)) {
                releaseTouchSwipeLocked(touchLastX, touchLastY, true);
                return false;
            }
            if (!ensureInputBinderLocked()) {
                touchSwipeActive = false;
                return false;
            }
            if (x != touchLastX || y != touchLastY) {
                long moveTime = nextTouchEventTimeLocked();
                injectTouchEventLocked(
                        touchDownTimeMs,
                        moveTime,
                        MotionEvent.ACTION_MOVE,
                        x,
                        y,
                        1.0f
                );
            }
            return releaseTouchSwipeLocked(x, y, false);
        }
    }

    public void cancelTouchSwipe() {
        synchronized (lock) {
            if (!touchSwipeActive) {
                return;
            }
            if (!ensureInputBinderLocked()) {
                touchSwipeActive = false;
                return;
            }
            releaseTouchSwipeLocked(touchLastX, touchLastY, true);
        }
    }

    public void release() {
        cancelDrag();
        cancelTouchSwipe();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        synchronized (lock) {
            if (listenersRegistered) {
                Api23Helper.removeBinderListeners(binderReceivedListener, binderDeadListener);
                listenersRegistered = false;
            }
            clearConnectionState();
        }
    }

    @SuppressLint("PrivateApi")
    private boolean ensureInputBinderLocked() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        if (queryStatus(appContext) != Status.READY) {
            clearConnectionState();
            return false;
        }
        if (wrappedInputBinder != null && wrappedInputBinder.isBinderAlive()
                && (injectInputEventProxyMethod != null || injectTransactionCode != null)) {
            return true;
        }
        IBinder rawInput = Api23Helper.getInputServiceBinder();
        if (rawInput == null || !rawInput.isBinderAlive()) {
            clearConnectionState();
            return false;
        }
        wrappedInputBinder = new ShizukuBinderWrapper(rawInput);

        if (!reflectionChecked) {
            reflectionChecked = true;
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
        }

        try {
            Class<?> stubClass = Class.forName(INPUT_MANAGER_STUB_CLASS);
            Method asInterface = stubClass.getMethod("asInterface", IBinder.class);
            inputManagerProxy = asInterface.invoke(null, wrappedInputBinder);
            injectInputEventProxyMethod = inputManagerProxy != null
                    ? inputManagerProxy.getClass().getMethod("injectInputEvent", InputEvent.class, int.class)
                    : null;
        } catch (Throwable ignored) {
            inputManagerProxy = null;
            injectInputEventProxyMethod = null;
        }

        if (injectInputEventProxyMethod == null) {
            injectTransactionCode = Api23Helper.getInjectTransactionCode();
        }
        if (injectInputEventProxyMethod == null && injectTransactionCode == null) {
            clearConnectionState();
            return false;
        }
        return true;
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

    private long nextTouchEventTimeLocked() {
        long now = SystemClock.uptimeMillis();
        if (now < touchLastEventTimeMs) {
            now = touchLastEventTimeMs;
        }
        touchLastEventTimeMs = now;
        return now;
    }

    private boolean releaseTouchSwipeLocked(float x, float y, boolean cancel) {
        long upTime = nextTouchEventTimeLocked();
        int finalAction = cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP;
        boolean ok = injectTouchEventLocked(
                touchDownTimeMs,
                upTime,
                finalAction,
                x,
                y,
                0.0f
        );
        touchSwipeActive = false;
        return ok;
    }

    private boolean injectTouchEventLocked(
            long downTime,
            long eventTime,
            int action,
            float x,
            float y,
            float pressure
    ) {
        return injectMotionEventLocked(
                touchPointerProperties,
                touchPointerCoords,
                InputDevice.SOURCE_TOUCHSCREEN,
                downTime,
                eventTime,
                action,
                x,
                y,
                0,
                pressure,
                0
        );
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
        return injectMotionEventLocked(
                pointerProperties,
                pointerCoords,
                InputDevice.SOURCE_MOUSE,
                downTime,
                eventTime,
                action,
                x,
                y,
                buttonState,
                pressure,
                actionButton
        );
    }

    private boolean injectMotionEventLocked(
            MotionEvent.PointerProperties[] props,
            MotionEvent.PointerCoords[] coords,
            int source,
            long downTime,
            long eventTime,
            int action,
            float x,
            float y,
            int buttonState,
            float pressure,
            int actionButton
    ) {
        if (wrappedInputBinder == null) {
            return false;
        }
        coords[0].x = x;
        coords[0].y = y;
        coords[0].pressure = pressure;
        MotionEvent event = MotionEvent.obtain(
                downTime,
                eventTime,
                action,
                1,
                props,
                coords,
                0,
                buttonState,
                1.0f,
                1.0f,
                0,
                0,
                source,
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
            if (inputManagerProxy != null && injectInputEventProxyMethod != null) {
                Object result = injectInputEventProxyMethod.invoke(
                        inputManagerProxy,
                        event,
                        INJECT_INPUT_EVENT_MODE_ASYNC
                );
                return Boolean.TRUE.equals(result);
            }
            if (injectTransactionCode != null) {
                return transactInjectInputEvent(wrappedInputBinder, injectTransactionCode, event);
            }
            return false;
        } catch (Throwable ignored) {
            clearConnectionState();
            return false;
        } finally {
            event.recycle();
        }
    }

    private static boolean transactInjectInputEvent(
            IBinder binder,
            int transactionCode,
            MotionEvent event
    ) throws RemoteException {
        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(INPUT_MANAGER_DESCRIPTOR);
            data.writeInt(1);
            event.writeToParcel(data, 0);
            data.writeInt(INJECT_INPUT_EVENT_MODE_ASYNC);
            binder.transact(transactionCode, data, reply, 0);
            reply.readException();
            return reply.readInt() != 0;
        } finally {
            reply.recycle();
            data.recycle();
        }
    }

    private void ensureListenersRegistered() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        synchronized (lock) {
            if (listenersRegistered) {
                return;
            }
            Shizuku.OnBinderReceivedListener received = new Shizuku.OnBinderReceivedListener() {
                @Override
                public void onBinderReceived() {
                    ensureBound();
                }
            };
            Shizuku.OnBinderDeadListener dead = new Shizuku.OnBinderDeadListener() {
                @Override
                public void onBinderDead() {
                    clearConnectionState();
                }
            };
            binderReceivedListener = received;
            binderDeadListener = dead;
            Api23Helper.addBinderListeners(received, dead);
            listenersRegistered = true;
        }
    }

    private void clearConnectionState() {
        synchronized (lock) {
            wrappedInputBinder = null;
            inputManagerProxy = null;
            injectInputEventProxyMethod = null;
            injectTransactionCode = null;
            dragActive = false;
            buttonPressSent = false;
            touchSwipeActive = false;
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

    @RequiresApi(Build.VERSION_CODES.M)
    private static final class Api23Helper {

        private Api23Helper() {
        }

        static Status queryStatus() {
            try {
                if (!Shizuku.pingBinder()) {
                    return Status.NOT_INSTALLED_OR_STOPPED;
                }
                if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                    return Status.READY;
                }
                return Status.PERMISSION_REQUIRED;
            } catch (Throwable ignored) {
                return Status.NOT_INSTALLED_OR_STOPPED;
            }
        }

        static boolean requestPermission(int requestCode) {
            try {
                if (!Shizuku.pingBinder()) {
                    return false;
                }
                if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                    return true;
                }
                Shizuku.requestPermission(requestCode);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        @Nullable
        static IBinder getInputServiceBinder() {
            try {
                return SystemServiceHelper.getSystemService(INPUT_SERVICE_NAME);
            } catch (Throwable ignored) {
                return null;
            }
        }

        @Nullable
        static Integer getInjectTransactionCode() {
            try {
                return SystemServiceHelper.getTransactionCode(
                        INPUT_MANAGER_STUB_CLASS,
                        "injectInputEvent"
                );
            } catch (Throwable ignored) {
                return null;
            }
        }

        static void addBinderListeners(
                Shizuku.OnBinderReceivedListener receivedListener,
                Shizuku.OnBinderDeadListener deadListener
        ) {
            try {
                Shizuku.addBinderReceivedListenerSticky(receivedListener);
                Shizuku.addBinderDeadListener(deadListener);
            } catch (Throwable ignored) {
                // Ignorar si la librería falla en un dispositivo incompatible.
            }
        }

        static void removeBinderListeners(Object receivedListener, Object deadListener) {
            try {
                if (receivedListener instanceof Shizuku.OnBinderReceivedListener) {
                    Shizuku.removeBinderReceivedListener(
                            (Shizuku.OnBinderReceivedListener) receivedListener
                    );
                }
                if (deadListener instanceof Shizuku.OnBinderDeadListener) {
                    Shizuku.removeBinderDeadListener(
                            (Shizuku.OnBinderDeadListener) deadListener
                    );
                }
            } catch (Throwable ignored) {
                // Ignorar al liberar.
            }
        }
    }
}
