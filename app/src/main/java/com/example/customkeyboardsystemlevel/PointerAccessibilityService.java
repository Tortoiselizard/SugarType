package com.example.customkeyboardsystemlevel;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ContentResolver;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.database.ContentObserver;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;

import java.io.FileDescriptor;
import java.io.PrintWriter;

/**
 * Servicio de Accesibilidad de SugarType con permisos mínimos (SUG-99).
 *
 * Ejecuta clics en coordenadas (x, y), arrastres simples o continuos (willContinue) y acciones
 * globales del sistema (Atrás, Inicio y Notificaciones) sin leer jamás contenido de ventanas,
 * textos ni contraseñas.
 *
 * Seguridad y privacidad:
 *  - {@link #onAccessibilityEvent(AccessibilityEvent)} permanece vacío por diseño.
 *  - Comunicación interna únicamente en memoria dentro del proceso de SugarType.
 *  - Sin Log.*, sin almacenamiento en disco ni endpoints expuestos a otras apps.
 *  - El puente de verificación solo funciona en compilación debug con sugartype_verificacion=1
 *    leyendo Settings.Global (inaccesible para apps normales).
 */
public class PointerAccessibilityService extends AccessibilityService
        implements PointerActionController.ActionBackend {

    private static final String SETTING_CMD = "sugartype_pointer_cmd";
    private static final long CANCEL_RELEASE_DURATION_MS = 10L;

    private static final Object PROBE_LOCK = new Object();

    @Nullable
    private static volatile PointerAccessibilityService activeInstance = null;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Object strokeLock = new Object();
    private final PointerActionController controller = new PointerActionController(this);

    private volatile boolean connected = false;
    @Nullable
    private WindowManager windowManager;
    @Nullable
    private ContentObserver settingsObserver;

    @Nullable
    private GestureDescription.StrokeDescription activeStroke = null;
    private float lastStrokeX = 0f;
    private float lastStrokeY = 0f;

    // Estado del puente de verificación (solo en memoria, solo debug + sugartype_verificacion=1).
    private static int probeLastCmdSeq = 0;
    private static String probeLastCmd = "-";
    private static String probeStatus = "idle";
    private static long probeDispatchMs = 0L;
    private static long probeTotalMs = 0L;
    private static int probeCompleted = 0;
    private static int probeCancelled = 0;
    private static int probeRejected = 0;
    private static int probeDragSegDone = 0;
    private static int probeDragSegTotal = 0;
    private static String probeGlobalOk = "-";

    // --- API interna en memoria para SUG-101 y el resto de SugarType ---

    public static boolean isServiceActive() {
        PointerAccessibilityService instance = activeInstance;
        return instance != null && instance.isActive();
    }

    public static boolean click(float x, float y) {
        return click(x, y, PointerActionController.DEFAULT_CLICK_DURATION_MS);
    }

    public static boolean click(float x, float y, long durationMs) {
        PointerAccessibilityService instance = activeInstance;
        return instance != null && instance.controller.performClick(x, y, durationMs);
    }

    public static boolean drag(float startX, float startY, float endX, float endY) {
        return drag(startX, startY, endX, endY, PointerActionController.DEFAULT_DRAG_DURATION_MS);
    }

    public static boolean drag(
            float startX,
            float startY,
            float endX,
            float endY,
            long durationMs
    ) {
        PointerAccessibilityService instance = activeInstance;
        return instance != null
                && instance.controller.performDrag(startX, startY, endX, endY, durationMs);
    }

    public static boolean startDrag(float x, float y) {
        return startDrag(x, y, PointerActionController.DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS);
    }

    public static boolean startDrag(float x, float y, long segmentDurationMs) {
        PointerAccessibilityService instance = activeInstance;
        return instance != null
                && instance.controller.startContinuousDrag(x, y, segmentDurationMs);
    }

    public static boolean continueDrag(float toX, float toY) {
        return continueDrag(toX, toY, PointerActionController.DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS);
    }

    public static boolean continueDrag(float toX, float toY, long segmentDurationMs) {
        PointerAccessibilityService instance = activeInstance;
        return instance != null
                && instance.controller.continueContinuousDrag(toX, toY, segmentDurationMs);
    }

    public static boolean finishDrag(float toX, float toY) {
        return finishDrag(toX, toY, PointerActionController.DEFAULT_CONTINUOUS_SEGMENT_DURATION_MS);
    }

    public static boolean finishDrag(float toX, float toY, long segmentDurationMs) {
        PointerAccessibilityService instance = activeInstance;
        return instance != null
                && instance.controller.finishContinuousDrag(toX, toY, segmentDurationMs);
    }

    public static void cancelDrag() {
        PointerAccessibilityService instance = activeInstance;
        if (instance != null) {
            instance.controller.cancelContinuousDrag();
        }
    }

    public static boolean performBack() {
        return performAction(PointerActionController.GlobalAction.BACK);
    }

    public static boolean performHome() {
        return performAction(PointerActionController.GlobalAction.HOME);
    }

    public static boolean performRecents() {
        return performAction(PointerActionController.GlobalAction.RECENTS);
    }

    public static boolean performNotifications() {
        return performAction(PointerActionController.GlobalAction.NOTIFICATIONS);
    }

    public static boolean performAction(@Nullable PointerActionController.GlobalAction action) {
        PointerAccessibilityService instance = activeInstance;
        return instance != null && instance.controller.performGlobalAction(action);
    }

    // --- Ciclo de vida de AccessibilityService ---

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        connected = true;
        activeInstance = this;
        clearActiveStroke();
        controller.resetDragState();

        synchronized (PROBE_LOCK) {
            if ("idle".equals(probeStatus)) {
                probeStatus = "connected";
            }
        }
        if (isDebuggable()) {
            // En HyperOS, uiautomator dump puede desconectar y reconectar el servicio:
            // sincronizar la secuencia evita reejecutar un comando viejo tras reconectar.
            syncInitialCmdSeq();
            registerProbeObservers();
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Prohibido inspeccionar o registrar eventos, textos, contraseñas o ventanas.
    }

    @Override
    public void onInterrupt() {
        clearActiveStroke();
        controller.resetDragState();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanupService();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanupService();
        super.onDestroy();
    }

    private void cleanupService() {
        unregisterProbeObservers();
        mainHandler.removeCallbacksAndMessages(null);
        clearActiveStroke();
        controller.resetDragState();
        connected = false;
        if (activeInstance == this) {
            activeInstance = null;
        }
        if (!isProbeEnabled()) {
            synchronized (PROBE_LOCK) {
                resetProbeMetricsLocked();
            }
        }
    }

    // --- Implementación de PointerActionController.ActionBackend ---

    @Override
    public boolean isActive() {
        return connected && activeInstance == this;
    }

    @Override
    public int getApiLevel() {
        return Build.VERSION.SDK_INT;
    }

    @Override
    public int getScreenWidth() {
        return readScreenDimension(true);
    }

    @Override
    public int getScreenHeight() {
        return readScreenDimension(false);
    }

    @Override
    public boolean dispatchClick(float x, float y, long durationMs) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !isActive()) {
            return false;
        }
        return dispatchSinglePointClickApi24(x, y, durationMs, null);
    }

    @Override
    public boolean dispatchDrag(
            float startX,
            float startY,
            float endX,
            float endY,
            long durationMs
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N || !isActive()) {
            return false;
        }
        return dispatchLinearDragApi24(startX, startY, endX, endY, durationMs, null);
    }

    @Override
    public boolean dispatchStartContinuousDrag(float x, float y, long segmentDurationMs) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isActive()) {
            return false;
        }
        return startContinuousStrokeApi26(x, y, segmentDurationMs, null);
    }

    @Override
    public boolean dispatchContinueContinuousDrag(
            float fromX,
            float fromY,
            float toX,
            float toY,
            long segmentDurationMs,
            boolean willContinue
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || !isActive()) {
            return false;
        }
        return continueContinuousStrokeApi26(
                fromX, fromY, toX, toY, segmentDurationMs, willContinue, null);
    }

    @Override
    public void dispatchCancelContinuousDrag() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && isActive()) {
            releaseActiveStrokeIfNeededApi26();
        } else {
            clearActiveStroke();
        }
    }

    @Override
    public boolean dispatchGlobalAction(int globalActionCode) {
        if (!isActive()) {
            return false;
        }
        try {
            return performGlobalAction(globalActionCode);
        } catch (RuntimeException e) {
            return false;
        }
    }

    // --- Construcción y despacho seguro de GestureDescription ---

    @RequiresApi(api = Build.VERSION_CODES.N)
    private boolean dispatchSinglePointClickApi24(
            float x,
            float y,
            long durationMs,
            @Nullable GestureResultCallback callback
    ) {
        float safeX = Math.max(0f, x);
        float safeY = Math.max(0f, y);
        long safeDuration = PointerActionController.resolveClickDurationMs(durationMs);

        Path path = new Path();
        path.moveTo(safeX, safeY);
        try {
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0L, safeDuration);
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();
            return dispatchGesture(gesture, callback, null);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException e) {
            return false;
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private boolean dispatchLinearDragApi24(
            float startX,
            float startY,
            float endX,
            float endY,
            long durationMs,
            @Nullable GestureResultCallback callback
    ) {
        float safeStartX = Math.max(0f, startX);
        float safeStartY = Math.max(0f, startY);
        float safeEndX = Math.max(0f, endX);
        float safeEndY = Math.max(0f, endY);
        long safeDuration = PointerActionController.resolveDragDurationMs(durationMs);

        Path path = new Path();
        path.moveTo(safeStartX, safeStartY);
        path.lineTo(safeEndX, safeEndY);
        try {
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0L, safeDuration);
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();
            return dispatchGesture(gesture, callback, null);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException e) {
            return false;
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private boolean startContinuousStrokeApi26(
            float x,
            float y,
            long segmentDurationMs,
            @Nullable GestureResultCallback externalCallback
    ) {
        float safeX = Math.max(0f, x);
        float safeY = Math.max(0f, y);
        long safeDuration = PointerActionController.resolveSegmentDurationMs(segmentDurationMs);

        Path path = new Path();
        path.moveTo(safeX, safeY);
        try {
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0L, safeDuration, true);
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();
            GestureResultCallback wrapped = wrapStrokeCallback(stroke, externalCallback);
            synchronized (strokeLock) {
                boolean dispatched = dispatchGesture(gesture, wrapped, null);
                if (dispatched) {
                    activeStroke = stroke;
                    lastStrokeX = safeX;
                    lastStrokeY = safeY;
                } else {
                    activeStroke = null;
                }
                return dispatched;
            }
        } catch (IllegalArgumentException | IllegalStateException | SecurityException e) {
            clearActiveStroke();
            return false;
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private boolean continueContinuousStrokeApi26(
            float fromX,
            float fromY,
            float toX,
            float toY,
            long segmentDurationMs,
            boolean willContinue,
            @Nullable GestureResultCallback externalCallback
    ) {
        float safeFromX = Math.max(0f, fromX);
        float safeFromY = Math.max(0f, fromY);
        float safeToX = Math.max(0f, toX);
        float safeToY = Math.max(0f, toY);
        long safeDuration = PointerActionController.resolveSegmentDurationMs(segmentDurationMs);

        synchronized (strokeLock) {
            if (activeStroke == null) {
                return false;
            }
            Path path = new Path();
            path.moveTo(safeFromX, safeFromY);
            path.lineTo(safeToX, safeToY);
            try {
                GestureDescription.StrokeDescription nextStroke =
                        activeStroke.continueStroke(path, 0L, safeDuration, willContinue);
                GestureDescription gesture = new GestureDescription.Builder()
                        .addStroke(nextStroke)
                        .build();
                GestureResultCallback wrapped = wrapStrokeCallback(nextStroke, externalCallback);
                boolean dispatched = dispatchGesture(gesture, wrapped, null);
                if (dispatched && willContinue) {
                    activeStroke = nextStroke;
                    lastStrokeX = safeToX;
                    lastStrokeY = safeToY;
                } else {
                    activeStroke = null;
                }
                return dispatched;
            } catch (IllegalArgumentException | IllegalStateException | SecurityException e) {
                activeStroke = null;
                return false;
            }
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private void releaseActiveStrokeIfNeededApi26() {
        GestureDescription.StrokeDescription current;
        float x;
        float y;
        synchronized (strokeLock) {
            current = activeStroke;
            x = lastStrokeX;
            y = lastStrokeY;
            activeStroke = null;
        }
        if (current == null) {
            return;
        }
        Path path = new Path();
        path.moveTo(Math.max(0f, x), Math.max(0f, y));
        try {
            GestureDescription.StrokeDescription finish =
                    current.continueStroke(path, 0L, CANCEL_RELEASE_DURATION_MS, false);
            GestureDescription gesture = new GestureDescription.Builder()
                    .addStroke(finish)
                    .build();
            dispatchGesture(gesture, null, null);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ignored) {
            // Limpieza defensiva: el trazo ya se descartó.
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private GestureResultCallback wrapStrokeCallback(
            final GestureDescription.StrokeDescription strokeRef,
            @Nullable final GestureResultCallback externalCallback
    ) {
        return new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                if (externalCallback != null) {
                    externalCallback.onCompleted(gestureDescription);
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                synchronized (strokeLock) {
                    if (activeStroke == strokeRef) {
                        activeStroke = null;
                    }
                }
                controller.resetDragState();
                if (externalCallback != null) {
                    externalCallback.onCancelled(gestureDescription);
                }
            }
        };
    }

    private void clearActiveStroke() {
        synchronized (strokeLock) {
            activeStroke = null;
        }
    }

    private int readScreenDimension(boolean width) {
        try {
            if (windowManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Rect bounds = windowManager.getCurrentWindowMetrics().getBounds();
                    return width ? bounds.width() : bounds.height();
                }
                DisplayMetrics metrics = readLegacyRealMetrics(windowManager);
                if (metrics != null) {
                    return width ? metrics.widthPixels : metrics.heightPixels;
                }
            }
            DisplayMetrics resMetrics = getResources().getDisplayMetrics();
            return width ? resMetrics.widthPixels : resMetrics.heightPixels;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    @Nullable
    @SuppressWarnings("deprecation")
    private static DisplayMetrics readLegacyRealMetrics(WindowManager wm) {
        Display display = wm.getDefaultDisplay();
        if (display == null) {
            return null;
        }
        DisplayMetrics metrics = new DisplayMetrics();
        display.getRealMetrics(metrics);
        return metrics;
    }

    // --- Puente de verificación SOLO debug + sugartype_verificacion=1 ---

    private boolean isDebuggable() {
        try {
            return (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean isProbeEnabled() {
        if (!isDebuggable()) {
            return false;
        }
        try {
            return "1".equals(
                    Settings.Global.getString(getContentResolver(), EstadoPrueba.AJUSTE));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void syncInitialCmdSeq() {
        String raw;
        try {
            raw = Settings.Global.getString(getContentResolver(), SETTING_CMD);
        } catch (RuntimeException e) {
            return;
        }
        if (raw == null || raw.trim().isEmpty()) {
            synchronized (PROBE_LOCK) {
                probeLastCmdSeq = 0;
            }
            return;
        }
        String[] parts = raw.trim().split(":");
        if (parts.length < 1) {
            return;
        }
        Integer seq = parseIntOrNull(parts[0]);
        if (seq != null) {
            synchronized (PROBE_LOCK) {
                if (seq > probeLastCmdSeq) {
                    probeLastCmdSeq = seq;
                }
            }
        }
    }

    private void registerProbeObservers() {
        if (settingsObserver != null) {
            return;
        }
        settingsObserver = new ContentObserver(mainHandler) {
            @Override
            public void onChange(boolean selfChange) {
                if (!isProbeEnabled()) {
                    synchronized (PROBE_LOCK) {
                        resetProbeMetricsLocked();
                    }
                    return;
                }
                handlePendingProbeCommand();
            }
        };
        ContentResolver resolver = getContentResolver();
        resolver.registerContentObserver(
                Settings.Global.getUriFor(SETTING_CMD), false, settingsObserver);
        resolver.registerContentObserver(
                Settings.Global.getUriFor(EstadoPrueba.AJUSTE), false, settingsObserver);
    }

    private void unregisterProbeObservers() {
        if (settingsObserver != null) {
            try {
                getContentResolver().unregisterContentObserver(settingsObserver);
            } catch (RuntimeException ignored) {
                // Sin acción si ya estaba desregistrado.
            }
            settingsObserver = null;
        }
    }

    private static void resetProbeMetricsLocked() {
        probeLastCmdSeq = 0;
        probeLastCmd = "-";
        probeStatus = "idle";
        probeDispatchMs = 0L;
        probeTotalMs = 0L;
        probeCompleted = 0;
        probeCancelled = 0;
        probeRejected = 0;
        probeDragSegDone = 0;
        probeDragSegTotal = 0;
        probeGlobalOk = "-";
    }

    private void handlePendingProbeCommand() {
        if (!isProbeEnabled()) {
            return;
        }
        String raw;
        try {
            raw = Settings.Global.getString(getContentResolver(), SETTING_CMD);
        } catch (RuntimeException e) {
            return;
        }
        if (raw == null || raw.trim().isEmpty()) {
            return;
        }
        String[] parts = raw.trim().split(":");
        if (parts.length < 2) {
            return;
        }
        Integer seqObj = parseIntOrNull(parts[0]);
        if (seqObj == null) {
            return;
        }
        int seq = seqObj;
        String cmd = parts[1].trim();
        synchronized (PROBE_LOCK) {
            if (seq <= probeLastCmdSeq) {
                return;
            }
            probeLastCmdSeq = seq;
            probeLastCmd = cmd;
            probeStatus = "running";
            probeGlobalOk = "-";
        }

        if ("reset".equals(cmd)) {
            synchronized (PROBE_LOCK) {
                resetProbeMetricsLocked();
                probeLastCmdSeq = seq;
                probeLastCmd = "reset";
                probeStatus = "completed";
            }
            return;
        }

        if ("click".equals(cmd)) {
            handleProbeClick(parts);
            return;
        }

        if ("drag".equals(cmd)) {
            handleProbeDrag(parts);
            return;
        }

        if ("drag_cont".equals(cmd)) {
            handleProbeContinuousDrag(parts);
            return;
        }

        if ("global".equals(cmd)) {
            handleProbeGlobal(parts);
            return;
        }

        markProbeError();
    }

    private void handleProbeClick(String[] parts) {
        if (parts.length < 4 || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            markProbeError();
            return;
        }
        Float x = parseFloatOrNull(parts[2]);
        Float y = parseFloatOrNull(parts[3]);
        long duration = parts.length >= 5
                ? parseLongOrDefault(parts[4], PointerActionController.DEFAULT_CLICK_DURATION_MS)
                : PointerActionController.DEFAULT_CLICK_DURATION_MS;
        if (x == null || y == null) {
            markProbeError();
            return;
        }
        if (!PointerActionController.isValidPoint(x, y, getScreenWidth(), getScreenHeight())) {
            markProbeRejected();
            return;
        }
        final long startNs = SystemClock.elapsedRealtimeNanos();
        boolean ok = dispatchSinglePointClickApi24(
                x, y, duration, createProbeCallback(startNs));
        recordProbeDispatch(startNs, ok);
    }

    private void handleProbeDrag(String[] parts) {
        if (parts.length < 6 || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            markProbeError();
            return;
        }
        Float x1 = parseFloatOrNull(parts[2]);
        Float y1 = parseFloatOrNull(parts[3]);
        Float x2 = parseFloatOrNull(parts[4]);
        Float y2 = parseFloatOrNull(parts[5]);
        long duration = parts.length >= 7
                ? parseLongOrDefault(parts[6], PointerActionController.DEFAULT_DRAG_DURATION_MS)
                : PointerActionController.DEFAULT_DRAG_DURATION_MS;
        if (x1 == null || y1 == null || x2 == null || y2 == null) {
            markProbeError();
            return;
        }
        int width = getScreenWidth();
        int height = getScreenHeight();
        if (!PointerActionController.isValidPoint(x1, y1, width, height)
                || !PointerActionController.isValidPoint(x2, y2, width, height)) {
            markProbeRejected();
            return;
        }
        final long startNs = SystemClock.elapsedRealtimeNanos();
        boolean ok = dispatchLinearDragApi24(
                x1, y1, x2, y2, duration, createProbeCallback(startNs));
        recordProbeDispatch(startNs, ok);
    }

    private void handleProbeContinuousDrag(String[] parts) {
        if (parts.length < 8 || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            markProbeError();
            return;
        }
        Float x1 = parseFloatOrNull(parts[2]);
        Float y1 = parseFloatOrNull(parts[3]);
        Float x2 = parseFloatOrNull(parts[4]);
        Float y2 = parseFloatOrNull(parts[5]);
        Integer stepsObj = parseIntOrNull(parts[6]);
        Long segMsObj = parseLongOrNull(parts[7]);
        if (x1 == null || y1 == null || x2 == null || y2 == null
                || stepsObj == null || segMsObj == null || stepsObj < 2) {
            markProbeError();
            return;
        }
        int width = getScreenWidth();
        int height = getScreenHeight();
        if (!PointerActionController.isValidPoint(x1, y1, width, height)
                || !PointerActionController.isValidPoint(x2, y2, width, height)) {
            markProbeRejected();
            return;
        }
        final int steps = Math.min(stepsObj, 20);
        final long segMs = PointerActionController.resolveSegmentDurationMs(segMsObj);
        final long startNs = SystemClock.elapsedRealtimeNanos();
        synchronized (PROBE_LOCK) {
            probeDragSegDone = 0;
            probeDragSegTotal = steps;
        }
        runContinuousDragStepApi26(x1, y1, x2, y2, steps, 0, segMs, startNs);
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private void runContinuousDragStepApi26(
            final float x1,
            final float y1,
            final float x2,
            final float y2,
            final int steps,
            final int index,
            final long segMs,
            final long startNs
    ) {
        final float prevFrac = index == 0 ? 0f : (float) (index - 1) / (float) (steps - 1);
        final float nextFrac = (float) index / (float) (steps - 1);
        final float fromX = x1 + (x2 - x1) * prevFrac;
        final float fromY = y1 + (y2 - y1) * prevFrac;
        final float toX = x1 + (x2 - x1) * nextFrac;
        final float toY = y1 + (y2 - y1) * nextFrac;
        final boolean willContinue = index < (steps - 1);

        GestureResultCallback stepCallback = new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                synchronized (PROBE_LOCK) {
                    probeDragSegDone = index + 1;
                }
                if (willContinue) {
                    runContinuousDragStepApi26(
                            x1, y1, x2, y2, steps, index + 1, segMs, startNs);
                } else {
                    long elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L;
                    synchronized (PROBE_LOCK) {
                        probeTotalMs = elapsedMs;
                        probeCompleted++;
                        probeStatus = "completed";
                    }
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                long elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L;
                synchronized (PROBE_LOCK) {
                    probeTotalMs = elapsedMs;
                    probeCancelled++;
                    probeStatus = "cancelled";
                }
            }
        };

        boolean ok;
        if (index == 0) {
            long callStartNs = SystemClock.elapsedRealtimeNanos();
            ok = startContinuousStrokeApi26(x1, y1, segMs, stepCallback);
            long dispatchMs = (SystemClock.elapsedRealtimeNanos() - callStartNs) / 1_000_000L;
            synchronized (PROBE_LOCK) {
                probeDispatchMs = dispatchMs;
            }
        } else {
            ok = continueContinuousStrokeApi26(
                    fromX, fromY, toX, toY, segMs, willContinue, stepCallback);
        }
        if (!ok) {
            markProbeRejected();
        }
    }

    private void handleProbeGlobal(String[] parts) {
        if (parts.length < 3) {
            markProbeError();
            return;
        }
        PointerActionController.GlobalAction action =
                PointerActionController.parseGlobalAction(parts[2]);
        if (action == null) {
            markProbeError();
            return;
        }
        long startNs = SystemClock.elapsedRealtimeNanos();
        boolean ok = performAction(action);
        long elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L;
        synchronized (PROBE_LOCK) {
            probeDispatchMs = elapsedMs;
            probeTotalMs = elapsedMs;
            probeGlobalOk = ok ? "si" : "no";
            probeStatus = ok ? "completed" : "rejected";
            if (!ok) {
                probeRejected++;
            }
        }
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private GestureResultCallback createProbeCallback(final long startNs) {
        return new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                long elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L;
                synchronized (PROBE_LOCK) {
                    probeTotalMs = elapsedMs;
                    probeCompleted++;
                    probeStatus = "completed";
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                long elapsedMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L;
                synchronized (PROBE_LOCK) {
                    probeTotalMs = elapsedMs;
                    probeCancelled++;
                    probeStatus = "cancelled";
                }
            }
        };
    }

    private void recordProbeDispatch(long startNs, boolean dispatched) {
        long dispatchMs = (SystemClock.elapsedRealtimeNanos() - startNs) / 1_000_000L;
        synchronized (PROBE_LOCK) {
            probeDispatchMs = dispatchMs;
            if (!dispatched) {
                probeRejected++;
                probeStatus = "rejected";
            }
        }
    }

    private void markProbeRejected() {
        synchronized (PROBE_LOCK) {
            probeRejected++;
            probeStatus = "rejected";
        }
    }

    private void markProbeError() {
        synchronized (PROBE_LOCK) {
            probeStatus = "error";
        }
    }

    @Nullable
    private static Integer parseIntOrNull(String raw) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Nullable
    private static Long parseLongOrNull(String raw) {
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long parseLongOrDefault(String raw, long fallback) {
        Long parsed = parseLongOrNull(raw);
        return parsed != null ? parsed : fallback;
    }

    @Nullable
    private static Float parseFloatOrNull(String raw) {
        try {
            return Float.parseFloat(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
        super.dump(fd, writer, args);
        if (!isProbeEnabled()) {
            writer.println("SugarType-pointer: activo=no");
            return;
        }
        synchronized (PROBE_LOCK) {
            writer.println(
                    "SugarType-pointer: activo=si"
                            + " connected=" + (isActive() ? "si" : "no")
                            + " api=" + Build.VERSION.SDK_INT
                            + " cmd_seq=" + probeLastCmdSeq
                            + " last_cmd=" + probeLastCmd
                            + " status=" + probeStatus
                            + " dispatch_ms=" + probeDispatchMs
                            + " total_ms=" + probeTotalMs
                            + " completed=" + probeCompleted
                            + " cancelled=" + probeCancelled
                            + " rejected=" + probeRejected
                            + " drag_seg=" + probeDragSegDone + "/" + probeDragSegTotal
                            + " global_ok=" + probeGlobalOk
            );
        }
    }
}
