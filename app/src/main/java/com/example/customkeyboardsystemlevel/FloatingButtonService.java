package com.example.customkeyboardsystemlevel;

import android.annotation.SuppressLint;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayoutManager;
import com.example.customkeyboardsystemlevel.config.ModifierKey;
import com.example.customkeyboardsystemlevel.config.Orientation;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class FloatingButtonService extends Service {

    public static final String ACTION_SHOW = "com.example.customkeyboardsystemlevel.ACTION_SHOW";
    public static final String ACTION_HIDE = "com.example.customkeyboardsystemlevel.ACTION_HIDE";
    public static final String EXTRA_ACTIVE_LAYER_ID = "extraActiveLayerId";

    private static final class FloatingButtonEntry {
        final StatefulButtonView view;
        final WindowManager.LayoutParams params;
        final Orientation orientation;
        final String layoutId;

        FloatingButtonEntry(
                StatefulButtonView view,
                WindowManager.LayoutParams params,
                Orientation orientation,
                String layoutId
        ) {
            this.view = view;
            this.params = params;
            this.orientation = orientation;
            this.layoutId = layoutId;
        }
    }

    private static WeakReference<FloatingButtonService> activeInstanceRef;
    private static volatile String latestSuggestion = "";

    private WindowManager windowManager;

    // Lista para rastrear cada vista flotante junto con sus parámetros de ventana.
    private final ArrayList<FloatingButtonEntry> floatingButtons = new ArrayList<>();
    private final EnumMap<ModifierKey, ModifierStateManager.ModifierState> currentModifierStates =
            new EnumMap<>(ModifierKey.class);
    private ArrayList<Integer> currentItems = null;
    private boolean buttonsVisible = false;
    private int viewCreationCount = 0;
    
    private DataUpdateReceiver dataUpdateReceiver;
    // NUEVO: Receiver para la actualización del texto
    private TextUpdateReceiver textUpdateReceiver;
    private StyleUpdateReceiver styleUpdateReceiver;
    private LayoutUpdateReceiver layoutUpdateReceiver;
    private ConfigReloadReceiver configReloadReceiver;
    
    // Para almacenar el estado actual (WORKING o EDITING)
    private StatefulButtonView.State currentButtonState = StatefulButtonView.State.WORKING;
    private Orientation currentDeviceOrientation = Orientation.PORTRAIT;
    private Orientation editingOrientation = null;
    private String editingLayoutId = null;
    private Orientation workingOrientation = null;
    private String workingLayoutId = null;
    private Orientation mountedOrientation = null;
    private String mountedLayoutId = null;
    private String mountedLayerId = null;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private int mountGeneration = 0;
    private int visibilityTransitionGeneration = 0;
    private Runnable pendingMountRunnable = null;
    private Orientation pendingMountOrientation = null;
    private String pendingMountLayoutId = null;
    private ArrayList<Integer> pendingMountItems = null;
    private String activeLayerId = null;
    private KeyboardConfigRepository configRepository;
    private boolean floatingButtonAnimationEnabled = KeyboardConfig.DEFAULT_FLOATING_BUTTON_ANIMATION_ENABLED;
    private boolean hapticFeedbackEnabled = ButtonHapticPolicy.DEFAULT_HAPTIC_FEEDBACK_ENABLED;
    private int keyRepeatSession = 0;
    private Runnable keyRepeatRunnable = null;
    private boolean keyRepeatStarted = false;
    private StatefulButtonView.Direction activeRepeatDirection = StatefulButtonView.Direction.NONE;
    private int modifierHoldSession = 0;
    private Runnable modifierHoldRunnable = null;
    private StatefulButtonView modifierHoldTarget = null;
    private boolean modifierLockedOnHold = false;
    private int swipeModifierHoldSession = 0;
    private Runnable swipeModifierHoldRunnable = null;
    private StatefulButtonView.Direction activeSwipeModifierDirection = StatefulButtonView.Direction.NONE;
    private boolean swipeModifierLocked = false;

    // Barra flotante de tamaño (solo visible en modo EDITING al seleccionar una tecla)
    private static final int SIZE_STEP_DP = 4;
    private View editSizeBarView = null;
    private WindowManager.LayoutParams editSizeBarParams = null;
    private TextView selectedButtonLabel = null;
    private TextView sizeBadgeView = null;
    private SeekBar sizeSeekBar = null;
    private String selectedButtonId = null;
    private int editSizeBarGeneration = -1;
    private Orientation editSizeBarOrientation = null;
    private String editSizeBarLayoutId = null;
    private boolean updatingSizeControls = false;

    // Sonda temporal Camino B (SUG-87): ventana transparente sobre la zona de botones, solo bajo interruptor de pruebas.
    private View traceOverlayBView = null;
    private WindowManager.LayoutParams traceOverlayBParams = null;

    // Posición inicial por defecto si no se encuentra ninguna guardada.
    private static final int DEFAULT_INITIAL_X = 0;
    private static final int DEFAULT_INITIAL_Y_OFFSET = 100;
    
    // Constantes para la detección de gestos (en dp, independientes de la densidad de pantalla)
    private static final float SWIPE_MIN_DISTANCE_DP = 36f; // Mínima distancia para considerarlo un deslizamiento
    private static final float DRAG_MAX_DISTANCE_DP = 36f; // Máxima distancia permitida para un click o arrastre en modo WORKING (evita mover el botón accidentalmente)

    // Umbrales de gestos calculados en píxeles reales para la pantalla actual
    private float swipeMinDistancePx;
    private float dragMaxDistancePx;
    private int touchSlopPx;
    private long holdTimeoutMs;

    public FloatingButtonService() {
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeInstanceRef = new WeakReference<>(this);
        
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        configRepository = new KeyboardConfigRepository(this);
        syncAnimationPreference(configRepository.load());
        currentDeviceOrientation = OrientationLayoutResolver.resolveOrientation(getResources().getConfiguration());
        updateGestureThresholds();

        dataUpdateReceiver = new DataUpdateReceiver();
        LocalBroadcastManager.getInstance(this).registerReceiver(
                dataUpdateReceiver, new IntentFilter(MainActivity.ACTION_DATA_UPDATE));
        
        // *** NUEVA MODIFICACIÓN: Registrar el TextUpdateReceiver ***
        textUpdateReceiver = new TextUpdateReceiver();
        LocalBroadcastManager.getInstance(this).registerReceiver(
            textUpdateReceiver, new IntentFilter(MyAdapter.ACTION_TEXT_UPDATE));
        // ***********************************************************

        styleUpdateReceiver = new StyleUpdateReceiver();
        LocalBroadcastManager.getInstance(this).registerReceiver(
                styleUpdateReceiver, new IntentFilter(MainActivity.ACTION_STYLE_UPDATE));

        layoutUpdateReceiver = new LayoutUpdateReceiver();
        LocalBroadcastManager.getInstance(this).registerReceiver(
                layoutUpdateReceiver, new IntentFilter(MainActivity.ACTION_LAYOUT_UPDATE));

        configReloadReceiver = new ConfigReloadReceiver();
        LocalBroadcastManager.getInstance(this).registerReceiver(
                configReloadReceiver, new IntentFilter(MainActivity.ACTION_CONFIG_IMPORTED));
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        cancelKeyRepeat();
        cancelModifierHold();
        modifierLockedOnHold = false;
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        updateGestureThresholds();

        Orientation previousOrientation = currentDeviceOrientation;
        Orientation newOrientation = OrientationLayoutResolver.resolveOrientation(newConfig);
        currentDeviceOrientation = newOrientation;

        OrientationLayoutResolver.Action action = OrientationLayoutResolver.resolveChange(
                previousOrientation,
                newOrientation,
                buttonsVisible,
                currentButtonState
        );
        if (action == OrientationLayoutResolver.Action.NO_OP) {
            return;
        }
        if (action == OrientationLayoutResolver.Action.DISCARD_HIDDEN_CACHE) {
            removeAllFloatingViews();
            return;
        }
        if (action == OrientationLayoutResolver.Action.PRESERVE_EDITING_LAYOUT) {
            mountGeneration++;
            hideEditSizeBar();
            return;
        }
        if (action == OrientationLayoutResolver.Action.RELOAD_WORKING_LAYOUT) {
            reloadWorkingLayoutForOrientation(newOrientation);
        }
    }

    private void reloadWorkingLayoutForOrientation(Orientation orientation) {
        workingOrientation = orientation;
        workingLayoutId = null;
        currentModifierStates.clear();
        if (configRepository == null) {
            removeAllFloatingViews();
            buttonsVisible = false;
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(config, orientation);
        if (activeLayout == null) {
            activeLayerId = null;
            removeAllFloatingViews();
            buttonsVisible = false;
            return;
        }
        workingLayoutId = activeLayout.getId();
        activeLayerId = activeLayout.getBaseLayerId();
        ArrayList<Integer> newItems = new ArrayList<>();
        for (ButtonConfig button : activeLayout.getButtons()) {
            try {
                newItems.add(Integer.parseInt(button.getId().trim()));
            } catch (NumberFormatException e) {
                // Ignorar valores no numéricos si los hubiera
            }
        }
        showButtons(newItems, true);
    }

    private void updateGestureThresholds() {
        float density = getResources().getDisplayMetrics().density;
        swipeMinDistancePx = SWIPE_MIN_DISTANCE_DP * density;
        dragMaxDistancePx = DRAG_MAX_DISTANCE_DP * density;
        touchSlopPx = ViewConfiguration.get(this).getScaledTouchSlop();
        holdTimeoutMs = ViewConfiguration.getLongPressTimeout();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_HIDE.equals(action)) {
                hideButtons();
                return START_NOT_STICKY;
            }

            // Leer el estado del Intent y actualizar la variable de clase
            if (intent.hasExtra(MainActivity.INITIAL_STATE_KEY)) {
                int stateIndex = intent.getIntExtra(MainActivity.INITIAL_STATE_KEY, MainActivity.STATE_WORKING_VALUE);
                StatefulButtonView.State[] states = StatefulButtonView.State.values();
                if (stateIndex >= 0 && stateIndex < states.length) {
                    this.currentButtonState = states[stateIndex];
                }
            }

            if (intent.hasExtra(EXTRA_ACTIVE_LAYER_ID)) {
                this.activeLayerId = intent.getStringExtra(EXTRA_ACTIVE_LAYER_ID);
            }

            if (this.currentButtonState == StatefulButtonView.State.EDITING) {
                if (intent.hasExtra(MainActivity.EXTRA_ORIENTATION)) {
                    String rawOrientation = intent.getStringExtra(MainActivity.EXTRA_ORIENTATION);
                    this.editingOrientation = rawOrientation != null ? Orientation.fromName(rawOrientation, null) : null;
                }
                if (intent.hasExtra(MainActivity.EXTRA_LAYOUT_ID)) {
                    this.editingLayoutId = intent.getStringExtra(MainActivity.EXTRA_LAYOUT_ID);
                }
                this.workingOrientation = null;
                this.workingLayoutId = null;
            } else {
                this.editingOrientation = null;
                this.editingLayoutId = null;
                Orientation deviceOrientation = OrientationLayoutResolver.resolveOrientation(getResources().getConfiguration());
                Orientation requestedOrientation = null;
                if (intent.hasExtra(MainActivity.EXTRA_ORIENTATION)) {
                    String rawOrientation = intent.getStringExtra(MainActivity.EXTRA_ORIENTATION);
                    if (rawOrientation != null) {
                        requestedOrientation = Orientation.fromName(rawOrientation, null);
                    }
                }
                boolean staleRequest = OrientationLayoutResolver.isStaleWorkingShowRequest(
                        deviceOrientation,
                        requestedOrientation
                );
                Orientation resolvedOrientation = OrientationLayoutResolver.resolveWorkingShowOrientation(
                        deviceOrientation,
                        requestedOrientation
                );
                this.currentDeviceOrientation = resolvedOrientation;
                this.workingOrientation = resolvedOrientation;
                if (staleRequest) {
                    this.workingLayoutId = null;
                    reloadWorkingLayoutForOrientation(resolvedOrientation);
                    return START_NOT_STICKY;
                }
                this.workingLayoutId = intent.hasExtra(MainActivity.EXTRA_LAYOUT_ID)
                        ? intent.getStringExtra(MainActivity.EXTRA_LAYOUT_ID)
                        : null;
            }

            if (intent.hasExtra(MainActivity.DATA_LIST_KEY)) {
                ArrayList<Integer> dataList = intent.getIntegerArrayListExtra(MainActivity.DATA_LIST_KEY);
                if (dataList != null) {
                    showButtons(dataList);
                }
            }
        }
        return START_NOT_STICKY;
    }

    private int flagsForState(StatefulButtonView.State state, boolean visible) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (!visible) {
            return flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        if (state == StatefulButtonView.State.WORKING) {
            flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        }
        return flags;
    }

    private void syncAnimationPreference(KeyboardConfig config) {
        this.floatingButtonAnimationEnabled = config != null
                ? config.isFloatingButtonAnimationEnabled()
                : KeyboardConfig.DEFAULT_FLOATING_BUTTON_ANIMATION_ENABLED;
    }

    protected boolean isButtonAnimationEnabled() {
        return floatingButtonAnimationEnabled;
    }

    private float resolveSystemAnimatorDurationScale() {
        try {
            return Settings.Global.getFloat(
                    getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1.0f
            );
        } catch (Exception e) {
            return 1.0f;
        }
    }

    private ButtonStyle resolveButtonStyle(KeyboardLayoutConfig activeLayout, String buttonId) {
        if (activeLayout == null) {
            return ButtonStyle.defaultTranslucent();
        }
        return activeLayout.resolveStyle(activeLayout.findButtonById(buttonId));
    }

    private int resolveButtonSizeDp(KeyboardLayoutConfig activeLayout, String buttonId) {
        if (activeLayout == null) {
            return ButtonConfig.DEFAULT_SIZE_DP;
        }
        ButtonConfig buttonConfig = activeLayout.findButtonById(buttonId);
        if (buttonConfig == null) {
            return ButtonConfig.DEFAULT_SIZE_DP;
        }
        return ButtonConfig.clampSizeDp(buttonConfig.getSizeDp());
    }

    /**
     * Actualiza al instante la capa activa en los botones flotantes ya montados
     * sin destruir ni recrear ventanas de WindowManager (SUG-50 / SUG-22).
     */
    static void updateActiveLayer(String layerId) {
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        if (service == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.applyActiveLayer(layerId);
        } else {
            new Handler(Looper.getMainLooper()).post(() -> service.applyActiveLayer(layerId));
        }
    }

    static boolean isEditingActive() {
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        return service != null
                && service.buttonsVisible
                && service.currentButtonState == StatefulButtonView.State.EDITING;
    }

    /**
     * Detiene el modo edición y limpia sus vistas (incluida la barra de tamaño)
     * solo si el servicio está en estado EDITING. Nunca afecta el modo WORKING.
     */
    static boolean stopEditingIfActive() {
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        if (service == null) {
            return false;
        }
        boolean isEditing = service.currentButtonState == StatefulButtonView.State.EDITING;
        if (!EditModeLifecyclePolicy.shouldStopServiceForEditingExit(isEditing)) {
            return false;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.exitEditingModeAndStop();
        } else {
            new Handler(Looper.getMainLooper()).post(service::exitEditingModeAndStop);
        }
        return true;
    }

    private void exitEditingModeAndStop() {
        boolean isEditing = currentButtonState == StatefulButtonView.State.EDITING;
        if (!EditModeLifecyclePolicy.shouldStopServiceForEditingExit(isEditing)) {
            return;
        }
        removeAllFloatingViews();
        buttonsVisible = false;
        editingOrientation = null;
        editingLayoutId = null;
        activeLayerId = null;
        EstadoPrueba.limpiar();
        stopSelf();
    }

    private Orientation resolveTargetOrientation() {
        if (currentButtonState == StatefulButtonView.State.EDITING && editingOrientation != null) {
            return editingOrientation;
        }
        if (currentButtonState == StatefulButtonView.State.WORKING && workingOrientation != null) {
            return workingOrientation;
        }
        return currentDeviceOrientation != null
                ? currentDeviceOrientation
                : OrientationLayoutResolver.resolveOrientation(getResources().getConfiguration());
    }

    private KeyboardLayoutConfig resolveCurrentLayout(KeyboardConfig config) {
        if (config == null) {
            return null;
        }
        Orientation targetOrientation = resolveTargetOrientation();
        if (currentButtonState == StatefulButtonView.State.EDITING
                && (editingOrientation != null || editingLayoutId != null)) {
            return LayoutManager.resolveLayout(config, targetOrientation, editingLayoutId);
        }
        if (workingLayoutId != null) {
            return LayoutManager.resolveLayout(config, targetOrientation, workingLayoutId);
        }
        return KeyboardConfigRepository.resolveActiveLayout(config, targetOrientation);
    }

    private void applyActiveLayer(String layerId) {
        cancelKeyRepeat();
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        this.activeLayerId = layerId;
        this.mountedLayerId = layerId;
        if (floatingButtons.isEmpty() || configRepository == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
        for (FloatingButtonEntry entry : floatingButtons) {
            entry.view.refreshForLayer(activeLayout, activeLayerId);
            applyModifierStateToView(entry.view);
            applySuggestionToView(entry.view);
        }
    }

    /**
     * Actualiza al instante el indicador visual de los botones modificadores
     * sin crear broadcasts por cada toque (usa WeakReference igual que CustomKeyboardApp).
     */
    static void updateModifierStates(Map<ModifierKey, ModifierStateManager.ModifierState> states) {
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        if (service == null) {
            return;
        }
        EnumMap<ModifierKey, ModifierStateManager.ModifierState> copy = new EnumMap<>(ModifierKey.class);
        if (states != null) {
            copy.putAll(states);
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.applyModifierStates(copy);
        } else {
            new Handler(Looper.getMainLooper()).post(() -> service.applyModifierStates(copy));
        }
    }

    private void applyModifierStates(Map<ModifierKey, ModifierStateManager.ModifierState> states) {
        currentModifierStates.clear();
        if (states != null) {
            currentModifierStates.putAll(states);
        }
        for (FloatingButtonEntry entry : floatingButtons) {
            applyModifierStateToView(entry.view);
        }
    }

    private void applyModifierStateToView(StatefulButtonView view) {
        if (view == null) {
            return;
        }
        ModifierKey primary = view.getAssignedModifier();
        Set<ModifierKey> secondary = view.getSecondaryModifiers();
        StatefulButtonView.ModifierVisualState overallState =
                ModifierVisualPolicy.resolveOverallVisualState(primary, secondary, currentModifierStates);
        StatefulButtonView.ModifierVisualState primaryState =
                ModifierVisualPolicy.resolvePrimaryVisualState(primary, currentModifierStates);
        view.setModifierVisualStates(overallState, primaryState);
    }

    /**
     * Actualiza al instante la palabra sugerida en memoria dentro del proceso y en todos los
     * botones con acción «Sugerencia» sin usar extras de Intent ni reconstruir vistas.
     */
    static void updateSuggestion(String suggestion) {
        final String safeSuggestion = suggestion != null ? suggestion : "";
        latestSuggestion = safeSuggestion;
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        if (service == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.applySuggestion(safeSuggestion);
        } else {
            service.mainHandler.post(() -> service.applySuggestion(latestSuggestion));
        }
    }

    private void applySuggestion(String suggestion) {
        String safe = suggestion != null ? suggestion : "";
        for (FloatingButtonEntry entry : floatingButtons) {
            applySuggestionToView(entry.view, safe);
        }
    }

    private void applySuggestionToView(StatefulButtonView view) {
        applySuggestionToView(view, latestSuggestion);
    }

    private void applySuggestionToView(StatefulButtonView view, String suggestion) {
        if (view == null) {
            return;
        }
        view.setSuggestionText(suggestion != null ? suggestion : "");
    }

    private void showButtons(ArrayList<Integer> items) {
        showButtons(items, false);
    }

    private void showButtons(ArrayList<Integer> items, boolean immediateReload) {
        if (currentButtonState != StatefulButtonView.State.EDITING) {
            hideEditSizeBar();
        }
        boolean wasVisible = buttonsVisible;
        KeyboardConfig config = configRepository.load();
        syncAnimationPreference(config);
        boolean animateEnter = ButtonAnimationPolicy.shouldAnimateEnter(
                currentButtonState,
                isButtonAnimationEnabled(),
                resolveSystemAnimatorDurationScale(),
                wasVisible,
                immediateReload
        );
        Orientation targetOrientation = resolveTargetOrientation();
        KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
        Orientation resolvedTargetOrientation = activeLayout != null ? activeLayout.getOrientation() : targetOrientation;
        String targetLayoutId = activeLayout != null ? activeLayout.getId() : null;
        boolean hasTargetItems = items != null && !items.isEmpty();
        OrientationLayoutResolver.ShowAction showAction = OrientationLayoutResolver.resolveShowAction(
                resolvedTargetOrientation,
                targetLayoutId,
                hasTargetItems,
                !floatingButtons.isEmpty(),
                mountedOrientation,
                mountedLayoutId,
                items != null && items.equals(currentItems),
                pendingMountRunnable != null,
                pendingMountOrientation,
                pendingMountLayoutId,
                items != null && items.equals(pendingMountItems)
        );
        if (showAction == OrientationLayoutResolver.ShowAction.KEEP_PENDING_MOUNT) {
            buttonsVisible = true;
            return;
        }
        if (showAction == OrientationLayoutResolver.ShowAction.REUSE_MOUNTED_VIEWS) {
            visibilityTransitionGeneration++;
            final int enterGeneration = visibilityTransitionGeneration;
            mountedLayerId = activeLayerId;
            for (FloatingButtonEntry entry : floatingButtons) {
                String buttonId = entry.view.getButtonValue();
                entry.view.setState(currentButtonState);
                entry.view.applyStyle(resolveButtonStyle(activeLayout, buttonId));
                entry.view.setSizeDp(resolveButtonSizeDp(activeLayout, buttonId));
                entry.view.refreshForLayer(activeLayout, activeLayerId);
                applyModifierStateToView(entry.view);
                applySuggestionToView(entry.view);
                entry.params.flags = flagsForState(currentButtonState, true);
                if (animateEnter) {
                    entry.view.prepareForEnterAnimation();
                } else {
                    entry.view.resetAnimationState();
                }
                entry.view.setVisibility(View.VISIBLE);
                if (entry.view.getParent() != null) {
                    windowManager.updateViewLayout(entry.view, entry.params);
                }
                if (animateEnter) {
                    entry.view.scheduleEnterAnimation(() -> ButtonAnimationPolicy.shouldStartEnter(
                            enterGeneration,
                            visibilityTransitionGeneration,
                            buttonsVisible
                    ));
                }
            }
            buttonsVisible = true;
            syncTraceOverlayB();
            return;
        }
        updateButtons(items, animateEnter);
    }

    private void hideButtons() {
        boolean wasVisible = buttonsVisible;
        buttonsVisible = false;
        visibilityTransitionGeneration++;
        final int exitGeneration = visibilityTransitionGeneration;
        removeTraceOverlayB();
        cancelKeyRepeat();
        cancelModifierHold();
        modifierLockedOnHold = false;
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        cancelPendingMount();
        hideEditSizeBar();
        currentModifierStates.clear();
        activeLayerId = null;
        EstadoPrueba.limpiar();
        if (floatingButtons.isEmpty()) {
            stopSelf();
            return;
        }
        boolean animateExit = ButtonAnimationPolicy.shouldAnimateExit(
                currentButtonState,
                isButtonAnimationEnabled(),
                resolveSystemAnimatorDurationScale(),
                wasVisible
        );
        for (FloatingButtonEntry entry : floatingButtons) {
            entry.view.setModifierPressed(false);
            entry.view.setModifierVisualState(StatefulButtonView.ModifierVisualState.OFF);
            entry.params.flags = flagsForState(currentButtonState, false);
            if (entry.view.getParent() != null) {
                windowManager.updateViewLayout(entry.view, entry.params);
            }
            if (animateExit) {
                final StatefulButtonView buttonView = entry.view;
                buttonView.animateExit(() -> {
                    if (!ButtonAnimationPolicy.shouldFinalizeExit(
                            exitGeneration,
                            visibilityTransitionGeneration,
                            buttonsVisible)) {
                        return;
                    }
                    buttonView.setVisibility(View.GONE);
                    buttonView.resetAnimationState();
                });
            } else {
                entry.view.resetAnimationState();
                entry.view.setVisibility(View.GONE);
            }
        }
    }

    private void cancelPendingMount() {
        if (pendingMountRunnable != null) {
            mainHandler.removeCallbacks(pendingMountRunnable);
            pendingMountRunnable = null;
        }
        pendingMountOrientation = null;
        pendingMountLayoutId = null;
        pendingMountItems = null;
    }

    private void removeViewSafelyImmediate(View view) {
        if (view == null || windowManager == null) {
            return;
        }
        view.setVisibility(View.GONE);
        if (view.getParent() != null || view.isAttachedToWindow()) {
            try {
                windowManager.removeViewImmediate(view);
            } catch (IllegalArgumentException e) {
                // La vista ya fue desadjuntada por el sistema en paralelo.
            }
        }
    }

    private void removeAllFloatingViews() {
        mountGeneration++;
        visibilityTransitionGeneration++;
        cancelKeyRepeat();
        cancelModifierHold();
        modifierLockedOnHold = false;
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        cancelPendingMount();
        hideEditSizeBar();
        removeTraceOverlayB();
        for (FloatingButtonEntry entry : floatingButtons) {
            if (entry.view != null) {
                entry.view.setModifierPressed(false);
                entry.view.resetAnimationState();
            }
            removeViewSafelyImmediate(entry.view);
        }
        floatingButtons.clear();
        currentItems = null;
        mountedOrientation = null;
        mountedLayoutId = null;
        mountedLayerId = null;
    }

    /**
     * MODIFICADO: Ahora crea instancias de StatefulButtonView, carga su posición
     * guardada, *carga el texto asociado* y añade cada una como una ventana flotante
     * separada al WindowManager.
     */
    private void updateButtons(ArrayList<Integer> items) {
        updateButtons(items, false);
    }

    private void updateButtons(ArrayList<Integer> items, boolean animateEnter) {
        boolean hadVisibleViews = buttonsVisible && !floatingButtons.isEmpty();

        // PASO 1: Remover todas las vistas flotantes actuales de inmediato.
        removeAllFloatingViews();

        if (items == null || items.isEmpty()) {
            buttonsVisible = false;
            return;
        }

        final ArrayList<Integer> itemsToMount = new ArrayList<>(items);
        final boolean shouldAnimateEnter = animateEnter;
        if (OrientationLayoutResolver.shouldDeferMountAfterRemoval(hadVisibleViews)) {
            KeyboardConfig config = configRepository.load();
            Orientation targetOrientation = resolveTargetOrientation();
            KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
            final int expectedGeneration = mountGeneration;
            buttonsVisible = true;
            pendingMountOrientation = activeLayout != null ? activeLayout.getOrientation() : targetOrientation;
            pendingMountLayoutId = activeLayout != null ? activeLayout.getId() : null;
            pendingMountItems = itemsToMount;
            pendingMountRunnable = () -> {
                pendingMountRunnable = null;
                pendingMountOrientation = null;
                pendingMountLayoutId = null;
                pendingMountItems = null;
                if (expectedGeneration != mountGeneration || !buttonsVisible) {
                    return;
                }
                mountButtonsNow(itemsToMount, shouldAnimateEnter);
            };
            mainHandler.post(pendingMountRunnable);
            return;
        }

        mountButtonsNow(itemsToMount, shouldAnimateEnter);
    }

    private void mountButtonsNow(ArrayList<Integer> items, boolean animateEnter) {
        KeyboardConfig config = configRepository.load();
        syncAnimationPreference(config);
        Orientation targetOrientation = resolveTargetOrientation();
        KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
        mountedOrientation = activeLayout != null ? activeLayout.getOrientation() : targetOrientation;
        mountedLayoutId = activeLayout != null ? activeLayout.getId() : null;
        mountedLayerId = activeLayerId;
        final Orientation viewOrientation = mountedOrientation;
        final String viewLayoutId = mountedLayoutId;

        StatefulButtonView.State initialState = this.currentButtonState;
        final int enterGeneration = visibilityTransitionGeneration;
        int verticalOffset = 0; // Para espaciar los botones verticalmente
        final int OFFSET_INCREMENT = 150; // Espaciado vertical entre botones

        int layout_parms;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            layout_parms = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            layout_parms = WindowManager.LayoutParams.TYPE_PHONE;
        }

        for (Integer itemNumber : items) {
            String buttonId = String.valueOf(itemNumber);
            // PASO 2: Crear la CustomView (será la ventana flotante).
            final StatefulButtonView statefulButton = new StatefulButtonView(
                this,
                buttonId,
                initialState
            );
            statefulButton.applyStyle(resolveButtonStyle(activeLayout, buttonId));
            statefulButton.setSizeDp(resolveButtonSizeDp(activeLayout, buttonId));

            // ************ NUEVA MODIFICACIÓN CLAVE (CARGA DE TEXTO) ************
            // Cargar y establecer la etiqueta del botón para la capa activa
            statefulButton.refreshForLayer(activeLayout, activeLayerId);
            applyModifierStateToView(statefulButton);
            applySuggestionToView(statefulButton);
            // ************ FIN NUEVA MODIFICACIÓN CLAVE (CARGA DE TEXTO) ************

            // Esto asegura que el FrameLayout (padre) reciba los eventos táctiles
            // y no solo el Button (hijo).
            statefulButton.findViewById(R.id.stateful_button).setClickable(false);

            // PASO 3: Crear un WindowManager.LayoutParams para esta VISTA INDIVIDUAL.
            final WindowManager.LayoutParams individualParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layout_parms,
                flagsForState(initialState, true),
                PixelFormat.TRANSLUCENT
            );

            individualParams.gravity = Gravity.TOP | Gravity.START;
            individualParams.windowAnimations = 0;

            // ************ MODIFICACIÓN CLAVE (CARGA DE POSICIÓN) ************
            // Cargar posición guardada desde el repositorio o usar posición por defecto si no existe.
            ButtonConfig buttonConfig = activeLayout != null
                    ? activeLayout.findButtonById(buttonId)
                    : null;
            int defaultY = DEFAULT_INITIAL_Y_OFFSET + verticalOffset;
            int savedX = buttonConfig != null ? buttonConfig.getX() : DEFAULT_INITIAL_X;
            int savedY = buttonConfig != null ? buttonConfig.getY() : defaultY;

            individualParams.x = savedX;
            individualParams.y = savedY;
            // Solo incrementamos el offset para la próxima vista si estamos usando la posición Y por defecto
            if (savedY == defaultY) {
                 verticalOffset += OFFSET_INCREMENT;
            }
            // ************ FIN MODIFICACIÓN CLAVE (CARGA DE POSICIÓN) ************


            // PASO 4: Añadir el listener de arrastre a esta nueva vista y sus parámetros.
            // MODIFICACIÓN: Se añade el itemNumber para guardar la posición.
            setupDragListener(statefulButton, individualParams, itemNumber, viewOrientation, viewLayoutId);

            if (animateEnter) {
                statefulButton.prepareForEnterAnimation();
            } else {
                statefulButton.resetAnimationState();
            }

            // PASO 5: Añadir la vista al WindowManager. Esto crea la ventana flotante.
            windowManager.addView(statefulButton, individualParams);
            viewCreationCount++;

            // PASO 6: Rastrear la vista y sus parámetros para poder reutilizarla u ocultarla más tarde.
            floatingButtons.add(new FloatingButtonEntry(statefulButton, individualParams, viewOrientation, viewLayoutId));

            if (animateEnter) {
                statefulButton.scheduleEnterAnimation(() -> ButtonAnimationPolicy.shouldStartEnter(
                        enterGeneration,
                        visibilityTransitionGeneration,
                        buttonsVisible
                ));
            }
        }

        currentItems = new ArrayList<>(items);
        buttonsVisible = !floatingButtons.isEmpty();
        syncTraceOverlayB();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void syncTraceOverlayB() {
        if (!buttonsVisible
                || currentButtonState != StatefulButtonView.State.WORKING
                || floatingButtons.isEmpty()
                || !EstadoPrueba.caminoBActivo(this)) {
            removeTraceOverlayB();
            return;
        }
        if (traceOverlayBView != null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        int minX = Integer.MAX_VALUE;
        int minY = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int maxY = Integer.MIN_VALUE;
        for (FloatingButtonEntry entry : floatingButtons) {
            int w = entry.view.getWidth() > 0
                    ? entry.view.getWidth()
                    : Math.round(entry.view.getSizeDp() * density);
            int h = entry.view.getHeight() > 0
                    ? entry.view.getHeight()
                    : Math.round(entry.view.getSizeDp() * density);
            minX = Math.min(minX, entry.params.x);
            minY = Math.min(minY, entry.params.y);
            maxX = Math.max(maxX, entry.params.x + w);
            maxY = Math.max(maxY, entry.params.y + h);
        }
        int width = Math.max(1, maxX - minX);
        int height = Math.max(1, maxY - minY);
        int layoutType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        View overlay = new View(this);
        overlay.setBackgroundColor(Color.TRANSPARENT);
        overlay.setOnTouchListener((v, event) -> {
            switch (event.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    EstadoPrueba.trazoInicio(
                            FloatingButtonService.this,
                            "overlayB",
                            event.getRawX(),
                            event.getRawY(),
                            event.getEventTime(),
                            SystemClock.uptimeMillis()
                    );
                    return true;
                case MotionEvent.ACTION_MOVE:
                    EstadoPrueba.trazoMueve(
                            "overlayB",
                            event.getRawX(),
                            event.getRawY(),
                            event.getEventTime(),
                            SystemClock.uptimeMillis(),
                            event.getHistorySize()
                    );
                    return true;
                case MotionEvent.ACTION_UP:
                    EstadoPrueba.trazoFin(
                            "overlayB",
                            false,
                            event.getRawX(),
                            event.getRawY(),
                            event.getEventTime(),
                            SystemClock.uptimeMillis()
                    );
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    EstadoPrueba.trazoFin(
                            "overlayB",
                            true,
                            event.getRawX(),
                            event.getRawY(),
                            event.getEventTime(),
                            SystemClock.uptimeMillis()
                    );
                    return true;
                default:
                    return false;
            }
        });
        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                width,
                height,
                layoutType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        params.gravity = Gravity.TOP | Gravity.START;
        params.x = minX;
        params.y = minY;
        params.windowAnimations = 0;
        windowManager.addView(overlay, params);
        traceOverlayBView = overlay;
        traceOverlayBParams = params;
    }

    private void removeTraceOverlayB() {
        if (traceOverlayBView != null) {
            removeViewSafelyImmediate(traceOverlayBView);
            traceOverlayBView = null;
            traceOverlayBParams = null;
        }
    }
    
    /**
     * MODIFICADO: Se añade el parámetro itemNumber para guardar la posición al finalizar el arrastre.
     * ADICIÓN: Lógica para detectar deslizamiento (swipe) en modo WORKING.
     */
    private void setupDragListener(
            final View viewToDrag,
            final WindowManager.LayoutParams viewParams,
            final int itemNumber,
            final Orientation viewOrientation,
            final String viewLayoutId
    ) {
        viewToDrag.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long startTime;
            private int touchGeneration = -1;
            private boolean dragCancelledByRotation = false;
            private boolean isMoving = false; // Bandera para rastrear si realmente hubo arrastre.
            private boolean repeatEligibleOnDown = false;
            private StatefulButtonView.Direction lastSwipeDirection = StatefulButtonView.Direction.NONE;
            private static final int MAX_CLICK_DURATION = 200;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!buttonsVisible) {
                    cancelKeyRepeat();
                    cancelModifierHold();
                    modifierLockedOnHold = false;
                    cancelSwipeModifierHold();
                    swipeModifierLocked = false;
                    lastSwipeDirection = StatefulButtonView.Direction.NONE;
                    return false;
                }
                final StatefulButtonView.State state = currentButtonState;
                
                // NOTA: Se elimina la restricción de arrastre para WORKING en ACTION_MOVE.
                // Ahora el arrastre/deslizamiento es posible en ambos estados, pero 
                // con diferentes consecuencias en ACTION_UP.
                
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        // Usamos los parámetros de la VISTA ESPECÍFICA
                        initialX = viewParams.x;
                        initialY = viewParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        startTime = System.currentTimeMillis();
                        touchGeneration = mountGeneration;
                        dragCancelledByRotation = false;
                        isMoving = false; // Reiniciar la bandera
                        repeatEligibleOnDown = false;
                        lastSwipeDirection = StatefulButtonView.Direction.NONE;
                        cancelSwipeModifierHold();
                        swipeModifierLocked = false;
                        if (state == StatefulButtonView.State.WORKING
                                && viewToDrag instanceof StatefulButtonView) {
                            StatefulButtonView statefulView = (StatefulButtonView) viewToDrag;
                            if (statefulView.getAssignedModifier() != null) {
                                cancelKeyRepeat();
                                startModifierHold(statefulView, touchGeneration);
                            } else {
                                cancelModifierHold();
                                modifierLockedOnHold = false;
                                repeatEligibleOnDown = startKeyRepeatIfEligible(
                                        statefulView,
                                        touchGeneration
                                );
                            }
                        } else {
                            cancelKeyRepeat();
                            cancelModifierHold();
                            modifierLockedOnHold = false;
                        }
                        if (ButtonHapticPolicy.shouldTriggerKeyTap(
                                state,
                                buttonsVisible,
                                hapticFeedbackEnabled,
                                event.getAction()
                        )) {
                            viewToDrag.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        EstadoPrueba.abajo(FloatingButtonService.this, itemNumber, state.name()); // señal de pruebas (SUG-37)
                        if (state == StatefulButtonView.State.WORKING) {
                            EstadoPrueba.trazoInicio(
                                    FloatingButtonService.this,
                                    "btn:" + itemNumber,
                                    event.getRawX(),
                                    event.getRawY(),
                                    event.getEventTime(),
                                    SystemClock.uptimeMillis()
                            );
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        // Solo permitimos el *arrastre de la vista* si el estado es EDITING.
                        if (state == StatefulButtonView.State.EDITING) {
                            if (touchGeneration != mountGeneration) {
                                if (!dragCancelledByRotation) {
                                    dragCancelledByRotation = true;
                                    isMoving = false;
                                    viewParams.x = initialX;
                                    viewParams.y = initialY;
                                    if (viewToDrag.getParent() != null) {
                                        windowManager.updateViewLayout(viewToDrag, viewParams);
                                    }
                                    EstadoPrueba.cancela();
                                }
                                return true;
                            }
                            // Solo procesar el movimiento si el movimiento excede la tolerancia para evitar
                            // un arrastre accidental al intentar un click.
                            if (Math.abs(event.getRawX() - initialTouchX) > touchSlopPx || 
                                Math.abs(event.getRawY() - initialTouchY) > touchSlopPx) {
                                
                                isMoving = true; // El arrastre ha comenzado (para modo EDITING).
                                // Actualizamos los parámetros de la VISTA ESPECÍFICA
                                viewParams.x = initialX + (int) (event.getRawX() - initialTouchX);
                                viewParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                                // Usamos updateViewLayout para actualizar SOLO esa vista.
                                windowManager.updateViewLayout(viewToDrag, viewParams); 
                            }
                            return true;
                        } else {
                            // En modo WORKING, rastreamos el deslizamiento, la repetición direccional (SUG-74)
                            // y el fijado de modificadores direccionales (SUG-76).
                            EstadoPrueba.trazoMueve(
                                    "btn:" + itemNumber,
                                    event.getRawX(),
                                    event.getRawY(),
                                    event.getEventTime(),
                                    SystemClock.uptimeMillis(),
                                    event.getHistorySize()
                            );
                            float moveDeltaX = event.getRawX() - initialTouchX;
                            float moveDeltaY = event.getRawY() - initialTouchY;
                            boolean exceedsTouchSlop = Math.abs(moveDeltaX) > touchSlopPx
                                    || Math.abs(moveDeltaY) > touchSlopPx;
                            if (exceedsTouchSlop || isMoving || swipeModifierHoldRunnable != null) {
                                if (!isMoving) {
                                    isMoving = true; // El deslizamiento ha comenzado (para modo WORKING).
                                    cancelKeyRepeat();
                                    cancelModifierHold();
                                }
                                StatefulButtonView.Direction currentDirection =
                                        calculateSwipeDirection(moveDeltaX, moveDeltaY);
                                EstadoPrueba.mueve(currentDirection.name()); // señal de pruebas (SUG-37)
                                if (viewToDrag instanceof StatefulButtonView && !swipeModifierLocked) {
                                    StatefulButtonView statefulView = (StatefulButtonView) viewToDrag;
                                    StatefulButtonView.Direction previousDirection = lastSwipeDirection;
                                    boolean currentIsModifier = currentDirection != StatefulButtonView.Direction.NONE
                                            && CustomKeyboardApp.isDirectionModifier(
                                                    statefulView.getButtonValue(),
                                                    currentDirection
                                            );
                                    SwipeModifierLockPolicy.DirectionTransition modTransition =
                                            SwipeModifierLockPolicy.evaluateDirectionTransition(
                                                    previousDirection,
                                                    currentDirection,
                                                    currentIsModifier
                                            );
                                    KeyRepeatPolicy.DirectionTransition repeatTransition =
                                            KeyRepeatPolicy.evaluateDirectionTransition(
                                                    previousDirection,
                                                    currentDirection
                                            );
                                    lastSwipeDirection = currentDirection;

                                    if (modTransition == SwipeModifierLockPolicy.DirectionTransition.CANCEL) {
                                        cancelSwipeModifierHold();
                                    } else if (modTransition == SwipeModifierLockPolicy.DirectionTransition.START) {
                                        cancelKeyRepeat();
                                        startSwipeModifierHoldIfEligible(
                                                statefulView,
                                                currentDirection,
                                                touchGeneration
                                        );
                                    }

                                    if (currentIsModifier
                                            || repeatTransition == KeyRepeatPolicy.DirectionTransition.CANCEL) {
                                        cancelKeyRepeat();
                                    } else if (repeatTransition == KeyRepeatPolicy.DirectionTransition.START) {
                                        cancelSwipeModifierHold();
                                        startDirectionRepeatIfEligible(
                                                statefulView,
                                                currentDirection,
                                                touchGeneration
                                        );
                                    }
                                }
                            }
                            // No se actualiza la posición de la vista en modo WORKING para impedir el arrastre.
                            return true;
                        }
                    case MotionEvent.ACTION_UP:
                        long endTime = System.currentTimeMillis();
                        float deltaX = event.getRawX() - initialTouchX;
                        float deltaY = event.getRawY() - initialTouchY;

                        // Lógica de "click" vs "drag/swipe"

                        if (state == StatefulButtonView.State.WORKING) {
                            EstadoPrueba.trazoFin(
                                    "btn:" + itemNumber,
                                    false,
                                    event.getRawX(),
                                    event.getRawY(),
                                    event.getEventTime(),
                                    SystemClock.uptimeMillis()
                            );
                            // --- Lógica para WORKING: Click vs Hold vs Swipe vs Repetición ---
                            final boolean wasRepeatStarted = keyRepeatStarted;
                            final boolean wasRepeatEligible = repeatEligibleOnDown;
                            repeatEligibleOnDown = false;
                            lastSwipeDirection = StatefulButtonView.Direction.NONE;
                            cancelKeyRepeat();

                            final boolean wasModifierLocked = modifierLockedOnHold;
                            modifierLockedOnHold = false;
                            cancelModifierHold();

                            final boolean wasSwipeModifierLocked = swipeModifierLocked;
                            swipeModifierLocked = false;
                            cancelSwipeModifierHold();

                            if (wasModifierLocked || wasSwipeModifierLocked) {
                                EstadoPrueba.suelta("sostener");
                                return true;
                            }

                            if (wasRepeatStarted) {
                                EstadoPrueba.suelta("repetir");
                                return true;
                            }

                            long pressDuration = endTime - startTime;
                            
                            // 1. Detección de Click (Toque simple, o suelta antes de iniciar repetición/fijado)
                            boolean withinTouchSlop = Math.abs(deltaX) < touchSlopPx
                                    && Math.abs(deltaY) < touchSlopPx;
                            boolean isModifierButton = viewToDrag instanceof StatefulButtonView
                                    && ((StatefulButtonView) viewToDrag).getAssignedModifier() != null;
                            if (withinTouchSlop && !isMoving
                                    && (pressDuration < MAX_CLICK_DURATION || wasRepeatEligible || isModifierButton)
                                    && KeyRepeatPolicy.shouldTriggerTapOnRelease(
                                            true,
                                            buttonsVisible,
                                            wasRepeatStarted
                                    )) {
                                
                                // Si es un click, llamamos a la acción de la CustomView.
                                EstadoPrueba.suelta("toque"); // señal de pruebas (SUG-37)
                                if (viewToDrag instanceof StatefulButtonView) {
                                    ((StatefulButtonView) viewToDrag).performClickAction();
                                }
                                return true; // Consumir el evento de clic.
                            }

                            // 2. Detección de Hold (Mantener presionado sin moverse; dispara al soltar, SUG-45)
                            if (!isMoving &&
                                pressDuration >= holdTimeoutMs &&
                                Math.abs(deltaX) < touchSlopPx &&
                                Math.abs(deltaY) < touchSlopPx) {

                                EstadoPrueba.suelta("sostener"); // señal de pruebas (SUG-45)
                                if (viewToDrag instanceof StatefulButtonView) {
                                    ((StatefulButtonView) viewToDrag).performHoldAction();
                                }
                                return true; // Consumir el evento de mantener presionado.
                            }
                            
                            // 3. Detección de Swipe (Deslizamiento)
                            if (isMoving
                                    && (Math.abs(deltaX) > swipeMinDistancePx || Math.abs(deltaY) > swipeMinDistancePx)
                                    && KeyRepeatPolicy.shouldTriggerSwipeOnRelease(
                                            true,
                                            buttonsVisible,
                                            wasRepeatStarted
                                    )
                                    && SwipeModifierLockPolicy.shouldTriggerSwipeOnRelease(
                                            true,
                                            buttonsVisible,
                                            wasSwipeModifierLocked
                                    )) {
                                
                                // Asegurarse de que el botón no se movió del lugar accidentalmente
                                if (Math.abs(viewParams.x - initialX) < dragMaxDistancePx &&
                                    Math.abs(viewParams.y - initialY) < dragMaxDistancePx) {
                                    
                                    // Calcular la dirección
                                    StatefulButtonView.Direction direction = calculateSwipeDirection(deltaX, deltaY);
                                    EstadoPrueba.suelta(direction == StatefulButtonView.Direction.NONE ? "ninguno" : "deslizamiento:" + direction.name()); // señal de pruebas (SUG-37)
                                    
                                    if (viewToDrag instanceof StatefulButtonView) {
                                        ((StatefulButtonView) viewToDrag).performSwipeAction(direction);
                                    }
                                    return true; // Consumir el evento de deslizamiento.
                                }
                            }
                            
                            // Si llegó hasta aquí, fue un movimiento que no calificó ni como click ni como swipe.
                            EstadoPrueba.suelta("ninguno"); // señal de pruebas (SUG-37)
                            return true;

                        } else if (state == StatefulButtonView.State.EDITING) {
                            // --- Lógica para EDITING: Click vs Drag ---
                            if (touchGeneration != mountGeneration) {
                                if (isMoving && !dragCancelledByRotation) {
                                    viewParams.x = initialX;
                                    viewParams.y = initialY;
                                    if (viewToDrag.getParent() != null) {
                                        windowManager.updateViewLayout(viewToDrag, viewParams);
                                    }
                                }
                                isMoving = false;
                                dragCancelledByRotation = false;
                                EstadoPrueba.cancela();
                                return true;
                            }
                            
                             if (endTime - startTime < MAX_CLICK_DURATION && 
                                Math.abs(deltaX) < touchSlopPx && 
                                Math.abs(deltaY) < touchSlopPx) {
                                
                                // Si es un click, llamamos a la acción de la CustomView.
                                EstadoPrueba.suelta("toque"); // señal de pruebas (SUG-37)
                                if (viewToDrag instanceof StatefulButtonView) {
                                    StatefulButtonView tappedButton = (StatefulButtonView) viewToDrag;
                                    tappedButton.performClickAction();
                                    selectButtonForEditing(tappedButton.getButtonValue());
                                }
                                
                                return true; // Consumir el evento de clic.
                            } else if (isMoving) {
                                // ************ MODIFICACIÓN CLAVE (GUARDADO DE POSICIÓN) ************
                                // Si fue un arrastre en modo EDITING, guardar la posición final en el repositorio
                                // usando explícitamente el (orientation, layoutId) con el que se montó esta vista.
                                saveButtonPosition(itemNumber, viewParams.x, viewParams.y, viewOrientation, viewLayoutId, touchGeneration);
                                if (String.valueOf(itemNumber).equals(selectedButtonId)) {
                                    positionEditSizeBarForTarget(findFloatingButtonEntry(selectedButtonId));
                                }
                                // ************ FIN MODIFICACIÓN CLAVE (GUARDADO DE POSICIÓN) ************
                                EstadoPrueba.suelta("arrastre"); // señal de pruebas (SUG-37)
                            } else {
                                EstadoPrueba.suelta("ninguno"); // señal de pruebas (SUG-37)
                            }
                            return true; // Consumir el evento (fue un arrastre o un click).
                        }
                        return false; 
                    case MotionEvent.ACTION_CANCEL:
                        // El sistema canceló el toque: solo se deja de estar presionada (señal de pruebas, SUG-37).
                        cancelKeyRepeat();
                        cancelModifierHold();
                        modifierLockedOnHold = false;
                        cancelSwipeModifierHold();
                        swipeModifierLocked = false;
                        repeatEligibleOnDown = false;
                        lastSwipeDirection = StatefulButtonView.Direction.NONE;
                        isMoving = false;
                        dragCancelledByRotation = false;
                        EstadoPrueba.cancela();
                        if (state == StatefulButtonView.State.WORKING) {
                            EstadoPrueba.trazoFin(
                                    "btn:" + itemNumber,
                                    true,
                                    event.getRawX(),
                                    event.getRawY(),
                                    event.getEventTime(),
                                    SystemClock.uptimeMillis()
                            );
                        }
                        return false; // igual que antes: no se pide consumir el evento
                }
                return false;
            }
        });
    }

    private boolean startKeyRepeatIfEligible(
            final StatefulButtonView buttonView,
            final int expectedGeneration
    ) {
        cancelKeyRepeat();
        if (buttonView == null
                || currentButtonState != StatefulButtonView.State.WORKING
                || !buttonsVisible) {
            return false;
        }
        final String buttonValue = buttonView.getButtonValue();
        if (!CustomKeyboardApp.canRepeatPrimary(buttonValue)) {
            return false;
        }
        final int session = ++keyRepeatSession;
        keyRepeatStarted = false;
        keyRepeatRunnable = new Runnable() {
            @Override
            public void run() {
                if (session != keyRepeatSession
                        || expectedGeneration != mountGeneration
                        || !buttonsVisible
                        || currentButtonState != StatefulButtonView.State.WORKING
                        || !CustomKeyboardApp.canRepeatPrimary(buttonValue)) {
                    cancelKeyRepeat();
                    return;
                }
                keyRepeatStarted = true;
                buttonView.performClickAction();
                triggerRepeatHapticFeedback(buttonView);
                mainHandler.postDelayed(this, KeyRepeatPolicy.REPEAT_INTERVAL_MS);
            }
        };
        mainHandler.postDelayed(keyRepeatRunnable, KeyRepeatPolicy.INITIAL_DELAY_MS);
        return true;
    }

    private boolean startDirectionRepeatIfEligible(
            final StatefulButtonView buttonView,
            final StatefulButtonView.Direction direction,
            final int expectedGeneration
    ) {
        cancelKeyRepeat();
        if (buttonView == null
                || direction == null
                || direction == StatefulButtonView.Direction.NONE
                || currentButtonState != StatefulButtonView.State.WORKING
                || !buttonsVisible) {
            return false;
        }
        final String buttonValue = buttonView.getButtonValue();
        if (!CustomKeyboardApp.canRepeatDirection(buttonValue, direction)) {
            return false;
        }
        final int session = ++keyRepeatSession;
        keyRepeatStarted = false;
        activeRepeatDirection = direction;
        keyRepeatRunnable = new Runnable() {
            @Override
            public void run() {
                if (session != keyRepeatSession
                        || expectedGeneration != mountGeneration
                        || !buttonsVisible
                        || currentButtonState != StatefulButtonView.State.WORKING
                        || activeRepeatDirection != direction
                        || !CustomKeyboardApp.canRepeatDirection(buttonValue, direction)) {
                    cancelKeyRepeat();
                    return;
                }
                keyRepeatStarted = true;
                buttonView.performSwipeAction(direction);
                triggerRepeatHapticFeedback(buttonView);
                mainHandler.postDelayed(this, KeyRepeatPolicy.REPEAT_INTERVAL_MS);
            }
        };
        mainHandler.postDelayed(keyRepeatRunnable, KeyRepeatPolicy.INITIAL_DELAY_MS);
        return true;
    }

    private void triggerRepeatHapticFeedback(View targetView) {
        if (targetView != null
                && ButtonHapticPolicy.shouldTriggerKeyRepeat(
                        currentButtonState,
                        buttonsVisible,
                        hapticFeedbackEnabled
                )) {
            targetView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        }
    }

    private void cancelKeyRepeat() {
        keyRepeatSession++;
        keyRepeatStarted = false;
        activeRepeatDirection = StatefulButtonView.Direction.NONE;
        if (keyRepeatRunnable != null) {
            mainHandler.removeCallbacks(keyRepeatRunnable);
            keyRepeatRunnable = null;
        }
    }

    private void startModifierHold(
            final StatefulButtonView buttonView,
            final int expectedGeneration
    ) {
        cancelModifierHold();
        modifierLockedOnHold = false;
        if (buttonView == null
                || currentButtonState != StatefulButtonView.State.WORKING
                || !buttonsVisible
                || buttonView.getAssignedModifier() == null) {
            return;
        }
        buttonView.setModifierPressed(true);
        modifierHoldTarget = buttonView;
        final int session = ++modifierHoldSession;
        modifierHoldRunnable = new Runnable() {
            @Override
            public void run() {
                if (session != modifierHoldSession
                        || expectedGeneration != mountGeneration
                        || !buttonsVisible
                        || currentButtonState != StatefulButtonView.State.WORKING
                        || buttonView.getAssignedModifier() == null) {
                    cancelModifierHold();
                    return;
                }
                modifierHoldRunnable = null;
                modifierLockedOnHold = true;
                buttonView.performModifierLockAction();
            }
        };
        mainHandler.postDelayed(modifierHoldRunnable, holdTimeoutMs);
    }

    private void cancelModifierHold() {
        modifierHoldSession++;
        if (modifierHoldRunnable != null) {
            mainHandler.removeCallbacks(modifierHoldRunnable);
            modifierHoldRunnable = null;
        }
        if (modifierHoldTarget != null) {
            modifierHoldTarget.setModifierPressed(false);
            modifierHoldTarget = null;
        }
    }

    private boolean startSwipeModifierHoldIfEligible(
            final StatefulButtonView buttonView,
            final StatefulButtonView.Direction direction,
            final int expectedGeneration
    ) {
        cancelSwipeModifierHold();
        if (buttonView == null
                || direction == null
                || direction == StatefulButtonView.Direction.NONE
                || currentButtonState != StatefulButtonView.State.WORKING
                || !buttonsVisible) {
            return false;
        }
        final String buttonValue = buttonView.getButtonValue();
        if (!CustomKeyboardApp.isDirectionModifier(buttonValue, direction)) {
            return false;
        }
        final int session = ++swipeModifierHoldSession;
        activeSwipeModifierDirection = direction;
        swipeModifierHoldRunnable = new Runnable() {
            @Override
            public void run() {
                if (session != swipeModifierHoldSession
                        || expectedGeneration != mountGeneration
                        || !buttonsVisible
                        || currentButtonState != StatefulButtonView.State.WORKING
                        || activeSwipeModifierDirection != direction
                        || !CustomKeyboardApp.isDirectionModifier(buttonValue, direction)) {
                    cancelSwipeModifierHold();
                    return;
                }
                swipeModifierHoldRunnable = null;
                swipeModifierLocked = true;
                buttonView.performSwipeModifierLockAction(direction);
            }
        };
        mainHandler.postDelayed(swipeModifierHoldRunnable, holdTimeoutMs);
        return true;
    }

    private void cancelSwipeModifierHold() {
        swipeModifierHoldSession++;
        activeSwipeModifierDirection = StatefulButtonView.Direction.NONE;
        if (swipeModifierHoldRunnable != null) {
            mainHandler.removeCallbacks(swipeModifierHoldRunnable);
            swipeModifierHoldRunnable = null;
        }
    }

    private void saveButtonPosition(
            int itemNumber,
            int x,
            int y,
            Orientation targetOrientation,
            String targetLayoutId,
            int expectedGeneration
    ) {
        if (configRepository == null || targetOrientation == null || expectedGeneration != mountGeneration) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = LayoutManager.resolveLayout(config, targetOrientation, targetLayoutId);
        if (activeLayout == null) {
            return;
        }
        String buttonId = String.valueOf(itemNumber);
        ButtonConfig button = activeLayout.findButtonById(buttonId);
        if (button != null) {
            button.setX(x);
            button.setY(y);
        } else {
            activeLayout.addButton(new ButtonConfig(buttonId, x, y));
        }
        configRepository.save(config);
    }

    private FloatingButtonEntry findFloatingButtonEntry(String buttonId) {
        if (buttonId == null) {
            return null;
        }
        for (FloatingButtonEntry entry : floatingButtons) {
            if (buttonId.equals(entry.view.getButtonValue())) {
                return entry;
            }
        }
        return null;
    }

    private void selectButtonForEditing(String buttonId) {
        if (currentButtonState != StatefulButtonView.State.EDITING || !buttonsVisible) {
            return;
        }
        FloatingButtonEntry target = findFloatingButtonEntry(buttonId);
        if (target == null) {
            return;
        }
        selectedButtonId = buttonId;
        for (FloatingButtonEntry entry : floatingButtons) {
            entry.view.setSelectedForEditing(buttonId.equals(entry.view.getButtonValue()));
        }
        showOrUpdateEditSizeBar(target);
    }

    private void positionEditSizeBarForTarget(FloatingButtonEntry target) {
        if (editSizeBarParams == null || target == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int buttonHalfPx = Math.round(target.view.getSizeDp() * density / 2f);
        int buttonCenterY = target.params.y + buttonHalfPx;

        boolean placeAtBottom = buttonCenterY < (screenHeight / 2);
        int desiredGravity = (placeAtBottom ? Gravity.BOTTOM : Gravity.TOP) | Gravity.START;
        // Margen inferior suficiente para no tapar los botones de acción (Edit ON/OFF) ni el campo de prueba.
        int desiredY = placeAtBottom ? Math.round(164f * density) : 0;

        boolean changed = editSizeBarParams.gravity != desiredGravity || editSizeBarParams.y != desiredY;
        editSizeBarParams.gravity = desiredGravity;
        editSizeBarParams.y = desiredY;

        if (changed && editSizeBarView != null && editSizeBarView.getParent() != null) {
            windowManager.updateViewLayout(editSizeBarView, editSizeBarParams);
        }
    }

    private void showOrUpdateEditSizeBar(FloatingButtonEntry target) {
        if (currentButtonState != StatefulButtonView.State.EDITING || !buttonsVisible || target == null) {
            return;
        }
        String buttonId = target.view.getButtonValue();
        int sizeDp = target.view.getSizeDp();
        editSizeBarGeneration = mountGeneration;
        editSizeBarOrientation = target.orientation;
        editSizeBarLayoutId = target.layoutId;
        if (editSizeBarView == null) {
            editSizeBarView = LayoutInflater.from(this).inflate(
                    R.layout.edit_size_bar,
                    new FrameLayout(this),
                    false
            );
            selectedButtonLabel = editSizeBarView.findViewById(R.id.textSelectedButton);
            sizeBadgeView = editSizeBarView.findViewById(R.id.textSizeBadge);
            sizeSeekBar = editSizeBarView.findViewById(R.id.seekBarButtonSize);
            View minusButton = editSizeBarView.findViewById(R.id.buttonSizeMinus);
            View plusButton = editSizeBarView.findViewById(R.id.buttonSizePlus);
            View closeButton = editSizeBarView.findViewById(R.id.buttonCloseSizeBar);

            sizeSeekBar.setMax(ButtonConfig.MAX_SIZE_DP - ButtonConfig.MIN_SIZE_DP);
            sizeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (updatingSizeControls || !fromUser || selectedButtonId == null) {
                        return;
                    }
                    int newSizeDp = ButtonConfig.clampSizeDp(ButtonConfig.MIN_SIZE_DP + progress);
                    applySelectedButtonSize(newSizeDp, false);
                }

                @Override
                public void onStartTrackingTouch(SeekBar seekBar) {
                    // Sin acción al empezar a deslizar.
                }

                @Override
                public void onStopTrackingTouch(SeekBar seekBar) {
                    if (selectedButtonId == null) {
                        return;
                    }
                    int finalSizeDp = ButtonConfig.clampSizeDp(
                            ButtonConfig.MIN_SIZE_DP + seekBar.getProgress()
                    );
                    applySelectedButtonSize(finalSizeDp, true);
                }
            });

            minusButton.setOnClickListener(v -> adjustSelectedButtonSize(-SIZE_STEP_DP));
            plusButton.setOnClickListener(v -> adjustSelectedButtonSize(SIZE_STEP_DP));
            closeButton.setOnClickListener(v -> hideEditSizeBar());

            int layoutType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
            editSizeBarParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    layoutType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                    PixelFormat.TRANSLUCENT
            );
            editSizeBarParams.x = 0;
            positionEditSizeBarForTarget(target);
            windowManager.addView(editSizeBarView, editSizeBarParams);
        } else {
            positionEditSizeBarForTarget(target);
        }

        int clampedSizeDp = ButtonConfig.clampSizeDp(sizeDp);
        updatingSizeControls = true;
        selectedButtonLabel.setText(getString(R.string.edit_size_selected_button, buttonId));
        sizeBadgeView.setText(getString(R.string.edit_size_dp_value, clampedSizeDp));
        sizeSeekBar.setProgress(clampedSizeDp - ButtonConfig.MIN_SIZE_DP);
        updatingSizeControls = false;
    }

    private void adjustSelectedButtonSize(int deltaDp) {
        if (currentButtonState != StatefulButtonView.State.EDITING || selectedButtonId == null) {
            return;
        }
        FloatingButtonEntry target = findFloatingButtonEntry(selectedButtonId);
        if (target == null) {
            return;
        }
        int newSizeDp = ButtonConfig.clampSizeDp(target.view.getSizeDp() + deltaDp);
        applySelectedButtonSize(newSizeDp, true);
    }

    private void applySelectedButtonSize(int requestedSizeDp, boolean persist) {
        if (currentButtonState != StatefulButtonView.State.EDITING
                || selectedButtonId == null
                || editSizeBarGeneration != mountGeneration) {
            return;
        }
        FloatingButtonEntry target = findFloatingButtonEntry(selectedButtonId);
        if (target == null) {
            return;
        }

        int oldSizeDp = target.view.getSizeDp();
        int newSizeDp = ButtonConfig.clampSizeDp(requestedSizeDp);
        if (newSizeDp != oldSizeDp) {
            float density = getResources().getDisplayMetrics().density;
            int oldSizePx = Math.round(oldSizeDp * density);
            int newSizePx = Math.round(newSizeDp * density);
            int deltaHalfPx = (newSizePx - oldSizePx) / 2;

            target.params.x = Math.max(0, target.params.x - deltaHalfPx);
            target.params.y = Math.max(0, target.params.y - deltaHalfPx);
            target.view.setSizeDp(newSizeDp);
            if (target.view.getParent() != null) {
                windowManager.updateViewLayout(target.view, target.params);
            }
        }

        if (sizeBadgeView != null && sizeSeekBar != null) {
            updatingSizeControls = true;
            sizeBadgeView.setText(getString(R.string.edit_size_dp_value, newSizeDp));
            sizeSeekBar.setProgress(newSizeDp - ButtonConfig.MIN_SIZE_DP);
            updatingSizeControls = false;
        }

        if (persist) {
            saveButtonSizeAndPosition(
                    selectedButtonId,
                    newSizeDp,
                    target.params.x,
                    target.params.y,
                    editSizeBarOrientation,
                    editSizeBarLayoutId,
                    editSizeBarGeneration
            );
        }
    }

    private void saveButtonSizeAndPosition(
            String buttonId,
            int sizeDp,
            int x,
            int y,
            Orientation targetOrientation,
            String targetLayoutId,
            int expectedGeneration
    ) {
        if (configRepository == null
                || buttonId == null
                || targetOrientation == null
                || expectedGeneration != mountGeneration) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = LayoutManager.resolveLayout(config, targetOrientation, targetLayoutId);
        if (activeLayout == null) {
            return;
        }
        int clampedSizeDp = ButtonConfig.clampSizeDp(sizeDp);
        ButtonConfig button = activeLayout.findButtonById(buttonId);
        if (button != null) {
            button.setSizeDp(clampedSizeDp);
            button.setX(x);
            button.setY(y);
        } else {
            activeLayout.addButton(new ButtonConfig(buttonId, x, y, clampedSizeDp, clampedSizeDp, null));
        }
        configRepository.save(config);
    }

    private void hideEditSizeBar() {
        selectedButtonId = null;
        editSizeBarGeneration = -1;
        editSizeBarOrientation = null;
        editSizeBarLayoutId = null;
        for (FloatingButtonEntry entry : floatingButtons) {
            if (entry.view != null) {
                entry.view.setSelectedForEditing(false);
            }
        }
        if (editSizeBarView != null) {
            removeViewSafelyImmediate(editSizeBarView);
            editSizeBarView = null;
            editSizeBarParams = null;
            selectedButtonLabel = null;
            sizeBadgeView = null;
            sizeSeekBar = null;
        }
    }
    
    /**
     * CORREGIDO: Calcula la dirección del deslizamiento (swipe) a partir de los deltas X e Y.
     * Se ajusta la lógica para detectar movimientos diagonales que no son puramente
     * horizontales o verticales, asegurando que se cumpla el umbral de distancia.
     */
    private StatefulButtonView.Direction calculateSwipeDirection(float deltaX, float deltaY) {
        
        // La distancia mínima requerida para un swipe.
        final float swipeThreshold = swipeMinDistancePx;
        
        // Umbral para considerar un movimiento en una dirección principal (horizontal o vertical)
        boolean isHorizontal = Math.abs(deltaY) <= swipeThreshold && Math.abs(deltaX) >= swipeThreshold;
        boolean isVertical = Math.abs(deltaX) <= swipeThreshold && Math.abs(deltaY) >= swipeThreshold;
        
        
        // Umbral para considerar una componente "significativa" para un swipe diagonal
        // (Usar un valor un poco menor al umbral principal para ser permisivo)
        final float diagonalThreshold = swipeThreshold * 0.7f; 

        // 1. Clasificación como Cardinal (Horizontal o Vertical)
        if (isHorizontal) {
            if (Math.abs(deltaX) > swipeThreshold) {
                // Si el movimiento horizontal es dominante Y supera el umbral
                return deltaX > 0 ? StatefulButtonView.Direction.RIGHT : StatefulButtonView.Direction.LEFT;
            }
        } else if (isVertical) {
            if (Math.abs(deltaY) > swipeThreshold) {
                // Si el movimiento vertical es dominante Y supera el umbral
                return deltaY > 0 ? StatefulButtonView.Direction.DOWN : StatefulButtonView.Direction.UP;
            }
        }
        
        // 2. Clasificación como Diagonal (Si ambas componentes son significativas)
        // Se ejecuta si el movimiento no se clasificó como puramente Cardinal,
        // pero ambas componentes superan el umbral diagonal.
        if (Math.abs(deltaX) > diagonalThreshold && Math.abs(deltaY) > diagonalThreshold) {
            
            // Cuadrante UP/LEFT
            if (deltaY < 0 && deltaX < 0) return StatefulButtonView.Direction.UP_LEFT;
            
            // Cuadrante UP/RIGHT
            if (deltaY < 0 && deltaX > 0) return StatefulButtonView.Direction.UP_RIGHT;
            
            // Cuadrante DOWN/LEFT
            if (deltaY > 0 && deltaX < 0) return StatefulButtonView.Direction.DOWN_LEFT;
            
            // Cuadrante DOWN/RIGHT
            if (deltaY > 0 && deltaX > 0) return StatefulButtonView.Direction.DOWN_RIGHT;
        }

        // Si no cumple los umbrales para una dirección clara (Cardinal o Diagonal), devuelve NINGUNO.
        return StatefulButtonView.Direction.NONE; 
    }

    private class DataUpdateReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (MainActivity.ACTION_DATA_UPDATE.equals(intent.getAction())) {
                ArrayList<Integer> dataList = intent.getIntegerArrayListExtra(MainActivity.DATA_LIST_KEY);

                // MODIFICACIÓN: Leer el estado del Intent antes de actualizar.
                if (intent.hasExtra(MainActivity.INITIAL_STATE_KEY)) {
                    int stateIndex = intent.getIntExtra(MainActivity.INITIAL_STATE_KEY, MainActivity.STATE_WORKING_VALUE);
                    StatefulButtonView.State[] states = StatefulButtonView.State.values();
                    if (stateIndex >= 0 && stateIndex < states.length) {
                        FloatingButtonService.this.currentButtonState = states[stateIndex];
                    }
                    if (FloatingButtonService.this.currentButtonState != StatefulButtonView.State.EDITING) {
                        hideEditSizeBar();
                    }
                }

                if (FloatingButtonService.this.currentButtonState == StatefulButtonView.State.EDITING) {
                    if (intent.hasExtra(MainActivity.EXTRA_ORIENTATION)) {
                        String rawOrientation = intent.getStringExtra(MainActivity.EXTRA_ORIENTATION);
                        editingOrientation = rawOrientation != null ? Orientation.fromName(rawOrientation, null) : null;
                    }
                    if (intent.hasExtra(MainActivity.EXTRA_LAYOUT_ID)) {
                        editingLayoutId = intent.getStringExtra(MainActivity.EXTRA_LAYOUT_ID);
                    }
                    if (intent.hasExtra(EXTRA_ACTIVE_LAYER_ID)) {
                        activeLayerId = intent.getStringExtra(EXTRA_ACTIVE_LAYER_ID);
                    }
                } else {
                    if (intent.hasExtra(MainActivity.EXTRA_ORIENTATION)) {
                        String rawOrientation = intent.getStringExtra(MainActivity.EXTRA_ORIENTATION);
                        Orientation broadcastOrientation = rawOrientation != null
                                ? Orientation.fromName(rawOrientation, null)
                                : null;
                        if (broadcastOrientation != null && broadcastOrientation != resolveTargetOrientation()) {
                            return;
                        }
                    }
                    if (intent.hasExtra(MainActivity.EXTRA_LAYOUT_ID) && mountedLayoutId != null) {
                        String broadcastLayoutId = intent.getStringExtra(MainActivity.EXTRA_LAYOUT_ID);
                        if (broadcastLayoutId != null && !Objects.equals(broadcastLayoutId, mountedLayoutId)) {
                            return;
                        }
                    }
                }

                if (dataList != null) {
                    if (buttonsVisible) {
                        if (!dataList.equals(currentItems)) {
                            updateButtons(dataList);
                        }
                    } else {
                        // Si las teclas están ocultas y cambió la lista, descartar las viejas sin mostrar nada
                        // para reconstruirlas recién al abrir el teclado.
                        if (!dataList.equals(currentItems)) {
                            removeAllFloatingViews();
                        }
                    }
                }
            }
        }
    }

    private class LayoutUpdateReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!MainActivity.ACTION_LAYOUT_UPDATE.equals(intent.getAction())) {
                return;
            }
            if (currentButtonState != StatefulButtonView.State.EDITING) {
                return;
            }
            if (intent.hasExtra(MainActivity.EXTRA_ORIENTATION)) {
                String rawOrientation = intent.getStringExtra(MainActivity.EXTRA_ORIENTATION);
                editingOrientation = rawOrientation != null ? Orientation.fromName(rawOrientation, null) : null;
            }
            if (intent.hasExtra(MainActivity.EXTRA_LAYOUT_ID)) {
                editingLayoutId = intent.getStringExtra(MainActivity.EXTRA_LAYOUT_ID);
            }
            if (intent.hasExtra(EXTRA_ACTIVE_LAYER_ID)) {
                activeLayerId = intent.getStringExtra(EXTRA_ACTIVE_LAYER_ID);
            }
            ArrayList<Integer> dataList = intent.getIntegerArrayListExtra(MainActivity.DATA_LIST_KEY);
            if (dataList != null && buttonsVisible) {
                boolean sameMounted = Objects.equals(editingOrientation, mountedOrientation)
                        && Objects.equals(editingLayoutId, mountedLayoutId)
                        && Objects.equals(activeLayerId, mountedLayerId)
                        && dataList.equals(currentItems);
                if (!sameMounted) {
                    updateButtons(dataList);
                }
            }
        }
    }

    private class ConfigReloadReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!MainActivity.ACTION_CONFIG_IMPORTED.equals(intent.getAction())) {
                return;
            }
            if (configRepository != null) {
                syncAnimationPreference(configRepository.load());
            }
            currentModifierStates.clear();
            hideEditSizeBar();
            boolean wasVisible = buttonsVisible;
            removeAllFloatingViews();

            if (!wasVisible) {
                buttonsVisible = false;
                editingOrientation = null;
                editingLayoutId = null;
                workingOrientation = null;
                workingLayoutId = null;
                activeLayerId = null;
                return;
            }

            if (currentButtonState == StatefulButtonView.State.EDITING) {
                if (intent.hasExtra(MainActivity.EXTRA_ORIENTATION)) {
                    String rawOrientation = intent.getStringExtra(MainActivity.EXTRA_ORIENTATION);
                    editingOrientation = rawOrientation != null ? Orientation.fromName(rawOrientation, null) : null;
                } else {
                    editingOrientation = null;
                }
                editingLayoutId = intent.hasExtra(MainActivity.EXTRA_LAYOUT_ID)
                        ? intent.getStringExtra(MainActivity.EXTRA_LAYOUT_ID)
                        : null;
                activeLayerId = intent.hasExtra(EXTRA_ACTIVE_LAYER_ID)
                        ? intent.getStringExtra(EXTRA_ACTIVE_LAYER_ID)
                        : null;
                ArrayList<Integer> dataList = intent.getIntegerArrayListExtra(MainActivity.DATA_LIST_KEY);
                if (dataList != null) {
                    updateButtons(dataList);
                }
            } else {
                reloadWorkingLayoutForOrientation(currentDeviceOrientation);
            }
        }
    }

    // *** NUEVA CLASE: Receiver para la actualización del texto ***
    private class TextUpdateReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (MyAdapter.ACTION_TEXT_UPDATE.equals(intent.getAction())) {
                String updatedButtonValue = intent.getStringExtra(MyAdapter.UPDATED_BUTTON_VALUE_KEY);

                if (updatedButtonValue != null) {
                    KeyboardConfig config = configRepository != null ? configRepository.load() : null;
                    KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
                    // Buscar el StatefulButtonView correspondiente y actualizar su etiqueta para la capa activa
                    for (FloatingButtonEntry entry : floatingButtons) {
                        StatefulButtonView statefulButton = entry.view;
                        if (updatedButtonValue.equals(statefulButton.getButtonValue())) {
                            statefulButton.refreshForLayer(activeLayout, activeLayerId);
                            applyModifierStateToView(statefulButton);
                            applySuggestionToView(statefulButton);
                            break;
                        }
                    }
                }
            }
        }
    }
    // *************************************************************

    private class StyleUpdateReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!MainActivity.ACTION_STYLE_UPDATE.equals(intent.getAction())) {
                return;
            }
            KeyboardConfig config = configRepository.load();
            syncAnimationPreference(config);
            if (floatingButtons.isEmpty()) {
                return;
            }
            KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
            for (FloatingButtonEntry entry : floatingButtons) {
                entry.view.applyStyle(resolveButtonStyle(activeLayout, entry.view.getButtonValue()));
                if (!floatingButtonAnimationEnabled && buttonsVisible) {
                    entry.view.resetAnimationState();
                }
            }
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        super.onTaskRemoved(rootIntent);
        if (EditModeLifecyclePolicy.shouldStopEditingOnTaskRemoved(
                currentButtonState == StatefulButtonView.State.EDITING)) {
            exitEditingModeAndStop();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        cancelKeyRepeat();
        cancelModifierHold();
        modifierLockedOnHold = false;
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        if (activeInstanceRef != null && activeInstanceRef.get() == this) {
            activeInstanceRef.clear();
            activeInstanceRef = null;
        }
        currentModifierStates.clear();
        activeLayerId = null;
        removeAllFloatingViews();
        buttonsVisible = false;

        if (dataUpdateReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(dataUpdateReceiver);
        }

        // *** NUEVA MODIFICACIÓN: Desregistrar el TextUpdateReceiver ***
        if (textUpdateReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(textUpdateReceiver);
        }
        // ***************************************************************

        if (styleUpdateReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(styleUpdateReceiver);
        }
        if (layoutUpdateReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(layoutUpdateReceiver);
        }
        if (configReloadReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(configReloadReceiver);
        }
        EstadoPrueba.limpiar(); // señal de pruebas (SUG-37): al ocultarse el teclado no queda nada anotado
    }

    // Señal de pruebas (SUG-37): lo que responde `adb shell dumpsys activity service .../.FloatingButtonService`.
    // Solo la puede pedir adb (dumpsys exige un permiso que las apps normales no tienen). Dice qué tecla se
    // presiona y en qué dirección, nunca el texto de una tecla. Con el interruptor apagado dice solo activo=no.
    @Override
    protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
        super.dump(fd, writer, args);
        String lineaEstado = EstadoPrueba.linea(this);
        writer.println(lineaEstado);
        if (lineaEstado.startsWith("SugarType-verificacion: activo=si")) {
            writer.println("SugarType-vistas: creadas=" + viewCreationCount
                    + " visibles=" + (buttonsVisible ? "si" : "no"));
            String lineaTrazo = EstadoPrueba.lineaTrazo(this);
            if (lineaTrazo != null) {
                writer.println(lineaTrazo);
            }
            String lineaPuntos = EstadoPrueba.lineaTrazoPuntos(this);
            if (lineaPuntos != null) {
                writer.println(lineaPuntos);
            }
            if (traceOverlayBView != null && traceOverlayBParams != null) {
                int[] ovLoc = new int[2];
                traceOverlayBView.getLocationOnScreen(ovLoc);
                writer.println("SugarType-overlayB: activo=si params="
                        + traceOverlayBParams.x + "," + traceOverlayBParams.y
                        + " screen=" + ovLoc[0] + "," + ovLoc[1]
                        + " size=" + traceOverlayBParams.width + "x" + traceOverlayBParams.height);
            } else {
                writer.println("SugarType-overlayB: activo=no");
            }
            StringBuilder sbBotones = new StringBuilder("SugarType-botones:");
            int[] loc = new int[2];
            for (FloatingButtonEntry entry : floatingButtons) {
                entry.view.getLocationOnScreen(loc);
                int dx = loc[0] - entry.params.x;
                int dy = loc[1] - entry.params.y;
                sbBotones.append(" id=").append(entry.view.getButtonValue())
                        .append("[p=").append(entry.params.x).append(",").append(entry.params.y)
                        .append(" s=").append(loc[0]).append(",").append(loc[1])
                        .append(" sz=").append(entry.view.getWidth()).append("x").append(entry.view.getHeight())
                        .append(" d=").append(dx).append(",").append(dy)
                        .append("]");
            }
            writer.println(sbBotones.toString());
        }
    }
}
