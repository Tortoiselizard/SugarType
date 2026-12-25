package com.example.customkeyboardsystemlevel;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.customkeyboardsystemlevel.clipboard.ClipboardHistoryManager;
import com.example.customkeyboardsystemlevel.clipboard.ClipboardPanelController;
import com.example.customkeyboardsystemlevel.clipboard.SharedPrefsClipboardStorage;
import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.LayerManager;
import com.example.customkeyboardsystemlevel.config.LayoutManager;
import com.example.customkeyboardsystemlevel.config.ModifierKey;
import com.example.customkeyboardsystemlevel.config.Orientation;
import com.example.customkeyboardsystemlevel.config.SuggestionAnchorEdge;
import com.example.customkeyboardsystemlevel.config.TrackpadPanelConfig;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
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
        int baseLeftX;
        int baseWidthPx;
        SuggestionAnchorEdge suggestionAnchorEdge;

        FloatingButtonEntry(
                StatefulButtonView view,
                WindowManager.LayoutParams params,
                Orientation orientation,
                String layoutId,
                int baseLeftX,
                int baseWidthPx,
                SuggestionAnchorEdge suggestionAnchorEdge
        ) {
            this.view = view;
            this.params = params;
            this.orientation = orientation;
            this.layoutId = layoutId;
            this.baseLeftX = baseLeftX;
            this.baseWidthPx = baseWidthPx;
            this.suggestionAnchorEdge = suggestionAnchorEdge != null
                    ? suggestionAnchorEdge
                    : ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE;
        }

        int getBaseRightX() {
            return baseLeftX + baseWidthPx;
        }
    }

    private static WeakReference<FloatingButtonService> activeInstanceRef;
    private static volatile String latestSuggestion = "";
    private static volatile boolean latestSwipeTypingModeActive = false;
    private static volatile boolean latestVoiceDictationListening = false;

    private WindowManager windowManager;

    // Lista para rastrear cada vista flotante junto con sus parámetros de ventana.
    private final ArrayList<FloatingButtonEntry> floatingButtons = new ArrayList<>();
    private final EnumMap<ModifierKey, ModifierStateManager.ModifierState> currentModifierStates =
            new EnumMap<>(ModifierKey.class);
    private ArrayList<Integer> currentItems = null;
    private ClipboardPanelController clipboardPanelController = null;
    private ClipboardHistoryManager clipboardPanelHistoryManager = null;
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
    private boolean swipeTypingModeActive = false;
    private boolean voiceDictationListening = false;
    private boolean swipeTraceActive = false;
    private String swipeTraceOriginButtonId = null;
    private String swipeTraceLayerId = null;
    private int swipeTraceMountGeneration = -1;
    private final ArrayList<SwipePathResolver.ButtonBounds> swipeTraceButtonBounds = new ArrayList<>();
    private final ArrayList<SwipePathResolver.TracePoint> swipeTracePoints = new ArrayList<>();
    private SwipeTrailOverlayView swipeTrailOverlayView = null;
    private WindowManager.LayoutParams swipeTrailOverlayParams = null;
    private boolean swipeTrailOverlayAttached = false;

    // Vistas y estado de la capa Trackpad (SUG-100 / SUG-101)
    private static final long TRACKPAD_DRAG_MIN_DURATION_MS = 180L;
    private static final long TRACKPAD_DRAG_MAX_DURATION_MS = 600L;
    private static final long TRACKPAD_A11Y_NOTICE_COOLDOWN_MS = 3500L;
    private static final long TRACKPAD_PASSTHROUGH_PRE_DISPATCH_MS = 45L;
    private static final long TRACKPAD_PASSTHROUGH_POST_DISPATCH_MARGIN_MS = 140L;
    private static final long TRACKPAD_NON_FINGER_PRE_DISPATCH_MS = 45L;
    private static final long TRACKPAD_NON_FINGER_POST_DISPATCH_MARGIN_MS = 45L;
    private static final long TRACKPAD_NON_FINGER_MIN_DRAG_DURATION_MS = 40L;
    private static final long TRACKPAD_NON_FINGER_MAX_DRAG_DURATION_MS = 80L;
    private static final long TRACKPAD_EDGE_PEEK_STEP_MS = 55L;
    private static final long TRACKPAD_EDGE_PEEK_STEP_DELAY_MS = 45L;
    private static final long TRACKPAD_EDGE_PEEK_HOLD_SEGMENT_MS = 1500L;
    private static final long TRACKPAD_EDGE_PEEK_HOLD_INTERVAL_MS = 1350L;
    private static final int TRACKPAD_EDGE_PEEK_INTRO_STEPS = 4;
    private static final long TRACKPAD_EDGE_PEEK_SELF_CANCEL_WINDOW_MS = 150L;
    private static final long TRACKPAD_EDGE_BOTTOM_HOME_DURATION_MS = 180L;
    private static final long TRACKPAD_EDGE_BOTTOM_RECENTS_DURATION_MS = 800L;
    private static final long TRACKPAD_EDGE_BOTTOM_MOVE_THROTTLE_MS = 6L;
    private static final long TRACKPAD_EDGE_BOTTOM_HOME_FINISH_STEP_MS = 12L;
    private static final long TRACKPAD_EDGE_BOTTOM_CANCEL_STEP_MS = 15L;
    private static final long TRACKPAD_EDGE_BOTTOM_CANCEL_PAUSE_MS = 150L;
    private static final String SETTING_EVDEV_PROBE = "sugartype_evdev_probe";
    private static final String SETTING_SIMULAR_SIN_SHIZUKU = "sugartype_simular_sin_shizuku";
    private static final float TRACKPAD_PASSTHROUGH_MARGIN_DP = 6f;
    private final TrackpadPointerController pointerController = new TrackpadPointerController();
    private TrackpadGestureController trackpadGestureController = null;
    private Runnable pendingTrackpadClickRunnable = null;
    private Runnable pendingTrackpadLongPressRunnable = null;
    private Runnable pendingTrackpadEdgeHoldRunnable = null;
    private Runnable trackpadEdgePeekStepRunnable = null;
    private boolean trackpadEdgePeekActive = false;
    private boolean trackpadEdgePeekStarted = false;
    private boolean trackpadEdgePeekAborted = false;
    private boolean trackpadEdgePeekSelfCancelIgnored = false;
    private long trackpadEdgePeekStartUptimeMs = 0L;
    private ShizukuTouchEventReader shizukuTouchEventReader = null;
    private long trackpadBottomKernelSessionId = 0L;
    private boolean trackpadBottomKernelPilfered = false;
    private TrackpadGestureController.EdgeSide trackpadEdgeKernelSide =
            TrackpadGestureController.EdgeSide.NONE;
    private int trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
    private int trackpadEdgeStripActiveFingerDeviceId = 0;
    private Runnable trackpadEdgeBackLiveFinishRunnable = null;
    private boolean trackpadEdgeBackLiveActive = false;
    private boolean trackpadEdgeBackLiveFallbackPending = false;
    private boolean trackpadEdgeBackLiveIsLeft = true;
    private float trackpadEdgeBackLiveY = 0f;
    private float trackpadEdgeBackLiveLastSentX = 0f;
    private long trackpadEdgeBackLiveStartUptimeMs = 0L;
    private long trackpadEdgeBackLiveLastMoveInjectMs = 0L;
    private Runnable trackpadBottomLiveFinishRunnable = null;
    private Runnable trackpadBottomLiveTimeoutRunnable = null;
    private boolean trackpadBottomLiveActive = false;
    private boolean trackpadBottomLiveFallbackPending = false;
    private boolean trackpadBottomLiveRecentsHeld = false;
    private boolean trackpadBottomLiveDebugProbeActive = false;
    private long trackpadBottomLiveStartUptimeMs = 0L;
    private long trackpadBottomLiveLastMoveInjectMs = 0L;
    private float trackpadBottomLiveX = 0f;
    private float trackpadBottomLiveLastSentY = 0f;
    private String lastTrackpadBottomMode = "-";
    private ContentObserver evdevProbeObserver = null;
    private int evdevProbeLastSeq = 0;
    private float trackpadEdgeTouchRawY = Float.NaN;
    private float trackpadEdgePeekStartX = 0f;
    private float trackpadEdgePeekEndX = 0f;
    private float trackpadEdgePeekTargetX = 0f;
    private float trackpadEdgePeekY = 0f;
    private boolean trackpadPassthroughActive = false;
    private Runnable trackpadPassthroughDispatchRunnable = null;
    private Runnable trackpadPassthroughRestoreRunnable = null;
    private final float[] trackpadPanelScreenRect = new float[4];
    private final int[] trackpadPanelLocationTmp = new int[2];
    private ShizukuDragClient shizukuDragClient = null;
    private RealTimeDragController realTimeDragController = null;
    private long lastTrackpadA11yNoticeMs = 0L;
    private Toast trackpadA11yToast = null;
    private String lastTrackpadGesture = "-";
    private int trackpadGestureSeq = 0;
    private int trackpadA11yNoticeCount = 0;
    private TrackpadEdgeStripView trackpadEdgeStripView = null;
    private WindowManager.LayoutParams trackpadEdgeStripParams = null;
    private boolean trackpadEdgeStripAttached = false;
    private int trackpadEdgeStripDp = KeyboardConfig.DEFAULT_TRACKPAD_EDGE_STRIP_DP;
    private int trackpadEdgeStripTouchCount = 0;
    private final int[] trackpadEdgeStripLocationTmp = new int[2];
    private TrackpadPanelView trackpadPanelView = null;
    private WindowManager.LayoutParams trackpadPanelParams = null;
    private boolean trackpadPanelAttached = false;
    private static final class TrackpadExtraButtonEntry {
        final StatefulButtonView view;
        final WindowManager.LayoutParams params;
        final String buttonId;
        int baseLeftX;
        int baseWidthPx;
        SuggestionAnchorEdge suggestionAnchorEdge;

        TrackpadExtraButtonEntry(
                StatefulButtonView view,
                WindowManager.LayoutParams params,
                String buttonId,
                int baseLeftX,
                int baseWidthPx,
                SuggestionAnchorEdge suggestionAnchorEdge
        ) {
            this.view = view;
            this.params = params;
            this.buttonId = buttonId;
            this.baseLeftX = baseLeftX;
            this.baseWidthPx = baseWidthPx;
            this.suggestionAnchorEdge = suggestionAnchorEdge != null
                    ? suggestionAnchorEdge
                    : ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE;
        }

        int getBaseRightX() {
            return baseLeftX + baseWidthPx;
        }
    }

    private StatefulButtonView trackpadSwitchButtonView = null;
    private WindowManager.LayoutParams trackpadSwitchButtonParams = null;
    private boolean trackpadSwitchButtonAttached = false;
    private final ArrayList<TrackpadExtraButtonEntry> trackpadExtraButtons = new ArrayList<>();
    private MousePointerOverlayView mousePointerView = null;
    private WindowManager.LayoutParams mousePointerParams = null;
    private boolean mousePointerAttached = false;
    private boolean trackpadViewsVisible = false;
    private Orientation trackpadMountedOrientation = null;
    private String trackpadMountedLayoutId = null;
    private String trackpadMountedLayerId = null;

    // Barra flotante de tamaño (solo visible en modo EDITING al seleccionar una tecla o elemento Trackpad)
    private enum EditSelectionTarget {
        NONE,
        NORMAL_BUTTON,
        TRACKPAD_PANEL,
        TRACKPAD_SWITCH_BUTTON,
        TRACKPAD_EXTRA_BUTTON
    }

    private enum TrackpadResizeAxis {
        WIDTH,
        HEIGHT
    }

    private static final int SIZE_STEP_DP = 4;
    private View editSizeBarView = null;
    private WindowManager.LayoutParams editSizeBarParams = null;
    private TextView selectedButtonLabel = null;
    private TextView sizeBadgeView = null;
    private SeekBar sizeSeekBar = null;
    private View editSizeAxisTabs = null;
    private TextView tabAxisWidth = null;
    private TextView tabAxisHeight = null;
    private TextView editSizeHintView = null;
    private String selectedButtonId = null;
    private EditSelectionTarget editSelectionTarget = EditSelectionTarget.NONE;
    private TrackpadResizeAxis trackpadResizeAxis = TrackpadResizeAxis.WIDTH;
    private int editSizeBarGeneration = -1;
    private Orientation editSizeBarOrientation = null;
    private String editSizeBarLayoutId = null;
    private String editSizeBarLayerId = null;
    private boolean updatingSizeControls = false;

    // Posición inicial por defecto si no se encuentra ninguna guardada.
    private static final int DEFAULT_INITIAL_X = 0;
    private static final int DEFAULT_INITIAL_Y_OFFSET = 100;
    
    // Constantes para la detección de gestos (en dp, independientes de la densidad de pantalla)
    private static final float SWIPE_MIN_DISTANCE_DP = 36f; // Mínima distancia para considerarlo un deslizamiento
    private static final float DRAG_MAX_DISTANCE_DP = 36f; // Máxima distancia permitida para un click o arrastre en modo WORKING (evita mover el botón accidentalmente)
    private static final float SWIPE_TRACE_EDGE_INSET_DP = SwipePathResolver.DEFAULT_EDGE_INSET_DP;

    // Umbrales de gestos calculados en píxeles reales para la pantalla actual
    private float swipeMinDistancePx;
    private float dragMaxDistancePx;
    private float swipeTraceEdgeInsetPx;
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

        if (isDebugBuild()) {
            registerEvdevProbeObserver();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        cancelKeyRepeat();
        cancelModifierHold();
        modifierLockedOnHold = false;
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        cancelActiveSwipeTrace();
        cancelPendingTrackpadLongPress();
        cancelTrackpadBottomLiveImmediate();
        if (trackpadGestureController != null) {
            trackpadGestureController.onCancel();
        }
        cancelRealTimeDrag();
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
            if (trackpadViewsVisible) {
                reclampTrackpadViewsToScreen();
            }
            return;
        }
        if (action == OrientationLayoutResolver.Action.DISCARD_HIDDEN_CACHE) {
            removeAllFloatingViews();
            return;
        }
        if (action == OrientationLayoutResolver.Action.PRESERVE_EDITING_LAYOUT) {
            mountGeneration++;
            hideEditSizeBar();
            if (trackpadViewsVisible) {
                reclampTrackpadViewsToScreen();
            }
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
        swipeTypingModeActive = false;
        latestSwipeTypingModeActive = false;
        voiceDictationListening = false;
        latestVoiceDictationListening = false;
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
        LayerConfig baseLayer = resolveActiveLayerConfig(activeLayout);
        ArrayList<Integer> newItems = extractNormalButtonIds(activeLayout, baseLayer);
        showButtons(newItems, true);
    }

    private void updateGestureThresholds() {
        float density = getResources().getDisplayMetrics().density;
        swipeMinDistancePx = SWIPE_MIN_DISTANCE_DP * density;
        dragMaxDistancePx = DRAG_MAX_DISTANCE_DP * density;
        swipeTraceEdgeInsetPx = SwipePathResolver.dpToPx(SWIPE_TRACE_EDGE_INSET_DP, density);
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
                hideClipboardPanel();
                cancelPendingTrackpadLongPress();
                cancelTrackpadBottomLiveImmediate();
                if (trackpadGestureController != null) {
                    trackpadGestureController.onCancel();
                }
                cancelRealTimeDrag();
                if (VoiceDictationPolicy.shouldCancelOnButtonState(true)) {
                    cancelVoiceDictationForEditing();
                }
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

    static ArrayList<Integer> extractNormalButtonIds(KeyboardLayoutConfig layout, LayerConfig layer) {
        ArrayList<Integer> ids = new ArrayList<>();
        if (layout == null) {
            return ids;
        }
        List<ButtonConfig> sourceButtons = (layer != null && !layer.isTrackpad())
                ? layer.getButtons()
                : layout.getButtons();
        for (ButtonConfig button : sourceButtons) {
            if (button == null) {
                continue;
            }
            try {
                ids.add(Integer.parseInt(button.getId().trim()));
            } catch (NumberFormatException e) {
                // Ignorar valores no numéricos si los hubiera
            }
        }
        return ids;
    }

    static ButtonConfig findButtonForLayer(
            KeyboardLayoutConfig layout,
            String layerId,
            String buttonId
    ) {
        if (layout == null || buttonId == null) {
            return null;
        }
        LayerConfig layer = LayerManager.resolveLayer(layout, layerId);
        if (layer != null && !layer.isTrackpad()) {
            return layer.findButtonById(buttonId);
        }
        return layout.findButtonById(buttonId);
    }

    static void upsertButtonPositionInLayer(LayerConfig layer, String buttonId, int x, int y) {
        if (layer == null || layer.isTrackpad() || buttonId == null) {
            return;
        }
        List<ButtonConfig> updated = new ArrayList<>();
        boolean found = false;
        for (ButtonConfig existing : layer.getButtons()) {
            if (existing == null) {
                continue;
            }
            if (buttonId.equals(existing.getId())) {
                existing.setX(x);
                existing.setY(y);
                found = true;
            }
            updated.add(existing);
        }
        if (found) {
            layer.setButtons(updated);
        } else {
            layer.addButton(new ButtonConfig(buttonId, x, y));
        }
    }

    static void upsertButtonSizeAndPositionInLayer(
            LayerConfig layer,
            String buttonId,
            int sizeDp,
            int x,
            int y
    ) {
        if (layer == null || layer.isTrackpad() || buttonId == null) {
            return;
        }
        int clampedSizeDp = ButtonConfig.clampSizeDp(sizeDp);
        List<ButtonConfig> updated = new ArrayList<>();
        boolean found = false;
        for (ButtonConfig existing : layer.getButtons()) {
            if (existing == null) {
                continue;
            }
            if (buttonId.equals(existing.getId())) {
                existing.setSizeDp(clampedSizeDp);
                existing.setX(x);
                existing.setY(y);
                found = true;
            }
            updated.add(existing);
        }
        if (found) {
            layer.setButtons(updated);
        } else {
            layer.addButton(new ButtonConfig(buttonId, x, y, clampedSizeDp, clampedSizeDp, null));
        }
    }

    private ButtonStyle resolveButtonStyle(KeyboardLayoutConfig activeLayout, String buttonId) {
        if (activeLayout == null) {
            return ButtonStyle.defaultTranslucent();
        }
        return activeLayout.resolveStyle(findButtonForLayer(activeLayout, activeLayerId, buttonId));
    }

    private int resolveButtonSizeDp(KeyboardLayoutConfig activeLayout, String buttonId) {
        if (activeLayout == null) {
            return ButtonConfig.DEFAULT_SIZE_DP;
        }
        ButtonConfig buttonConfig = findButtonForLayer(activeLayout, activeLayerId, buttonId);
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
        hideClipboardPanel();
        clipboardPanelController = null;
        clipboardPanelHistoryManager = null;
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

    private LayerConfig resolveActiveLayerConfig(KeyboardLayoutConfig activeLayout) {
        if (activeLayout == null) {
            return null;
        }
        return LayerManager.resolveLayer(activeLayout, activeLayerId);
    }

    private boolean isTrackpadLayer(KeyboardLayoutConfig activeLayout) {
        LayerConfig layer = resolveActiveLayerConfig(activeLayout);
        return layer != null && layer.isTrackpad();
    }

    private void setNormalButtonsVisibility(boolean visible) {
        for (FloatingButtonEntry entry : floatingButtons) {
            if (entry.view == null) {
                continue;
            }
            entry.view.resetAnimationState();
            entry.params.flags = flagsForState(currentButtonState, visible);
            entry.view.setVisibility(visible ? View.VISIBLE : View.GONE);
            if (entry.view.getParent() != null && windowManager != null) {
                try {
                    windowManager.updateViewLayout(entry.view, entry.params);
                } catch (IllegalArgumentException e) {
                    // La vista ya fue desadjuntada.
                }
            }
        }
    }

    /**
     * Respaldo local (SUG-103) cuando SugarType fue desplegado desde la bola flotante
     * antes de que Android creara CustomKeyboardApp: permite cambiar de capa y ocultar el panel.
     */
    private void handleLocalActionWithoutIme(String buttonId, GestureType gesture) {
        if (buttonId == null || gesture == null || configRepository == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
        if (activeLayout == null) {
            return;
        }
        LayerConfig currentLayer = resolveActiveLayerConfig(activeLayout);
        if (currentLayer == null) {
            return;
        }
        if (gesture == GestureType.CLICK
                && LayerConfig.TRACKPAD_SWITCH_BUTTON_ID.equals(buttonId)
                && currentLayer.isTrackpad()) {
            ActiveLayerController localController = new ActiveLayerController();
            localController.loadLayout(activeLayout);
            localController.switchToLayer(currentLayer.getId());
            if (localController.switchFromTrackpadToTarget()) {
                applyActiveLayer(localController.getActiveLayerId());
            }
            return;
        }
        KeyAction action = currentLayer.getAction(buttonId, gesture);
        if (action == null) {
            return;
        }
        if (action.getType() == ActionType.LAYER_SWITCH) {
            String targetLayerId = action.getValue() != null ? action.getValue().trim() : "";
            if (!targetLayerId.isEmpty() && activeLayout.findLayerById(targetLayerId) != null) {
                applyActiveLayer(targetLayerId);
            }
            return;
        }
        if (action.getType() == ActionType.HIDE_KEYBOARD) {
            hideButtons();
        }
    }

    private void applyActiveLayer(String layerId) {
        cancelKeyRepeat();
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        cancelActiveSwipeTrace();
        this.activeLayerId = layerId;
        this.mountedLayerId = layerId;
        if (configRepository == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
        LayerConfig targetLayer = resolveActiveLayerConfig(activeLayout);
        if (targetLayer != null && targetLayer.isTrackpad()) {
            hideEditSizeBar();
            setNormalButtonsVisibility(false);
            if (buttonsVisible) {
                showTrackpadViews(activeLayout, targetLayer);
            }
            return;
        }
        hideTrackpadViews();
        ArrayList<Integer> targetItems = extractNormalButtonIds(activeLayout, targetLayer);
        if (floatingButtons.isEmpty() || !targetItems.equals(currentItems)) {
            if (buttonsVisible) {
                updateButtons(targetItems, false);
            } else {
                removeAllFloatingViews();
                currentItems = targetItems;
            }
            return;
        }
        for (FloatingButtonEntry entry : floatingButtons) {
            String buttonId = entry.view.getButtonValue();
            ButtonConfig buttonConfig = findButtonForLayer(activeLayout, activeLayerId, buttonId);
            if (buttonConfig != null) {
                entry.params.x = buttonConfig.getX();
                entry.params.y = buttonConfig.getY();
                entry.baseLeftX = buttonConfig.getX();
            }
            entry.view.applyStyle(resolveButtonStyle(activeLayout, buttonId));
            entry.view.setSizeDp(resolveButtonSizeDp(activeLayout, buttonId));
            entry.view.refreshForLayer(activeLayout, activeLayerId);
            entry.baseWidthPx = entry.view.getBaseWidthPx();
            entry.suggestionAnchorEdge = resolveButtonSuggestionAnchorEdge(
                    activeLayout,
                    buttonId
            );
            applyModifierStateToView(entry.view);
            applySwipeTypingModeToView(entry.view);
            applyVoiceDictationListeningToView(entry.view);
            applySuggestionToEntry(entry, latestSuggestion, true);
            if (entry.view.getParent() != null && windowManager != null) {
                try {
                    windowManager.updateViewLayout(entry.view, entry.params);
                } catch (IllegalArgumentException e) {
                    // La vista ya fue desadjuntada.
                }
            }
        }
        if (buttonsVisible) {
            setNormalButtonsVisibility(true);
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
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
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
            applySuggestionToEntry(entry, safe, true);
        }
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            applySuggestionToTrackpadExtraEntry(entry, safe, true);
        }
    }

    private void applySuggestionToEntry(
            FloatingButtonEntry entry,
            String suggestion,
            boolean updateWindowManager
    ) {
        if (entry == null || entry.view == null) {
            return;
        }
        String safe = suggestion != null ? suggestion : "";
        entry.view.setSuggestionText(safe);
        syncSuggestionGeometry(
                entry.view,
                entry.params,
                entry.baseLeftX,
                entry.getBaseRightX(),
                entry.suggestionAnchorEdge,
                safe,
                updateWindowManager
        );
    }

    private void applySuggestionToTrackpadExtraEntry(
            TrackpadExtraButtonEntry entry,
            String suggestion,
            boolean updateWindowManager
    ) {
        if (entry == null || entry.view == null) {
            return;
        }
        String safe = suggestion != null ? suggestion : "";
        entry.view.setSuggestionText(safe);
        syncSuggestionGeometry(
                entry.view,
                entry.params,
                entry.baseLeftX,
                entry.getBaseRightX(),
                entry.suggestionAnchorEdge,
                safe,
                updateWindowManager
        );
    }

    private void syncSuggestionGeometry(
            StatefulButtonView view,
            WindowManager.LayoutParams params,
            int baseLeftX,
            int baseRightX,
            SuggestionAnchorEdge anchorEdge,
            String suggestion,
            boolean updateWindowManager
    ) {
        if (view == null || params == null) {
            return;
        }
        boolean useDynamic = SuggestionDisplayPolicy.shouldUseSuggestionPresentation(
                view.isSuggestionAction(),
                currentButtonState == StatefulButtonView.State.EDITING
        );
        if (!useDynamic) {
            boolean widthChanged = view.getDynamicWidthPx() != 0;
            if (widthChanged) {
                view.setDynamicWidthPx(0);
            }
            boolean xChanged = params.x != baseLeftX;
            if (xChanged) {
                params.x = baseLeftX;
            }
            if ((widthChanged || xChanged)
                    && updateWindowManager
                    && view.getParent() != null
                    && windowManager != null) {
                try {
                    windowManager.updateViewLayout(view, params);
                } catch (IllegalArgumentException e) {
                    // La vista ya fue desadjuntada.
                }
            }
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        int screenWidthPx = getResources().getDisplayMetrics().widthPixels;
        float textWidthPx = view.measureSuggestionTextWidthPx(suggestion);
        int newWidthPx = SuggestionDisplayPolicy.calculateDynamicWidthPx(
                textWidthPx,
                view.getBaseHeightPx(),
                screenWidthPx,
                density
        );
        int newX = SuggestionDisplayPolicy.calculateAnchoredX(
                baseLeftX,
                baseRightX,
                newWidthPx,
                screenWidthPx,
                anchorEdge != null ? anchorEdge : ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE
        );
        boolean widthChanged = view.getDynamicWidthPx() != newWidthPx;
        boolean xChanged = params.x != newX;
        if (widthChanged) {
            view.setDynamicWidthPx(newWidthPx);
        }
        if (xChanged) {
            params.x = newX;
        }
        if ((widthChanged || xChanged)
                && updateWindowManager
                && view.getParent() != null
                && windowManager != null) {
            try {
                windowManager.updateViewLayout(view, params);
            } catch (IllegalArgumentException e) {
                // La vista ya fue desadjuntada.
            }
        }
    }

    private SuggestionAnchorEdge resolveButtonSuggestionAnchorEdge(
            KeyboardLayoutConfig layout,
            String buttonId
    ) {
        if (layout == null || buttonId == null) {
            return ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE;
        }
        ButtonConfig button = findButtonForLayer(layout, activeLayerId, buttonId);
        return button != null
                ? button.getSuggestionAnchorEdge()
                : ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE;
    }

    /**
     * Sincroniza al instante el estado del modo trazo en todos los botones montados
     * y cancela cualquier repetición o fijado direccional activo al encenderlo (SUG-88).
     */
    static void updateSwipeTypingMode(boolean active) {
        latestSwipeTypingModeActive = active;
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        if (service == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.applySwipeTypingMode(active);
        } else {
            service.mainHandler.post(() -> service.applySwipeTypingMode(latestSwipeTypingModeActive));
        }
    }

    private void applySwipeTypingMode(boolean active) {
        this.swipeTypingModeActive = active;
        if (active) {
            if (activeRepeatDirection != StatefulButtonView.Direction.NONE) {
                cancelKeyRepeat();
            }
            cancelSwipeModifierHold();
            swipeModifierLocked = false;
        } else {
            cancelActiveSwipeTrace();
        }
        for (FloatingButtonEntry entry : floatingButtons) {
            applySwipeTypingModeToView(entry.view, active);
        }
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            applySwipeTypingModeToView(entry.view, active);
        }
    }

    /**
     * Sincroniza al instante el estado de escucha del dictado por voz en todos los botones montados.
     */
    static void updateVoiceDictationListening(boolean listening) {
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        boolean effectiveListening = service != null
                ? VoiceDictationPolicy.shouldAllowListeningInState(
                        listening,
                        service.currentButtonState == StatefulButtonView.State.EDITING
                )
                : listening;
        latestVoiceDictationListening = effectiveListening;
        if (service == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.applyVoiceDictationListening(effectiveListening);
        } else {
            service.mainHandler.post(() -> service.applyVoiceDictationListening(latestVoiceDictationListening));
        }
    }

    private void cancelVoiceDictationForEditing() {
        applyVoiceDictationListening(false);
        CustomKeyboardApp.cancelVoiceDictationOnEditing();
    }

    static void toggleClipboardPanel(ClipboardHistoryManager historyManager) {
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        if (service == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.toggleClipboardPanelInternal(historyManager);
        } else {
            service.mainHandler.post(() -> service.toggleClipboardPanelInternal(historyManager));
        }
    }

    static void closeClipboardPanel() {
        WeakReference<FloatingButtonService> ref = activeInstanceRef;
        FloatingButtonService service = (ref != null) ? ref.get() : null;
        if (service == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            service.hideClipboardPanel();
        } else {
            service.mainHandler.post(service::hideClipboardPanel);
        }
    }

    private void toggleClipboardPanelInternal(ClipboardHistoryManager historyManager) {
        if (currentButtonState == StatefulButtonView.State.EDITING || !buttonsVisible || windowManager == null) {
            hideClipboardPanel();
            return;
        }
        ClipboardHistoryManager resolvedManager = historyManager != null
                ? historyManager
                : new ClipboardHistoryManager(new SharedPrefsClipboardStorage(this));
        if (clipboardPanelController == null || clipboardPanelHistoryManager != resolvedManager) {
            hideClipboardPanel();
            clipboardPanelHistoryManager = resolvedManager;
            clipboardPanelController = new ClipboardPanelController(
                    this,
                    windowManager,
                    resolvedManager,
                    CustomKeyboardApp::commitClipboardText
            );
        }
        clipboardPanelController.toggle();
    }

    private void hideClipboardPanel() {
        if (clipboardPanelController != null) {
            clipboardPanelController.hide();
        }
    }

    private void applyVoiceDictationListening(boolean listening) {
        boolean effectiveListening = VoiceDictationPolicy.shouldAllowListeningInState(
                listening,
                currentButtonState == StatefulButtonView.State.EDITING
        );
        this.voiceDictationListening = effectiveListening;
        latestVoiceDictationListening = effectiveListening;
        for (FloatingButtonEntry entry : floatingButtons) {
            applyVoiceDictationListeningToView(entry.view, effectiveListening);
        }
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            applyVoiceDictationListeningToView(entry.view, effectiveListening);
        }
    }

    private void clearActiveSwipeTraceData() {
        swipeTraceActive = false;
        swipeTraceOriginButtonId = null;
        swipeTraceLayerId = null;
        swipeTraceMountGeneration = -1;
        swipeTraceButtonBounds.clear();
        swipeTracePoints.clear();
    }

    private void cancelActiveSwipeTrace() {
        clearActiveSwipeTraceData();
        removeSwipeTrailOverlayImmediate();
    }

    private boolean ensureSwipeTrailOverlayAttached() {
        if (windowManager == null
                || !buttonsVisible
                || currentButtonState != StatefulButtonView.State.WORKING) {
            return false;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            return false;
        }
        if (swipeTrailOverlayAttached
                && swipeTrailOverlayView != null
                && (swipeTrailOverlayView.getParent() != null || swipeTrailOverlayView.isAttachedToWindow())) {
            swipeTrailOverlayView.setVisibility(View.VISIBLE);
            return true;
        }
        if (swipeTrailOverlayView == null) {
            swipeTrailOverlayView = new SwipeTrailOverlayView(this);
            swipeTrailOverlayView.setOnTrailFinishedListener(this::removeSwipeTrailOverlayImmediate);
        }
        if (swipeTrailOverlayParams == null) {
            int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                    ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                    : WindowManager.LayoutParams.TYPE_PHONE;
            swipeTrailOverlayParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
            );
            swipeTrailOverlayParams.gravity = Gravity.TOP | Gravity.START;
            swipeTrailOverlayParams.x = 0;
            swipeTrailOverlayParams.y = 0;
            swipeTrailOverlayParams.windowAnimations = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                swipeTrailOverlayParams.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
        }
        swipeTrailOverlayView.setVisibility(View.VISIBLE);
        try {
            windowManager.addView(swipeTrailOverlayView, swipeTrailOverlayParams);
            swipeTrailOverlayAttached = true;
            return true;
        } catch (RuntimeException e) {
            swipeTrailOverlayAttached = false;
            return false;
        }
    }

    private void removeSwipeTrailOverlayImmediate() {
        if (swipeTrailOverlayView != null) {
            swipeTrailOverlayView.clearImmediate();
            removeViewSafelyImmediate(swipeTrailOverlayView);
        }
        swipeTrailOverlayAttached = false;
    }

    private void releaseSwipeTrailOverlay() {
        removeSwipeTrailOverlayImmediate();
        if (swipeTrailOverlayView != null) {
            swipeTrailOverlayView.setOnTrailFinishedListener(null);
            swipeTrailOverlayView = null;
        }
        swipeTrailOverlayParams = null;
    }

    private void prepareSwipeTraceSnapshot(
            String originButtonId,
            float startRawX,
            float startRawY,
            int expectedGeneration
    ) {
        cancelActiveSwipeTrace();
        if (originButtonId == null || originButtonId.trim().isEmpty()) {
            return;
        }
        swipeTraceOriginButtonId = originButtonId;
        swipeTraceLayerId = activeLayerId;
        swipeTraceMountGeneration = expectedGeneration;
        int[] location = new int[2];
        for (FloatingButtonEntry entry : floatingButtons) {
            StatefulButtonView view = entry.view;
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }
            int width = view.getWidth();
            int height = view.getHeight();
            if (width <= 0 || height <= 0) {
                continue;
            }
            // Hallazgo SUG-87: usar getLocationOnScreen() (no LayoutParams.y, que tiene desfase en HyperOS).
            view.getLocationOnScreen(location);
            swipeTraceButtonBounds.add(new SwipePathResolver.ButtonBounds(
                    view.getButtonValue(),
                    swipeTraceLayerId,
                    location[0],
                    location[1],
                    location[0] + width,
                    location[1] + height
            ));
        }
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            StatefulButtonView view = entry.view;
            if (view == null || view.getVisibility() != View.VISIBLE) {
                continue;
            }
            int width = view.getWidth();
            int height = view.getHeight();
            if (width <= 0 || height <= 0) {
                continue;
            }
            view.getLocationOnScreen(location);
            swipeTraceButtonBounds.add(new SwipePathResolver.ButtonBounds(
                    view.getButtonValue(),
                    swipeTraceLayerId,
                    location[0],
                    location[1],
                    location[0] + width,
                    location[1] + height
            ));
        }
        swipeTracePoints.add(new SwipePathResolver.TracePoint(startRawX, startRawY));
    }

    private void applySwipeTypingModeToView(StatefulButtonView view) {
        applySwipeTypingModeToView(view, swipeTypingModeActive);
    }

    private void applySwipeTypingModeToView(StatefulButtonView view, boolean active) {
        if (view == null) {
            return;
        }
        view.setSwipeTypingModeActive(active);
    }

    private void applyVoiceDictationListeningToView(StatefulButtonView view) {
        applyVoiceDictationListeningToView(view, voiceDictationListening);
    }

    private void applyVoiceDictationListeningToView(StatefulButtonView view, boolean listening) {
        if (view == null) {
            return;
        }
        view.setVoiceDictationListening(listening);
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
            LayerConfig targetLayer = resolveActiveLayerConfig(activeLayout);
            if (targetLayer != null && targetLayer.isTrackpad()) {
                setNormalButtonsVisibility(false);
                buttonsVisible = true;
                showTrackpadViews(activeLayout, targetLayer);
                return;
            }
            hideTrackpadViews();
            for (FloatingButtonEntry entry : floatingButtons) {
                String buttonId = entry.view.getButtonValue();
                ButtonConfig buttonConfig = findButtonForLayer(activeLayout, activeLayerId, buttonId);
                if (buttonConfig != null) {
                    entry.params.x = buttonConfig.getX();
                    entry.params.y = buttonConfig.getY();
                    entry.baseLeftX = buttonConfig.getX();
                }
                entry.view.setState(currentButtonState);
                entry.view.applyStyle(resolveButtonStyle(activeLayout, buttonId));
                entry.view.setSizeDp(resolveButtonSizeDp(activeLayout, buttonId));
                entry.view.refreshForLayer(activeLayout, activeLayerId);
                entry.baseWidthPx = entry.view.getBaseWidthPx();
                entry.suggestionAnchorEdge = resolveButtonSuggestionAnchorEdge(activeLayout, buttonId);
                applyModifierStateToView(entry.view);
                applySwipeTypingModeToView(entry.view);
                applyVoiceDictationListeningToView(entry.view);
                applySuggestionToEntry(entry, latestSuggestion, false);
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
            return;
        }
        updateButtons(items, animateEnter);
    }

    private void hideButtons() {
        boolean wasVisible = buttonsVisible;
        boolean wasTrackpadVisible = trackpadViewsVisible;
        buttonsVisible = false;
        visibilityTransitionGeneration++;
        final int exitGeneration = visibilityTransitionGeneration;
        cancelKeyRepeat();
        cancelModifierHold();
        modifierLockedOnHold = false;
        cancelSwipeModifierHold();
        swipeModifierLocked = false;
        cancelActiveSwipeTrace();
        cancelPendingMount();
        hideEditSizeBar();
        hideTrackpadViews();
        hideClipboardPanel();
        currentModifierStates.clear();
        swipeTypingModeActive = false;
        latestSwipeTypingModeActive = false;
        voiceDictationListening = false;
        latestVoiceDictationListening = false;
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
            entry.view.setSwipeTypingModeActive(false);
            entry.view.setVoiceDictationListening(false);
            entry.params.flags = flagsForState(currentButtonState, false);
            if (entry.view.getParent() != null) {
                windowManager.updateViewLayout(entry.view, entry.params);
            }
            if (animateExit && !wasTrackpadVisible) {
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
        cancelActiveSwipeTrace();
        releaseSwipeTrailOverlay();
        swipeTypingModeActive = false;
        latestSwipeTypingModeActive = false;
        voiceDictationListening = false;
        latestVoiceDictationListening = false;
        cancelPendingMount();
        hideEditSizeBar();
        hideTrackpadViews();
        hideClipboardPanel();
        for (FloatingButtonEntry entry : floatingButtons) {
            if (entry.view != null) {
                entry.view.setModifierPressed(false);
                entry.view.setSwipeTypingModeActive(false);
                entry.view.setVoiceDictationListening(false);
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

        KeyboardConfig preConfig = configRepository != null ? configRepository.load() : null;
        KeyboardLayoutConfig preLayout = resolveCurrentLayout(preConfig);
        boolean trackpadTarget = isTrackpadLayer(preLayout);
        if ((items == null || items.isEmpty()) && !trackpadTarget) {
            buttonsVisible = false;
            return;
        }

        final ArrayList<Integer> itemsToMount = items != null ? new ArrayList<>(items) : new ArrayList<>();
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
        LayerConfig targetLayer = resolveActiveLayerConfig(activeLayout);
        boolean trackpadActive = targetLayer != null && targetLayer.isTrackpad();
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
            applySwipeTypingModeToView(statefulButton);
            applyVoiceDictationListeningToView(statefulButton);
            // ************ FIN NUEVA MODIFICACIÓN CLAVE (CARGA DE TEXTO) ************

            // Esto asegura que el FrameLayout (padre) reciba los eventos táctiles
            // y no solo el Button (hijo).
            statefulButton.findViewById(R.id.stateful_button).setClickable(false);

            // PASO 3: Crear un WindowManager.LayoutParams para esta VISTA INDIVIDUAL.
            final WindowManager.LayoutParams individualParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layout_parms,
                flagsForState(initialState, !trackpadActive),
                PixelFormat.TRANSLUCENT
            );

            individualParams.gravity = Gravity.TOP | Gravity.START;
            individualParams.windowAnimations = 0;

            // ************ MODIFICACIÓN CLAVE (CARGA DE POSICIÓN) ************
            // Cargar posición guardada desde el repositorio o usar posición por defecto si no existe.
            ButtonConfig buttonConfig = findButtonForLayer(activeLayout, activeLayerId, buttonId);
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

            if (trackpadActive) {
                statefulButton.resetAnimationState();
                statefulButton.setVisibility(View.GONE);
            } else if (animateEnter) {
                statefulButton.prepareForEnterAnimation();
            } else {
                statefulButton.resetAnimationState();
            }

            FloatingButtonEntry entry = new FloatingButtonEntry(
                    statefulButton,
                    individualParams,
                    viewOrientation,
                    viewLayoutId,
                    savedX,
                    statefulButton.getBaseWidthPx(),
                    resolveButtonSuggestionAnchorEdge(activeLayout, buttonId)
            );
            applySuggestionToEntry(entry, latestSuggestion, false);

            // PASO 5: Añadir la vista al WindowManager. Esto crea la ventana flotante.
            windowManager.addView(statefulButton, individualParams);
            viewCreationCount++;

            // PASO 6: Rastrear la vista y sus parámetros para poder reutilizarla u ocultarla más tarde.
            floatingButtons.add(entry);

            if (!trackpadActive && animateEnter) {
                statefulButton.scheduleEnterAnimation(() -> ButtonAnimationPolicy.shouldStartEnter(
                        enterGeneration,
                        visibilityTransitionGeneration,
                        buttonsVisible
                ));
            }
        }

        currentItems = new ArrayList<>(items);
        if (trackpadActive) {
            buttonsVisible = true;
            showTrackpadViews(activeLayout, targetLayer);
        } else {
            hideTrackpadViews();
            buttonsVisible = !floatingButtons.isEmpty();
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
            private String touchLayerId = null;
            private boolean dragCancelledByRotation = false;
            private boolean isMoving = false; // Bandera para rastrear si realmente hubo arrastre.
            private boolean repeatEligibleOnDown = false;
            private boolean repeatStartedDuringTouch = false;
            private StatefulButtonView.Direction lastSwipeDirection = StatefulButtonView.Direction.NONE;
            private static final int MAX_CLICK_DURATION = 200;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!buttonsVisible) {
                    cancelKeyRepeat();
                    repeatStartedDuringTouch = false;
                    cancelModifierHold();
                    modifierLockedOnHold = false;
                    cancelSwipeModifierHold();
                    swipeModifierLocked = false;
                    cancelActiveSwipeTrace();
                    lastSwipeDirection = StatefulButtonView.Direction.NONE;
                    return false;
                }
                final StatefulButtonView.State state = currentButtonState;
                final String buttonId = (viewToDrag instanceof StatefulButtonView)
                        ? ((StatefulButtonView) viewToDrag).getButtonValue()
                        : String.valueOf(itemNumber);
                if (state == StatefulButtonView.State.WORKING
                        && swipeTraceActive
                        && !Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                    // Mientras dura un trazo en curso, ningún otro botón procesa toques ni escribe.
                    return true;
                }
                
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
                        touchLayerId = mountedLayerId;
                        dragCancelledByRotation = false;
                        isMoving = false; // Reiniciar la bandera
                        repeatEligibleOnDown = false;
                        repeatStartedDuringTouch = false;
                        lastSwipeDirection = StatefulButtonView.Direction.NONE;
                        cancelSwipeModifierHold();
                        swipeModifierLocked = false;
                        if (state == StatefulButtonView.State.WORKING
                                && viewToDrag instanceof StatefulButtonView) {
                            StatefulButtonView statefulView = (StatefulButtonView) viewToDrag;
                            boolean exemptFromSwipeTrace = statefulView.hasSwipeTypingModeAction()
                                    || statefulView.isSuggestionAction();
                            if (SwipeTypingPolicy.shouldStartSwipeTrace(
                                    swipeTypingModeActive,
                                    exemptFromSwipeTrace
                            )) {
                                prepareSwipeTraceSnapshot(
                                        buttonId,
                                        initialTouchX,
                                        initialTouchY,
                                        touchGeneration
                                );
                            } else {
                                cancelActiveSwipeTrace();
                            }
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
                            cancelActiveSwipeTrace();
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
                            float moveDeltaX = event.getRawX() - initialTouchX;
                            float moveDeltaY = event.getRawY() - initialTouchY;
                            boolean exceedsTouchSlop = Math.abs(moveDeltaX) > touchSlopPx
                                    || Math.abs(moveDeltaY) > touchSlopPx;
                            if (exceedsTouchSlop || isMoving || swipeModifierHoldRunnable != null) {
                                if (!isMoving) {
                                    isMoving = true; // El deslizamiento ha comenzado (para modo WORKING).
                                    if (keyRepeatStarted) {
                                        repeatStartedDuringTouch = true;
                                    }
                                    cancelKeyRepeat();
                                    cancelModifierHold();
                                }
                                boolean exemptFromSwipeTrace = (viewToDrag instanceof StatefulButtonView)
                                        && (((StatefulButtonView) viewToDrag).hasSwipeTypingModeAction()
                                                || ((StatefulButtonView) viewToDrag).isSuggestionAction());
                                if (!SwipeTypingPolicy.shouldAllowDirectionalSwipe(
                                        swipeTypingModeActive,
                                        exemptFromSwipeTrace
                                )) {
                                    cancelSwipeModifierHold();
                                    swipeModifierLocked = false;
                                    lastSwipeDirection = StatefulButtonView.Direction.NONE;
                                    if (!keyRepeatStarted
                                            && !repeatStartedDuringTouch
                                            && !modifierLockedOnHold
                                            && touchGeneration == mountGeneration
                                            && swipeTraceMountGeneration == touchGeneration
                                            && Objects.equals(buttonId, swipeTraceOriginButtonId)
                                            && Objects.equals(swipeTraceLayerId, activeLayerId)) {
                                        boolean justStartedTrace = !swipeTraceActive;
                                        swipeTraceActive = true;
                                        float rawX = event.getRawX();
                                        float rawY = event.getRawY();
                                        swipeTracePoints.add(new SwipePathResolver.TracePoint(rawX, rawY));
                                        if (justStartedTrace) {
                                            if (ensureSwipeTrailOverlayAttached() && swipeTrailOverlayView != null) {
                                                swipeTrailOverlayView.startTrail(initialTouchX, initialTouchY);
                                                swipeTrailOverlayView.addTrailPoint(rawX, rawY);
                                            }
                                        } else if (swipeTrailOverlayAttached && swipeTrailOverlayView != null) {
                                            swipeTrailOverlayView.addTrailPoint(rawX, rawY);
                                        }
                                    }
                                    return true;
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
                            // --- Lógica para WORKING: Click vs Hold vs Swipe vs Repetición ---
                            final boolean wasRepeatStarted = keyRepeatStarted || repeatStartedDuringTouch;
                            final boolean wasRepeatEligible = repeatEligibleOnDown;
                            repeatEligibleOnDown = false;
                            repeatStartedDuringTouch = false;
                            lastSwipeDirection = StatefulButtonView.Direction.NONE;
                            cancelKeyRepeat();

                            final boolean wasModifierLocked = modifierLockedOnHold;
                            modifierLockedOnHold = false;
                            cancelModifierHold();

                            final boolean wasSwipeModifierLocked = swipeModifierLocked;
                            swipeModifierLocked = false;
                            cancelSwipeModifierHold();

                            if (wasModifierLocked || wasSwipeModifierLocked) {
                                if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                                    cancelActiveSwipeTrace();
                                }
                                EstadoPrueba.suelta("sostener");
                                return true;
                            }

                            if (wasRepeatStarted) {
                                if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                                    cancelActiveSwipeTrace();
                                }
                                EstadoPrueba.suelta("repetir");
                                return true;
                            }

                            if (swipeTraceActive && Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                                if (touchGeneration == mountGeneration
                                        && swipeTraceMountGeneration == touchGeneration
                                        && Objects.equals(swipeTraceLayerId, activeLayerId)
                                        && swipeTypingModeActive) {
                                    float endRawX = event.getRawX();
                                    float endRawY = event.getRawY();
                                    swipeTracePoints.add(new SwipePathResolver.TracePoint(endRawX, endRawY));
                                    if (swipeTrailOverlayAttached && swipeTrailOverlayView != null) {
                                        swipeTrailOverlayView.addTrailPoint(endRawX, endRawY);
                                        swipeTrailOverlayView.finishTrail();
                                    }
                                    List<String> resolvedPath = SwipePathResolver.resolve(
                                            swipeTraceOriginButtonId,
                                            swipeTraceButtonBounds,
                                            swipeTraceLayerId,
                                            swipeTracePoints,
                                            swipeTraceEdgeInsetPx
                                    );
                                    EstadoPrueba.trazo(FloatingButtonService.this, resolvedPath);
                                    EstadoPrueba.suelta("trazo");
                                    CustomKeyboardApp.SwipeTraceResult traceResult =
                                            CustomKeyboardApp.dispatchSwipeTrace(resolvedPath, swipeTraceLayerId);
                                    if (ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                                            state,
                                            buttonsVisible,
                                            hapticFeedbackEnabled,
                                            traceResult == CustomKeyboardApp.SwipeTraceResult.COMMITTED
                                    )) {
                                        viewToDrag.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                                    }
                                    clearActiveSwipeTraceData();
                                } else {
                                    EstadoPrueba.cancela();
                                    cancelActiveSwipeTrace();
                                }
                                return true;
                            }
                            if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                                cancelActiveSwipeTrace();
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
                                    StatefulButtonView tapped = (StatefulButtonView) viewToDrag;
                                    if (CustomKeyboardApp.isServiceRunning()) {
                                        tapped.performClickAction();
                                    } else {
                                        handleLocalActionWithoutIme(tapped.getButtonValue(), GestureType.CLICK);
                                    }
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
                                    StatefulButtonView held = (StatefulButtonView) viewToDrag;
                                    if (CustomKeyboardApp.isServiceRunning()) {
                                        held.performHoldAction();
                                    } else {
                                        handleLocalActionWithoutIme(held.getButtonValue(), GestureType.HOLD);
                                    }
                                }
                                return true; // Consumir el evento de mantener presionado.
                            }
                            
                            // 3. Detección de Swipe (Deslizamiento)
                            boolean exemptFromSwipeTrace = (viewToDrag instanceof StatefulButtonView)
                                    && (((StatefulButtonView) viewToDrag).hasSwipeTypingModeAction()
                                            || ((StatefulButtonView) viewToDrag).isSuggestionAction());
                            if (isMoving
                                    && SwipeTypingPolicy.shouldAllowDirectionalSwipe(
                                            swipeTypingModeActive,
                                            exemptFromSwipeTrace
                                    )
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
                                        StatefulButtonView swiped = (StatefulButtonView) viewToDrag;
                                        if (CustomKeyboardApp.isServiceRunning()) {
                                            swiped.performSwipeAction(direction);
                                        } else {
                                            GestureType gesture = GestureType.fromName(direction.name());
                                            if (gesture != null) {
                                                handleLocalActionWithoutIme(swiped.getButtonValue(), gesture);
                                            }
                                        }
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
                                saveButtonPosition(itemNumber, viewParams.x, viewParams.y, viewOrientation, viewLayoutId, touchLayerId, touchGeneration);
                                FloatingButtonEntry draggedEntry = findFloatingButtonEntry(buttonId);
                                if (draggedEntry != null) {
                                    draggedEntry.baseLeftX = viewParams.x;
                                }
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
                        if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                            cancelActiveSwipeTrace();
                        }
                        repeatEligibleOnDown = false;
                        repeatStartedDuringTouch = false;
                        lastSwipeDirection = StatefulButtonView.Direction.NONE;
                        isMoving = false;
                        dragCancelledByRotation = false;
                        EstadoPrueba.cancela();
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
                || !buttonsVisible
                || !SwipeTypingPolicy.shouldAllowDirectionalRepeat(
                        swipeTypingModeActive,
                        buttonView.hasSwipeTypingModeAction()
                )) {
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
                || !buttonsVisible
                || !SwipeTypingPolicy.shouldAllowDirectionalModifierLock(
                        swipeTypingModeActive,
                        buttonView.hasSwipeTypingModeAction()
                )) {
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
            String targetLayerId,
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
        LayerConfig targetLayer = LayerManager.resolveLayer(activeLayout, targetLayerId);
        if (targetLayer != null && !targetLayer.isTrackpad()) {
            upsertButtonPositionInLayer(targetLayer, buttonId, x, y);
        } else {
            ButtonConfig button = activeLayout.findButtonById(buttonId);
            if (button != null) {
                button.setX(x);
                button.setY(y);
            } else {
                activeLayout.addButton(new ButtonConfig(buttonId, x, y));
            }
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

    private void clearAllEditSelectionHighlights() {
        for (FloatingButtonEntry entry : floatingButtons) {
            if (entry.view != null) {
                entry.view.setSelectedForEditing(false);
            }
        }
        if (trackpadPanelView != null) {
            trackpadPanelView.setSelectedForEditing(false);
        }
        if (trackpadSwitchButtonView != null) {
            trackpadSwitchButtonView.setSelectedForEditing(false);
        }
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            if (entry.view != null) {
                entry.view.setSelectedForEditing(false);
            }
        }
    }

    private void selectButtonForEditing(String buttonId) {
        if (currentButtonState != StatefulButtonView.State.EDITING || !buttonsVisible) {
            return;
        }
        FloatingButtonEntry target = findFloatingButtonEntry(buttonId);
        if (target == null) {
            return;
        }
        editSelectionTarget = EditSelectionTarget.NORMAL_BUTTON;
        selectedButtonId = buttonId;
        clearAllEditSelectionHighlights();
        target.view.setSelectedForEditing(true);
        showOrUpdateEditSizeBarForNormalButton(target);
    }

    private TrackpadExtraButtonEntry findTrackpadExtraButtonEntry(String buttonId) {
        if (buttonId == null) {
            return null;
        }
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            if (buttonId.equals(entry.buttonId)) {
                return entry;
            }
        }
        return null;
    }

    private void selectTrackpadExtraButtonForEditing(String buttonId) {
        if (currentButtonState != StatefulButtonView.State.EDITING
                || !buttonsVisible
                || !trackpadViewsVisible) {
            return;
        }
        TrackpadExtraButtonEntry target = findTrackpadExtraButtonEntry(buttonId);
        if (target == null) {
            return;
        }
        editSelectionTarget = EditSelectionTarget.TRACKPAD_EXTRA_BUTTON;
        selectedButtonId = buttonId;
        clearAllEditSelectionHighlights();
        target.view.setSelectedForEditing(true);
        showOrUpdateEditSizeBarForTrackpadExtraButton(target);
    }

    private void selectTrackpadPanelForEditing() {
        if (currentButtonState != StatefulButtonView.State.EDITING
                || !buttonsVisible
                || !trackpadPanelAttached
                || trackpadPanelView == null
                || trackpadPanelParams == null) {
            return;
        }
        editSelectionTarget = EditSelectionTarget.TRACKPAD_PANEL;
        selectedButtonId = null;
        clearAllEditSelectionHighlights();
        trackpadPanelView.setSelectedForEditing(true);
        showOrUpdateEditSizeBarForTrackpad();
    }

    private void selectTrackpadSwitchButtonForEditing() {
        if (currentButtonState != StatefulButtonView.State.EDITING
                || !buttonsVisible
                || !trackpadSwitchButtonAttached
                || trackpadSwitchButtonView == null
                || trackpadSwitchButtonParams == null) {
            return;
        }
        editSelectionTarget = EditSelectionTarget.TRACKPAD_SWITCH_BUTTON;
        selectedButtonId = null;
        clearAllEditSelectionHighlights();
        trackpadSwitchButtonView.setSelectedForEditing(true);
        showOrUpdateEditSizeBarForTrackpad();
    }

    private void positionEditSizeBarForBounds(int targetY, int targetHeightPx) {
        if (editSizeBarParams == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        int targetCenterY = targetY + (Math.max(0, targetHeightPx) / 2);

        boolean placeAtBottom = targetCenterY < (screenHeight / 2);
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

    private void positionEditSizeBarForTarget(FloatingButtonEntry target) {
        if (editSizeBarParams == null || target == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        int buttonPx = Math.round(target.view.getSizeDp() * density);
        positionEditSizeBarForBounds(target.params.y, buttonPx);
    }

    private void positionEditSizeBarForCurrentSelection() {
        if (editSelectionTarget == EditSelectionTarget.TRACKPAD_PANEL
                && trackpadPanelView != null
                && trackpadPanelParams != null) {
            positionEditSizeBarForBounds(trackpadPanelParams.y, trackpadPanelView.getPanelHeightPx());
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_SWITCH_BUTTON
                && trackpadSwitchButtonView != null
                && trackpadSwitchButtonParams != null) {
            float density = getResources().getDisplayMetrics().density;
            int btnPx = Math.round(trackpadSwitchButtonView.getSizeDp() * density);
            positionEditSizeBarForBounds(trackpadSwitchButtonParams.y, btnPx);
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_EXTRA_BUTTON && selectedButtonId != null) {
            TrackpadExtraButtonEntry target = findTrackpadExtraButtonEntry(selectedButtonId);
            if (target != null) {
                float density = getResources().getDisplayMetrics().density;
                int btnPx = Math.round(target.view.getSizeDp() * density);
                positionEditSizeBarForBounds(target.params.y, btnPx);
            }
        } else if (editSelectionTarget == EditSelectionTarget.NORMAL_BUTTON && selectedButtonId != null) {
            positionEditSizeBarForTarget(findFloatingButtonEntry(selectedButtonId));
        }
    }

    private void ensureEditSizeBarCreated() {
        if (editSizeBarView != null) {
            return;
        }
        editSizeBarView = LayoutInflater.from(this).inflate(
                R.layout.edit_size_bar,
                new FrameLayout(this),
                false
        );
        selectedButtonLabel = editSizeBarView.findViewById(R.id.textSelectedButton);
        sizeBadgeView = editSizeBarView.findViewById(R.id.textSizeBadge);
        sizeSeekBar = editSizeBarView.findViewById(R.id.seekBarButtonSize);
        editSizeAxisTabs = editSizeBarView.findViewById(R.id.editSizeAxisTabs);
        tabAxisWidth = editSizeBarView.findViewById(R.id.tabAxisWidth);
        tabAxisHeight = editSizeBarView.findViewById(R.id.tabAxisHeight);
        editSizeHintView = editSizeBarView.findViewById(R.id.textResizeHint);
        View minusButton = editSizeBarView.findViewById(R.id.buttonSizeMinus);
        View plusButton = editSizeBarView.findViewById(R.id.buttonSizePlus);
        View closeButton = editSizeBarView.findViewById(R.id.buttonCloseSizeBar);

        if (tabAxisWidth != null) {
            tabAxisWidth.setOnClickListener(v -> {
                if (trackpadResizeAxis != TrackpadResizeAxis.WIDTH) {
                    trackpadResizeAxis = TrackpadResizeAxis.WIDTH;
                    syncEditSizeBarControls();
                }
            });
        }
        if (tabAxisHeight != null) {
            tabAxisHeight.setOnClickListener(v -> {
                if (trackpadResizeAxis != TrackpadResizeAxis.HEIGHT) {
                    trackpadResizeAxis = TrackpadResizeAxis.HEIGHT;
                    syncEditSizeBarControls();
                }
            });
        }

        sizeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingSizeControls || !fromUser || editSelectionTarget == EditSelectionTarget.NONE) {
                    return;
                }
                applySizeFromSeekBarProgress(progress, false);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                // Sin acción al empezar a deslizar.
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (editSelectionTarget == EditSelectionTarget.NONE) {
                    return;
                }
                applySizeFromSeekBarProgress(seekBar.getProgress(), true);
            }
        });

        minusButton.setOnClickListener(v -> adjustSelectedSize(-SIZE_STEP_DP));
        plusButton.setOnClickListener(v -> adjustSelectedSize(SIZE_STEP_DP));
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
        positionEditSizeBarForCurrentSelection();
        windowManager.addView(editSizeBarView, editSizeBarParams);
    }

    private void showOrUpdateEditSizeBarForNormalButton(FloatingButtonEntry target) {
        if (currentButtonState != StatefulButtonView.State.EDITING || !buttonsVisible || target == null) {
            return;
        }
        editSizeBarGeneration = mountGeneration;
        editSizeBarOrientation = target.orientation;
        editSizeBarLayoutId = target.layoutId;
        editSizeBarLayerId = activeLayerId;
        ensureEditSizeBarCreated();
        positionEditSizeBarForTarget(target);
        syncEditSizeBarControls();
    }

    private void showOrUpdateEditSizeBarForTrackpad() {
        if (currentButtonState != StatefulButtonView.State.EDITING || !buttonsVisible) {
            return;
        }
        editSizeBarGeneration = mountGeneration;
        editSizeBarOrientation = trackpadMountedOrientation;
        editSizeBarLayoutId = trackpadMountedLayoutId;
        editSizeBarLayerId = trackpadMountedLayerId;
        ensureEditSizeBarCreated();
        positionEditSizeBarForCurrentSelection();
        syncEditSizeBarControls();
    }

    private void showOrUpdateEditSizeBarForTrackpadExtraButton(TrackpadExtraButtonEntry target) {
        if (currentButtonState != StatefulButtonView.State.EDITING || !buttonsVisible || target == null) {
            return;
        }
        editSizeBarGeneration = mountGeneration;
        editSizeBarOrientation = trackpadMountedOrientation;
        editSizeBarLayoutId = trackpadMountedLayoutId;
        editSizeBarLayerId = trackpadMountedLayerId;
        ensureEditSizeBarCreated();
        positionEditSizeBarForCurrentSelection();
        syncEditSizeBarControls();
    }

    private void styleAxisTab(TextView tab, boolean active) {
        if (tab == null) {
            return;
        }
        float density = getResources().getDisplayMetrics().density;
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(8f * density);
        if (active) {
            bg.setColor(0xFF6750A4);
            bg.setStroke(Math.max(1, Math.round(density)), 0xFF6750A4);
            tab.setTextColor(0xFFFFFFFF);
        } else {
            bg.setColor(0xFFF7F7F9);
            bg.setStroke(Math.max(1, Math.round(density)), 0xFFD5DBE3);
            tab.setTextColor(0xFF1C1B1F);
        }
        tab.setBackground(bg);
    }

    private int resolveTrackpadMaxWidthDp() {
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        int screenWidthDp = Math.round(getResources().getDisplayMetrics().widthPixels / density);
        int screenBound = Math.max(TrackpadPanelConfig.MIN_WIDTH_DP, screenWidthDp - 16);
        return Math.min(TrackpadPanelConfig.MAX_WIDTH_DP, screenBound);
    }

    private int resolveTrackpadMaxHeightDp() {
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        int screenHeightDp = Math.round(getResources().getDisplayMetrics().heightPixels / density);
        int screenBound = Math.max(TrackpadPanelConfig.MIN_HEIGHT_DP, screenHeightDp - 48);
        return Math.min(TrackpadPanelConfig.MAX_HEIGHT_DP, screenBound);
    }

    private void syncEditSizeBarControls() {
        if (editSizeBarView == null || sizeSeekBar == null || selectedButtonLabel == null || sizeBadgeView == null) {
            return;
        }
        updatingSizeControls = true;
        if (editSelectionTarget == EditSelectionTarget.TRACKPAD_PANEL && trackpadPanelView != null) {
            if (editSizeAxisTabs != null) {
                editSizeAxisTabs.setVisibility(View.VISIBLE);
            }
            styleAxisTab(tabAxisWidth, trackpadResizeAxis == TrackpadResizeAxis.WIDTH);
            styleAxisTab(tabAxisHeight, trackpadResizeAxis == TrackpadResizeAxis.HEIGHT);
            int widthDp = trackpadPanelView.getPanelWidthDp();
            int heightDp = trackpadPanelView.getPanelHeightDp();
            selectedButtonLabel.setText(R.string.trackpad_panel_edit_title);
            sizeBadgeView.setText(getString(R.string.trackpad_panel_size_format, widthDp, heightDp));
            if (editSizeHintView != null) {
                editSizeHintView.setText(R.string.edit_size_trackpad_hint);
            }
            if (trackpadResizeAxis == TrackpadResizeAxis.WIDTH) {
                int maxW = resolveTrackpadMaxWidthDp();
                sizeSeekBar.setMax(Math.max(1, maxW - TrackpadPanelConfig.MIN_WIDTH_DP));
                sizeSeekBar.setProgress(Math.max(0, Math.min(sizeSeekBar.getMax(), widthDp - TrackpadPanelConfig.MIN_WIDTH_DP)));
            } else {
                int maxH = resolveTrackpadMaxHeightDp();
                sizeSeekBar.setMax(Math.max(1, maxH - TrackpadPanelConfig.MIN_HEIGHT_DP));
                sizeSeekBar.setProgress(Math.max(0, Math.min(sizeSeekBar.getMax(), heightDp - TrackpadPanelConfig.MIN_HEIGHT_DP)));
            }
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_SWITCH_BUTTON && trackpadSwitchButtonView != null) {
            if (editSizeAxisTabs != null) {
                editSizeAxisTabs.setVisibility(View.GONE);
            }
            int clampedSizeDp = ButtonConfig.clampSizeDp(trackpadSwitchButtonView.getSizeDp());
            selectedButtonLabel.setText(R.string.trackpad_switch_button_edit_title);
            sizeBadgeView.setText(getString(R.string.edit_size_dp_value, clampedSizeDp));
            if (editSizeHintView != null) {
                editSizeHintView.setText(R.string.edit_size_trackpad_hint);
            }
            sizeSeekBar.setMax(ButtonConfig.MAX_SIZE_DP - ButtonConfig.MIN_SIZE_DP);
            sizeSeekBar.setProgress(clampedSizeDp - ButtonConfig.MIN_SIZE_DP);
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_EXTRA_BUTTON && selectedButtonId != null) {
            TrackpadExtraButtonEntry target = findTrackpadExtraButtonEntry(selectedButtonId);
            if (target != null) {
                if (editSizeAxisTabs != null) {
                    editSizeAxisTabs.setVisibility(View.GONE);
                }
                int clampedSizeDp = ButtonConfig.clampSizeDp(target.view.getSizeDp());
                selectedButtonLabel.setText(getString(R.string.edit_size_selected_button, selectedButtonId));
                sizeBadgeView.setText(getString(R.string.edit_size_dp_value, clampedSizeDp));
                if (editSizeHintView != null) {
                    editSizeHintView.setText(R.string.edit_size_hint);
                }
                sizeSeekBar.setMax(ButtonConfig.MAX_SIZE_DP - ButtonConfig.MIN_SIZE_DP);
                sizeSeekBar.setProgress(clampedSizeDp - ButtonConfig.MIN_SIZE_DP);
            }
        } else if (editSelectionTarget == EditSelectionTarget.NORMAL_BUTTON && selectedButtonId != null) {
            FloatingButtonEntry target = findFloatingButtonEntry(selectedButtonId);
            if (target != null) {
                if (editSizeAxisTabs != null) {
                    editSizeAxisTabs.setVisibility(View.GONE);
                }
                int clampedSizeDp = ButtonConfig.clampSizeDp(target.view.getSizeDp());
                selectedButtonLabel.setText(getString(R.string.edit_size_selected_button, selectedButtonId));
                sizeBadgeView.setText(getString(R.string.edit_size_dp_value, clampedSizeDp));
                if (editSizeHintView != null) {
                    editSizeHintView.setText(R.string.edit_size_hint);
                }
                sizeSeekBar.setMax(ButtonConfig.MAX_SIZE_DP - ButtonConfig.MIN_SIZE_DP);
                sizeSeekBar.setProgress(clampedSizeDp - ButtonConfig.MIN_SIZE_DP);
            }
        }
        updatingSizeControls = false;
    }

    private void applySizeFromSeekBarProgress(int progress, boolean persist) {
        if (editSelectionTarget == EditSelectionTarget.TRACKPAD_PANEL && trackpadPanelView != null) {
            if (trackpadResizeAxis == TrackpadResizeAxis.WIDTH) {
                int requested = Math.min(resolveTrackpadMaxWidthDp(), TrackpadPanelConfig.MIN_WIDTH_DP + progress);
                applyTrackpadPanelSize(requested, trackpadPanelView.getPanelHeightDp(), persist);
            } else {
                int requested = Math.min(resolveTrackpadMaxHeightDp(), TrackpadPanelConfig.MIN_HEIGHT_DP + progress);
                applyTrackpadPanelSize(trackpadPanelView.getPanelWidthDp(), requested, persist);
            }
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_SWITCH_BUTTON) {
            int newSizeDp = ButtonConfig.clampSizeDp(ButtonConfig.MIN_SIZE_DP + progress);
            applyTrackpadSwitchButtonSize(newSizeDp, persist);
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_EXTRA_BUTTON && selectedButtonId != null) {
            int newSizeDp = ButtonConfig.clampSizeDp(ButtonConfig.MIN_SIZE_DP + progress);
            applyTrackpadExtraButtonSize(newSizeDp, persist);
        } else if (editSelectionTarget == EditSelectionTarget.NORMAL_BUTTON && selectedButtonId != null) {
            int newSizeDp = ButtonConfig.clampSizeDp(ButtonConfig.MIN_SIZE_DP + progress);
            applySelectedButtonSize(newSizeDp, persist);
        }
    }

    private void adjustSelectedSize(int deltaDp) {
        if (currentButtonState != StatefulButtonView.State.EDITING) {
            return;
        }
        if (editSelectionTarget == EditSelectionTarget.TRACKPAD_PANEL && trackpadPanelView != null) {
            if (trackpadResizeAxis == TrackpadResizeAxis.WIDTH) {
                int requested = Math.min(
                        resolveTrackpadMaxWidthDp(),
                        TrackpadPanelConfig.clampWidthDp(trackpadPanelView.getPanelWidthDp() + deltaDp)
                );
                applyTrackpadPanelSize(requested, trackpadPanelView.getPanelHeightDp(), true);
            } else {
                int requested = Math.min(
                        resolveTrackpadMaxHeightDp(),
                        TrackpadPanelConfig.clampHeightDp(trackpadPanelView.getPanelHeightDp() + deltaDp)
                );
                applyTrackpadPanelSize(trackpadPanelView.getPanelWidthDp(), requested, true);
            }
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_SWITCH_BUTTON && trackpadSwitchButtonView != null) {
            int newSizeDp = ButtonConfig.clampSizeDp(trackpadSwitchButtonView.getSizeDp() + deltaDp);
            applyTrackpadSwitchButtonSize(newSizeDp, true);
        } else if (editSelectionTarget == EditSelectionTarget.TRACKPAD_EXTRA_BUTTON && selectedButtonId != null) {
            TrackpadExtraButtonEntry target = findTrackpadExtraButtonEntry(selectedButtonId);
            if (target == null) {
                return;
            }
            int newSizeDp = ButtonConfig.clampSizeDp(target.view.getSizeDp() + deltaDp);
            applyTrackpadExtraButtonSize(newSizeDp, true);
        } else if (editSelectionTarget == EditSelectionTarget.NORMAL_BUTTON && selectedButtonId != null) {
            FloatingButtonEntry target = findFloatingButtonEntry(selectedButtonId);
            if (target == null) {
                return;
            }
            int newSizeDp = ButtonConfig.clampSizeDp(target.view.getSizeDp() + deltaDp);
            applySelectedButtonSize(newSizeDp, true);
        }
    }

    private void applyTrackpadPanelSize(int requestedWidthDp, int requestedHeightDp, boolean persist) {
        if (currentButtonState != StatefulButtonView.State.EDITING
                || editSelectionTarget != EditSelectionTarget.TRACKPAD_PANEL
                || editSizeBarGeneration != mountGeneration
                || trackpadPanelView == null
                || trackpadPanelParams == null) {
            return;
        }
        int newWidthDp = Math.min(resolveTrackpadMaxWidthDp(), TrackpadPanelConfig.clampWidthDp(requestedWidthDp));
        int newHeightDp = Math.min(resolveTrackpadMaxHeightDp(), TrackpadPanelConfig.clampHeightDp(requestedHeightDp));
        int oldWidthPx = trackpadPanelView.getPanelWidthPx();
        int oldHeightPx = trackpadPanelView.getPanelHeightPx();

        trackpadPanelView.setPanelSizeDp(newWidthDp, newHeightDp);
        int newWidthPx = trackpadPanelView.getPanelWidthPx();
        int newHeightPx = trackpadPanelView.getPanelHeightPx();

        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int screenHeight = getResources().getDisplayMetrics().heightPixels;
        trackpadPanelParams.width = newWidthPx;
        trackpadPanelParams.height = newHeightPx;
        trackpadPanelParams.x = TrackpadPointerController.clampViewPosition(
                trackpadPanelParams.x - ((newWidthPx - oldWidthPx) / 2),
                newWidthPx,
                screenWidth
        );
        trackpadPanelParams.y = TrackpadPointerController.clampViewPosition(
                trackpadPanelParams.y - ((newHeightPx - oldHeightPx) / 2),
                newHeightPx,
                screenHeight
        );
        if (trackpadPanelView.getParent() != null && windowManager != null) {
            windowManager.updateViewLayout(trackpadPanelView, trackpadPanelParams);
        }
        updateTrackpadEdgeStripLayout();
        syncEditSizeBarControls();
        if (persist) {
            saveTrackpadPanelGeometry(
                    trackpadPanelParams.x,
                    trackpadPanelParams.y,
                    newWidthDp,
                    newHeightDp,
                    editSizeBarOrientation,
                    editSizeBarLayoutId,
                    editSizeBarLayerId,
                    editSizeBarGeneration
            );
        }
    }

    private void applyTrackpadSwitchButtonSize(int requestedSizeDp, boolean persist) {
        if (currentButtonState != StatefulButtonView.State.EDITING
                || editSelectionTarget != EditSelectionTarget.TRACKPAD_SWITCH_BUTTON
                || editSizeBarGeneration != mountGeneration
                || trackpadSwitchButtonView == null
                || trackpadSwitchButtonParams == null) {
            return;
        }
        int oldSizeDp = trackpadSwitchButtonView.getSizeDp();
        int newSizeDp = ButtonConfig.clampSizeDp(requestedSizeDp);
        if (newSizeDp != oldSizeDp) {
            float density = getResources().getDisplayMetrics().density;
            int oldSizePx = Math.round(oldSizeDp * density);
            int newSizePx = Math.round(newSizeDp * density);
            int screenWidth = getResources().getDisplayMetrics().widthPixels;
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            trackpadSwitchButtonParams.x = TrackpadPointerController.clampViewPosition(
                    trackpadSwitchButtonParams.x - ((newSizePx - oldSizePx) / 2),
                    newSizePx,
                    screenWidth
            );
            trackpadSwitchButtonParams.y = TrackpadPointerController.clampViewPosition(
                    trackpadSwitchButtonParams.y - ((newSizePx - oldSizePx) / 2),
                    newSizePx,
                    screenHeight
            );
            trackpadSwitchButtonView.setSizeDp(newSizeDp);
            if (trackpadSwitchButtonView.getParent() != null && windowManager != null) {
                windowManager.updateViewLayout(trackpadSwitchButtonView, trackpadSwitchButtonParams);
            }
        }
        syncEditSizeBarControls();
        if (persist) {
            saveTrackpadSwitchButtonGeometry(
                    trackpadSwitchButtonParams.x,
                    trackpadSwitchButtonParams.y,
                    newSizeDp,
                    editSizeBarOrientation,
                    editSizeBarLayoutId,
                    editSizeBarLayerId,
                    editSizeBarGeneration
            );
        }
    }

    private void applyTrackpadExtraButtonSize(int requestedSizeDp, boolean persist) {
        if (currentButtonState != StatefulButtonView.State.EDITING
                || editSelectionTarget != EditSelectionTarget.TRACKPAD_EXTRA_BUTTON
                || selectedButtonId == null
                || editSizeBarGeneration != mountGeneration) {
            return;
        }
        TrackpadExtraButtonEntry target = findTrackpadExtraButtonEntry(selectedButtonId);
        if (target == null) {
            return;
        }

        int oldSizeDp = target.view.getSizeDp();
        int newSizeDp = ButtonConfig.clampSizeDp(requestedSizeDp);
        if (newSizeDp != oldSizeDp) {
            float density = getResources().getDisplayMetrics().density;
            boolean isSuggestion = target.view.isSuggestionAction();
            int oldWidthPx = Math.round(
                    SuggestionDisplayPolicy.calculateButtonWidthDp(oldSizeDp, isSuggestion) * density
            );
            int newWidthPx = Math.round(
                    SuggestionDisplayPolicy.calculateButtonWidthDp(newSizeDp, isSuggestion) * density
            );
            int oldHeightPx = Math.round(oldSizeDp * density);
            int newHeightPx = Math.round(newSizeDp * density);
            int screenWidth = Math.max(1, getResources().getDisplayMetrics().widthPixels);
            int screenHeight = Math.max(1, getResources().getDisplayMetrics().heightPixels);

            target.params.x = TrackpadPointerController.clampViewPosition(
                    target.params.x - ((newWidthPx - oldWidthPx) / 2),
                    newWidthPx,
                    screenWidth
            );
            target.params.y = TrackpadPointerController.clampViewPosition(
                    target.params.y - ((newHeightPx - oldHeightPx) / 2),
                    newHeightPx,
                    screenHeight
            );
            target.view.setSizeDp(newSizeDp);
            target.baseLeftX = target.params.x;
            target.baseWidthPx = target.view.getBaseWidthPx() > 0
                    ? target.view.getBaseWidthPx()
                    : newWidthPx;
            if (target.view.getParent() != null && windowManager != null) {
                windowManager.updateViewLayout(target.view, target.params);
            }
            applySuggestionToTrackpadExtraEntry(target, latestSuggestion, true);
        }

        syncEditSizeBarControls();
        if (persist) {
            saveTrackpadExtraButtonGeometry(
                    selectedButtonId,
                    target.params.x,
                    target.params.y,
                    newSizeDp,
                    editSizeBarOrientation,
                    editSizeBarLayoutId,
                    editSizeBarLayerId,
                    editSizeBarGeneration
            );
        }
    }

    private void saveTrackpadExtraButtonGeometry(
            String buttonId,
            int x,
            int y,
            int sizeDp,
            Orientation targetOrientation,
            String targetLayoutId,
            String targetLayerId,
            int expectedGeneration
    ) {
        if (configRepository == null
                || buttonId == null
                || LayerConfig.TRACKPAD_SWITCH_BUTTON_ID.equals(buttonId)
                || targetOrientation == null
                || targetLayerId == null
                || expectedGeneration != mountGeneration) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = LayoutManager.resolveLayout(config, targetOrientation, targetLayoutId);
        if (activeLayout == null) {
            return;
        }
        LayerConfig layer = activeLayout.findLayerById(targetLayerId);
        if (layer == null || !layer.isTrackpad()) {
            return;
        }
        int clampedSizeDp = ButtonConfig.clampSizeDp(sizeDp);
        ArrayList<ButtonConfig> updated = new ArrayList<>();
        boolean found = false;
        for (ButtonConfig existing : layer.getTrackpadButtons()) {
            if (existing == null) {
                continue;
            }
            if (buttonId.equals(existing.getId())) {
                existing.setX(x);
                existing.setY(y);
                existing.setSizeDp(clampedSizeDp);
                found = true;
            }
            updated.add(existing);
        }
        if (found && LayerManager.updateTrackpadButtons(activeLayout, targetLayerId, updated)) {
            configRepository.save(config);
        }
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
            boolean isSuggestion = target.view.isSuggestionAction();
            int oldWidthPx = Math.round(
                    SuggestionDisplayPolicy.calculateButtonWidthDp(oldSizeDp, isSuggestion) * density
            );
            int newWidthPx = Math.round(
                    SuggestionDisplayPolicy.calculateButtonWidthDp(newSizeDp, isSuggestion) * density
            );
            int oldHeightPx = Math.round(oldSizeDp * density);
            int newHeightPx = Math.round(newSizeDp * density);
            int deltaHalfWidthPx = (newWidthPx - oldWidthPx) / 2;
            int deltaHalfHeightPx = (newHeightPx - oldHeightPx) / 2;

            target.params.x = Math.max(0, target.params.x - deltaHalfWidthPx);
            target.params.y = Math.max(0, target.params.y - deltaHalfHeightPx);
            target.view.setSizeDp(newSizeDp);
            target.baseLeftX = target.params.x;
            target.baseWidthPx = target.view.getBaseWidthPx();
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
                    editSizeBarLayerId,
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
            String targetLayerId,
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
        LayerConfig targetLayer = LayerManager.resolveLayer(activeLayout, targetLayerId);
        if (targetLayer != null && !targetLayer.isTrackpad()) {
            upsertButtonSizeAndPositionInLayer(targetLayer, buttonId, clampedSizeDp, x, y);
        } else {
            ButtonConfig button = activeLayout.findButtonById(buttonId);
            if (button != null) {
                button.setSizeDp(clampedSizeDp);
                button.setX(x);
                button.setY(y);
            } else {
                activeLayout.addButton(new ButtonConfig(buttonId, x, y, clampedSizeDp, clampedSizeDp, null));
            }
        }
        configRepository.save(config);
    }

    private void hideEditSizeBar() {
        selectedButtonId = null;
        editSelectionTarget = EditSelectionTarget.NONE;
        editSizeBarGeneration = -1;
        editSizeBarOrientation = null;
        editSizeBarLayoutId = null;
        editSizeBarLayerId = null;
        clearAllEditSelectionHighlights();
        if (editSizeBarView != null) {
            removeViewSafelyImmediate(editSizeBarView);
            editSizeBarView = null;
            editSizeBarParams = null;
            selectedButtonLabel = null;
            sizeBadgeView = null;
            sizeSeekBar = null;
            editSizeAxisTabs = null;
            tabAxisWidth = null;
            tabAxisHeight = null;
            editSizeHintView = null;
        }
    }

    private void showTrackpadViews(KeyboardLayoutConfig layout, LayerConfig layer) {
        hideTrackpadViews();
        if (windowManager == null || layout == null || layer == null || !layer.isTrackpad()) {
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            return;
        }
        ensureRealTimeDragController();
        if (shizukuDragClient != null) {
            shizukuDragClient.prepare();
        }

        int screenWidth = Math.max(1, getResources().getDisplayMetrics().widthPixels);
        int screenHeight = Math.max(1, getResources().getDisplayMetrics().heightPixels);
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        int overlayType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;

        Orientation viewOrientation = layout.getOrientation();
        String viewLayoutId = layout.getId();
        String viewLayerId = layer.getId();
        trackpadMountedOrientation = viewOrientation;
        trackpadMountedLayoutId = viewLayoutId;
        trackpadMountedLayerId = viewLayerId;

        // 1. Panel táctil traslúcido
        TrackpadPanelConfig panelConfig = layer.getTrackpadPanel() != null
                ? layer.getTrackpadPanel()
                : TrackpadPanelConfig.defaultConfig();
        int clampedPanelWidthDp = Math.min(
                resolveTrackpadMaxWidthDp(),
                TrackpadPanelConfig.clampWidthDp(panelConfig.getWidthDp())
        );
        int clampedPanelHeightDp = Math.min(
                resolveTrackpadMaxHeightDp(),
                TrackpadPanelConfig.clampHeightDp(panelConfig.getHeightDp())
        );
        TrackpadPanelView panelView = new TrackpadPanelView(this);
        panelView.setState(currentButtonState);
        panelView.applyStyle(layout.getDefaultStyle());
        panelView.setPanelSizeDp(clampedPanelWidthDp, clampedPanelHeightDp);
        panelView.setSelectedForEditing(false);

        int panelW = panelView.getPanelWidthPx();
        int panelH = panelView.getPanelHeightPx();
        WindowManager.LayoutParams panelParams = new WindowManager.LayoutParams(
                panelW,
                panelH,
                overlayType,
                flagsForState(currentButtonState, true),
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.START;
        panelParams.windowAnimations = 0;
        panelParams.x = TrackpadPointerController.clampViewPosition(panelConfig.getX(), panelW, screenWidth);
        panelParams.y = TrackpadPointerController.clampViewPosition(panelConfig.getY(), panelH, screenHeight);
        setupTrackpadPanelTouchListener(panelView, panelParams, viewOrientation, viewLayoutId, viewLayerId);

        // 0. Franja invisible exterior detrás del panel y del botón de capa (SUG-114)
        trackpadEdgeStripDp = configRepository != null
                ? configRepository.load().getTrackpadEdgeStripDp()
                : KeyboardConfig.DEFAULT_TRACKPAD_EDGE_STRIP_DP;
        int stripWidthPx = Math.max(0, Math.round(trackpadEdgeStripDp * density));
        int[] stripBounds = TrackpadPointerController.computeEdgeStripBounds(
                panelParams.x,
                panelParams.y,
                panelW,
                panelH,
                stripWidthPx,
                screenWidth,
                screenHeight
        );
        TrackpadEdgeStripView stripView = new TrackpadEdgeStripView(this);
        setupTrackpadEdgeStripTouchListener(stripView);
        WindowManager.LayoutParams stripParams = new WindowManager.LayoutParams(
                stripBounds[2],
                stripBounds[3],
                overlayType,
                flagsForState(currentButtonState, true),
                PixelFormat.TRANSLUCENT
        );
        stripParams.gravity = Gravity.TOP | Gravity.START;
        stripParams.windowAnimations = 0;
        stripParams.x = stripBounds[0];
        stripParams.y = stripBounds[1];

        try {
            windowManager.addView(stripView, stripParams);
            trackpadEdgeStripView = stripView;
            trackpadEdgeStripParams = stripParams;
            trackpadEdgeStripAttached = true;
            viewCreationCount++;
        } catch (RuntimeException e) {
            hideTrackpadViews();
            return;
        }

        try {
            windowManager.addView(panelView, panelParams);
            trackpadPanelView = panelView;
            trackpadPanelParams = panelParams;
            trackpadPanelAttached = true;
            viewCreationCount++;
        } catch (RuntimeException e) {
            hideTrackpadViews();
            return;
        }

        // 2. Botón único de cambio de capa
        ButtonConfig switchConfig = layer.getTrackpadSwitchButton() != null
                ? layer.getTrackpadSwitchButton()
                : LayerConfig.defaultTrackpadSwitchButton();
        String switchButtonId = switchConfig.getId();
        StatefulButtonView switchView = new StatefulButtonView(this, switchButtonId, currentButtonState);
        switchView.applyStyle(layout.resolveStyle(switchConfig));
        int switchSizeDp = ButtonConfig.clampSizeDp(switchConfig.getSizeDp());
        switchView.setSizeDp(switchSizeDp);
        refreshTrackpadSwitchButtonView(switchView, layout, layer);
        View innerButton = switchView.findViewById(R.id.stateful_button);
        if (innerButton != null) {
            innerButton.setClickable(false);
        }

        int switchSizePx = Math.max(1, Math.round(switchSizeDp * density));
        WindowManager.LayoutParams switchParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayType,
                flagsForState(currentButtonState, true),
                PixelFormat.TRANSLUCENT
        );
        switchParams.gravity = Gravity.TOP | Gravity.START;
        switchParams.windowAnimations = 0;
        switchParams.x = TrackpadPointerController.clampViewPosition(switchConfig.getX(), switchSizePx, screenWidth);
        switchParams.y = TrackpadPointerController.clampViewPosition(switchConfig.getY(), switchSizePx, screenHeight);
        setupTrackpadSwitchTouchListener(switchView, switchParams, viewOrientation, viewLayoutId, viewLayerId);

        try {
            windowManager.addView(switchView, switchParams);
            trackpadSwitchButtonView = switchView;
            trackpadSwitchButtonParams = switchParams;
            trackpadSwitchButtonAttached = true;
            viewCreationCount++;
        } catch (RuntimeException e) {
            hideTrackpadViews();
            return;
        }

        // 2b. Botones normales propios de la capa Trackpad (SUG-117)
        for (ButtonConfig extraConfig : layer.getTrackpadButtons()) {
            if (extraConfig == null
                    || LayerConfig.TRACKPAD_SWITCH_BUTTON_ID.equals(extraConfig.getId())) {
                continue;
            }
            String extraId = extraConfig.getId();
            StatefulButtonView extraView = new StatefulButtonView(this, extraId, currentButtonState);
            extraView.applyStyle(layout.resolveStyle(extraConfig));
            int extraSizeDp = ButtonConfig.clampSizeDp(extraConfig.getSizeDp());
            extraView.setSizeDp(extraSizeDp);
            extraView.refreshForLayer(layout, layer.getId());
            applyModifierStateToView(extraView);
            applySwipeTypingModeToView(extraView);
            applyVoiceDictationListeningToView(extraView);
            View extraInner = extraView.findViewById(R.id.stateful_button);
            if (extraInner != null) {
                extraInner.setClickable(false);
            }

            int extraHeightPx = Math.max(1, Math.round(extraSizeDp * density));
            int extraWidthPx = extraView.getBaseWidthPx() > 0
                    ? extraView.getBaseWidthPx()
                    : extraHeightPx;
            WindowManager.LayoutParams extraParams = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    overlayType,
                    flagsForState(currentButtonState, true),
                    PixelFormat.TRANSLUCENT
            );
            extraParams.gravity = Gravity.TOP | Gravity.START;
            extraParams.windowAnimations = 0;
            int baseLeftX = TrackpadPointerController.clampViewPosition(
                    extraConfig.getX(),
                    extraWidthPx,
                    screenWidth
            );
            extraParams.x = baseLeftX;
            extraParams.y = TrackpadPointerController.clampViewPosition(
                    extraConfig.getY(),
                    extraHeightPx,
                    screenHeight
            );
            TrackpadExtraButtonEntry extraEntry = new TrackpadExtraButtonEntry(
                    extraView,
                    extraParams,
                    extraId,
                    baseLeftX,
                    extraWidthPx,
                    extraConfig.getSuggestionAnchorEdge()
            );
            applySuggestionToTrackpadExtraEntry(extraEntry, latestSuggestion, false);
            setupTrackpadExtraButtonTouchListener(extraEntry, viewOrientation, viewLayoutId, viewLayerId);

            try {
                windowManager.addView(extraView, extraParams);
                trackpadExtraButtons.add(extraEntry);
                viewCreationCount++;
            } catch (RuntimeException e) {
                // Si una ventana extra falla al agregarse, no bloquea el panel ni el botón de capa.
            }
        }

        // 3. Flechita del mouse flotante (solo en WORKING; en EDITING se oculta para no estorbar)
        if (currentButtonState == StatefulButtonView.State.WORKING) {
            int realScreenWidth = readRealScreenDimension(true);
            int realScreenHeight = readRealScreenDimension(false);
            pointerController.setScreenBounds(realScreenWidth, realScreenHeight);
            pointerController.centerPointer();

            MousePointerOverlayView ptrView = new MousePointerOverlayView(this);
            WindowManager.LayoutParams ptrParams = new WindowManager.LayoutParams(
                    ptrView.getPointerWidthPx(),
                    ptrView.getPointerHeightPx(),
                    overlayType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
            );
            ptrParams.gravity = Gravity.TOP | Gravity.START;
            ptrParams.windowAnimations = 0;
            ptrParams.x = pointerController.getPointerXInt();
            ptrParams.y = pointerController.getPointerYInt();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ptrParams.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            try {
                windowManager.addView(ptrView, ptrParams);
                mousePointerView = ptrView;
                mousePointerParams = ptrParams;
                mousePointerAttached = true;
                viewCreationCount++;
            } catch (RuntimeException e) {
                mousePointerView = null;
                mousePointerParams = null;
                mousePointerAttached = false;
            }
        }

        trackpadViewsVisible = trackpadPanelAttached && trackpadSwitchButtonAttached;
    }

    private void refreshTrackpadSwitchButtonView(
            StatefulButtonView switchView,
            KeyboardLayoutConfig layout,
            LayerConfig layer
    ) {
        if (switchView == null || layout == null || layer == null) {
            return;
        }
        String switchId = switchView.getButtonValue();
        KeyAction configured = layer.getAction(switchId, GestureType.CLICK);
        boolean hasValidTarget = configured != null
                && configured.getType() == ActionType.LAYER_SWITCH
                && layout.findLayerById(configured.getValue()) != null;
        if (hasValidTarget) {
            switchView.refreshForLayer(layout, layer.getId());
            return;
        }
        // Si el botón único aún no tiene acción asignada explícitamente, mostrarlo con estilo
        // de cambio de capa hacia la capa base (fiel al mockup y nunca atrapa al usuario).
        KeyboardLayoutConfig previewLayout = layout.copy();
        LayerConfig previewLayer = previewLayout.findLayerById(layer.getId());
        String baseId = previewLayout.getBaseLayerId();
        if (previewLayer != null && baseId != null && !baseId.isEmpty()) {
            previewLayer.setAction(switchId, GestureType.CLICK, KeyAction.layerSwitch(baseId));
            switchView.refreshForLayer(previewLayout, previewLayer.getId());
        } else {
            switchView.refreshForLayer(layout, layer.getId());
            switchView.setButtonText(getString(R.string.trackpad_switch_default_label));
        }
    }

    private void hideTrackpadViews() {
        cancelTrackpadGestures();
        if (editSelectionTarget == EditSelectionTarget.TRACKPAD_PANEL
                || editSelectionTarget == EditSelectionTarget.TRACKPAD_SWITCH_BUTTON) {
            hideEditSizeBar();
        }
        if (mousePointerView != null) {
            removeViewSafelyImmediate(mousePointerView);
            mousePointerView = null;
        }
        mousePointerParams = null;
        mousePointerAttached = false;

        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            if (entry.view != null) {
                removeViewSafelyImmediate(entry.view);
            }
        }
        trackpadExtraButtons.clear();

        if (trackpadSwitchButtonView != null) {
            removeViewSafelyImmediate(trackpadSwitchButtonView);
            trackpadSwitchButtonView = null;
        }
        trackpadSwitchButtonParams = null;
        trackpadSwitchButtonAttached = false;

        if (trackpadPanelView != null) {
            removeViewSafelyImmediate(trackpadPanelView);
            trackpadPanelView = null;
        }
        trackpadPanelParams = null;
        trackpadPanelAttached = false;

        if (trackpadEdgeStripView != null) {
            removeViewSafelyImmediate(trackpadEdgeStripView);
            trackpadEdgeStripView = null;
        }
        trackpadEdgeStripParams = null;
        trackpadEdgeStripAttached = false;

        trackpadViewsVisible = false;
        trackpadMountedOrientation = null;
        if (realTimeDragController != null) {
            realTimeDragController.resetModeDump();
        }
        trackpadMountedLayoutId = null;
        trackpadMountedLayerId = null;
    }

    private void reclampTrackpadViewsToScreen() {
        if (windowManager == null) {
            return;
        }
        int screenWidth = Math.max(1, getResources().getDisplayMetrics().widthPixels);
        int screenHeight = Math.max(1, getResources().getDisplayMetrics().heightPixels);
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);

        if (trackpadPanelAttached && trackpadPanelView != null && trackpadPanelParams != null) {
            int clampedWidthDp = Math.min(
                    resolveTrackpadMaxWidthDp(),
                    TrackpadPanelConfig.clampWidthDp(trackpadPanelView.getPanelWidthDp())
            );
            int clampedHeightDp = Math.min(
                    resolveTrackpadMaxHeightDp(),
                    TrackpadPanelConfig.clampHeightDp(trackpadPanelView.getPanelHeightDp())
            );
            if (clampedWidthDp != trackpadPanelView.getPanelWidthDp()
                    || clampedHeightDp != trackpadPanelView.getPanelHeightDp()) {
                trackpadPanelView.setPanelSizeDp(clampedWidthDp, clampedHeightDp);
                trackpadPanelParams.width = trackpadPanelView.getPanelWidthPx();
                trackpadPanelParams.height = trackpadPanelView.getPanelHeightPx();
            }
            trackpadPanelParams.x = TrackpadPointerController.clampViewPosition(
                    trackpadPanelParams.x,
                    trackpadPanelView.getPanelWidthPx(),
                    screenWidth
            );
            trackpadPanelParams.y = TrackpadPointerController.clampViewPosition(
                    trackpadPanelParams.y,
                    trackpadPanelView.getPanelHeightPx(),
                    screenHeight
            );
            if (trackpadPanelView.getParent() != null) {
                try {
                    windowManager.updateViewLayout(trackpadPanelView, trackpadPanelParams);
                } catch (IllegalArgumentException e) {
                    // Vista ya desadjuntada.
                }
            }
            updateTrackpadEdgeStripLayout();
        }
        if (trackpadSwitchButtonAttached && trackpadSwitchButtonView != null && trackpadSwitchButtonParams != null) {
            int switchPx = Math.max(1, Math.round(trackpadSwitchButtonView.getSizeDp() * density));
            trackpadSwitchButtonParams.x = TrackpadPointerController.clampViewPosition(
                    trackpadSwitchButtonParams.x,
                    switchPx,
                    screenWidth
            );
            trackpadSwitchButtonParams.y = TrackpadPointerController.clampViewPosition(
                    trackpadSwitchButtonParams.y,
                    switchPx,
                    screenHeight
            );
            if (trackpadSwitchButtonView.getParent() != null) {
                try {
                    windowManager.updateViewLayout(trackpadSwitchButtonView, trackpadSwitchButtonParams);
                } catch (IllegalArgumentException e) {
                    // Vista ya desadjuntada.
                }
            }
        }
        for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
            if (entry.view == null || entry.params == null) {
                continue;
            }
            int extraHeightPx = Math.max(1, Math.round(entry.view.getSizeDp() * density));
            int extraWidthPx = entry.view.getBaseWidthPx() > 0
                    ? entry.view.getBaseWidthPx()
                    : extraHeightPx;
            entry.baseWidthPx = extraWidthPx;
            entry.baseLeftX = TrackpadPointerController.clampViewPosition(
                    entry.baseLeftX,
                    extraWidthPx,
                    screenWidth
            );
            entry.params.x = entry.baseLeftX;
            entry.params.y = TrackpadPointerController.clampViewPosition(
                    entry.params.y,
                    extraHeightPx,
                    screenHeight
            );
            applySuggestionToTrackpadExtraEntry(entry, latestSuggestion, false);
            if (entry.view.getParent() != null) {
                try {
                    windowManager.updateViewLayout(entry.view, entry.params);
                } catch (IllegalArgumentException e) {
                    // Vista ya desadjuntada.
                }
            }
        }
        if (mousePointerAttached && mousePointerView != null && mousePointerParams != null) {
            int realScreenWidth = readRealScreenDimension(true);
            int realScreenHeight = readRealScreenDimension(false);
            pointerController.setScreenBounds(realScreenWidth, realScreenHeight);
            updateMousePointerLayout();
        }
    }

    private int readRealScreenDimension(boolean width) {
        try {
            if (windowManager != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Rect bounds = windowManager.getCurrentWindowMetrics().getBounds();
                    return Math.max(1, width ? bounds.width() : bounds.height());
                }
                DisplayMetrics metrics = readLegacyRealMetrics(windowManager);
                if (metrics != null) {
                    return Math.max(1, width ? metrics.widthPixels : metrics.heightPixels);
                }
            }
            DisplayMetrics resMetrics = getResources().getDisplayMetrics();
            return Math.max(1, width ? resMetrics.widthPixels : resMetrics.heightPixels);
        } catch (RuntimeException e) {
            DisplayMetrics resMetrics = getResources().getDisplayMetrics();
            return Math.max(1, width ? resMetrics.widthPixels : resMetrics.heightPixels);
        }
    }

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

    private void updateMousePointerLayout() {
        if (!mousePointerAttached || mousePointerView == null || mousePointerParams == null || windowManager == null) {
            return;
        }
        int nextX = pointerController.getPointerXInt();
        int nextY = pointerController.getPointerYInt();
        if (mousePointerParams.x == nextX && mousePointerParams.y == nextY) {
            return;
        }
        mousePointerParams.x = nextX;
        mousePointerParams.y = nextY;
        if (mousePointerView.getParent() != null) {
            try {
                windowManager.updateViewLayout(mousePointerView, mousePointerParams);
            } catch (IllegalArgumentException e) {
                // La vista fue desadjuntada en paralelo.
            }
        }
    }

    private void cancelPendingTrackpadClick() {
        if (pendingTrackpadClickRunnable != null) {
            mainHandler.removeCallbacks(pendingTrackpadClickRunnable);
            pendingTrackpadClickRunnable = null;
        }
    }

    private void cancelPendingTrackpadLongPress() {
        if (pendingTrackpadLongPressRunnable != null) {
            mainHandler.removeCallbacks(pendingTrackpadLongPressRunnable);
            pendingTrackpadLongPressRunnable = null;
        }
    }

    private void cancelPendingTrackpadEdgeHold() {
        if (pendingTrackpadEdgeHoldRunnable != null) {
            mainHandler.removeCallbacks(pendingTrackpadEdgeHoldRunnable);
            pendingTrackpadEdgeHoldRunnable = null;
        }
    }

    private void cancelTrackpadEdgePeekRunnable() {
        if (trackpadEdgePeekStepRunnable != null) {
            mainHandler.removeCallbacks(trackpadEdgePeekStepRunnable);
            trackpadEdgePeekStepRunnable = null;
        }
    }

    private void cancelTrackpadBottomLiveFinishRunnable() {
        if (trackpadBottomLiveFinishRunnable != null) {
            mainHandler.removeCallbacks(trackpadBottomLiveFinishRunnable);
            trackpadBottomLiveFinishRunnable = null;
        }
    }

    private void cancelTrackpadBottomLiveTimeoutRunnable() {
        if (trackpadBottomLiveTimeoutRunnable != null) {
            mainHandler.removeCallbacks(trackpadBottomLiveTimeoutRunnable);
            trackpadBottomLiveTimeoutRunnable = null;
        }
    }

    private void scheduleTrackpadBottomLiveTimeout() {
        cancelTrackpadBottomLiveTimeoutRunnable();
        trackpadBottomLiveTimeoutRunnable = new Runnable() {
            @Override
            public void run() {
                trackpadBottomLiveTimeoutRunnable = null;
                if (!trackpadBottomLiveActive) {
                    return;
                }
                if (trackpadGestureController != null) {
                    trackpadGestureController.onEdgeStripCancel();
                } else {
                    finishTrackpadBottomLive(TrackpadGestureController.BottomEdgeOutcome.CANCEL);
                }
            }
        };
        mainHandler.postDelayed(
                trackpadBottomLiveTimeoutRunnable,
                TrackpadGestureController.DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS
        );
    }

    private void ensureTouchEventReader() {
        if (shizukuTouchEventReader == null) {
            shizukuTouchEventReader = new ShizukuTouchEventReader(this, mainHandler);
        }
    }

    private void cancelTrackpadEdgeBackLiveFinishRunnable() {
        if (trackpadEdgeBackLiveFinishRunnable != null) {
            mainHandler.removeCallbacks(trackpadEdgeBackLiveFinishRunnable);
            trackpadEdgeBackLiveFinishRunnable = null;
        }
    }

    private void cancelTrackpadEdgeBackLiveImmediate() {
        stopTrackpadBottomKernelReader();
        cancelTrackpadEdgeBackLiveFinishRunnable();
        trackpadEdgeBackLiveActive = false;
        trackpadEdgeBackLiveFallbackPending = false;
        if (shizukuDragClient != null) {
            shizukuDragClient.cancelTouchSwipe();
        }
    }

    private void stopTrackpadBottomKernelReader() {
        trackpadBottomKernelSessionId = 0L;
        trackpadBottomKernelPilfered = false;
        trackpadEdgeKernelSide = TrackpadGestureController.EdgeSide.NONE;
        if (shizukuTouchEventReader != null) {
            shizukuTouchEventReader.stopSession();
        }
    }

    private void cancelTrackpadBottomLiveImmediate() {
        stopTrackpadBottomKernelReader();
        cancelTrackpadBottomLiveFinishRunnable();
        cancelTrackpadBottomLiveTimeoutRunnable();
        trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
        trackpadEdgeStripActiveFingerDeviceId = 0;
        trackpadBottomLiveActive = false;
        trackpadBottomLiveFallbackPending = false;
        trackpadBottomLiveRecentsHeld = false;
        trackpadBottomLiveDebugProbeActive = false;
        if (shizukuDragClient != null) {
            shizukuDragClient.cancelTouchSwipe();
        }
    }

    private int readDisplayRotation() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Display display = getDisplay();
                if (display != null) {
                    return display.getRotation();
                }
            }
            if (windowManager != null) {
                @SuppressWarnings("deprecation")
                Display display = windowManager.getDefaultDisplay();
                if (display != null) {
                    return display.getRotation();
                }
            }
        } catch (RuntimeException ignored) {
            // Fallback a rotación natural.
        }
        return Surface.ROTATION_0;
    }

    private boolean isBottomLiveShizukuReady() {
        if (isDebugVerificationProbeEnabled()) {
            try {
                if ("1".equals(Settings.Global.getString(
                        getContentResolver(), SETTING_SIMULAR_SIN_SHIZUKU))) {
                    return false;
                }
            } catch (RuntimeException ignored) {
                // Ignorar en fallback.
            }
        }
        if (shizukuDragClient == null) {
            shizukuDragClient = new ShizukuDragClient(this);
        }
        return shizukuDragClient.isLiveReady();
    }

    private void startTrackpadBottomKernelReader(float downRawX, float downRawY) {
        startTrackpadEdgeKernelReader(TrackpadGestureController.EdgeSide.BOTTOM, downRawX, downRawY);
    }

    private void startTrackpadEdgeKernelReader(
            final TrackpadGestureController.EdgeSide side,
            float downRawX,
            float downRawY
    ) {
        stopTrackpadBottomKernelReader();
        ensureTouchEventReader();
        int realW = readRealScreenDimension(true);
        int realH = readRealScreenDimension(false);
        int rotation = readDisplayRotation();
        final long sessionId = shizukuTouchEventReader.startSession(
                downRawX,
                downRawY,
                realW,
                realH,
                rotation,
                new ShizukuTouchEventReader.Listener() {
                    @Override
                    public void onLivePosition(long sid, float screenX, float screenY) {
                        if (sid != trackpadBottomKernelSessionId
                                || trackpadGestureController == null
                                || !buttonsVisible
                                || !trackpadEdgeStripAttached
                                || currentButtonState != StatefulButtonView.State.WORKING) {
                            return;
                        }
                        if (!trackpadBottomKernelPilfered) {
                            return;
                        }
                        long now = SystemClock.uptimeMillis();
                        if (side == TrackpadGestureController.EdgeSide.BOTTOM) {
                            trackpadGestureController.onEdgeBottomLiveExternalMove(screenY, now);
                        } else if (side == TrackpadGestureController.EdgeSide.LEFT
                                || side == TrackpadGestureController.EdgeSide.RIGHT) {
                            trackpadGestureController.onEdgeBackPeekExternalMove(screenX, now);
                        }
                    }

                    @Override
                    public void onFingerUp(long sid, float lastScreenX, float lastScreenY) {
                        if (sid != trackpadBottomKernelSessionId) {
                            return;
                        }
                        boolean wasPilfered = trackpadBottomKernelPilfered;
                        stopTrackpadBottomKernelReader();
                        if (!wasPilfered) {
                            return;
                        }
                        if (trackpadGestureController != null
                                && buttonsVisible
                                && trackpadEdgeStripAttached
                                && currentButtonState == StatefulButtonView.State.WORKING) {
                            trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                            trackpadEdgeStripActiveFingerDeviceId = 0;
                            long now = SystemClock.uptimeMillis();
                            if (side == TrackpadGestureController.EdgeSide.BOTTOM) {
                                trackpadGestureController.onEdgeBottomLiveExternalUp(lastScreenY, now);
                            } else if (side == TrackpadGestureController.EdgeSide.LEFT
                                    || side == TrackpadGestureController.EdgeSide.RIGHT) {
                                trackpadGestureController.onEdgeBackPeekExternalUp(lastScreenX, now);
                            }
                        }
                    }

                    @Override
                    public void onReaderError(long sid) {
                        if (sid != trackpadBottomKernelSessionId) {
                            return;
                        }
                        boolean wasPilfered = trackpadBottomKernelPilfered;
                        stopTrackpadBottomKernelReader();
                        if (trackpadGestureController != null
                                && (wasPilfered
                                || trackpadGestureController.isEdgeBottomLive()
                                || trackpadGestureController.isEdgeBackPeeking())) {
                            trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                            trackpadEdgeStripActiveFingerDeviceId = 0;
                            trackpadGestureController.onEdgeStripCancel();
                        }
                    }
                }
        );
        trackpadBottomKernelSessionId = sessionId;
        trackpadBottomKernelPilfered = false;
        trackpadEdgeKernelSide = sessionId != 0L ? side : TrackpadGestureController.EdgeSide.NONE;
    }

    private int readSystemNavigationMode() {
        try {
            return Settings.Secure.getInt(getContentResolver(), "navigation_mode", -1);
        } catch (Exception ignored) {
            return -1;
        }
    }

    private void startTrackpadBottomLive() {
        cancelTrackpadBottomLiveFinishRunnable();
        cancelTrackpadBottomLiveTimeoutRunnable();
        if (trackpadBottomLiveActive && shizukuDragClient != null) {
            shizukuDragClient.cancelTouchSwipe();
        }
        trackpadBottomLiveActive = false;
        trackpadBottomLiveFallbackPending = false;
        trackpadBottomLiveRecentsHeld = false;

        int navigationMode = readSystemNavigationMode();
        boolean shizukuReady = isBottomLiveShizukuReady();
        boolean probeLive = isDebugVerificationProbeEnabled() && trackpadBottomLiveDebugProbeActive;
        int effectiveDeviceId = probeLive ? 1 : trackpadEdgeStripActiveFingerDeviceId;
        boolean kernelReaderActive = probeLive || (trackpadBottomKernelSessionId != 0L
                && shizukuTouchEventReader != null
                && shizukuTouchEventReader.isSessionActive(trackpadBottomKernelSessionId));
        if (!TrackpadPointerController.shouldUseLiveBottomEdgeGesture(
                navigationMode,
                Build.VERSION.SDK_INT,
                shizukuReady,
                effectiveDeviceId,
                kernelReaderActive
        )) {
            stopTrackpadBottomKernelReader();
            trackpadBottomLiveFallbackPending = true;
            lastTrackpadBottomMode = TrackpadPointerController.shouldUseGestureNavigation(
                    navigationMode,
                    Build.VERSION.SDK_INT
            ) ? "sug115" : "global";
            return;
        }

        if (shizukuDragClient == null) {
            shizukuDragClient = new ShizukuDragClient(this);
        }
        int realW = readRealScreenDimension(true);
        int realH = readRealScreenDimension(false);
        trackpadBottomLiveX = Math.max(0f, realW - 1f) * 0.5f;
        float startY = Math.max(0f, realH - 1f);
        if (!shizukuDragClient.startTouchSwipe(trackpadBottomLiveX, startY)) {
            trackpadBottomLiveFallbackPending = true;
            lastTrackpadBottomMode = "sug115";
            stopTrackpadBottomKernelReader();
            return;
        }
        trackpadBottomLiveActive = true;
        lastTrackpadBottomMode = "shizuku";
        trackpadBottomLiveLastSentY = startY;
        trackpadBottomLiveStartUptimeMs = SystemClock.uptimeMillis();
        trackpadBottomLiveLastMoveInjectMs = trackpadBottomLiveStartUptimeMs;
        scheduleTrackpadBottomLiveTimeout();
    }

    private void updateTrackpadBottomLiveProgress(float upwardProgress) {
        if (!trackpadBottomLiveActive || shizukuDragClient == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (TrackpadGestureController.isBottomEdgeLiveDurationExceeded(
                now - trackpadBottomLiveStartUptimeMs,
                TrackpadGestureController.DEFAULT_BOTTOM_EDGE_MAX_DURATION_MS
        )) {
            if (trackpadGestureController != null) {
                trackpadGestureController.onEdgeStripCancel();
            } else {
                finishTrackpadBottomLive(TrackpadGestureController.BottomEdgeOutcome.CANCEL);
            }
            return;
        }
        int realH = readRealScreenDimension(false);
        float liveY = TrackpadPointerController.computeEdgeBottomLiveY(upwardProgress, realH);
        if (upwardProgress <= TrackpadGestureController.DEFAULT_BOTTOM_EDGE_CANCEL_PROGRESS) {
            trackpadBottomLiveRecentsHeld = false;
        }
        float targetY;
        if (trackpadBottomLiveRecentsHeld) {
            float recentsY = TrackpadPointerController.computeEdgeBottomLiveY(
                    TrackpadPointerController.EDGE_BOTTOM_LIVE_RECENTS_PROGRESS,
                    realH
            );
            targetY = Math.min(liveY, recentsY);
        } else {
            targetY = liveY;
        }
        if (Math.abs(targetY - trackpadBottomLiveLastSentY) < 0.5f) {
            return;
        }
        if ((now - trackpadBottomLiveLastMoveInjectMs) < TRACKPAD_EDGE_BOTTOM_MOVE_THROTTLE_MS
                && Math.abs(targetY - trackpadBottomLiveLastSentY) < 6f) {
            return;
        }
        if (!shizukuDragClient.moveTouchSwipe(trackpadBottomLiveX, targetY)) {
            if (trackpadGestureController != null) {
                trackpadGestureController.onEdgeStripCancel();
            } else {
                finishTrackpadBottomLive(TrackpadGestureController.BottomEdgeOutcome.CANCEL);
            }
            return;
        }
        trackpadBottomLiveLastSentY = targetY;
        trackpadBottomLiveLastMoveInjectMs = now;
    }

    private void onTrackpadBottomLiveRecentsReady() {
        recordTrackpadGesture("edge_recents_hold");
        if (!trackpadBottomLiveActive || shizukuDragClient == null) {
            return;
        }
        trackpadBottomLiveRecentsHeld = true;
        int realH = readRealScreenDimension(false);
        float recentsY = TrackpadPointerController.computeEdgeBottomLiveY(
                TrackpadPointerController.EDGE_BOTTOM_LIVE_RECENTS_PROGRESS,
                realH
        );
        if (trackpadBottomLiveLastSentY > recentsY) {
            if (shizukuDragClient.moveTouchSwipe(trackpadBottomLiveX, recentsY)) {
                trackpadBottomLiveLastSentY = recentsY;
                trackpadBottomLiveLastMoveInjectMs = SystemClock.uptimeMillis();
            }
        }
    }

    private void finishTrackpadBottomLive(TrackpadGestureController.BottomEdgeOutcome outcome) {
        stopTrackpadBottomKernelReader();
        cancelTrackpadBottomLiveTimeoutRunnable();
        cancelTrackpadBottomLiveFinishRunnable();
        boolean wasLive = trackpadBottomLiveActive;
        boolean fallbackPending = trackpadBottomLiveFallbackPending;
        trackpadBottomLiveActive = false;
        trackpadBottomLiveFallbackPending = false;
        trackpadBottomLiveRecentsHeld = false;
        trackpadBottomLiveDebugProbeActive = false;

        TrackpadGestureController.BottomEdgeOutcome safeOutcome = outcome != null
                ? outcome
                : TrackpadGestureController.BottomEdgeOutcome.CANCEL;
        switch (safeOutcome) {
            case HOME:
                recordTrackpadGesture("edge_home");
                break;
            case RECENTS:
                recordTrackpadGesture("edge_recents");
                break;
            case CANCEL:
            default:
                recordTrackpadGesture("edge_bottom_live_cancel");
                break;
        }
        if (wasLive && shizukuDragClient != null && shizukuDragClient.isTouchSwipeActive()) {
            final int realH = readRealScreenDimension(false);
            final float injectX = trackpadBottomLiveX;
            if (safeOutcome == TrackpadGestureController.BottomEdgeOutcome.HOME) {
                final float homeY = TrackpadPointerController.computeEdgeBottomLiveY(1.0f, realH);
                if (trackpadBottomLiveLastSentY > homeY + 4f) {
                    float midY = (trackpadBottomLiveLastSentY + homeY) * 0.5f;
                    shizukuDragClient.moveTouchSwipe(injectX, midY);
                    trackpadBottomLiveLastSentY = midY;
                    trackpadBottomLiveFinishRunnable = new Runnable() {
                        @Override
                        public void run() {
                            trackpadBottomLiveFinishRunnable = null;
                            if (shizukuDragClient != null && shizukuDragClient.isTouchSwipeActive()) {
                                shizukuDragClient.moveTouchSwipe(injectX, homeY);
                                shizukuDragClient.endTouchSwipe(injectX, homeY);
                            }
                        }
                    };
                    mainHandler.postDelayed(
                            trackpadBottomLiveFinishRunnable,
                            TRACKPAD_EDGE_BOTTOM_HOME_FINISH_STEP_MS
                    );
                } else {
                    shizukuDragClient.endTouchSwipe(
                            injectX,
                            Math.min(homeY, trackpadBottomLiveLastSentY)
                    );
                }
            } else if (safeOutcome == TrackpadGestureController.BottomEdgeOutcome.RECENTS) {
                shizukuDragClient.endTouchSwipe(injectX, trackpadBottomLiveLastSentY);
            } else {
                final float overshootY =
                        TrackpadPointerController.computeEdgeBottomCancelOvershootY(realH);
                if (trackpadBottomLiveLastSentY < overshootY - 40f) {
                    float midY = (trackpadBottomLiveLastSentY + overshootY) * 0.5f;
                    shizukuDragClient.moveTouchSwipe(injectX, midY);
                    trackpadBottomLiveLastSentY = midY;
                }
                trackpadBottomLiveFinishRunnable = new Runnable() {
                    @Override
                    public void run() {
                        if (shizukuDragClient == null || !shizukuDragClient.isTouchSwipeActive()) {
                            trackpadBottomLiveFinishRunnable = null;
                            return;
                        }
                        shizukuDragClient.moveTouchSwipe(injectX, overshootY);
                        trackpadBottomLiveLastSentY = overshootY;
                        trackpadBottomLiveFinishRunnable = new Runnable() {
                            @Override
                            public void run() {
                                trackpadBottomLiveFinishRunnable = null;
                                if (shizukuDragClient != null
                                        && shizukuDragClient.isTouchSwipeActive()) {
                                    shizukuDragClient.endTouchSwipe(injectX, overshootY);
                                }
                            }
                        };
                        mainHandler.postDelayed(
                                trackpadBottomLiveFinishRunnable,
                                TRACKPAD_EDGE_BOTTOM_CANCEL_PAUSE_MS
                        );
                    }
                };
                mainHandler.postDelayed(
                        trackpadBottomLiveFinishRunnable,
                        TRACKPAD_EDGE_BOTTOM_CANCEL_STEP_MS
                );
            }
            return;
        }
        if (fallbackPending && safeOutcome != TrackpadGestureController.BottomEdgeOutcome.CANCEL) {
            if (!PointerAccessibilityService.isServiceActive()) {
                showTrackpadAccessibilityRequiredNotice();
                return;
            }
            performTrackpadBottomEdgeGesture(
                    safeOutcome == TrackpadGestureController.BottomEdgeOutcome.RECENTS
            );
        }
    }

    private void performTrackpadBottomEdgeGesture(final boolean forRecents) {
        int navigationMode = readSystemNavigationMode();
        if (!TrackpadPointerController.shouldUseGestureNavigation(navigationMode, Build.VERSION.SDK_INT)) {
            if (forRecents) {
                PointerAccessibilityService.performRecents();
            } else {
                PointerAccessibilityService.performHome();
            }
            return;
        }
        int realW = readRealScreenDimension(true);
        int realH = readRealScreenDimension(false);
        float[] coords = TrackpadPointerController.computeEdgeBottomGestureCoordinates(
                forRecents,
                realW,
                realH
        );
        final float x = coords[0];
        final float startY = coords[1];
        final float endY = coords[2];
        final long durationMs = forRecents
                ? TRACKPAD_EDGE_BOTTOM_RECENTS_DURATION_MS
                : TRACKPAD_EDGE_BOTTOM_HOME_DURATION_MS;
        dispatchTrackpadAccessibilityGesture(
                x,
                startY,
                x,
                endY,
                durationMs,
                true,
                new Runnable() {
                    @Override
                    public void run() {
                        boolean dispatched = PointerAccessibilityService.drag(
                                x,
                                startY,
                                x,
                                endY,
                                durationMs
                        );
                        if (!dispatched) {
                            if (forRecents) {
                                PointerAccessibilityService.performRecents();
                            } else {
                                PointerAccessibilityService.performHome();
                            }
                        }
                    }
                }
        );
    }

    private void startTrackpadEdgeBackPeek(TrackpadGestureController.EdgeSide side) {
        cancelTrackpadEdgePeekRunnable();
        cancelTrackpadEdgeBackLiveFinishRunnable();
        if (trackpadEdgeBackLiveActive && shizukuDragClient != null) {
            shizukuDragClient.cancelTouchSwipe();
        }
        trackpadEdgeBackLiveActive = false;
        trackpadEdgeBackLiveFallbackPending = false;
        if (trackpadEdgePeekActive || trackpadEdgePeekStarted) {
            trackpadEdgePeekActive = false;
            trackpadEdgePeekStarted = false;
            trackpadEdgePeekSelfCancelIgnored = false;
            PointerAccessibilityService.cancelDrag();
        }

        int navigationMode = readSystemNavigationMode();
        boolean shizukuReady = isBottomLiveShizukuReady();
        boolean kernelReaderActive = trackpadBottomKernelSessionId != 0L
                && shizukuTouchEventReader != null
                && shizukuTouchEventReader.isSessionActive(trackpadBottomKernelSessionId);
        if (!TrackpadPointerController.shouldUseLiveEdgeBackGesture(
                navigationMode,
                Build.VERSION.SDK_INT,
                shizukuReady,
                trackpadEdgeStripActiveFingerDeviceId,
                kernelReaderActive
        )) {
            stopTrackpadBottomKernelReader();
            trackpadEdgeBackLiveFallbackPending = true;
            return;
        }

        if (shizukuDragClient == null) {
            shizukuDragClient = new ShizukuDragClient(this);
        }
        int realW = readRealScreenDimension(true);
        int realH = readRealScreenDimension(false);
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        boolean isLeft = side == TrackpadGestureController.EdgeSide.LEFT;
        float[] coords = TrackpadPointerController.computeEdgeBackPeekCoordinates(
                isLeft,
                trackpadEdgeTouchRawY,
                realW,
                realH,
                density
        );
        float startX = coords[0];
        float targetY = coords[2];
        if (!shizukuDragClient.startTouchSwipe(startX, targetY)) {
            trackpadEdgeBackLiveFallbackPending = true;
            stopTrackpadBottomKernelReader();
            return;
        }
        trackpadEdgeBackLiveActive = true;
        trackpadEdgeBackLiveIsLeft = isLeft;
        trackpadEdgeBackLiveY = targetY;
        trackpadEdgeBackLiveLastSentX = startX;
        trackpadEdgeBackLiveStartUptimeMs = SystemClock.uptimeMillis();
        trackpadEdgeBackLiveLastMoveInjectMs = trackpadEdgeBackLiveStartUptimeMs;
    }

    private void updateTrackpadEdgeBackPeekProgress(float inwardProgress) {
        if (!trackpadEdgeBackLiveActive || shizukuDragClient == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (TrackpadGestureController.isEdgePeekDurationExceeded(
                now - trackpadEdgeBackLiveStartUptimeMs,
                TrackpadGestureController.DEFAULT_EDGE_PEEK_MAX_DURATION_MS
        )) {
            if (trackpadGestureController != null) {
                trackpadGestureController.onEdgeStripCancel();
            } else {
                finishTrackpadEdgeBackPeek(false);
            }
            return;
        }
        int realW = readRealScreenDimension(true);
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        float targetX = TrackpadPointerController.computeEdgeBackLiveX(
                trackpadEdgeBackLiveIsLeft,
                inwardProgress,
                realW,
                density
        );
        if (Math.abs(targetX - trackpadEdgeBackLiveLastSentX) < 0.5f) {
            return;
        }
        if ((now - trackpadEdgeBackLiveLastMoveInjectMs) < TRACKPAD_EDGE_BOTTOM_MOVE_THROTTLE_MS
                && Math.abs(targetX - trackpadEdgeBackLiveLastSentX) < 6f) {
            return;
        }
        if (!shizukuDragClient.moveTouchSwipe(targetX, trackpadEdgeBackLiveY)) {
            if (trackpadGestureController != null) {
                trackpadGestureController.onEdgeStripCancel();
            } else {
                finishTrackpadEdgeBackPeek(false);
            }
            return;
        }
        trackpadEdgeBackLiveLastSentX = targetX;
        trackpadEdgeBackLiveLastMoveInjectMs = now;
    }

    private void abortTrackpadEdgeBackPeekWithoutBack() {
        cancelTrackpadEdgePeekRunnable();
        boolean hadPeek = trackpadEdgePeekActive || trackpadEdgePeekStarted;
        trackpadEdgePeekActive = false;
        trackpadEdgePeekStarted = false;
        trackpadEdgePeekAborted = true;
        trackpadEdgePeekSelfCancelIgnored = false;
        if (hadPeek && PointerAccessibilityService.isServiceActive()) {
            PointerAccessibilityService.click(
                    trackpadEdgePeekStartX,
                    trackpadEdgePeekY,
                    PointerActionController.MIN_CLICK_DURATION_MS
            );
        }
    }

    private void scheduleTrackpadEdgePeekStep(final int stepIndex, long delayMs) {
        cancelTrackpadEdgePeekRunnable();
        final boolean isIntro = stepIndex <= TRACKPAD_EDGE_PEEK_INTRO_STEPS;
        trackpadEdgePeekStepRunnable = new Runnable() {
            @Override
            public void run() {
                trackpadEdgePeekStepRunnable = null;
                if (!trackpadEdgePeekActive
                        || !buttonsVisible
                        || !trackpadEdgeStripAttached
                        || currentButtonState != StatefulButtonView.State.WORKING
                        || !PointerAccessibilityService.isServiceActive()) {
                    finishTrackpadEdgeBackPeek(false);
                    return;
                }
                long elapsedMs = SystemClock.uptimeMillis() - trackpadEdgePeekStartUptimeMs;
                if (TrackpadGestureController.isEdgePeekDurationExceeded(
                        elapsedMs,
                        TrackpadGestureController.DEFAULT_EDGE_PEEK_MAX_DURATION_MS
                )) {
                    if (trackpadGestureController != null) {
                        trackpadGestureController.onEdgeStripCancel();
                    } else {
                        finishTrackpadEdgeBackPeek(false);
                    }
                    return;
                }
                float targetX;
                long segDuration;
                long nextDelayMs;
                if (isIntro) {
                    float fraction = (float) stepIndex / (float) TRACKPAD_EDGE_PEEK_INTRO_STEPS;
                    targetX = trackpadEdgePeekStartX
                            + (trackpadEdgePeekTargetX - trackpadEdgePeekStartX) * fraction;
                    segDuration = TRACKPAD_EDGE_PEEK_STEP_MS;
                    nextDelayMs = TRACKPAD_EDGE_PEEK_STEP_DELAY_MS;
                } else {
                    targetX = trackpadEdgePeekTargetX;
                    segDuration = TRACKPAD_EDGE_PEEK_HOLD_SEGMENT_MS;
                    nextDelayMs = TRACKPAD_EDGE_PEEK_HOLD_INTERVAL_MS;
                }
                boolean continued = PointerAccessibilityService.continueDrag(
                        targetX,
                        trackpadEdgePeekY,
                        segDuration
                );
                if (!continued) {
                    boolean wasSelfCancelled = trackpadEdgePeekSelfCancelIgnored;
                    trackpadEdgePeekActive = false;
                    trackpadEdgePeekSelfCancelIgnored = false;
                    if (wasSelfCancelled
                            && trackpadGestureController != null
                            && trackpadGestureController.completeEdgeBackPeekExternally()) {
                        trackpadEdgePeekStarted = false;
                        recordTrackpadGesture("edge_back_peek_commit");
                    }
                    return;
                }
                scheduleTrackpadEdgePeekStep(stepIndex + 1, nextDelayMs);
            }
        };
        mainHandler.postDelayed(trackpadEdgePeekStepRunnable, delayMs);
    }

    private void finishTrackpadEdgeBackPeek(boolean commitBack) {
        stopTrackpadBottomKernelReader();
        cancelTrackpadEdgePeekRunnable();
        cancelTrackpadEdgeBackLiveFinishRunnable();
        trackpadEdgePeekSelfCancelIgnored = false;
        boolean wasLive = trackpadEdgeBackLiveActive;
        boolean fallbackPending = trackpadEdgeBackLiveFallbackPending;
        boolean isLeft = trackpadEdgeBackLiveIsLeft;
        final float injectY = trackpadEdgeBackLiveY;
        trackpadEdgeBackLiveActive = false;
        trackpadEdgeBackLiveFallbackPending = false;

        if (wasLive && shizukuDragClient != null && shizukuDragClient.isTouchSwipeActive()) {
            int realW = readRealScreenDimension(true);
            float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
            if (commitBack) {
                recordTrackpadGesture("edge_back");
                float targetEndX = TrackpadPointerController.computeEdgeBackLiveX(
                        isLeft,
                        1.0f,
                        realW,
                        density
                );
                float finalX = isLeft
                        ? Math.max(trackpadEdgeBackLiveLastSentX, targetEndX)
                        : Math.min(trackpadEdgeBackLiveLastSentX, targetEndX);
                if (Math.abs(finalX - trackpadEdgeBackLiveLastSentX) > 4f) {
                    shizukuDragClient.moveTouchSwipe(finalX, injectY);
                }
                shizukuDragClient.endTouchSwipe(finalX, injectY);
            } else {
                recordTrackpadGesture("edge_back_peek_cancel");
                final float cancelX = TrackpadPointerController.computeEdgeBackCancelX(isLeft, realW);
                if (Math.abs(trackpadEdgeBackLiveLastSentX - cancelX) > 4f) {
                    float midX = (trackpadEdgeBackLiveLastSentX + cancelX) * 0.5f;
                    shizukuDragClient.moveTouchSwipe(midX, injectY);
                    trackpadEdgeBackLiveLastSentX = midX;
                    trackpadEdgeBackLiveFinishRunnable = new Runnable() {
                        @Override
                        public void run() {
                            if (shizukuDragClient == null || !shizukuDragClient.isTouchSwipeActive()) {
                                trackpadEdgeBackLiveFinishRunnable = null;
                                return;
                            }
                            shizukuDragClient.moveTouchSwipe(cancelX, injectY);
                            trackpadEdgeBackLiveLastSentX = cancelX;
                            trackpadEdgeBackLiveFinishRunnable = new Runnable() {
                                @Override
                                public void run() {
                                    trackpadEdgeBackLiveFinishRunnable = null;
                                    if (shizukuDragClient != null
                                            && shizukuDragClient.isTouchSwipeActive()) {
                                        shizukuDragClient.endTouchSwipe(cancelX, injectY);
                                    }
                                }
                            };
                            mainHandler.postDelayed(
                                    trackpadEdgeBackLiveFinishRunnable,
                                    TRACKPAD_EDGE_BOTTOM_CANCEL_PAUSE_MS
                            );
                        }
                    };
                    mainHandler.postDelayed(
                            trackpadEdgeBackLiveFinishRunnable,
                            TRACKPAD_EDGE_BOTTOM_CANCEL_STEP_MS
                    );
                } else {
                    shizukuDragClient.endTouchSwipe(cancelX, injectY);
                }
            }
            return;
        }

        if (fallbackPending && commitBack) {
            if (!PointerAccessibilityService.isServiceActive()) {
                showTrackpadAccessibilityRequiredNotice();
                return;
            }
            recordTrackpadGesture("edge_back");
            PointerAccessibilityService.performBack();
        } else if (trackpadEdgePeekActive || trackpadEdgePeekStarted) {
            abortTrackpadEdgeBackPeekWithoutBack();
        }
    }

    private void cancelTrackpadGestures() {
        cancelPendingTrackpadClick();
        cancelPendingTrackpadLongPress();
        cancelPendingTrackpadEdgeHold();
        cancelTrackpadEdgePeekRunnable();
        cancelTrackpadBottomLiveImmediate();
        cancelTrackpadEdgeBackLiveImmediate();
        cancelTrackpadPassthrough(true);
        trackpadEdgePeekAborted = false;
        trackpadEdgePeekSelfCancelIgnored = false;
        if (trackpadGestureController != null) {
            trackpadGestureController.reset();
            trackpadGestureController = null;
        }
        boolean hadLiveDrag = trackpadEdgePeekActive || trackpadEdgePeekStarted;
        trackpadEdgePeekActive = false;
        trackpadEdgePeekStarted = false;
        if (hadLiveDrag) {
            PointerAccessibilityService.cancelDrag();
        }
        cancelRealTimeDrag();
    }

    private void ensureRealTimeDragController() {
        if (shizukuDragClient == null) {
            shizukuDragClient = new ShizukuDragClient(this);
        }
        if (realTimeDragController == null) {
            realTimeDragController = new RealTimeDragController(
                    new RealTimeDragController.LiveDragBackend() {
                        @Override
                        public boolean isAvailable() {
                            return shizukuDragClient != null && shizukuDragClient.isAvailable();
                        }

                        @Override
                        public boolean startDrag(float x, float y) {
                            // Si el punto de inicio cae sobre el propio panel o su franja, inyectar
                            // SOURCE_MOUSE aquí golpearía nuestra propia ventana y cancelaría el dedo
                            // activo; caer al respaldo de Accesibilidad permite atravesar el panel al soltar.
                            if (shizukuDragClient == null
                                    || doesTrackpadGestureTouchPanel(x, y, x, y)) {
                                return false;
                            }
                            return shizukuDragClient.startDrag(x, y);
                        }

                        @Override
                        public boolean moveDrag(float x, float y) {
                            return shizukuDragClient != null && shizukuDragClient.moveDrag(x, y);
                        }

                        @Override
                        public boolean endDrag(float x, float y) {
                            return shizukuDragClient != null && shizukuDragClient.endDrag(x, y);
                        }

                        @Override
                        public void cancelDrag() {
                            if (shizukuDragClient != null) {
                                shizukuDragClient.cancelDrag();
                            }
                        }
                    },
                    new RealTimeDragController.FallbackDragBackend() {
                        @Override
                        public boolean isAvailable() {
                            return PointerAccessibilityService.isServiceActive();
                        }

                        @Override
                        public void dispatchDrag(
                                final float startX,
                                final float startY,
                                final float endX,
                                final float endY,
                                final long durationMs
                        ) {
                            dispatchTrackpadAccessibilityGesture(
                                    startX,
                                    startY,
                                    endX,
                                    endY,
                                    durationMs,
                                    new Runnable() {
                                        @Override
                                        public void run() {
                                            PointerAccessibilityService.drag(
                                                    startX,
                                                    startY,
                                                    endX,
                                                    endY,
                                                    durationMs
                                            );
                                        }
                                    }
                            );
                        }
                    },
                    RealTimeDragController.DEFAULT_MOVE_THROTTLE_MS,
                    RealTimeDragController.DEFAULT_MIN_MOVE_DISTANCE_PX,
                    TRACKPAD_DRAG_MIN_DURATION_MS,
                    TRACKPAD_DRAG_MAX_DURATION_MS
            );
        }
    }

    private void cancelRealTimeDrag() {
        if (realTimeDragController != null) {
            realTimeDragController.cancelDrag();
        }
        if (shizukuDragClient != null) {
            shizukuDragClient.cancelDrag();
        }
    }

    private void updateTrackpadEdgeStripLayout() {
        if (!trackpadEdgeStripAttached
                || trackpadEdgeStripView == null
                || trackpadEdgeStripParams == null
                || !trackpadPanelAttached
                || trackpadPanelView == null
                || trackpadPanelParams == null
                || windowManager == null) {
            return;
        }
        int screenWidth = Math.max(1, getResources().getDisplayMetrics().widthPixels);
        int screenHeight = Math.max(1, getResources().getDisplayMetrics().heightPixels);
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        int stripWidthPx = Math.max(0, Math.round(trackpadEdgeStripDp * density));
        int[] stripBounds = TrackpadPointerController.computeEdgeStripBounds(
                trackpadPanelParams.x,
                trackpadPanelParams.y,
                trackpadPanelView.getPanelWidthPx(),
                trackpadPanelView.getPanelHeightPx(),
                stripWidthPx,
                screenWidth,
                screenHeight
        );
        if (trackpadEdgeStripParams.x == stripBounds[0]
                && trackpadEdgeStripParams.y == stripBounds[1]
                && trackpadEdgeStripParams.width == stripBounds[2]
                && trackpadEdgeStripParams.height == stripBounds[3]) {
            return;
        }
        trackpadEdgeStripParams.x = stripBounds[0];
        trackpadEdgeStripParams.y = stripBounds[1];
        trackpadEdgeStripParams.width = stripBounds[2];
        trackpadEdgeStripParams.height = stripBounds[3];
        if (trackpadEdgeStripView.getParent() != null) {
            try {
                windowManager.updateViewLayout(trackpadEdgeStripView, trackpadEdgeStripParams);
            } catch (IllegalArgumentException e) {
                // Vista ya desadjuntada.
            }
        }
    }

    private boolean getTrackpadPanelScreenRect(float[] outRect) {
        if (!trackpadPanelAttached || trackpadPanelView == null || outRect == null || outRect.length < 4) {
            return false;
        }
        int width = trackpadPanelView.getWidth() > 0
                ? trackpadPanelView.getWidth()
                : trackpadPanelView.getPanelWidthPx();
        int height = trackpadPanelView.getHeight() > 0
                ? trackpadPanelView.getHeight()
                : trackpadPanelView.getPanelHeightPx();
        if (width <= 0 || height <= 0) {
            return false;
        }
        trackpadPanelView.getLocationOnScreen(trackpadPanelLocationTmp);
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        float marginPx = Math.max(8f, TRACKPAD_PASSTHROUGH_MARGIN_DP * density);
        outRect[0] = trackpadPanelLocationTmp[0] - marginPx;
        outRect[1] = trackpadPanelLocationTmp[1] - marginPx;
        outRect[2] = trackpadPanelLocationTmp[0] + width + marginPx;
        outRect[3] = trackpadPanelLocationTmp[1] + height + marginPx;
        if (trackpadEdgeStripAttached && trackpadEdgeStripView != null && trackpadEdgeStripParams != null) {
            int stripW = trackpadEdgeStripView.getWidth() > 0
                    ? trackpadEdgeStripView.getWidth()
                    : trackpadEdgeStripParams.width;
            int stripH = trackpadEdgeStripView.getHeight() > 0
                    ? trackpadEdgeStripView.getHeight()
                    : trackpadEdgeStripParams.height;
            if (stripW > 0 && stripH > 0) {
                trackpadEdgeStripView.getLocationOnScreen(trackpadEdgeStripLocationTmp);
                outRect[0] = Math.min(outRect[0], trackpadEdgeStripLocationTmp[0] - marginPx);
                outRect[1] = Math.min(outRect[1], trackpadEdgeStripLocationTmp[1] - marginPx);
                outRect[2] = Math.max(outRect[2], trackpadEdgeStripLocationTmp[0] + stripW + marginPx);
                outRect[3] = Math.max(outRect[3], trackpadEdgeStripLocationTmp[1] + stripH + marginPx);
            }
        }
        return true;
    }

    private boolean doesTrackpadGestureTouchPanel(
            float startX,
            float startY,
            float endX,
            float endY
    ) {
        if (!getTrackpadPanelScreenRect(trackpadPanelScreenRect)) {
            return false;
        }
        return TrackpadGestureController.doesSegmentIntersectRect(
                startX,
                startY,
                endX,
                endY,
                trackpadPanelScreenRect[0],
                trackpadPanelScreenRect[1],
                trackpadPanelScreenRect[2],
                trackpadPanelScreenRect[3]
        );
    }

    private void setTrackpadPanelTouchable(boolean touchable) {
        if (windowManager == null) {
            return;
        }
        int baseFlags = flagsForState(currentButtonState, buttonsVisible);
        int desiredFlags = touchable
                ? baseFlags
                : (baseFlags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        if (trackpadPanelAttached
                && trackpadPanelView != null
                && trackpadPanelParams != null
                && trackpadPanelParams.flags != desiredFlags) {
            trackpadPanelParams.flags = desiredFlags;
            if (trackpadPanelView.getParent() != null) {
                try {
                    windowManager.updateViewLayout(trackpadPanelView, trackpadPanelParams);
                } catch (IllegalArgumentException e) {
                    // Vista ya desadjuntada.
                }
            }
        }
        if (trackpadEdgeStripAttached
                && trackpadEdgeStripView != null
                && trackpadEdgeStripParams != null
                && trackpadEdgeStripParams.flags != desiredFlags) {
            trackpadEdgeStripParams.flags = desiredFlags;
            if (trackpadEdgeStripView.getParent() != null) {
                try {
                    windowManager.updateViewLayout(trackpadEdgeStripView, trackpadEdgeStripParams);
                } catch (IllegalArgumentException e) {
                    // Vista ya desadjuntada.
                }
            }
        }
    }

    private void cancelTrackpadPassthrough(boolean restoreTouchable) {
        if (trackpadPassthroughDispatchRunnable != null) {
            mainHandler.removeCallbacks(trackpadPassthroughDispatchRunnable);
            trackpadPassthroughDispatchRunnable = null;
        }
        if (trackpadPassthroughRestoreRunnable != null) {
            mainHandler.removeCallbacks(trackpadPassthroughRestoreRunnable);
            trackpadPassthroughRestoreRunnable = null;
        }
        trackpadPassthroughActive = false;
        if (restoreTouchable) {
            setTrackpadPanelTouchable(true);
        }
    }

    /**
     * Despacha un clic o arrastre de Accesibilidad. Si el gesto cae sobre o cruza el propio
     * {@link TrackpadPanelView}, lo vuelve temporalmente {@code FLAG_NOT_TOUCHABLE} para que
     * el gesto atraviese el panel traslúcido hasta la app de detrás sin realimentar el panel
     * (evita bucles de clics, movimientos duplicados o gestos de borde falsos).
     */
    private void dispatchTrackpadAccessibilityGesture(
            float startX,
            float startY,
            float endX,
            float endY,
            final long gestureDurationMs,
            final Runnable dispatchAction
    ) {
        dispatchTrackpadAccessibilityGesture(
                startX,
                startY,
                endX,
                endY,
                gestureDurationMs,
                false,
                dispatchAction
        );
    }

    private void dispatchTrackpadAccessibilityGesture(
            float startX,
            float startY,
            float endX,
            float endY,
            final long gestureDurationMs,
            final boolean forcePassthrough,
            final Runnable dispatchAction
    ) {
        dispatchTrackpadAccessibilityGesture(
                startX,
                startY,
                endX,
                endY,
                gestureDurationMs,
                TRACKPAD_PASSTHROUGH_PRE_DISPATCH_MS,
                TRACKPAD_PASSTHROUGH_POST_DISPATCH_MARGIN_MS,
                forcePassthrough,
                dispatchAction
        );
    }

    private void dispatchTrackpadAccessibilityGesture(
            float startX,
            float startY,
            float endX,
            float endY,
            final long gestureDurationMs,
            final long preDispatchMs,
            final long postDispatchMarginMs,
            final Runnable dispatchAction
    ) {
        dispatchTrackpadAccessibilityGesture(
                startX,
                startY,
                endX,
                endY,
                gestureDurationMs,
                preDispatchMs,
                postDispatchMarginMs,
                false,
                dispatchAction
        );
    }

    private void dispatchTrackpadAccessibilityGesture(
            float startX,
            float startY,
            float endX,
            float endY,
            final long gestureDurationMs,
            final long preDispatchMs,
            final long postDispatchMarginMs,
            final boolean forcePassthrough,
            final Runnable dispatchAction
    ) {
        if (!forcePassthrough && !doesTrackpadGestureTouchPanel(startX, startY, endX, endY)) {
            dispatchAction.run();
            return;
        }
        cancelTrackpadPassthrough(false);
        trackpadPassthroughActive = true;
        setTrackpadPanelTouchable(false);

        final long restoreDelayMs = Math.max(1L, gestureDurationMs)
                + Math.max(1L, postDispatchMarginMs);
        trackpadPassthroughDispatchRunnable = new Runnable() {
            @Override
            public void run() {
                trackpadPassthroughDispatchRunnable = null;
                if (!trackpadPassthroughActive
                        || !buttonsVisible
                        || !trackpadPanelAttached
                        || currentButtonState != StatefulButtonView.State.WORKING
                        || !PointerAccessibilityService.isServiceActive()) {
                    cancelTrackpadPassthrough(true);
                    return;
                }
                dispatchAction.run();
                trackpadPassthroughRestoreRunnable = new Runnable() {
                    @Override
                    public void run() {
                        trackpadPassthroughRestoreRunnable = null;
                        cancelTrackpadPassthrough(true);
                    }
                };
                mainHandler.postDelayed(trackpadPassthroughRestoreRunnable, restoreDelayMs);
            }
        };
        mainHandler.postDelayed(
                trackpadPassthroughDispatchRunnable,
                Math.max(1L, preDispatchMs)
        );
    }

    /**
     * Reenvía a la app de debajo un toque o arrastre originado por una herramienta no-dedo
     * (mouse físico, stylus, etc.) sobre el panel Trackpad en modo WORKING, usando una ventana
     * mínima de {@code FLAG_NOT_TOUCHABLE} para que el primer clic frío llegue a la app de debajo
     * sin dejar el panel ciego al dedo inmediatamente después (SUG-107).
     */
    private void forwardNonFingerTouchThroughPanel(
            final float startX,
            final float startY,
            final float endX,
            final float endY,
            long elapsedMs
    ) {
        if (!buttonsVisible
                || !trackpadPanelAttached
                || currentButtonState != StatefulButtonView.State.WORKING
                || !PointerAccessibilityService.isServiceActive()) {
            return;
        }
        if (TrackpadGestureController.isNonFingerTap(startX, startY, endX, endY, touchSlopPx)) {
            dispatchTrackpadAccessibilityGesture(
                    endX,
                    endY,
                    endX,
                    endY,
                    PointerActionController.DEFAULT_CLICK_DURATION_MS,
                    TRACKPAD_NON_FINGER_PRE_DISPATCH_MS,
                    TRACKPAD_NON_FINGER_POST_DISPATCH_MARGIN_MS,
                    new Runnable() {
                        @Override
                        public void run() {
                            PointerAccessibilityService.click(endX, endY);
                        }
                    }
            );
        } else {
            final long dragDurationMs = Math.max(
                    TRACKPAD_NON_FINGER_MIN_DRAG_DURATION_MS,
                    Math.min(TRACKPAD_NON_FINGER_MAX_DRAG_DURATION_MS, Math.max(0L, elapsedMs))
            );
            dispatchTrackpadAccessibilityGesture(
                    startX,
                    startY,
                    endX,
                    endY,
                    dragDurationMs,
                    TRACKPAD_NON_FINGER_PRE_DISPATCH_MS,
                    TRACKPAD_NON_FINGER_POST_DISPATCH_MARGIN_MS,
                    new Runnable() {
                        @Override
                        public void run() {
                            PointerAccessibilityService.drag(
                                    startX,
                                    startY,
                                    endX,
                                    endY,
                                    dragDurationMs
                            );
                        }
                    }
            );
        }
    }

    private void recordTrackpadGesture(String gestureName) {
        lastTrackpadGesture = gestureName != null ? gestureName : "-";
        trackpadGestureSeq++;
    }

    private void showTrackpadAccessibilityRequiredNotice() {
        long now = SystemClock.uptimeMillis();
        if (lastTrackpadA11yNoticeMs > 0L
                && (now - lastTrackpadA11yNoticeMs) < TRACKPAD_A11Y_NOTICE_COOLDOWN_MS) {
            return;
        }
        lastTrackpadA11yNoticeMs = now;
        trackpadA11yNoticeCount++;
        if (trackpadA11yToast != null) {
            trackpadA11yToast.cancel();
        }
        trackpadA11yToast = Toast.makeText(
                this,
                R.string.trackpad_accessibility_required_toast,
                Toast.LENGTH_SHORT
        );
        trackpadA11yToast.show();
    }

    private TrackpadGestureController createTrackpadGestureController() {
        float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
        float systemTouchSlopPx = ViewConfiguration.get(this).getScaledTouchSlop();
        return new TrackpadGestureController(
                density,
                systemTouchSlopPx,
                new TrackpadGestureController.Listener() {
            @Override
            public void onPointerMove(float dx, float dy) {
                if (pointerController.moveBy(dx, dy)) {
                    updateMousePointerLayout();
                }
            }

            @Override
            public void onPointerMoveAbsolute(
                    float localX,
                    float localY,
                    float panelWidthPx,
                    float panelHeightPx
            ) {
                float[] mapped = TrackpadPointerController.mapPanelToScreen(
                        localX,
                        localY,
                        panelWidthPx,
                        panelHeightPx,
                        pointerController.getScreenWidthPx(),
                        pointerController.getScreenHeightPx()
                );
                pointerController.setPosition(mapped[0], mapped[1]);
                updateMousePointerLayout();
            }

            @Override
            public void onSingleClick() {
                recordTrackpadGesture("click");
                if (!PointerAccessibilityService.isServiceActive()) {
                    showTrackpadAccessibilityRequiredNotice();
                    return;
                }
                final float clickX = pointerController.getPointerX();
                final float clickY = pointerController.getPointerY();
                dispatchTrackpadAccessibilityGesture(
                        clickX,
                        clickY,
                        clickX,
                        clickY,
                        PointerActionController.DEFAULT_CLICK_DURATION_MS,
                        new Runnable() {
                            @Override
                            public void run() {
                                PointerAccessibilityService.click(clickX, clickY);
                            }
                        }
                );
            }

            @Override
            public void onDragStart() {
                recordTrackpadGesture("drag_start");
                ensureRealTimeDragController();
                if (shizukuDragClient != null) {
                    shizukuDragClient.ensureBound();
                }
                RealTimeDragController.DragMode mode = realTimeDragController.startDrag(
                        pointerController.getPointerX(),
                        pointerController.getPointerY(),
                        SystemClock.uptimeMillis()
                );
                if (mode == RealTimeDragController.DragMode.NONE) {
                    showTrackpadAccessibilityRequiredNotice();
                }
            }

            @Override
            public void onDragMove(float dx, float dy) {
                if (pointerController.moveBy(dx, dy)) {
                    updateMousePointerLayout();
                    if (realTimeDragController != null) {
                        realTimeDragController.moveDrag(
                                pointerController.getPointerX(),
                                pointerController.getPointerY(),
                                SystemClock.uptimeMillis()
                        );
                    }
                }
            }

            @Override
            public void onAbsoluteDragStart(
                    float localX,
                    float localY,
                    float panelWidthPx,
                    float panelHeightPx
            ) {
                recordTrackpadGesture("drag_abs_start");
                float[] mapped = TrackpadPointerController.mapPanelToScreen(
                        localX,
                        localY,
                        panelWidthPx,
                        panelHeightPx,
                        pointerController.getScreenWidthPx(),
                        pointerController.getScreenHeightPx()
                );
                pointerController.setPosition(mapped[0], mapped[1]);
                updateMousePointerLayout();
                ensureRealTimeDragController();
                if (shizukuDragClient != null) {
                    shizukuDragClient.ensureBound();
                }
                RealTimeDragController.DragMode mode = realTimeDragController.startDrag(
                        pointerController.getPointerX(),
                        pointerController.getPointerY(),
                        SystemClock.uptimeMillis()
                );
                if (mode == RealTimeDragController.DragMode.NONE) {
                    showTrackpadAccessibilityRequiredNotice();
                }
            }

            @Override
            public void onAbsoluteDragMove(
                    float localX,
                    float localY,
                    float panelWidthPx,
                    float panelHeightPx
            ) {
                float[] mapped = TrackpadPointerController.mapPanelToScreen(
                        localX,
                        localY,
                        panelWidthPx,
                        panelHeightPx,
                        pointerController.getScreenWidthPx(),
                        pointerController.getScreenHeightPx()
                );
                float previousX = pointerController.getPointerX();
                float previousY = pointerController.getPointerY();
                pointerController.setPosition(mapped[0], mapped[1]);
                if (pointerController.getPointerX() != previousX
                        || pointerController.getPointerY() != previousY) {
                    updateMousePointerLayout();
                    if (realTimeDragController != null) {
                        realTimeDragController.moveDrag(
                                pointerController.getPointerX(),
                                pointerController.getPointerY(),
                                SystemClock.uptimeMillis()
                        );
                    }
                }
            }

            @Override
            public void onDragEnd() {
                recordTrackpadGesture("drag_end");
                if (realTimeDragController != null) {
                    realTimeDragController.endDrag(
                            pointerController.getPointerX(),
                            pointerController.getPointerY(),
                            SystemClock.uptimeMillis()
                    );
                }
            }

            @Override
            public void onDragCancel() {
                recordTrackpadGesture("drag_cancel");
                cancelRealTimeDrag();
            }

            @Override
            public void onLongPressStart() {
                recordTrackpadGesture("long_press_start");
                ensureRealTimeDragController();
                if (shizukuDragClient != null) {
                    shizukuDragClient.ensureBound();
                }
                RealTimeDragController.DragMode mode = realTimeDragController.startLongPress(
                        pointerController.getPointerX(),
                        pointerController.getPointerY(),
                        SystemClock.uptimeMillis()
                );
                if (mode == RealTimeDragController.DragMode.NONE) {
                    showTrackpadAccessibilityRequiredNotice();
                }
            }

            @Override
            public void onLongPressEnd() {
                recordTrackpadGesture("long_press_end");
                if (realTimeDragController != null) {
                    realTimeDragController.endDrag(
                            pointerController.getPointerX(),
                            pointerController.getPointerY(),
                            SystemClock.uptimeMillis()
                    );
                }
            }

            @Override
            public void onLongPressCancel() {
                recordTrackpadGesture("long_press_cancel");
                cancelRealTimeDrag();
            }

            @Override
            public void onEdgeGesture(TrackpadGestureController.EdgeGesture gesture) {
                if (gesture == null) {
                    return;
                }
                switch (gesture) {
                    case BACK:
                        recordTrackpadGesture("edge_back");
                        break;
                    case HOME:
                        recordTrackpadGesture("edge_home");
                        break;
                    case RECENTS:
                        recordTrackpadGesture("edge_recents");
                        break;
                    case NOTIFICATIONS:
                        recordTrackpadGesture("edge_notifications");
                        break;
                }
                if (!PointerAccessibilityService.isServiceActive()) {
                    showTrackpadAccessibilityRequiredNotice();
                    return;
                }
                switch (gesture) {
                    case BACK:
                        PointerAccessibilityService.performBack();
                        break;
                    case HOME:
                        performTrackpadBottomEdgeGesture(false);
                        break;
                    case RECENTS:
                        performTrackpadBottomEdgeGesture(true);
                        break;
                    case NOTIFICATIONS:
                        PointerAccessibilityService.performNotifications();
                        break;
                }
            }

            @Override
            public void onEdgeBackPeekStart(TrackpadGestureController.EdgeSide side) {
                recordTrackpadGesture(
                        side == TrackpadGestureController.EdgeSide.LEFT
                                ? "edge_back_peek_left"
                                : "edge_back_peek_right"
                );
                if (!PointerAccessibilityService.isServiceActive()) {
                    showTrackpadAccessibilityRequiredNotice();
                    return;
                }
                startTrackpadEdgeBackPeek(side);
            }

            @Override
            public void onEdgeBackPeekMove(
                    TrackpadGestureController.EdgeSide side,
                    float inwardProgress
            ) {
                updateTrackpadEdgeBackPeekProgress(inwardProgress);
            }

            @Override
            public void onEdgeBackPeekEnd(
                    TrackpadGestureController.EdgeSide side,
                    boolean commitBack
            ) {
                recordTrackpadGesture(commitBack ? "edge_back_peek_commit" : "edge_back_peek_cancel");
                if (!PointerAccessibilityService.isServiceActive()) {
                    cancelTrackpadEdgePeekRunnable();
                    trackpadEdgePeekActive = false;
                    return;
                }
                finishTrackpadEdgeBackPeek(commitBack);
            }

            @Override
            public void onEdgeBottomLiveStart() {
                recordTrackpadGesture("edge_bottom_live_start");
                startTrackpadBottomLive();
            }

            @Override
            public void onEdgeBottomLiveMove(float upwardProgress) {
                updateTrackpadBottomLiveProgress(upwardProgress);
            }

            @Override
            public void onEdgeBottomLiveEnd(TrackpadGestureController.BottomEdgeOutcome outcome) {
                finishTrackpadBottomLive(outcome);
            }

            @Override
            public void onSchedulePendingClick(long delayMs) {
                cancelPendingTrackpadClick();
                pendingTrackpadClickRunnable = new Runnable() {
                    @Override
                    public void run() {
                        pendingTrackpadClickRunnable = null;
                        if (trackpadGestureController != null
                                && buttonsVisible
                                && trackpadPanelAttached
                                && currentButtonState == StatefulButtonView.State.WORKING) {
                            trackpadGestureController.onPendingClickTimeout(SystemClock.uptimeMillis());
                        }
                    }
                };
                mainHandler.postDelayed(pendingTrackpadClickRunnable, delayMs);
            }

            @Override
            public void onCancelPendingClick() {
                cancelPendingTrackpadClick();
            }

            @Override
            public void onScheduleSecondDownHold(long delayMs) {
                cancelPendingTrackpadLongPress();
                pendingTrackpadLongPressRunnable = new Runnable() {
                    @Override
                    public void run() {
                        pendingTrackpadLongPressRunnable = null;
                        if (trackpadGestureController != null
                                && buttonsVisible
                                && trackpadPanelAttached
                                && currentButtonState == StatefulButtonView.State.WORKING) {
                            trackpadGestureController.onSecondDownHoldTimeout(SystemClock.uptimeMillis());
                        }
                    }
                };
                mainHandler.postDelayed(pendingTrackpadLongPressRunnable, delayMs);
            }

            @Override
            public void onCancelSecondDownHold() {
                cancelPendingTrackpadLongPress();
            }

            @Override
            public void onScheduleEdgeHold(long delayMs) {
                cancelPendingTrackpadEdgeHold();
                pendingTrackpadEdgeHoldRunnable = new Runnable() {
                    @Override
                    public void run() {
                        pendingTrackpadEdgeHoldRunnable = null;
                        if (trackpadGestureController != null
                                && buttonsVisible
                                && trackpadEdgeStripAttached
                                && currentButtonState == StatefulButtonView.State.WORKING) {
                            trackpadGestureController.onEdgeHoldTimeout(SystemClock.uptimeMillis());
                            if (trackpadGestureController.isEdgeBottomLiveRecentsReady()) {
                                onTrackpadBottomLiveRecentsReady();
                            }
                        }
                    }
                };
                mainHandler.postDelayed(pendingTrackpadEdgeHoldRunnable, delayMs);
            }

            @Override
            public void onCancelEdgeHold() {
                cancelPendingTrackpadEdgeHold();
            }
        });
    }

    private void setupTrackpadPanelTouchListener(
            final TrackpadPanelView panelView,
            final WindowManager.LayoutParams panelParams,
            final Orientation viewOrientation,
            final String viewLayoutId,
            final String viewLayerId
    ) {
        final TrackpadGestureController gestureController = createTrackpadGestureController();
        trackpadGestureController = gestureController;
        panelView.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long startTime;
            private int touchGeneration = -1;
            private boolean isMoving = false;
            private int activePointerId = MotionEvent.INVALID_POINTER_ID;
            private int nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
            private float nonFingerStartX = 0f;
            private float nonFingerStartY = 0f;
            private float nonFingerLastX = 0f;
            private float nonFingerLastY = 0f;
            private long nonFingerDownTime = 0L;
            private static final int MAX_CLICK_DURATION = 200;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!buttonsVisible || !trackpadPanelAttached) {
                    if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                        activePointerId = MotionEvent.INVALID_POINTER_ID;
                        gestureController.onCancel();
                    }
                    nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                    return false;
                }
                final StatefulButtonView.State state = currentButtonState;
                if (state == StatefulButtonView.State.WORKING) {
                    if (trackpadPassthroughActive) {
                        return false;
                    }
                    return handleWorkingTouch(panelView, gestureController, event);
                }
                if (trackpadPassthroughActive) {
                    cancelTrackpadPassthrough(true);
                }
                if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                    activePointerId = MotionEvent.INVALID_POINTER_ID;
                    gestureController.onCancel();
                }
                nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = panelParams.x;
                        initialY = panelParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        startTime = System.currentTimeMillis();
                        touchGeneration = mountGeneration;
                        isMoving = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (touchGeneration != mountGeneration) {
                            return true;
                        }
                        float dx = event.getRawX() - initialTouchX;
                        float dy = event.getRawY() - initialTouchY;
                        if (Math.abs(dx) > touchSlopPx || Math.abs(dy) > touchSlopPx) {
                            isMoving = true;
                            int screenW = Math.max(1, getResources().getDisplayMetrics().widthPixels);
                            int screenH = Math.max(1, getResources().getDisplayMetrics().heightPixels);
                            panelParams.x = TrackpadPointerController.clampViewPosition(
                                    initialX + Math.round(dx),
                                    panelView.getPanelWidthPx(),
                                    screenW
                            );
                            panelParams.y = TrackpadPointerController.clampViewPosition(
                                    initialY + Math.round(dy),
                                    panelView.getPanelHeightPx(),
                                    screenH
                            );
                            if (panelView.getParent() != null && windowManager != null) {
                                windowManager.updateViewLayout(panelView, panelParams);
                            }
                            updateTrackpadEdgeStripLayout();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (touchGeneration != mountGeneration) {
                            isMoving = false;
                            return true;
                        }
                        long duration = System.currentTimeMillis() - startTime;
                        float upDx = event.getRawX() - initialTouchX;
                        float upDy = event.getRawY() - initialTouchY;
                        if (!isMoving
                                && duration < MAX_CLICK_DURATION
                                && Math.abs(upDx) < touchSlopPx
                                && Math.abs(upDy) < touchSlopPx) {
                            selectTrackpadPanelForEditing();
                        } else if (isMoving) {
                            saveTrackpadPanelGeometry(
                                    panelParams.x,
                                    panelParams.y,
                                    panelView.getPanelWidthDp(),
                                    panelView.getPanelHeightDp(),
                                    viewOrientation,
                                    viewLayoutId,
                                    viewLayerId,
                                    touchGeneration
                            );
                            if (editSelectionTarget == EditSelectionTarget.TRACKPAD_PANEL) {
                                positionEditSizeBarForCurrentSelection();
                            }
                        }
                        isMoving = false;
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        isMoving = false;
                        return false;
                    default:
                        return false;
                }
            }

            private boolean handleWorkingTouch(
                    TrackpadPanelView view,
                    TrackpadGestureController controller,
                    MotionEvent event
            ) {
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        int pointerIndex = event.getActionIndex();
                        if (!TrackpadGestureController.isFingerTool(event.getToolType(pointerIndex))) {
                            if (activePointerId == MotionEvent.INVALID_POINTER_ID) {
                                nonFingerPointerId = event.getPointerId(pointerIndex);
                                nonFingerStartX = resolveRawX(event, pointerIndex);
                                nonFingerStartY = resolveRawY(event, pointerIndex);
                                nonFingerLastX = nonFingerStartX;
                                nonFingerLastY = nonFingerStartY;
                                nonFingerDownTime = event.getEventTime();
                                return true;
                            }
                            return false;
                        }
                        nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                        activePointerId = event.getPointerId(pointerIndex);
                        float panelW = view.getWidth() > 0 ? view.getWidth() : view.getPanelWidthPx();
                        float panelH = view.getHeight() > 0 ? view.getHeight() : view.getPanelHeightPx();
                        controller.onDown(
                                event.getX(pointerIndex),
                                event.getY(pointerIndex),
                                resolveRawX(event, pointerIndex),
                                resolveRawY(event, pointerIndex),
                                panelW,
                                panelH,
                                event.getEventTime()
                        );
                        return true;
                    }
                    case MotionEvent.ACTION_POINTER_DOWN:
                        // Ignora punteros secundarios (incluido mouse) sin cancelar el puntero activo.
                        return activePointerId != MotionEvent.INVALID_POINTER_ID
                                || nonFingerPointerId != MotionEvent.INVALID_POINTER_ID;
                    case MotionEvent.ACTION_MOVE: {
                        if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                            int activeIndex = event.findPointerIndex(activePointerId);
                            if (activeIndex < 0
                                    || !TrackpadGestureController.isFingerTool(event.getToolType(activeIndex))) {
                                return false;
                            }
                            controller.onMove(
                                    resolveRawX(event, activeIndex),
                                    resolveRawY(event, activeIndex),
                                    event.getX(activeIndex),
                                    event.getY(activeIndex),
                                    event.getEventTime()
                            );
                            return true;
                        }
                        if (nonFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            int nfIndex = event.findPointerIndex(nonFingerPointerId);
                            if (nfIndex >= 0) {
                                nonFingerLastX = resolveRawX(event, nfIndex);
                                nonFingerLastY = resolveRawY(event, nfIndex);
                            }
                            return true;
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_POINTER_UP: {
                        int pointerIndex = event.getActionIndex();
                        int pointerId = event.getPointerId(pointerIndex);
                        if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                            if (pointerId == activePointerId) {
                                activePointerId = MotionEvent.INVALID_POINTER_ID;
                                controller.onUp(
                                        resolveRawX(event, pointerIndex),
                                        resolveRawY(event, pointerIndex),
                                        event.getEventTime()
                                );
                            }
                            return true;
                        }
                        if (nonFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            if (pointerId == nonFingerPointerId) {
                                float endX = resolveRawX(event, pointerIndex);
                                float endY = resolveRawY(event, pointerIndex);
                                long elapsed = event.getEventTime() - nonFingerDownTime;
                                nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                                forwardNonFingerTouchThroughPanel(
                                        nonFingerStartX,
                                        nonFingerStartY,
                                        endX,
                                        endY,
                                        elapsed
                                );
                            }
                            return true;
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_UP: {
                        if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                            int activeIndex = event.findPointerIndex(activePointerId);
                            activePointerId = MotionEvent.INVALID_POINTER_ID;
                            if (activeIndex < 0
                                    || !TrackpadGestureController.isFingerTool(event.getToolType(activeIndex))) {
                                controller.onCancel();
                                return false;
                            }
                            controller.onUp(
                                    resolveRawX(event, activeIndex),
                                    resolveRawY(event, activeIndex),
                                    event.getEventTime()
                            );
                            return true;
                        }
                        if (nonFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            int nfIndex = event.findPointerIndex(nonFingerPointerId);
                            float endX = nfIndex >= 0
                                    ? resolveRawX(event, nfIndex)
                                    : nonFingerLastX;
                            float endY = nfIndex >= 0
                                    ? resolveRawY(event, nfIndex)
                                    : nonFingerLastY;
                            long elapsed = event.getEventTime() - nonFingerDownTime;
                            nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                            forwardNonFingerTouchThroughPanel(
                                    nonFingerStartX,
                                    nonFingerStartY,
                                    endX,
                                    endY,
                                    elapsed
                            );
                            return true;
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_CANCEL: {
                        nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                        if (activePointerId != MotionEvent.INVALID_POINTER_ID) {
                            activePointerId = MotionEvent.INVALID_POINTER_ID;
                            controller.onCancel();
                        }
                        return false;
                    }
                    default:
                        return false;
                }
            }

            private float resolveRawX(MotionEvent event, int pointerIndex) {
                if (pointerIndex == 0) {
                    return event.getRawX();
                }
                return event.getRawX() + (event.getX(pointerIndex) - event.getX(0));
            }

            private float resolveRawY(MotionEvent event, int pointerIndex) {
                if (pointerIndex == 0) {
                    return event.getRawY();
                }
                return event.getRawY() + (event.getY(pointerIndex) - event.getY(0));
            }
        });

        panelView.setOnHoverListener(new View.OnHoverListener() {
            @Override
            public boolean onHover(View v, MotionEvent event) {
                // El panel no consume eventos hover de mouse/stylus ni desactiva el toque de dedo:
                // cualquier clic no-dedo se reenvía de forma momentánea al soltar en handleWorkingTouch.
                return false;
            }
        });
    }

    private void setupTrackpadEdgeStripTouchListener(final TrackpadEdgeStripView stripView) {
        stripView.setTouchHandler(new TrackpadEdgeStripView.TouchHandler() {
            private int nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
            private float nonFingerStartX = 0f;
            private float nonFingerStartY = 0f;
            private float nonFingerLastX = 0f;
            private float nonFingerLastY = 0f;
            private long nonFingerDownTime = 0L;

            @Override
            public boolean onStripTouch(MotionEvent event) {
                if (!buttonsVisible || !trackpadEdgeStripAttached || trackpadPassthroughActive) {
                    trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                    trackpadEdgeStripActiveFingerDeviceId = 0;
                    nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                    return false;
                }
                if (currentButtonState != StatefulButtonView.State.WORKING) {
                    trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                    trackpadEdgeStripActiveFingerDeviceId = 0;
                    nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                    return false;
                }
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        int pointerIndex = event.getActionIndex();
                        if (!TrackpadGestureController.isFingerTool(event.getToolType(pointerIndex))) {
                            if (trackpadEdgeStripActiveFingerPointerId == MotionEvent.INVALID_POINTER_ID) {
                                nonFingerPointerId = event.getPointerId(pointerIndex);
                                nonFingerStartX = resolveEventRawX(event, pointerIndex);
                                nonFingerStartY = resolveEventRawY(event, pointerIndex);
                                nonFingerLastX = nonFingerStartX;
                                nonFingerLastY = nonFingerStartY;
                                nonFingerDownTime = event.getEventTime();
                                return true;
                            }
                            return false;
                        }
                        nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                        trackpadEdgeStripActiveFingerPointerId = event.getPointerId(pointerIndex);
                        trackpadEdgeStripActiveFingerDeviceId = event.getDeviceId();
                        trackpadEdgeStripTouchCount++;
                        float rawX = resolveEventRawX(event, pointerIndex);
                        float rawY = resolveEventRawY(event, pointerIndex);
                        trackpadEdgeTouchRawY = rawY;
                        if (trackpadGestureController != null) {
                            TrackpadGestureController.EdgeSide side = classifyEdgeStripTouchSide(rawX, rawY);
                            if (side == TrackpadGestureController.EdgeSide.BOTTOM
                                    || side == TrackpadGestureController.EdgeSide.LEFT
                                    || side == TrackpadGestureController.EdgeSide.RIGHT) {
                                if (side == TrackpadGestureController.EdgeSide.BOTTOM) {
                                    cancelTrackpadBottomLiveImmediate();
                                } else {
                                    cancelTrackpadEdgeBackLiveImmediate();
                                }
                                trackpadEdgeStripActiveFingerPointerId = event.getPointerId(pointerIndex);
                                trackpadEdgeStripActiveFingerDeviceId = event.getDeviceId();
                                if (trackpadEdgeStripActiveFingerDeviceId > 0
                                        && readSystemNavigationMode() == 2
                                        && Build.VERSION.SDK_INT
                                                >= TrackpadPointerController.MIN_LIVE_BOTTOM_GESTURE_API_LEVEL
                                        && isBottomLiveShizukuReady()) {
                                    startTrackpadEdgeKernelReader(side, rawX, rawY);
                                }
                            }
                            trackpadGestureController.onEdgeStripDown(
                                    side,
                                    rawX,
                                    rawY,
                                    event.getEventTime()
                            );
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_POINTER_DOWN:
                        return trackpadEdgeStripActiveFingerPointerId != MotionEvent.INVALID_POINTER_ID
                                || nonFingerPointerId != MotionEvent.INVALID_POINTER_ID;
                    case MotionEvent.ACTION_MOVE: {
                        if (trackpadEdgeStripActiveFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            int activeIndex = event.findPointerIndex(trackpadEdgeStripActiveFingerPointerId);
                            if (activeIndex < 0
                                    || !TrackpadGestureController.isFingerTool(event.getToolType(activeIndex))) {
                                return false;
                            }
                            if (trackpadGestureController != null) {
                                trackpadGestureController.onEdgeStripMove(
                                        resolveEventRawX(event, activeIndex),
                                        resolveEventRawY(event, activeIndex),
                                        event.getEventTime()
                                );
                                if (!trackpadGestureController.isEdgeBottomPending()
                                        && !trackpadGestureController.isEdgeBottomLive()
                                        && !trackpadGestureController.isEdgeBackPending()
                                        && !trackpadGestureController.isEdgeBackPeeking()) {
                                    stopTrackpadBottomKernelReader();
                                }
                            }
                            return true;
                        }
                        if (nonFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            int nfIndex = event.findPointerIndex(nonFingerPointerId);
                            if (nfIndex >= 0) {
                                nonFingerLastX = resolveEventRawX(event, nfIndex);
                                nonFingerLastY = resolveEventRawY(event, nfIndex);
                            }
                            return true;
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_POINTER_UP: {
                        int pointerIndex = event.getActionIndex();
                        int pointerId = event.getPointerId(pointerIndex);
                        if (trackpadEdgeStripActiveFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            if (pointerId == trackpadEdgeStripActiveFingerPointerId) {
                                trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                                trackpadEdgeStripActiveFingerDeviceId = 0;
                                stopTrackpadBottomKernelReader();
                                if (trackpadGestureController != null) {
                                    trackpadGestureController.onEdgeStripUp(
                                            resolveEventRawX(event, pointerIndex),
                                            resolveEventRawY(event, pointerIndex),
                                            event.getEventTime()
                                    );
                                }
                            }
                            return true;
                        }
                        if (nonFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            if (pointerId == nonFingerPointerId) {
                                float endX = resolveEventRawX(event, pointerIndex);
                                float endY = resolveEventRawY(event, pointerIndex);
                                long elapsed = event.getEventTime() - nonFingerDownTime;
                                nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                                forwardNonFingerTouchThroughPanel(
                                        nonFingerStartX,
                                        nonFingerStartY,
                                        endX,
                                        endY,
                                        elapsed
                                );
                            }
                            return true;
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_UP: {
                        if (trackpadEdgeStripActiveFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            int activeIndex = event.findPointerIndex(trackpadEdgeStripActiveFingerPointerId);
                            trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                            trackpadEdgeStripActiveFingerDeviceId = 0;
                            stopTrackpadBottomKernelReader();
                            if (trackpadGestureController != null) {
                                if (activeIndex >= 0
                                        && TrackpadGestureController.isFingerTool(event.getToolType(activeIndex))) {
                                    trackpadGestureController.onEdgeStripUp(
                                            resolveEventRawX(event, activeIndex),
                                            resolveEventRawY(event, activeIndex),
                                            event.getEventTime()
                                    );
                                } else {
                                    trackpadGestureController.onEdgeStripCancel();
                                }
                            }
                            return true;
                        }
                        if (nonFingerPointerId != MotionEvent.INVALID_POINTER_ID) {
                            int nfIndex = event.findPointerIndex(nonFingerPointerId);
                            float endX = nfIndex >= 0
                                    ? resolveEventRawX(event, nfIndex)
                                    : nonFingerLastX;
                            float endY = nfIndex >= 0
                                    ? resolveEventRawY(event, nfIndex)
                                    : nonFingerLastY;
                            long elapsed = event.getEventTime() - nonFingerDownTime;
                            nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                            forwardNonFingerTouchThroughPanel(
                                    nonFingerStartX,
                                    nonFingerStartY,
                                    endX,
                                    endY,
                                    elapsed
                            );
                            return true;
                        }
                        return false;
                    }
                    case MotionEvent.ACTION_CANCEL:
                        if (TrackpadGestureController.isSelfTriggeredPeekCancel(
                                trackpadEdgePeekActive,
                                trackpadEdgePeekSelfCancelIgnored,
                                SystemClock.uptimeMillis() - trackpadEdgePeekStartUptimeMs,
                                TRACKPAD_EDGE_PEEK_SELF_CANCEL_WINDOW_MS,
                                trackpadEdgeStripActiveFingerDeviceId,
                                event.getDeviceId()
                        )) {
                            trackpadEdgePeekSelfCancelIgnored = true;
                            return true;
                        }
                        if (trackpadEdgeStripActiveFingerDeviceId > 0
                                && trackpadBottomKernelSessionId != 0L
                                && shizukuTouchEventReader != null
                                && shizukuTouchEventReader.isSessionActive(trackpadBottomKernelSessionId)
                                && trackpadGestureController != null
                                && (trackpadGestureController.isEdgeBottomLive()
                                || trackpadGestureController.isEdgeBackPeeking())) {
                            trackpadBottomKernelPilfered = true;
                            trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                            trackpadEdgeStripActiveFingerDeviceId = 0;
                            return true;
                        }
                        stopTrackpadBottomKernelReader();
                        if (trackpadEdgeStripActiveFingerPointerId != MotionEvent.INVALID_POINTER_ID
                                && trackpadGestureController != null) {
                            trackpadGestureController.onEdgeStripCancel();
                        }
                        trackpadEdgeStripActiveFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                        trackpadEdgeStripActiveFingerDeviceId = 0;
                        nonFingerPointerId = MotionEvent.INVALID_POINTER_ID;
                        return false;
                    default:
                        return false;
                }
            }
        });
        stripView.setOnHoverListener(new View.OnHoverListener() {
            @Override
            public boolean onHover(View v, MotionEvent event) {
                return false;
            }
        });
    }

    private TrackpadGestureController.EdgeSide classifyEdgeStripTouchSide(float rawX, float rawY) {
        if (!trackpadPanelAttached || trackpadPanelView == null) {
            return TrackpadGestureController.EdgeSide.NONE;
        }
        int width = trackpadPanelView.getWidth() > 0
                ? trackpadPanelView.getWidth()
                : trackpadPanelView.getPanelWidthPx();
        int height = trackpadPanelView.getHeight() > 0
                ? trackpadPanelView.getHeight()
                : trackpadPanelView.getPanelHeightPx();
        if (width <= 0 || height <= 0) {
            return TrackpadGestureController.EdgeSide.NONE;
        }
        trackpadPanelView.getLocationOnScreen(trackpadPanelLocationTmp);
        float left = trackpadPanelLocationTmp[0];
        float top = trackpadPanelLocationTmp[1];
        return TrackpadPointerController.classifyEdgeStripSide(
                rawX,
                rawY,
                left,
                top,
                left + width,
                top + height
        );
    }

    private static float resolveEventRawX(MotionEvent event, int pointerIndex) {
        if (pointerIndex == 0) {
            return event.getRawX();
        }
        return event.getRawX() + (event.getX(pointerIndex) - event.getX(0));
    }

    private static float resolveEventRawY(MotionEvent event, int pointerIndex) {
        if (pointerIndex == 0) {
            return event.getRawY();
        }
        return event.getRawY() + (event.getY(pointerIndex) - event.getY(0));
    }

    private void setupTrackpadExtraButtonTouchListener(
            final TrackpadExtraButtonEntry extraEntry,
            final Orientation viewOrientation,
            final String viewLayoutId,
            final String viewLayerId
    ) {
        final StatefulButtonView extraView = extraEntry.view;
        final WindowManager.LayoutParams extraParams = extraEntry.params;
        final String buttonId = extraView.getButtonValue();
        extraView.setOnTouchListener(new View.OnTouchListener() {
            private static final int MAX_CLICK_DURATION = 200;
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long startTime;
            private int touchGeneration = -1;
            private boolean isMoving = false;
            private boolean repeatEligibleOnDown = false;
            private boolean repeatStartedDuringTouch = false;
            private StatefulButtonView.Direction lastSwipeDirection = StatefulButtonView.Direction.NONE;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!buttonsVisible || !trackpadViewsVisible) {
                    return false;
                }
                final StatefulButtonView.State state = currentButtonState;
                if (state == StatefulButtonView.State.WORKING
                        && swipeTraceActive
                        && !Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                    return true;
                }
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = extraParams.x;
                        initialY = extraParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        startTime = System.currentTimeMillis();
                        touchGeneration = mountGeneration;
                        isMoving = false;
                        repeatEligibleOnDown = false;
                        repeatStartedDuringTouch = false;
                        lastSwipeDirection = StatefulButtonView.Direction.NONE;
                        cancelSwipeModifierHold();
                        swipeModifierLocked = false;
                        if (state == StatefulButtonView.State.WORKING) {
                            boolean exemptFromSwipeTrace = extraView.hasSwipeTypingModeAction()
                                    || extraView.isSuggestionAction();
                            if (SwipeTypingPolicy.shouldStartSwipeTrace(
                                    swipeTypingModeActive,
                                    exemptFromSwipeTrace
                            )) {
                                prepareSwipeTraceSnapshot(
                                        buttonId,
                                        initialTouchX,
                                        initialTouchY,
                                        touchGeneration
                                );
                            } else {
                                cancelActiveSwipeTrace();
                            }
                            if (extraView.getAssignedModifier() != null) {
                                cancelKeyRepeat();
                                startModifierHold(extraView, touchGeneration);
                            } else {
                                cancelModifierHold();
                                modifierLockedOnHold = false;
                                repeatEligibleOnDown = startKeyRepeatIfEligible(
                                        extraView,
                                        touchGeneration
                                );
                            }
                        } else {
                            cancelActiveSwipeTrace();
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
                            extraView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (state == StatefulButtonView.State.EDITING) {
                            if (touchGeneration != mountGeneration) {
                                return true;
                            }
                            float editDx = event.getRawX() - initialTouchX;
                            float editDy = event.getRawY() - initialTouchY;
                            if (Math.abs(editDx) > touchSlopPx || Math.abs(editDy) > touchSlopPx) {
                                isMoving = true;
                                float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
                                int sizePx = Math.max(1, Math.round(extraView.getSizeDp() * density));
                                int widthPx = extraView.getWidth() > 0 ? extraView.getWidth() : sizePx;
                                int screenW = Math.max(1, getResources().getDisplayMetrics().widthPixels);
                                int screenH = Math.max(1, getResources().getDisplayMetrics().heightPixels);
                                extraParams.x = TrackpadPointerController.clampViewPosition(
                                        initialX + Math.round(editDx),
                                        widthPx,
                                        screenW
                                );
                                extraParams.y = TrackpadPointerController.clampViewPosition(
                                        initialY + Math.round(editDy),
                                        sizePx,
                                        screenH
                                );
                                extraEntry.baseLeftX = extraParams.x;
                                if (extraView.getParent() != null && windowManager != null) {
                                    windowManager.updateViewLayout(extraView, extraParams);
                                }
                            }
                            return true;
                        }
                        if (state != StatefulButtonView.State.WORKING) {
                            return true;
                        }
                        float moveDeltaX = event.getRawX() - initialTouchX;
                        float moveDeltaY = event.getRawY() - initialTouchY;
                        boolean exceedsTouchSlop = Math.abs(moveDeltaX) > touchSlopPx
                                || Math.abs(moveDeltaY) > touchSlopPx;
                        if (exceedsTouchSlop || isMoving || swipeModifierHoldRunnable != null) {
                            if (!isMoving) {
                                isMoving = true;
                                if (keyRepeatStarted) {
                                    repeatStartedDuringTouch = true;
                                }
                                cancelKeyRepeat();
                                cancelModifierHold();
                            }
                            boolean exemptFromSwipeTrace = extraView.hasSwipeTypingModeAction()
                                    || extraView.isSuggestionAction();
                            if (!SwipeTypingPolicy.shouldAllowDirectionalSwipe(
                                    swipeTypingModeActive,
                                    exemptFromSwipeTrace
                            )) {
                                cancelSwipeModifierHold();
                                swipeModifierLocked = false;
                                lastSwipeDirection = StatefulButtonView.Direction.NONE;
                                if (!keyRepeatStarted
                                        && !repeatStartedDuringTouch
                                        && !modifierLockedOnHold
                                        && touchGeneration == mountGeneration
                                        && swipeTraceMountGeneration == touchGeneration
                                        && Objects.equals(buttonId, swipeTraceOriginButtonId)
                                        && Objects.equals(swipeTraceLayerId, activeLayerId)) {
                                    boolean justStartedTrace = !swipeTraceActive;
                                    swipeTraceActive = true;
                                    float rawX = event.getRawX();
                                    float rawY = event.getRawY();
                                    swipeTracePoints.add(new SwipePathResolver.TracePoint(rawX, rawY));
                                    if (justStartedTrace) {
                                        if (ensureSwipeTrailOverlayAttached() && swipeTrailOverlayView != null) {
                                            swipeTrailOverlayView.startTrail(initialTouchX, initialTouchY);
                                            swipeTrailOverlayView.addTrailPoint(rawX, rawY);
                                        }
                                    } else if (swipeTrailOverlayAttached && swipeTrailOverlayView != null) {
                                        swipeTrailOverlayView.addTrailPoint(rawX, rawY);
                                    }
                                }
                                return true;
                            }
                            StatefulButtonView.Direction currentDirection =
                                    calculateSwipeDirection(moveDeltaX, moveDeltaY);
                            if (!swipeModifierLocked) {
                                StatefulButtonView.Direction previousDirection = lastSwipeDirection;
                                boolean currentIsModifier = currentDirection != StatefulButtonView.Direction.NONE
                                        && CustomKeyboardApp.isDirectionModifier(
                                                buttonId,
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
                                            extraView,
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
                                            extraView,
                                            currentDirection,
                                            touchGeneration
                                    );
                                }
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (state == StatefulButtonView.State.EDITING) {
                            if (touchGeneration != mountGeneration) {
                                isMoving = false;
                                return true;
                            }
                            float editDx = event.getRawX() - initialTouchX;
                            float editDy = event.getRawY() - initialTouchY;
                            boolean withinSlop = Math.abs(editDx) < touchSlopPx && Math.abs(editDy) < touchSlopPx;
                            long duration = System.currentTimeMillis() - startTime;
                            if (!isMoving && duration < MAX_CLICK_DURATION && withinSlop) {
                                selectTrackpadExtraButtonForEditing(buttonId);
                            } else if (isMoving) {
                                saveTrackpadExtraButtonGeometry(
                                        buttonId,
                                        extraParams.x,
                                        extraParams.y,
                                        extraView.getSizeDp(),
                                        viewOrientation,
                                        viewLayoutId,
                                        viewLayerId,
                                        touchGeneration
                                );
                                if (editSelectionTarget == EditSelectionTarget.TRACKPAD_EXTRA_BUTTON
                                        && Objects.equals(selectedButtonId, buttonId)) {
                                    positionEditSizeBarForCurrentSelection();
                                }
                            }
                            isMoving = false;
                            return true;
                        }
                        if (state != StatefulButtonView.State.WORKING) {
                            return true;
                        }
                        long endTime = System.currentTimeMillis();
                        float dx = event.getRawX() - initialTouchX;
                        float dy = event.getRawY() - initialTouchY;

                        final boolean wasRepeatStarted = keyRepeatStarted || repeatStartedDuringTouch;
                        final boolean wasRepeatEligible = repeatEligibleOnDown;
                        repeatEligibleOnDown = false;
                        repeatStartedDuringTouch = false;
                        lastSwipeDirection = StatefulButtonView.Direction.NONE;
                        cancelKeyRepeat();

                        final boolean wasModifierLocked = modifierLockedOnHold;
                        modifierLockedOnHold = false;
                        cancelModifierHold();

                        final boolean wasSwipeModifierLocked = swipeModifierLocked;
                        swipeModifierLocked = false;
                        cancelSwipeModifierHold();

                        if (wasModifierLocked || wasSwipeModifierLocked) {
                            if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                                cancelActiveSwipeTrace();
                            }
                            recordTrackpadGesture("extra_hold");
                            return true;
                        }

                        if (wasRepeatStarted) {
                            if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                                cancelActiveSwipeTrace();
                            }
                            return true;
                        }

                        if (swipeTraceActive && Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                            if (touchGeneration == mountGeneration
                                    && swipeTraceMountGeneration == touchGeneration
                                    && Objects.equals(swipeTraceLayerId, activeLayerId)
                                    && swipeTypingModeActive) {
                                float endRawX = event.getRawX();
                                float endRawY = event.getRawY();
                                swipeTracePoints.add(new SwipePathResolver.TracePoint(endRawX, endRawY));
                                if (swipeTrailOverlayAttached && swipeTrailOverlayView != null) {
                                    swipeTrailOverlayView.addTrailPoint(endRawX, endRawY);
                                    swipeTrailOverlayView.finishTrail();
                                }
                                List<String> resolvedPath = SwipePathResolver.resolve(
                                        swipeTraceOriginButtonId,
                                        swipeTraceButtonBounds,
                                        swipeTraceLayerId,
                                        swipeTracePoints,
                                        swipeTraceEdgeInsetPx
                                );
                                CustomKeyboardApp.SwipeTraceResult traceResult =
                                        CustomKeyboardApp.dispatchSwipeTrace(resolvedPath, swipeTraceLayerId);
                                if (ButtonHapticPolicy.shouldTriggerSwipeWordCommit(
                                        state,
                                        buttonsVisible,
                                        hapticFeedbackEnabled,
                                        traceResult == CustomKeyboardApp.SwipeTraceResult.COMMITTED
                                )) {
                                    extraView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                                }
                                recordTrackpadGesture("extra_trace");
                                clearActiveSwipeTraceData();
                            } else {
                                cancelActiveSwipeTrace();
                            }
                            return true;
                        }
                        if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                            cancelActiveSwipeTrace();
                        }

                        long pressDuration = endTime - startTime;
                        boolean withinSlop = Math.abs(dx) < touchSlopPx && Math.abs(dy) < touchSlopPx;
                        boolean isModifierButton = extraView.getAssignedModifier() != null;

                        // 1. Click
                        if (withinSlop && !isMoving
                                && (pressDuration < MAX_CLICK_DURATION || wasRepeatEligible || isModifierButton)
                                && KeyRepeatPolicy.shouldTriggerTapOnRelease(
                                        true,
                                        buttonsVisible,
                                        wasRepeatStarted
                                )) {
                            recordTrackpadGesture("extra_click");
                            if (CustomKeyboardApp.isServiceRunning()) {
                                extraView.performClickAction();
                            } else {
                                handleLocalActionWithoutIme(buttonId, GestureType.CLICK);
                            }
                            return true;
                        }

                        // 2. Hold
                        if (!isMoving
                                && pressDuration >= holdTimeoutMs
                                && withinSlop) {
                            recordTrackpadGesture("extra_hold");
                            if (CustomKeyboardApp.isServiceRunning()) {
                                extraView.performHoldAction();
                            } else {
                                handleLocalActionWithoutIme(buttonId, GestureType.HOLD);
                            }
                            return true;
                        }

                        // 3. Swipe direccional
                        boolean exemptFromSwipeTrace = extraView.hasSwipeTypingModeAction()
                                || extraView.isSuggestionAction();
                        if (isMoving
                                && SwipeTypingPolicy.shouldAllowDirectionalSwipe(
                                        swipeTypingModeActive,
                                        exemptFromSwipeTrace
                                )
                                && (Math.abs(dx) > swipeMinDistancePx || Math.abs(dy) > swipeMinDistancePx)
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
                            StatefulButtonView.Direction direction = calculateSwipeDirection(dx, dy);
                            if (direction != StatefulButtonView.Direction.NONE) {
                                recordTrackpadGesture("extra_swipe_"
                                        + direction.name().toLowerCase(java.util.Locale.US));
                                if (CustomKeyboardApp.isServiceRunning()) {
                                    extraView.performSwipeAction(direction);
                                } else {
                                    GestureType gesture = GestureType.fromName(direction.name());
                                    if (gesture != null) {
                                        handleLocalActionWithoutIme(buttonId, gesture);
                                    }
                                }
                            }
                            return true;
                        }
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        isMoving = false;
                        repeatEligibleOnDown = false;
                        repeatStartedDuringTouch = false;
                        lastSwipeDirection = StatefulButtonView.Direction.NONE;
                        cancelKeyRepeat();
                        cancelModifierHold();
                        modifierLockedOnHold = false;
                        cancelSwipeModifierHold();
                        swipeModifierLocked = false;
                        if (Objects.equals(buttonId, swipeTraceOriginButtonId)) {
                            cancelActiveSwipeTrace();
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private void setupTrackpadSwitchTouchListener(
            final StatefulButtonView switchView,
            final WindowManager.LayoutParams switchParams,
            final Orientation viewOrientation,
            final String viewLayoutId,
            final String viewLayerId
    ) {
        switchView.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long startTime;
            private int touchGeneration = -1;
            private boolean isMoving = false;
            private static final int MAX_CLICK_DURATION = 250;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!buttonsVisible || !trackpadSwitchButtonAttached) {
                    return false;
                }
                final StatefulButtonView.State state = currentButtonState;
                switch (event.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        initialX = switchParams.x;
                        initialY = switchParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        startTime = System.currentTimeMillis();
                        touchGeneration = mountGeneration;
                        isMoving = false;
                        if (ButtonHapticPolicy.shouldTriggerKeyTap(
                                state,
                                buttonsVisible,
                                hapticFeedbackEnabled,
                                event.getAction()
                        )) {
                            switchView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        }
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (state == StatefulButtonView.State.EDITING) {
                            if (touchGeneration != mountGeneration) {
                                return true;
                            }
                            float dx = event.getRawX() - initialTouchX;
                            float dy = event.getRawY() - initialTouchY;
                            if (Math.abs(dx) > touchSlopPx || Math.abs(dy) > touchSlopPx) {
                                isMoving = true;
                                float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
                                int sizePx = Math.max(1, Math.round(switchView.getSizeDp() * density));
                                int screenW = Math.max(1, getResources().getDisplayMetrics().widthPixels);
                                int screenH = Math.max(1, getResources().getDisplayMetrics().heightPixels);
                                switchParams.x = TrackpadPointerController.clampViewPosition(
                                        initialX + Math.round(dx),
                                        sizePx,
                                        screenW
                                );
                                switchParams.y = TrackpadPointerController.clampViewPosition(
                                        initialY + Math.round(dy),
                                        sizePx,
                                        screenH
                                );
                                if (switchView.getParent() != null && windowManager != null) {
                                    windowManager.updateViewLayout(switchView, switchParams);
                                }
                            }
                            return true;
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        float dx = event.getRawX() - initialTouchX;
                        float dy = event.getRawY() - initialTouchY;
                        boolean withinSlop = Math.abs(dx) < touchSlopPx && Math.abs(dy) < touchSlopPx;
                        if (state == StatefulButtonView.State.WORKING) {
                            if (withinSlop) {
                                if (CustomKeyboardApp.isServiceRunning()) {
                                    switchView.performClickAction();
                                } else {
                                    handleLocalActionWithoutIme(switchView.getButtonValue(), GestureType.CLICK);
                                }
                            }
                            return true;
                        } else if (state == StatefulButtonView.State.EDITING) {
                            if (touchGeneration != mountGeneration) {
                                isMoving = false;
                                return true;
                            }
                            long duration = System.currentTimeMillis() - startTime;
                            if (!isMoving && duration < MAX_CLICK_DURATION && withinSlop) {
                                selectTrackpadSwitchButtonForEditing();
                            } else if (isMoving) {
                                saveTrackpadSwitchButtonGeometry(
                                        switchParams.x,
                                        switchParams.y,
                                        switchView.getSizeDp(),
                                        viewOrientation,
                                        viewLayoutId,
                                        viewLayerId,
                                        touchGeneration
                                );
                                if (editSelectionTarget == EditSelectionTarget.TRACKPAD_SWITCH_BUTTON) {
                                    positionEditSizeBarForCurrentSelection();
                                }
                            }
                            isMoving = false;
                            return true;
                        }
                        return false;
                    case MotionEvent.ACTION_CANCEL:
                        isMoving = false;
                        return false;
                    default:
                        return false;
                }
            }
        });
    }

    private void saveTrackpadPanelGeometry(
            int x,
            int y,
            int widthDp,
            int heightDp,
            Orientation targetOrientation,
            String targetLayoutId,
            String targetLayerId,
            int expectedGeneration
    ) {
        if (configRepository == null
                || targetOrientation == null
                || targetLayerId == null
                || expectedGeneration != mountGeneration) {
            return;
        }
        configRepository.updateTrackpadPanel(
                targetOrientation,
                targetLayoutId,
                targetLayerId,
                x,
                y,
                widthDp,
                heightDp
        );
    }

    private void saveTrackpadSwitchButtonGeometry(
            int x,
            int y,
            int sizeDp,
            Orientation targetOrientation,
            String targetLayoutId,
            String targetLayerId,
            int expectedGeneration
    ) {
        if (configRepository == null
                || targetOrientation == null
                || targetLayerId == null
                || expectedGeneration != mountGeneration) {
            return;
        }
        int clamped = ButtonConfig.clampSizeDp(sizeDp);
        configRepository.updateTrackpadSwitchButton(
                targetOrientation,
                targetLayoutId,
                targetLayerId,
                x,
                y,
                clamped,
                clamped
        );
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
                    cancelPendingTrackpadLongPress();
                    cancelTrackpadBottomLiveImmediate();
                    if (trackpadGestureController != null) {
                        trackpadGestureController.onCancel();
                    }
                    cancelRealTimeDrag();
                    if (VoiceDictationPolicy.shouldCancelOnButtonState(true)) {
                        cancelVoiceDictationForEditing();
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
                    if (intent.hasExtra(EXTRA_ACTIVE_LAYER_ID)) {
                        String broadcastLayerId = intent.getStringExtra(EXTRA_ACTIVE_LAYER_ID);
                        String currentLayerId = mountedLayerId != null ? mountedLayerId : activeLayerId;
                        if (broadcastLayerId != null && currentLayerId != null
                                && !Objects.equals(broadcastLayerId, currentLayerId)) {
                            return;
                        }
                    }
                }

                if (dataList != null) {
                    boolean activeIsTrackpad = trackpadViewsVisible;
                    if (!activeIsTrackpad && configRepository != null) {
                        KeyboardConfig cfg = configRepository.load();
                        activeIsTrackpad = isTrackpadLayer(resolveCurrentLayout(cfg));
                    }
                    boolean layerChanged = !Objects.equals(activeLayerId, mountedLayerId);
                    if (buttonsVisible) {
                        if (!dataList.equals(currentItems) || activeIsTrackpad || layerChanged) {
                            updateButtons(dataList);
                        }
                    } else {
                        // Si las teclas están ocultas y cambió la lista, descartar las viejas sin mostrar nada
                        // para reconstruirlas recién al abrir el teclado.
                        if (!dataList.equals(currentItems) || activeIsTrackpad || layerChanged) {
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
                boolean activeIsTrackpad = trackpadViewsVisible;
                if (!activeIsTrackpad && configRepository != null) {
                    KeyboardConfig cfg = configRepository.load();
                    activeIsTrackpad = isTrackpadLayer(resolveCurrentLayout(cfg));
                }
                boolean sameMounted = !activeIsTrackpad
                        && Objects.equals(editingOrientation, mountedOrientation)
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
            swipeTypingModeActive = false;
            latestSwipeTypingModeActive = false;
            voiceDictationListening = false;
            latestVoiceDictationListening = false;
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
                            entry.baseWidthPx = statefulButton.getBaseWidthPx();
                            entry.suggestionAnchorEdge = resolveButtonSuggestionAnchorEdge(
                                    activeLayout,
                                    statefulButton.getButtonValue()
                            );
                            applyModifierStateToView(statefulButton);
                            applySwipeTypingModeToView(statefulButton);
                            applyVoiceDictationListeningToView(statefulButton);
                            applySuggestionToEntry(entry, latestSuggestion, true);
                            break;
                        }
                    }
                    LayerConfig mountedLayer = trackpadMountedLayerId != null && activeLayout != null
                            ? activeLayout.findLayerById(trackpadMountedLayerId)
                            : null;
                    for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
                        if (updatedButtonValue.equals(entry.buttonId)) {
                            entry.view.refreshForLayer(activeLayout, activeLayerId);
                            int updatedWidth = entry.view.getBaseWidthPx();
                            if (updatedWidth > 0) {
                                entry.baseWidthPx = updatedWidth;
                            }
                            ButtonConfig extraCfg = mountedLayer != null
                                    ? mountedLayer.findTrackpadButton(entry.buttonId)
                                    : null;
                            if (extraCfg != null) {
                                entry.suggestionAnchorEdge = extraCfg.getSuggestionAnchorEdge();
                            }
                            applyModifierStateToView(entry.view);
                            applySwipeTypingModeToView(entry.view);
                            applyVoiceDictationListeningToView(entry.view);
                            applySuggestionToTrackpadExtraEntry(entry, latestSuggestion, true);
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
            trackpadEdgeStripDp = config.getTrackpadEdgeStripDp();
            if (floatingButtons.isEmpty() && trackpadPanelView == null) {
                return;
            }
            KeyboardLayoutConfig activeLayout = resolveCurrentLayout(config);
            for (FloatingButtonEntry entry : floatingButtons) {
                entry.view.applyStyle(resolveButtonStyle(activeLayout, entry.view.getButtonValue()));
                if (!floatingButtonAnimationEnabled && buttonsVisible) {
                    entry.view.resetAnimationState();
                }
            }
            if (trackpadPanelView != null) {
                trackpadPanelView.applyStyle(
                        activeLayout != null ? activeLayout.getDefaultStyle() : ButtonStyle.defaultTranslucent()
                );
                updateTrackpadEdgeStripLayout();
            }
            if (activeLayout != null && trackpadMountedLayerId != null) {
                LayerConfig mountedLayer = activeLayout.findLayerById(trackpadMountedLayerId);
                if (mountedLayer != null && mountedLayer.isTrackpad()) {
                    if (trackpadSwitchButtonView != null) {
                        ButtonConfig switchCfg = mountedLayer.getTrackpadSwitchButton();
                        trackpadSwitchButtonView.applyStyle(
                                switchCfg != null
                                        ? activeLayout.resolveStyle(switchCfg)
                                        : activeLayout.getDefaultStyle()
                        );
                    }
                    for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
                        ButtonConfig extraCfg = mountedLayer.findTrackpadButton(entry.buttonId);
                        entry.view.applyStyle(
                                extraCfg != null
                                        ? activeLayout.resolveStyle(extraCfg)
                                        : activeLayout.getDefaultStyle()
                        );
                        if (!floatingButtonAnimationEnabled && buttonsVisible) {
                            entry.view.resetAnimationState();
                        }
                    }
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
        cancelActiveSwipeTrace();
        cancelTrackpadGestures();
        unregisterEvdevProbeObserver();
        if (shizukuTouchEventReader != null) {
            shizukuTouchEventReader.release();
            shizukuTouchEventReader = null;
        }
        if (shizukuDragClient != null) {
            shizukuDragClient.release();
            shizukuDragClient = null;
        }
        realTimeDragController = null;
        if (trackpadA11yToast != null) {
            trackpadA11yToast.cancel();
            trackpadA11yToast = null;
        }
        if (activeInstanceRef != null && activeInstanceRef.get() == this) {
            activeInstanceRef.clear();
            activeInstanceRef = null;
        }
        currentModifierStates.clear();
        swipeTypingModeActive = false;
        latestSwipeTypingModeActive = false;
        voiceDictationListening = false;
        latestVoiceDictationListening = false;
        activeLayerId = null;
        removeAllFloatingViews();
        hideClipboardPanel();
        clipboardPanelController = null;
        clipboardPanelHistoryManager = null;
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
                    + " visibles=" + (buttonsVisible ? "si" : "no")
                    + " trazo=" + (swipeTypingModeActive ? "si" : "no")
                    + " estela=" + (swipeTrailOverlayAttached ? "si" : "no")
                    + " dictado=" + (voiceDictationListening ? "si" : "no"));
            String stripRectStr = (trackpadEdgeStripAttached && trackpadEdgeStripParams != null)
                    ? (trackpadEdgeStripParams.x + "," + trackpadEdgeStripParams.y
                    + "," + trackpadEdgeStripParams.width + "," + trackpadEdgeStripParams.height)
                    : "-";
            String evdevPath = shizukuTouchEventReader != null
                    ? shizukuTouchEventReader.getCachedDevicePath()
                    : null;
            writer.println("SugarType-trackpad: visible=" + (trackpadViewsVisible ? "si" : "no")
                    + " panel=" + (trackpadPanelAttached ? "si" : "no")
                    + " franja=" + (trackpadEdgeStripAttached ? "si" : "no")
                    + " franja_dp=" + trackpadEdgeStripDp
                    + " franja_rect=" + stripRectStr
                    + " franja_toques=" + trackpadEdgeStripTouchCount
                    + " boton=" + (trackpadSwitchButtonAttached ? "si" : "no")
                    + " extras=" + trackpadExtraButtons.size()
                    + " puntero=" + (mousePointerAttached ? "si" : "no")
                    + " x=" + pointerController.getPointerXInt()
                    + " y=" + pointerController.getPointerYInt()
                    + " gesto=" + lastTrackpadGesture
                    + " seq=" + trackpadGestureSeq
                    + " a11y=" + (PointerAccessibilityService.isServiceActive() ? "si" : "no")
                    + " aviso=" + trackpadA11yNoticeCount
                    + " shizuku=" + (shizukuDragClient != null && shizukuDragClient.isLiveReady() ? "si" : "no")
                    + " drag_modo=" + (realTimeDragController != null ? realTimeDragController.getModeDumpValue() : "-")
                    + " evdev_activo=" + (shizukuTouchEventReader != null && shizukuTouchEventReader.isSessionActive() ? "si" : "no")
                    + " evdev_dev=" + (evdevPath != null ? evdevPath : "-")
                    + " bottom_modo=" + lastTrackpadBottomMode);
            for (FloatingButtonEntry entry : floatingButtons) {
                if (entry.view.isSuggestionAction()) {
                    int w = entry.view.getCurrentWidthPx();
                    writer.println("SugarType-sugerencia: id=" + entry.view.getButtonValue()
                            + " x=" + entry.params.x
                            + " w=" + w
                            + " r=" + (entry.params.x + w)
                            + " borde=" + entry.suggestionAnchorEdge.name());
                }
            }
            for (TrackpadExtraButtonEntry entry : trackpadExtraButtons) {
                if (entry.view != null && entry.view.isSuggestionAction()) {
                    int w = entry.view.getCurrentWidthPx();
                    writer.println("SugarType-sugerencia: id=" + entry.buttonId
                            + " x=" + entry.params.x
                            + " w=" + w
                            + " r=" + (entry.params.x + w)
                            + " borde=" + entry.suggestionAnchorEdge.name());
                }
            }
        }
    }

    // --- Puente de verificación SOLO debug + sugartype_verificacion=1 (SUG-124) ---

    private boolean isDebugBuild() {
        try {
            return (getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean isDebugVerificationProbeEnabled() {
        if (!isDebugBuild()) {
            return false;
        }
        try {
            return "1".equals(Settings.Global.getString(
                    getContentResolver(), EstadoPrueba.AJUSTE));
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void registerEvdevProbeObserver() {
        if (evdevProbeObserver != null) {
            return;
        }
        try {
            String raw = Settings.Global.getString(getContentResolver(), SETTING_EVDEV_PROBE);
            if (raw != null && !raw.trim().isEmpty()) {
                String[] parts = raw.trim().split(":");
                evdevProbeLastSeq = Integer.parseInt(parts[0].trim());
            }
        } catch (RuntimeException ignored) {
            evdevProbeLastSeq = 0;
        }
        evdevProbeObserver = new ContentObserver(mainHandler) {
            @Override
            public void onChange(boolean selfChange) {
                handlePendingEvdevProbeCommand();
            }
        };
        ContentResolver resolver = getContentResolver();
        resolver.registerContentObserver(
                Settings.Global.getUriFor(SETTING_EVDEV_PROBE),
                false,
                evdevProbeObserver
        );
    }

    private void unregisterEvdevProbeObserver() {
        if (evdevProbeObserver != null) {
            try {
                getContentResolver().unregisterContentObserver(evdevProbeObserver);
            } catch (RuntimeException ignored) {
                // Ignorar al cerrar.
            }
            evdevProbeObserver = null;
        }
    }

    private void handlePendingEvdevProbeCommand() {
        if (!isDebugVerificationProbeEnabled()) {
            return;
        }
        String raw;
        try {
            raw = Settings.Global.getString(getContentResolver(), SETTING_EVDEV_PROBE);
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
        final int seq;
        try {
            seq = Integer.parseInt(parts[0].trim());
        } catch (NumberFormatException e) {
            return;
        }
        if (seq <= evdevProbeLastSeq) {
            return;
        }
        evdevProbeLastSeq = seq;
        String action = parts[1].trim();
        if ("reader_stop".equals(action)) {
            stopTrackpadBottomKernelReader();
            return;
        }
        if (!buttonsVisible
                || !trackpadEdgeStripAttached
                || currentButtonState != StatefulButtonView.State.WORKING
                || trackpadGestureController == null) {
            return;
        }
        if ("discover".equals(action)) {
            ensureTouchEventReader();
            Thread t = new Thread(new Runnable() {
                @Override
                public void run() {
                    if (shizukuTouchEventReader != null) {
                        shizukuTouchEventReader.discoverTouchDeviceSync();
                    }
                }
            }, "SugarType-EvdevDiscover");
            t.setDaemon(true);
            t.start();
            return;
        }
        if ("reader_start".equals(action) && parts.length >= 4) {
            try {
                float x = Float.parseFloat(parts[2].trim());
                float y = Float.parseFloat(parts[3].trim());
                startTrackpadBottomKernelReader(x, y);
            } catch (NumberFormatException ignored) {
                // Ignorar comando inválido.
            }
            return;
        }
        long now = SystemClock.uptimeMillis();
        if ("sim_down".equals(action) && parts.length >= 4) {
            try {
                float x = Float.parseFloat(parts[2].trim());
                float y = Float.parseFloat(parts[3].trim());
                cancelTrackpadBottomLiveImmediate();
                trackpadBottomLiveDebugProbeActive = true;
                trackpadGestureController.onEdgeStripDown(
                        TrackpadGestureController.EdgeSide.BOTTOM,
                        x,
                        y,
                        now
                );
            } catch (NumberFormatException ignored) {
                trackpadBottomLiveDebugProbeActive = false;
            }
        } else if ("sim_move".equals(action) && parts.length >= 3) {
            try {
                float y = Float.parseFloat(parts[2].trim());
                trackpadGestureController.onEdgeBottomLiveExternalMove(y, now);
            } catch (NumberFormatException ignored) {
                // Ignorar comando inválido.
            }
        } else if ("sim_up".equals(action) && parts.length >= 3) {
            try {
                float y = Float.parseFloat(parts[2].trim());
                trackpadGestureController.onEdgeBottomLiveExternalUp(y, now);
            } catch (NumberFormatException ignored) {
                // Ignorar comando inválido.
            } finally {
                trackpadBottomLiveDebugProbeActive = false;
            }
        } else if ("sim_cancel".equals(action)) {
            trackpadGestureController.onEdgeStripCancel();
            trackpadBottomLiveDebugProbeActive = false;
        }
    }
}
