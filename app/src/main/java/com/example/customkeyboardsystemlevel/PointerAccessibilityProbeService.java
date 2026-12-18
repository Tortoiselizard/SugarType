package com.example.customkeyboardsystemlevel;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.database.ContentObserver;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import androidx.annotation.RequiresApi;

import java.io.FileDescriptor;
import java.io.PrintWriter;

/**
 * Servicio experimental SOLO PARA EXPLORACION (SUG-96, en rama aparte).
 *
 * Valida en dispositivo real (HyperOS):
 *  - Activacion del AccessibilityService con permisos minimos (sin canRetrieveWindowContent).
 *  - Puntero flotante no-tocable (FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE) y sus coordenadas reales.
 *  - Inyeccion de gestos con dispatchGesture: clic corto, trazo simple y arrastre continuo encadenado
 *    (willContinue), midiendo latencias y cancelaciones.
 *  - Acciones globales con performGlobalAction (BACK, HOME, NOTIFICATIONS).
 *
 * Seguridad y privacidad:
 *  - No lee contenido de ventanas ni eventos de accesibilidad.
 *  - No escribe Log, archivos ni abre endpoints para otras apps.
 *  - Solo obedece comandos de Settings.Global cuando la app es debuggable Y sugartype_verificacion=1.
 */
public class PointerAccessibilityProbeService extends AccessibilityService {

    private static final String SETTING_CMD = "sugartype_probe_cmd";
    private static final int POINTER_SIZE_PX = 56;
    private static final int POINTER_HOTSPOT_OFFSET_PX = 0;
    private static final int MIN_STROKE_DURATION_MS = 1;
    private static final int MAX_STROKE_DURATION_MS = 60000;

    private static final Object STATE_LOCK = new Object();

    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private WindowManager windowManager;
    private PointerOverlayView pointerView;
    private WindowManager.LayoutParams pointerParams;
    private ContentObserver settingsObserver;

    private static boolean connected = false;
    private static int lastCmdSeq = 0;
    private static String lastCmd = "-";
    private static String status = "idle";
    private static long dispatchCallMs = 0L;
    private static long totalMs = 0L;
    private static int completedCount = 0;
    private static int cancelledCount = 0;
    private static int rejectedCount = 0;
    private static boolean pointerShown = false;
    private static String pointerType = "-";
    private static int reqX = -1;
    private static int reqY = -1;
    private static int visX = -1;
    private static int visY = -1;
    private static int pointerTouches = 0;
    private static String lastGlobalOk = "-";
    private static int dragSegmentsDone = 0;
    private static int dragSegmentsTotal = 0;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        synchronized (STATE_LOCK) {
            connected = true;
            if ("idle".equals(status)) {
                status = "connected";
            }
        }
        if (isDebuggable()) {
            // No reejecutar ningun comando previo al arranque o reconexion del servicio.
            syncInitialCmdSeq();
            registerProbeObservers();
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Prohibido leer contenido de ventanas o textos de otras apps.
    }

    @Override
    public void onInterrupt() {
        mainHandler.post(this::removePointerOverlay);
    }

    @Override
    public boolean onUnbind(Intent intent) {
        cleanupProbe();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        cleanupProbe();
        super.onDestroy();
    }

    private void cleanupProbe() {
        unregisterProbeObservers();
        removePointerOverlay();
        boolean probeActive = isProbeEnabled();
        synchronized (STATE_LOCK) {
            connected = false;
            if (!probeActive) {
                resetMetricsLocked();
            }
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
            return;
        }
        String[] parts = raw.trim().split(":");
        if (parts.length < 1) {
            return;
        }
        Integer seq = parseIntOrNull(parts[0]);
        if (seq != null) {
            synchronized (STATE_LOCK) {
                if (seq > lastCmdSeq) {
                    lastCmdSeq = seq;
                }
            }
        }
    }

    private boolean isDebuggable() {
        return (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
    }

    private boolean isProbeEnabled() {
        if (!isDebuggable()) {
            return false;
        }
        try {
            return "1".equals(Settings.Global.getString(getContentResolver(), EstadoPrueba.AJUSTE));
        } catch (RuntimeException e) {
            return false;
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
                    removePointerOverlay();
                    synchronized (STATE_LOCK) {
                        resetMetricsLocked();
                    }
                    return;
                }
                handlePendingCommand();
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
                // Sin accion si ya estaba desregistrado.
            }
            settingsObserver = null;
        }
    }

    private void resetMetricsLocked() {
        lastCmdSeq = 0;
        lastCmd = "-";
        status = "idle";
        dispatchCallMs = 0L;
        totalMs = 0L;
        completedCount = 0;
        cancelledCount = 0;
        rejectedCount = 0;
        pointerShown = false;
        pointerType = "-";
        reqX = -1;
        reqY = -1;
        visX = -1;
        visY = -1;
        pointerTouches = 0;
        lastGlobalOk = "-";
        dragSegmentsDone = 0;
        dragSegmentsTotal = 0;
    }

    private void handlePendingCommand() {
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
        synchronized (STATE_LOCK) {
            if (seq <= lastCmdSeq) {
                return;
            }
            lastCmdSeq = seq;
            lastCmd = parts[1];
            status = "running";
            dispatchCallMs = 0L;
            totalMs = 0L;
            lastGlobalOk = "-";
            dragSegmentsDone = 0;
            dragSegmentsTotal = 0;
        }
        executeCommand(parts);
    }

    private void setStatusError() {
        synchronized (STATE_LOCK) {
            status = "error";
        }
    }

    private void executeCommand(String[] parts) {
        String action = parts[1];
        switch (action) {
            case "reset":
                removePointerOverlay();
                synchronized (STATE_LOCK) {
                    int seq = lastCmdSeq;
                    resetMetricsLocked();
                    lastCmdSeq = seq;
                    lastCmd = "reset";
                    status = "ok";
                }
                break;

            case "show": {
                if (parts.length < 4) {
                    setStatusError();
                    break;
                }
                Integer x = parseIntOrNull(parts[2]);
                Integer y = parseIntOrNull(parts[3]);
                if (x == null || y == null) {
                    setStatusError();
                    break;
                }
                String mode = parts.length >= 5 ? parts[4] : "accessibility";
                showOrMovePointer(clampCoord(x), clampCoord(y), mode);
                break;
            }

            case "hide":
                removePointerOverlay();
                synchronized (STATE_LOCK) {
                    status = "ok";
                }
                break;

            case "click": {
                if (parts.length < 4) {
                    setStatusError();
                    break;
                }
                Integer x = parseIntOrNull(parts[2]);
                Integer y = parseIntOrNull(parts[3]);
                Integer durObj = parts.length >= 5 ? parseIntOrNull(parts[4]) : Integer.valueOf(40);
                if (x == null || y == null || durObj == null) {
                    setStatusError();
                    break;
                }
                int cx = clampCoord(x);
                int cy = clampCoord(y);
                int durMs = clampDurationMs(durObj);
                dispatchSimpleStroke(cx, cy, cx, cy, durMs);
                break;
            }

            case "swipe": {
                if (parts.length < 6) {
                    setStatusError();
                    break;
                }
                Integer x1 = parseIntOrNull(parts[2]);
                Integer y1 = parseIntOrNull(parts[3]);
                Integer x2 = parseIntOrNull(parts[4]);
                Integer y2 = parseIntOrNull(parts[5]);
                Integer durObj = parts.length >= 7 ? parseIntOrNull(parts[6]) : Integer.valueOf(250);
                if (x1 == null || y1 == null || x2 == null || y2 == null || durObj == null) {
                    setStatusError();
                    break;
                }
                dispatchSimpleStroke(
                        clampCoord(x1),
                        clampCoord(y1),
                        clampCoord(x2),
                        clampCoord(y2),
                        clampDurationMs(durObj)
                );
                break;
            }

            case "drag_cont": {
                if (parts.length < 6) {
                    setStatusError();
                    break;
                }
                Integer x1 = parseIntOrNull(parts[2]);
                Integer y1 = parseIntOrNull(parts[3]);
                Integer x2 = parseIntOrNull(parts[4]);
                Integer y2 = parseIntOrNull(parts[5]);
                Integer segObj = parts.length >= 7 ? parseIntOrNull(parts[6]) : Integer.valueOf(5);
                Integer segMsObj = parts.length >= 8 ? parseIntOrNull(parts[7]) : Integer.valueOf(60);
                if (x1 == null || y1 == null || x2 == null || y2 == null
                        || segObj == null || segMsObj == null) {
                    setStatusError();
                    break;
                }
                int segments = Math.max(2, Math.min(20, segObj));
                int segMs = clampDurationMs(segMsObj);
                dispatchContinuedDrag(
                        clampCoord(x1),
                        clampCoord(y1),
                        clampCoord(x2),
                        clampCoord(y2),
                        segments,
                        segMs
                );
                break;
            }

            case "global":
                if (parts.length < 3) {
                    setStatusError();
                    break;
                }
                runGlobalAction(parts[2]);
                break;

            default:
                synchronized (STATE_LOCK) {
                    status = "unknown_cmd";
                }
                break;
        }
    }

    private void showOrMovePointer(int x, int y, String mode) {
        if (windowManager == null) {
            synchronized (STATE_LOCK) {
                status = "no_wm";
            }
            return;
        }
        String resolvedMode = "app_overlay".equals(mode) ? "app_overlay" : "accessibility";
        if (pointerView != null && !resolvedMode.equals(pointerType)) {
            removePointerOverlay();
        }
        if (pointerView == null) {
            pointerView = new PointerOverlayView(this);
            pointerParams = createPointerLayoutParams(resolvedMode, x, y);
            try {
                windowManager.addView(pointerView, pointerParams);
                synchronized (STATE_LOCK) {
                    pointerShown = true;
                    pointerType = resolvedMode;
                    reqX = x;
                    reqY = y;
                    status = "ok";
                }
            } catch (RuntimeException e) {
                pointerView = null;
                pointerParams = null;
                synchronized (STATE_LOCK) {
                    pointerShown = false;
                    status = "overlay_error";
                }
                return;
            }
        } else {
            pointerParams.x = x - POINTER_HOTSPOT_OFFSET_PX;
            pointerParams.y = y - POINTER_HOTSPOT_OFFSET_PX;
            try {
                windowManager.updateViewLayout(pointerView, pointerParams);
                synchronized (STATE_LOCK) {
                    reqX = x;
                    reqY = y;
                    status = "ok";
                }
            } catch (RuntimeException e) {
                synchronized (STATE_LOCK) {
                    status = "update_error";
                }
                return;
            }
        }
        pointerView.post(this::refreshPointerVisualLocation);
    }

    private WindowManager.LayoutParams createPointerLayoutParams(String mode, int x, int y) {
        int overlayType;
        if ("app_overlay".equals(mode)) {
            overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP_MR1) {
            overlayType = WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY;
        } else {
            overlayType = WindowManager.LayoutParams.TYPE_PHONE;
        }
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                POINTER_SIZE_PX,
                POINTER_SIZE_PX,
                overlayType,
                flags,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = x - POINTER_HOTSPOT_OFFSET_PX;
        params.y = y - POINTER_HOTSPOT_OFFSET_PX;
        params.windowAnimations = 0;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            params.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return params;
    }

    private void refreshPointerVisualLocation() {
        if (pointerView == null || !pointerView.isAttachedToWindow()) {
            return;
        }
        int[] loc = new int[2];
        pointerView.getLocationOnScreen(loc);
        synchronized (STATE_LOCK) {
            visX = loc[0] + POINTER_HOTSPOT_OFFSET_PX;
            visY = loc[1] + POINTER_HOTSPOT_OFFSET_PX;
        }
    }

    private void removePointerOverlay() {
        if (pointerView != null && windowManager != null) {
            try {
                windowManager.removeViewImmediate(pointerView);
            } catch (RuntimeException ignored) {
                // La vista ya podia estar desacoplada.
            }
        }
        pointerView = null;
        pointerParams = null;
        synchronized (STATE_LOCK) {
            pointerShown = false;
            pointerType = "-";
            visX = -1;
            visY = -1;
        }
    }

    private void dispatchSimpleStroke(int x1, int y1, int x2, int y2, int durMs) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            synchronized (STATE_LOCK) {
                status = "unsupported_api";
            }
            return;
        }
        dispatchSimpleStrokeApi24(x1, y1, x2, y2, durMs);
    }

    @RequiresApi(api = Build.VERSION_CODES.N)
    private void dispatchSimpleStrokeApi24(int x1, int y1, int x2, int y2, int durMs) {
        int safeX1 = clampCoord(x1);
        int safeY1 = clampCoord(y1);
        int safeX2 = clampCoord(x2);
        int safeY2 = clampCoord(y2);
        int safeDurMs = clampDurationMs(durMs);

        GestureDescription gesture;
        try {
            Path path = new Path();
            path.moveTo(safeX1, safeY1);
            if (safeX1 != safeX2 || safeY1 != safeY2) {
                path.lineTo(safeX2, safeY2);
            }
            GestureDescription.StrokeDescription stroke =
                    new GestureDescription.StrokeDescription(path, 0L, safeDurMs);
            gesture = new GestureDescription.Builder()
                    .addStroke(stroke)
                    .build();
        } catch (IllegalArgumentException e) {
            setStatusError();
            return;
        }

        final long startMs = SystemClock.elapsedRealtime();
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                long elapsed = SystemClock.elapsedRealtime() - startMs;
                synchronized (STATE_LOCK) {
                    totalMs = elapsed;
                    completedCount++;
                    status = "completed";
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                long elapsed = SystemClock.elapsedRealtime() - startMs;
                synchronized (STATE_LOCK) {
                    totalMs = elapsed;
                    cancelledCount++;
                    status = "cancelled";
                }
            }
        }, mainHandler);
        long callMs = SystemClock.elapsedRealtime() - startMs;
        synchronized (STATE_LOCK) {
            dispatchCallMs = callMs;
            if (!accepted) {
                rejectedCount++;
                status = "rejected";
            }
        }
    }

    private void dispatchContinuedDrag(int x1, int y1, int x2, int y2, int segments, int segMs) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            synchronized (STATE_LOCK) {
                status = "unsupported_api";
            }
            return;
        }
        synchronized (STATE_LOCK) {
            dragSegmentsDone = 0;
            dragSegmentsTotal = segments;
        }
        final long startMs = SystemClock.elapsedRealtime();
        dispatchDragSegmentApi26(null, 0, x1, y1, x2, y2, segments, segMs, startMs);
    }

    @RequiresApi(api = Build.VERSION_CODES.O)
    private void dispatchDragSegmentApi26(
            GestureDescription.StrokeDescription previousStroke,
            int index,
            int x1,
            int y1,
            int x2,
            int y2,
            int segments,
            int segMs,
            long startMs
    ) {
        float t0 = (float) index / (float) segments;
        float t1 = (float) (index + 1) / (float) segments;
        float sx = Math.max(0f, x1 + (x2 - x1) * t0);
        float sy = Math.max(0f, y1 + (y2 - y1) * t0);
        float ex = Math.max(0f, x1 + (x2 - x1) * t1);
        float ey = Math.max(0f, y1 + (y2 - y1) * t1);
        int safeSegMs = clampDurationMs(segMs);

        boolean willContinue = (index + 1) < segments;
        GestureDescription.StrokeDescription nextStroke;
        GestureDescription gesture;
        try {
            Path segPath = new Path();
            segPath.moveTo(sx, sy);
            segPath.lineTo(ex, ey);

            if (previousStroke == null) {
                nextStroke = new GestureDescription.StrokeDescription(segPath, 0L, safeSegMs, willContinue);
            } else {
                nextStroke = previousStroke.continueStroke(segPath, 0L, safeSegMs, willContinue);
            }
            gesture = new GestureDescription.Builder()
                    .addStroke(nextStroke)
                    .build();
        } catch (IllegalArgumentException e) {
            setStatusError();
            return;
        }

        long callStart = SystemClock.elapsedRealtime();
        boolean accepted = dispatchGesture(gesture, new GestureResultCallback() {
            @Override
            public void onCompleted(GestureDescription gestureDescription) {
                synchronized (STATE_LOCK) {
                    dragSegmentsDone = index + 1;
                }
                if (willContinue) {
                    dispatchDragSegmentApi26(nextStroke, index + 1, x1, y1, x2, y2, segments, segMs, startMs);
                } else {
                    long elapsed = SystemClock.elapsedRealtime() - startMs;
                    synchronized (STATE_LOCK) {
                        totalMs = elapsed;
                        completedCount++;
                        status = "completed";
                    }
                }
            }

            @Override
            public void onCancelled(GestureDescription gestureDescription) {
                long elapsed = SystemClock.elapsedRealtime() - startMs;
                synchronized (STATE_LOCK) {
                    totalMs = elapsed;
                    cancelledCount++;
                    status = "cancelled_seg_" + index;
                }
            }
        }, mainHandler);
        long callMs = SystemClock.elapsedRealtime() - callStart;
        synchronized (STATE_LOCK) {
            if (index == 0) {
                dispatchCallMs = callMs;
            }
            if (!accepted) {
                rejectedCount++;
                status = "rejected_seg_" + index;
            }
        }
    }

    private void runGlobalAction(String name) {
        int actionId;
        switch (name) {
            case "back":
                actionId = GLOBAL_ACTION_BACK;
                break;
            case "home":
                actionId = GLOBAL_ACTION_HOME;
                break;
            case "notifications":
                actionId = GLOBAL_ACTION_NOTIFICATIONS;
                break;
            default:
                synchronized (STATE_LOCK) {
                    status = "unknown_global";
                    lastGlobalOk = "no";
                }
                return;
        }
        long t0 = SystemClock.elapsedRealtime();
        boolean ok = performGlobalAction(actionId);
        long elapsed = SystemClock.elapsedRealtime() - t0;
        synchronized (STATE_LOCK) {
            dispatchCallMs = elapsed;
            totalMs = elapsed;
            lastGlobalOk = ok ? "si" : "no";
            status = ok ? "completed" : "failed";
        }
    }

    private int clampCoord(int value) {
        return Math.max(0, value);
    }

    private int clampDurationMs(int durMs) {
        return Math.max(MIN_STROKE_DURATION_MS, Math.min(MAX_STROKE_DURATION_MS, durMs));
    }

    private Integer parseIntOrNull(String text) {
        try {
            return Integer.valueOf(Integer.parseInt(text));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @Override
    protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
        if (!isProbeEnabled()) {
            synchronized (STATE_LOCK) {
                resetMetricsLocked();
            }
            writer.println("SugarType-probe: activo=no");
            return;
        }
        if (pointerView != null && pointerView.isAttachedToWindow()) {
            int[] loc = new int[2];
            pointerView.getLocationOnScreen(loc);
            synchronized (STATE_LOCK) {
                visX = loc[0] + POINTER_HOTSPOT_OFFSET_PX;
                visY = loc[1] + POINTER_HOTSPOT_OFFSET_PX;
            }
        }
        synchronized (STATE_LOCK) {
            int deltaX = (reqX >= 0 && visX >= 0) ? (visX - reqX) : 0;
            int deltaY = (reqY >= 0 && visY >= 0) ? (visY - reqY) : 0;
            writer.println("SugarType-probe: activo=si"
                    + " connected=" + (connected ? "si" : "no")
                    + " api=" + Build.VERSION.SDK_INT
                    + " cmd_seq=" + lastCmdSeq
                    + " last_cmd=" + lastCmd
                    + " status=" + status
                    + " dispatch_ms=" + dispatchCallMs
                    + " total_ms=" + totalMs
                    + " completed=" + completedCount
                    + " cancelled=" + cancelledCount
                    + " rejected=" + rejectedCount
                    + " drag_seg=" + dragSegmentsDone + "/" + dragSegmentsTotal
                    + " pointer_shown=" + (pointerShown ? "si" : "no")
                    + " pointer_type=" + pointerType
                    + " req_xy=" + reqX + "," + reqY
                    + " vis_xy=" + visX + "," + visY
                    + " delta_xy=" + deltaX + "," + deltaY
                    + " pointer_touches=" + pointerTouches
                    + " global_ok=" + lastGlobalOk);
        }
    }

    /** Flechita minimalista cuya punta esta en (0, 0) de la vista. */
    private final class PointerOverlayView extends View {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path arrowPath = new Path();

        PointerOverlayView(Context context) {
            super(context);
            setClickable(false);
            setFocusable(false);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(Color.parseColor("#E53935"));
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(Color.WHITE);
            strokePaint.setStrokeWidth(3f);

            arrowPath.moveTo(2f, 2f);
            arrowPath.lineTo(2f, 44f);
            arrowPath.lineTo(14f, 32f);
            arrowPath.lineTo(24f, 50f);
            arrowPath.lineTo(31f, 46f);
            arrowPath.lineTo(21f, 28f);
            arrowPath.lineTo(38f, 28f);
            arrowPath.close();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawPath(arrowPath, fillPaint);
            canvas.drawPath(arrowPath, strokePaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            synchronized (STATE_LOCK) {
                pointerTouches++;
            }
            return false;
        }
    }
}
