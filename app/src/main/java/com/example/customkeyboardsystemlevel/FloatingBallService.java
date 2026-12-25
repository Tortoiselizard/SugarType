package com.example.customkeyboardsystemlevel;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;

import androidx.annotation.Nullable;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.LayerManager;
import com.example.customkeyboardsystemlevel.config.Orientation;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * Servicio independiente que mantiene la bola flotante lateral de SugarType encima de otras apps,
 * incluso cuando no hay un campo de texto activo.
 *
 * Dos estados:
 * - COMPRESSED: pastilla discreta en el borde izquierdo o derecho.
 * - ACTIVATED: botón circular traslúcido (60 dp) con ícono de teclado, auto-ocultado tras 4 s
 *   de inactividad o al tocar cualquier otra zona de la pantalla (FLAG_WATCH_OUTSIDE_TOUCH).
 */
public class FloatingBallService extends Service {

    public static final String ACTION_SYNC =
            "com.example.customkeyboardsystemlevel.FLOATING_BALL_SYNC";

    private static final String PREFS_NAME = "SugarTypeFloatingBallPrefs";
    private static final String KEY_EDGE = "ball_edge";
    private static final String KEY_Y_RATIO = "ball_y_ratio";

    /**
     * Gancho limpio para SUG-103 (desplegar teclado o trackpad al tocar la bola en estado activado).
     */
    public interface OnActivatedTapListener {
        void onActivatedBallTapped();
    }

    private static volatile OnActivatedTapListener activatedTapListener;

    public static void setOnActivatedTapListener(@Nullable OnActivatedTapListener listener) {
        activatedTapListener = listener;
    }

    public static boolean canDrawOverlays(Context context) {
        if (context == null) {
            return false;
        }
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context);
    }

    /**
     * Arranca o detiene el servicio según la preferencia guardada y el permiso de superposición.
     */
    public static void syncWithConfig(Context context) {
        if (context == null) {
            return;
        }
        Context appContext = context.getApplicationContext();
        KeyboardConfigRepository repo = new KeyboardConfigRepository(appContext);
        boolean enabled = repo.load().isFloatingBallEnabled();
        Intent intent = new Intent(appContext, FloatingBallService.class);
        if (enabled && canDrawOverlays(appContext)) {
            intent.setAction(ACTION_SYNC);
            try {
                appContext.startService(intent);
            } catch (IllegalStateException | SecurityException ignored) {
                // En segundo plano estricto, el próximo arranque de la app o del IME reintentará.
            }
        } else {
            appContext.stopService(intent);
        }
    }

    private WindowManager windowManager;
    private WindowManager.LayoutParams layoutParams;
    private FloatingBallView ballView;
    private boolean isViewAttached = false;

    private KeyboardConfigRepository configRepository;
    private SharedPreferences ballPrefs;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int touchSlopPx;

    private FloatingBallPolicy.State currentState = FloatingBallPolicy.State.COMPRESSED;
    private FloatingBallPolicy.Edge anchorEdge = FloatingBallPolicy.DEFAULT_EDGE;
    private float yRatio = FloatingBallPolicy.DEFAULT_Y_RATIO;

    private float downRawX;
    private float downRawY;
    private int startParamsX;
    private int startParamsY;
    private boolean isDragging = false;

    private final Runnable autoHideRunnable = () -> {
        if (!isViewAttached || isDragging) {
            return;
        }
        FloatingBallPolicy.State next =
                FloatingBallPolicy.nextStateOnInactivityTimeout(currentState);
        applyStateAndLayout(next, false);
    };

    private final BroadcastReceiver configUpdateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) {
                return;
            }
            String action = intent.getAction();
            if (MainActivity.ACTION_STYLE_UPDATE.equals(action)
                    || MainActivity.ACTION_CONFIG_IMPORTED.equals(action)) {
                reloadConfigAndRefresh();
            }
        }
    };

    @Override
    public void onCreate() {
        super.onCreate();
        configRepository = new KeyboardConfigRepository(this);
        ballPrefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        touchSlopPx = ViewConfiguration.get(this).getScaledTouchSlop();

        anchorEdge = FloatingBallPolicy.Edge.fromName(
                ballPrefs.getString(KEY_EDGE, FloatingBallPolicy.DEFAULT_EDGE.name()),
                FloatingBallPolicy.DEFAULT_EDGE
        );
        yRatio = FloatingBallPolicy.clampYRatio(
                ballPrefs.getFloat(KEY_Y_RATIO, FloatingBallPolicy.DEFAULT_Y_RATIO)
        );

        IntentFilter filter = new IntentFilter();
        filter.addAction(MainActivity.ACTION_STYLE_UPDATE);
        filter.addAction(MainActivity.ACTION_CONFIG_IMPORTED);
        LocalBroadcastManager.getInstance(this).registerReceiver(configUpdateReceiver, filter);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (!canDrawOverlays(this)) {
            stopSelf();
            return START_NOT_STICKY;
        }
        KeyboardConfig config = configRepository.load();
        if (!config.isFloatingBallEnabled()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        if (!isViewAttached) {
            attachFloatingBall(resolveActiveDefaultStyle(config));
        } else if (ballView != null) {
            ballView.applyStyle(resolveActiveDefaultStyle(config));
        }
        return START_STICKY;
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (!isViewAttached || ballView == null || layoutParams == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        ballView.applyStyle(resolveActiveDefaultStyle(config));
        repositionAnchored();
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        cancelAutoHide();
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(configUpdateReceiver);
        } catch (IllegalArgumentException ignored) {
            // Ya desregistrado
        }
        detachFloatingBall();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
        super.dump(fd, writer, args);
        if (!EstadoPrueba.linea(this).startsWith("SugarType-verificacion: activo=si")) {
            return;
        }
        int x = layoutParams != null ? layoutParams.x : -1;
        int y = layoutParams != null ? layoutParams.y : -1;
        int w = layoutParams != null ? layoutParams.width : 0;
        int h = layoutParams != null ? layoutParams.height : 0;
        int sx = x;
        int sy = y;
        if (isViewAttached && ballView != null) {
            int[] loc = new int[2];
            ballView.getLocationOnScreen(loc);
            sx = loc[0];
            sy = loc[1];
        }
        writer.println("SugarType-bola: adjunta=" + (isViewAttached ? "si" : "no")
                + " estado=" + currentState.name()
                + " borde=" + anchorEdge.name()
                + " x=" + x
                + " y=" + y
                + " sx=" + sx
                + " sy=" + sy
                + " w=" + w
                + " h=" + h);
    }

    private void reloadConfigAndRefresh() {
        if (configRepository == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        if (!config.isFloatingBallEnabled() || !canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        if (ballView != null) {
            ballView.applyStyle(resolveActiveDefaultStyle(config));
        }
    }

    private ButtonStyle resolveActiveDefaultStyle(KeyboardConfig config) {
        Orientation orientation = KeyboardConfigRepository.resolveOrientation(this);
        KeyboardLayoutConfig activeLayout =
                KeyboardConfigRepository.resolveActiveLayout(config, orientation);
        if (activeLayout != null && activeLayout.getDefaultStyle() != null) {
            return activeLayout.getDefaultStyle();
        }
        return ButtonStyle.defaultTranslucent();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void attachFloatingBall(ButtonStyle style) {
        if (windowManager == null || !canDrawOverlays(this)) {
            stopSelf();
            return;
        }
        detachFloatingBall();

        currentState = FloatingBallPolicy.State.COMPRESSED;
        ballView = new FloatingBallView(this);
        ballView.setBallState(currentState);
        ballView.setAnchorEdge(anchorEdge);
        ballView.applyStyle(style);

        int ballW = ballView.getDesiredWidthPx();
        int ballH = ballView.getDesiredHeightPx();
        int screenW = getScreenWidth();
        int screenH = getScreenHeight();

        int windowType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        layoutParams = new WindowManager.LayoutParams(
                ballW,
                ballH,
                windowType,
                FloatingBallPolicy.resolveWindowFlags(currentState),
                PixelFormat.TRANSLUCENT
        );
        layoutParams.gravity = Gravity.TOP | Gravity.START;
        layoutParams.x = FloatingBallPolicy.computeAnchoredX(
                anchorEdge,
                currentState,
                screenW,
                ballW,
                dpToPx(FloatingBallPolicy.ACTIVATED_EDGE_MARGIN_DP)
        );
        layoutParams.y = FloatingBallPolicy.computeYFromRatio(
                yRatio,
                screenH,
                ballH,
                dpToPx(FloatingBallPolicy.MIN_Y_MARGIN_DP),
                dpToPx(FloatingBallPolicy.BOTTOM_Y_MARGIN_DP)
        );

        ballView.setOnTouchListener((v, event) -> handleTouch(event));

        try {
            windowManager.addView(ballView, layoutParams);
            isViewAttached = true;
        } catch (WindowManager.BadTokenException | SecurityException | IllegalStateException e) {
            ballView = null;
            layoutParams = null;
            isViewAttached = false;
            stopSelf();
        }
    }

    private void detachFloatingBall() {
        if (isViewAttached && windowManager != null && ballView != null) {
            try {
                windowManager.removeView(ballView);
            } catch (IllegalArgumentException ignored) {
                // La vista ya había sido removida
            }
        }
        isViewAttached = false;
        ballView = null;
        layoutParams = null;
    }

    private boolean handleTouch(MotionEvent event) {
        if (!isViewAttached || ballView == null || layoutParams == null) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_OUTSIDE:
                if (currentState == FloatingBallPolicy.State.ACTIVATED && !isDragging) {
                    applyStateAndLayout(
                            FloatingBallPolicy.nextStateOnOutsideTouch(currentState),
                            false
                    );
                }
                return false;

            case MotionEvent.ACTION_DOWN:
                downRawX = event.getRawX();
                downRawY = event.getRawY();
                startParamsX = layoutParams.x;
                startParamsY = layoutParams.y;
                isDragging = false;
                cancelAutoHide();
                return true;

            case MotionEvent.ACTION_MOVE: {
                float dx = event.getRawX() - downRawX;
                float dy = event.getRawY() - downRawY;
                if (!isDragging && FloatingBallPolicy.isDragExceeded(dx, dy, touchSlopPx)) {
                    isDragging = true;
                    if (currentState != FloatingBallPolicy.State.ACTIVATED) {
                        promoteToActivatedForDrag();
                    }
                }
                if (isDragging) {
                    int screenW = getScreenWidth();
                    int screenH = getScreenHeight();
                    layoutParams.x = FloatingBallPolicy.clampX(
                            Math.round(startParamsX + dx),
                            screenW,
                            layoutParams.width
                    );
                    layoutParams.y = FloatingBallPolicy.clampY(
                            Math.round(startParamsY + dy),
                            screenH,
                            layoutParams.height,
                            dpToPx(FloatingBallPolicy.MIN_Y_MARGIN_DP),
                            dpToPx(FloatingBallPolicy.BOTTOM_Y_MARGIN_DP)
                    );
                    updateWindowLayout();
                }
                return true;
            }

            case MotionEvent.ACTION_UP:
                if (isDragging) {
                    finishDragAndAnchor();
                } else {
                    handleTap();
                }
                return true;

            case MotionEvent.ACTION_CANCEL:
                if (isDragging) {
                    finishDragAndAnchor();
                } else if (FloatingBallPolicy.shouldScheduleAutoHide(currentState)) {
                    scheduleAutoHide();
                }
                return true;

            default:
                return false;
        }
    }

    private void promoteToActivatedForDrag() {
        int oldCenterX = startParamsX + layoutParams.width / 2;
        int oldCenterY = startParamsY + layoutParams.height / 2;

        currentState = FloatingBallPolicy.State.ACTIVATED;
        ballView.setBallState(currentState);
        int newW = ballView.getDesiredWidthPx();
        int newH = ballView.getDesiredHeightPx();

        layoutParams.width = newW;
        layoutParams.height = newH;
        layoutParams.flags = FloatingBallPolicy.resolveWindowFlags(currentState);

        int screenW = getScreenWidth();
        int screenH = getScreenHeight();
        startParamsX = FloatingBallPolicy.clampX(oldCenterX - newW / 2, screenW, newW);
        startParamsY = FloatingBallPolicy.clampY(
                oldCenterY - newH / 2,
                screenH,
                newH,
                dpToPx(FloatingBallPolicy.MIN_Y_MARGIN_DP),
                dpToPx(FloatingBallPolicy.BOTTOM_Y_MARGIN_DP)
        );
        layoutParams.x = startParamsX;
        layoutParams.y = startParamsY;
        updateWindowLayout();
    }

    private void finishDragAndAnchor() {
        isDragging = false;
        int screenW = getScreenWidth();
        int screenH = getScreenHeight();
        int centerX = layoutParams.x + layoutParams.width / 2;

        anchorEdge = FloatingBallPolicy.resolveNearestEdge(centerX, screenW);
        yRatio = FloatingBallPolicy.computeYRatio(layoutParams.y, layoutParams.height, screenH);
        saveBallPosition();

        FloatingBallPolicy.State nextState = FloatingBallPolicy.nextStateOnDragEnd();
        applyStateAndLayout(nextState, true);
    }

    private void handleTap() {
        if (currentState == FloatingBallPolicy.State.COMPRESSED) {
            applyStateAndLayout(FloatingBallPolicy.nextStateOnTap(currentState), true);
        } else {
            applyStateAndLayout(FloatingBallPolicy.nextStateOnTap(currentState), false);
            onActivatedBallTapped();
        }
    }

    /**
     * Despliega SugarType al tocar la bola en estado activado (SUG-103):
     * delega al IME si está corriendo o arranca FloatingButtonService directamente como respaldo.
     */
    protected void onActivatedBallTapped() {
        OnActivatedTapListener listener = activatedTapListener;
        if (listener != null) {
            listener.onActivatedBallTapped();
            return;
        }
        launchSugarTypeFromBall();
    }

    private void launchSugarTypeFromBall() {
        if (!canDrawOverlays(this)) {
            return;
        }
        if (!FloatingBallLaunchPolicy.canLaunchFromFloatingBall(FloatingButtonService.isEditingActive())) {
            return;
        }
        if (CustomKeyboardApp.openFromFloatingBall()) {
            return;
        }
        if (configRepository == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        Orientation orientation = KeyboardConfigRepository.resolveOrientation(this);
        KeyboardLayoutConfig activeLayout =
                KeyboardConfigRepository.resolveActiveLayout(config, orientation);
        if (activeLayout == null) {
            return;
        }
        String targetLayerId = FloatingBallLaunchPolicy.resolveTargetLayerId(
                activeLayout,
                CustomKeyboardApp.hasActiveInput()
        );
        LayerConfig targetLayer = LayerManager.resolveLayer(activeLayout, targetLayerId);
        List<ButtonConfig> sourceButtons = (targetLayer != null && !targetLayer.isTrackpad())
                ? targetLayer.getButtons()
                : activeLayout.getButtons();
        ArrayList<Integer> dataList = new ArrayList<>();
        for (ButtonConfig button : sourceButtons) {
            if (button == null) {
                continue;
            }
            try {
                dataList.add(Integer.parseInt(button.getId().trim()));
            } catch (NumberFormatException ignored) {
                // Ignorar IDs no numéricos si los hubiera
            }
        }
        Intent intent = new Intent(this, FloatingButtonService.class);
        intent.setAction(FloatingButtonService.ACTION_SHOW);
        intent.putIntegerArrayListExtra(MainActivity.DATA_LIST_KEY, dataList);
        intent.putExtra(MainActivity.INITIAL_STATE_KEY, MainActivity.STATE_WORKING_VALUE);
        intent.putExtra(MainActivity.EXTRA_ORIENTATION, orientation.name());
        intent.putExtra(MainActivity.EXTRA_LAYOUT_ID, activeLayout.getId());
        if (targetLayerId != null && !targetLayerId.isEmpty()) {
            intent.putExtra(FloatingButtonService.EXTRA_ACTIVE_LAYER_ID, targetLayerId);
        }
        try {
            startService(intent);
        } catch (IllegalStateException | SecurityException ignored) {
            // Si el sistema restringe el arranque en segundo plano, no crashear.
        }
    }

    private void applyStateAndLayout(FloatingBallPolicy.State newState, boolean scheduleTimer) {
        currentState = newState != null ? newState : FloatingBallPolicy.State.COMPRESSED;
        cancelAutoHide();
        if (ballView == null || layoutParams == null) {
            return;
        }
        ballView.setAnchorEdge(anchorEdge);
        ballView.setBallState(currentState);

        layoutParams.width = ballView.getDesiredWidthPx();
        layoutParams.height = ballView.getDesiredHeightPx();
        layoutParams.flags = FloatingBallPolicy.resolveWindowFlags(currentState);
        repositionAnchored();

        if (scheduleTimer && FloatingBallPolicy.shouldScheduleAutoHide(currentState)) {
            scheduleAutoHide();
        }
    }

    private void repositionAnchored() {
        if (layoutParams == null) {
            return;
        }
        int screenW = getScreenWidth();
        int screenH = getScreenHeight();
        layoutParams.x = FloatingBallPolicy.computeAnchoredX(
                anchorEdge,
                currentState,
                screenW,
                layoutParams.width,
                dpToPx(FloatingBallPolicy.ACTIVATED_EDGE_MARGIN_DP)
        );
        layoutParams.y = FloatingBallPolicy.computeYFromRatio(
                yRatio,
                screenH,
                layoutParams.height,
                dpToPx(FloatingBallPolicy.MIN_Y_MARGIN_DP),
                dpToPx(FloatingBallPolicy.BOTTOM_Y_MARGIN_DP)
        );
        updateWindowLayout();
    }

    private void updateWindowLayout() {
        if (!isViewAttached || windowManager == null || ballView == null || layoutParams == null) {
            return;
        }
        try {
            windowManager.updateViewLayout(ballView, layoutParams);
        } catch (IllegalArgumentException ignored) {
            // Vista no adjunta en este instante
        }
    }

    private void scheduleAutoHide() {
        cancelAutoHide();
        mainHandler.postDelayed(autoHideRunnable, FloatingBallPolicy.AUTO_HIDE_DELAY_MS);
    }

    private void cancelAutoHide() {
        mainHandler.removeCallbacks(autoHideRunnable);
    }

    private void saveBallPosition() {
        if (ballPrefs == null) {
            return;
        }
        ballPrefs.edit()
                .putString(KEY_EDGE, anchorEdge.name())
                .putFloat(KEY_Y_RATIO, yRatio)
                .apply();
    }

    private int getScreenWidth() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return dm != null ? dm.widthPixels : 0;
    }

    private int getScreenHeight() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        return dm != null ? dm.heightPixels : 0;
    }

    private int dpToPx(int dp) {
        return Math.max(1, Math.round(dp * getResources().getDisplayMetrics().density));
    }
}
