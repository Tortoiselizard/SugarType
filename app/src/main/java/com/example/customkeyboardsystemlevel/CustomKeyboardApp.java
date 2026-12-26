package com.example.customkeyboardsystemlevel;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.view.WindowCompat;

import com.example.customkeyboardsystemlevel.clipboard.ClipboardHistoryManager;
import com.example.customkeyboardsystemlevel.clipboard.ClipboardMonitor;
import com.example.customkeyboardsystemlevel.clipboard.SharedPrefsClipboardStorage;
import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyCatalog;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.ModifierKey;
import com.example.customkeyboardsystemlevel.config.Orientation;
import com.example.customkeyboardsystemlevel.config.SharedPrefsConfigStorage;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class CustomKeyboardApp extends InputMethodService {

    enum SwipeTraceResult {
        COMMITTED,
        NO_MATCH,
        IGNORED_FIELD
    }

    private interface KeyActionListener {
        void onKeyClick(String buttonValue);
        void onKeyHold(String buttonValue);
        void onKeySwipe(String buttonValue, StatefulButtonView.Direction direction);
        SwipeTraceResult onSwipeTrace(List<String> buttonIds, String layerId);
        void onModifierLock(String buttonValue);
        void onSwipeModifierLock(String buttonValue, StatefulButtonView.Direction direction);
        boolean canRepeatPrimary(String buttonValue);
        boolean canRepeatDirection(String buttonValue, StatefulButtonView.Direction direction);
        boolean isDirectionModifier(String buttonValue, StatefulButtonView.Direction direction);
    }

    private static final long ROTATION_REOPEN_WINDOW_MS = 2500L;
    private static final long ROTATION_IGNORE_HIDE_MS = 1500L;
    private static final long PREDICTOR_WAIT_STEP_MS = 25L;
    private static final long PREDICTOR_MAX_WAIT_MS = 15_000L;

    private static final Object PREDICTOR_BUILD_LOCK = new Object();
    private static final Object GLIDE_DECODER_LOCK = new Object();
    private static volatile WordPrefixPredictor sharedWordPrefixPredictor = null;
    private static volatile WordDictionary sharedPredictorDictionary = null;
    private static volatile GlideWordDecoder sharedGlideWordDecoder = null;
    private static volatile WordDictionary sharedGlideDictionary = null;
    private static boolean predictorBuildInProgress = false;
    private static WeakReference<CustomKeyboardApp> activeAppRef;
    private static WeakReference<KeyActionListener> activeListenerRef;

    private final ArrayList<Integer> dataList = new ArrayList<>();
    private final ModifierStateManager modifierStateManager = new ModifierStateManager();
    private final ActiveLayerController activeLayerController = new ActiveLayerController();
    private static final int SWIPE_TRACE_CANDIDATE_LIMIT = 6;
    private final SwipeAlternativeTracker swipeAlternativeTracker = new SwipeAlternativeTracker();
    private final SuggestionCycleController suggestionCycleController = new SuggestionCycleController();
    private KeyboardConfigRepository configRepository;
    private SharedPreferences sharedPreferences;
    private SharedPreferences.OnSharedPreferenceChangeListener prefsListener;
    private KeyActionListener keyActionListener;
    private boolean floatingServiceRequested = false;
    private boolean floatingButtonsVisible = false;
    private boolean openedManuallyWithoutInput = false;
    private long lastVisibleFinishUptimeMs = 0L;
    private long reopenAfterConfigChangeUntilMs = 0L;
    private long rotationIgnoreHideUntilMs = 0L;
    private String lastVisiblePackageName = null;
    private Orientation currentOrientation = Orientation.PORTRAIT;
    private String currentLayoutId = null;
    private boolean suggestionsAllowed = false;
    private boolean learningAllowed = false;
    private boolean userWordLearningEnabled = KeyboardConfig.DEFAULT_USER_WORD_LEARNING_ENABLED;
    private CurrentWordExtractor.WordContext currentWordContext = CurrentWordExtractor.WordContext.EMPTY;
    private String currentWord = "";
    private String currentSuggestion = "";
    private boolean hasActiveSelection = false;
    private boolean swipeTypingModeEnabled = false;
    private UserWordStore userWordStore;
    private UserBigramStore userBigramStore;
    private VoiceDictationCoordinator voiceDictationCoordinator;
    private Toast voiceDictationToast;
    private ClipboardHistoryManager clipboardHistoryManager;
    private ClipboardMonitor clipboardMonitor;

    static boolean isServiceRunning() {
        WeakReference<CustomKeyboardApp> ref = activeAppRef;
        return ref != null && ref.get() != null;
    }

    static boolean hasActiveInput() {
        WeakReference<CustomKeyboardApp> ref = activeAppRef;
        CustomKeyboardApp app = (ref != null) ? ref.get() : null;
        return app != null && app.hasActiveTextInput();
    }

    static boolean openFromFloatingBall() {
        WeakReference<CustomKeyboardApp> ref = activeAppRef;
        CustomKeyboardApp app = (ref != null) ? ref.get() : null;
        if (app == null) {
            return false;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            app.showFromFloatingBall();
        } else {
            new Handler(Looper.getMainLooper()).post(app::showFromFloatingBall);
        }
        return true;
    }

    static void dispatchClick(String buttonValue) {
        if (buttonValue == null) {
            return;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        if (listener != null) {
            listener.onKeyClick(buttonValue);
        }
    }

    static void dispatchHold(String buttonValue) {
        if (buttonValue == null) {
            return;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        if (listener != null) {
            listener.onKeyHold(buttonValue);
        }
    }

    static void dispatchSwipe(String buttonValue, StatefulButtonView.Direction direction) {
        if (buttonValue == null || direction == null || direction == StatefulButtonView.Direction.NONE) {
            return;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        if (listener != null) {
            listener.onKeySwipe(buttonValue, direction);
        }
    }

    static SwipeTraceResult dispatchSwipeTrace(List<String> buttonIds, String layerId) {
        if (buttonIds == null || buttonIds.isEmpty()) {
            return SwipeTraceResult.NO_MATCH;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        if (listener == null) {
            return SwipeTraceResult.IGNORED_FIELD;
        }
        return listener.onSwipeTrace(Collections.unmodifiableList(new ArrayList<>(buttonIds)), layerId);
    }

    static void dispatchModifierLock(String buttonValue) {
        if (buttonValue == null) {
            return;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        if (listener != null) {
            listener.onModifierLock(buttonValue);
        }
    }

    static void dispatchSwipeModifierLock(String buttonValue, StatefulButtonView.Direction direction) {
        if (buttonValue == null || direction == null || direction == StatefulButtonView.Direction.NONE) {
            return;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        if (listener != null) {
            listener.onSwipeModifierLock(buttonValue, direction);
        }
    }

    static boolean canRepeatPrimary(String buttonValue) {
        if (buttonValue == null) {
            return false;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        return listener != null && listener.canRepeatPrimary(buttonValue);
    }

    static boolean canRepeatDirection(String buttonValue, StatefulButtonView.Direction direction) {
        if (buttonValue == null || direction == null || direction == StatefulButtonView.Direction.NONE) {
            return false;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        return listener != null && listener.canRepeatDirection(buttonValue, direction);
    }

    static boolean isDirectionModifier(String buttonValue, StatefulButtonView.Direction direction) {
        if (buttonValue == null || direction == null || direction == StatefulButtonView.Direction.NONE) {
            return false;
        }
        WeakReference<KeyActionListener> ref = activeListenerRef;
        KeyActionListener listener = (ref != null) ? ref.get() : null;
        return listener != null && listener.isDirectionModifier(buttonValue, direction);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        activeAppRef = new WeakReference<>(this);
        SpanishDictionaryLoader.preloadAsync(getApplicationContext());
        schedulePredictorBuildAsync();
        userWordStore = UserWordStore.getInstance(getApplicationContext());
        userWordStore.loadAsync();
        userBigramStore = UserBigramStore.getInstance(getApplicationContext());
        userBigramStore.loadAsync();

        configRepository = new KeyboardConfigRepository(this);
        sharedPreferences = getSharedPreferences(SharedPrefsConfigStorage.CONFIG_PREFS_NAME, MODE_PRIVATE);
        loadConfigFromRepository();

        prefsListener = (prefs, key) -> {
            if (key == null || SharedPrefsConfigStorage.KEY_CONFIG_JSON.equals(key)) {
                loadConfigFromRepository();
            }
        };
        sharedPreferences.registerOnSharedPreferenceChangeListener(prefsListener);

        keyActionListener = new KeyActionListener() {
            @Override
            public void onKeyClick(String buttonValue) {
                handleKeyClick(buttonValue);
            }

            @Override
            public void onKeyHold(String buttonValue) {
                handleKeyHold(buttonValue);
            }

            @Override
            public void onKeySwipe(String buttonValue, StatefulButtonView.Direction direction) {
                handleKeySwipe(buttonValue, direction);
            }

            @Override
            public SwipeTraceResult onSwipeTrace(List<String> buttonIds, String layerId) {
                return handleSwipeTrace(buttonValueListOrEmpty(buttonIds), layerId);
            }

            @Override
            public void onModifierLock(String buttonValue) {
                handleModifierLock(buttonValue);
            }

            @Override
            public void onSwipeModifierLock(String buttonValue, StatefulButtonView.Direction direction) {
                handleSwipeModifierLock(buttonValue, direction);
            }

            @Override
            public boolean canRepeatPrimary(String buttonValue) {
                return isButtonRepeatable(buttonValue);
            }

            @Override
            public boolean canRepeatDirection(String buttonValue, StatefulButtonView.Direction direction) {
                return isDirectionRepeatable(buttonValue, direction);
            }

            @Override
            public boolean isDirectionModifier(String buttonValue, StatefulButtonView.Direction direction) {
                return isDirectionModifierAction(buttonValue, direction);
            }
        };
        activeListenerRef = new WeakReference<>(keyActionListener);
        voiceDictationCoordinator = new VoiceDictationCoordinator(
                new AndroidSpeechRecognizerEngine(this),
                () -> VoicePermissionHelper.hasRecordAudioPermission(this),
                createVoiceDictationHost()
        );
        clipboardHistoryManager = new ClipboardHistoryManager(new SharedPrefsClipboardStorage(this));
        clipboardMonitor = new ClipboardMonitor(this, clipboardHistoryManager);
        clipboardMonitor.start();
    }

    @Override
    public View onCreateInputView() {
        FrameLayout container = new FrameLayout(this);
        container.setBackgroundColor(Color.TRANSPARENT);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0));

        View minimalView = new View(this);
        minimalView.setBackgroundColor(Color.TRANSPARENT);
        minimalView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0));
        container.addView(minimalView);
        return container;
    }

    @Override
    public boolean onEvaluateInputViewShown() {
        super.onEvaluateInputViewShown();
        return false;
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public boolean onShowInputRequested(int flags, boolean configChange) {
        EditorInfo info = getCurrentInputEditorInfo();
        boolean hasConnection = getCurrentInputConnection() != null;
        int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
        if (InputVisibilityPolicy.shouldShowOnRequest(info != null, inputType, hasConnection)) {
            updateLastVisiblePackage(info);
            showFloatingButtons();
            refreshSuggestionState(info, hasActiveSelection, true);
        }
        return false;
    }

    @Override
    public void onStartInput(EditorInfo attribute, boolean restarting) {
        super.onStartInput(attribute, restarting);
        if (clipboardMonitor != null) {
            clipboardMonitor.captureCurrentClip();
        }
        cancelVoiceDictationSession();
        swipeAlternativeTracker.clear();
        hasActiveSelection = hasInitialSelection(attribute);
        refreshSuggestionState(attribute, hasActiveSelection);
        boolean hasConnection = getCurrentInputConnection() != null;
        int inputType = attribute != null ? attribute.inputType : InputType.TYPE_NULL;
        String packageName = attribute != null ? attribute.packageName : null;
        boolean hasRealInput = FloatingBallLaunchPolicy.hasActiveTextInput(
                attribute != null,
                inputType,
                hasConnection
        );
        if (openedManuallyWithoutInput && hasRealInput) {
            openedManuallyWithoutInput = false;
        }
        if (SwipeTypingPolicy.shouldResetOnPackageChange(lastVisiblePackageName, packageName)) {
            resetSwipeTypingMode();
        }
        long now = SystemClock.uptimeMillis();
        boolean withinReopenWindow = reopenAfterConfigChangeUntilMs > 0L
                && now <= reopenAfterConfigChangeUntilMs;
        InputVisibilityPolicy.StartInputAction action = InputVisibilityPolicy.decideOnStartInput(
                attribute != null,
                inputType,
                hasConnection,
                packageName,
                lastVisiblePackageName,
                floatingButtonsVisible,
                restarting,
                withinReopenWindow
        );
        if (action == InputVisibilityPolicy.StartInputAction.HIDE) {
            if (FloatingBallLaunchPolicy.shouldKeepManualOverlayWithoutInput(
                    openedManuallyWithoutInput,
                    attribute != null,
                    inputType,
                    hasConnection
            )) {
                return;
            }
            rotationIgnoreHideUntilMs = 0L;
            hideFloatingButtons();
            return;
        }
        if (action == InputVisibilityPolicy.StartInputAction.REOPEN) {
            reopenAfterConfigChangeUntilMs = 0L;
            updateLastVisiblePackage(attribute);
            showFloatingButtons();
            return;
        }
        if (reopenAfterConfigChangeUntilMs > 0L && now > reopenAfterConfigChangeUntilMs) {
            reopenAfterConfigChangeUntilMs = 0L;
        }
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        refreshSuggestionState(info, hasActiveSelection, true);
    }

    @Override
    public void onUpdateSelection(
            int oldSelStart,
            int oldSelEnd,
            int newSelStart,
            int newSelEnd,
            int candidatesStart,
            int candidatesEnd
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd);
        hasActiveSelection = newSelStart != newSelEnd;
        if (swipeAlternativeTracker.isActive()) {
            InputConnection ic = getCurrentInputConnection();
            CharSequence beforeCursor = ic != null
                    ? ic.getTextBeforeCursor(swipeAlternativeTracker.getRequiredLookbackChars(), 0)
                    : null;
            if (swipeAlternativeTracker.onSelectionChanged(beforeCursor, newSelStart, newSelEnd)) {
                return;
            }
        }
        refreshSuggestionState(getCurrentInputEditorInfo(), hasActiveSelection);
    }

    @Override
    public void onFinishInput() {
        super.onFinishInput();
        cancelVoiceDictationSession();
        clearSuggestionState();
        if (userWordStore != null) {
            userWordStore.flushAsync();
        }
        if (userBigramStore != null) {
            userBigramStore.flushAsync();
        }
        if (openedManuallyWithoutInput) {
            return;
        }
        if (floatingButtonsVisible) {
            lastVisibleFinishUptimeMs = SystemClock.uptimeMillis();
        }
        hideFloatingButtons();
    }

    @Override
    public void hideWindow() {
        super.hideWindow();
        if (openedManuallyWithoutInput || shouldIgnoreHideDuringRotation()) {
            return;
        }
        cancelVoiceDictationSession();
        if (floatingButtonsVisible) {
            lastVisibleFinishUptimeMs = SystemClock.uptimeMillis();
        }
        hideFloatingButtons();
    }

    @Override
    public void onConfigureWindow(Window win, boolean isFullscreen, boolean isCandidatesOnly) {
        super.onConfigureWindow(win, isFullscreen, isCandidatesOnly);
        configureTransparentImeWindow(win);
    }

    @Override
    public void onComputeInsets(Insets outInsets) {
        super.onComputeInsets(outInsets);
        int decorHeight = 0;
        Dialog dialog = getWindow();
        if (dialog != null && dialog.getWindow() != null) {
            decorHeight = dialog.getWindow().getDecorView().getHeight();
        }
        if (decorHeight <= 0) {
            decorHeight = getResources().getDisplayMetrics().heightPixels;
        }
        outInsets.contentTopInsets = decorHeight;
        outInsets.visibleTopInsets = decorHeight;
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION;
        outInsets.touchableRegion.setEmpty();
    }

    private void configureTransparentImeWindow(Window window) {
        if (window == null) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.setNavigationBarContrastEnforced(false);
        }
        WindowCompat.setDecorFitsSystemWindows(window, false);
        View decorView = window.getDecorView();
        if (decorView != null) {
            decorView.setBackgroundColor(Color.TRANSPARENT);
        }
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        Dialog dialog = getWindow();
        if (dialog != null) {
            configureTransparentImeWindow(dialog.getWindow());
        }
        EditorInfo info = getCurrentInputEditorInfo();
        updateLastVisiblePackage(info);
        showFloatingButtons();
        refreshSuggestionState(info, hasActiveSelection, true);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Orientation newOrientation = OrientationLayoutResolver.resolveOrientation(newConfig);
        if (newOrientation == currentOrientation) {
            return;
        }
        cancelVoiceDictationSession();
        long now = SystemClock.uptimeMillis();
        boolean wasOpenBeforeRotation = floatingButtonsVisible
                || (lastVisibleFinishUptimeMs > 0L && (now - lastVisibleFinishUptimeMs) <= ROTATION_REOPEN_WINDOW_MS);
        loadConfigFromRepository(newOrientation);
        activeLayerController.resetToBase();
        clearAllModifiers();
        resetSwipeTypingMode();
        if (wasOpenBeforeRotation) {
            reopenAfterConfigChangeUntilMs = now + ROTATION_REOPEN_WINDOW_MS;
            rotationIgnoreHideUntilMs = now + ROTATION_IGNORE_HIDE_MS;
            EditorInfo info = getCurrentInputEditorInfo();
            boolean hasConnection = getCurrentInputConnection() != null;
            int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
            String packageName = info != null ? info.packageName : null;
            if (InputVisibilityPolicy.shouldReopenOnConfigChange(
                    wasOpenBeforeRotation,
                    floatingButtonsVisible,
                    info != null,
                    inputType,
                    hasConnection,
                    packageName,
                    lastVisiblePackageName
            )) {
                updateLastVisiblePackage(info);
                showFloatingButtons(newOrientation);
            }
        }
    }

    @Override
    public void onWindowHidden() {
        super.onWindowHidden();
        if (openedManuallyWithoutInput || shouldIgnoreHideDuringRotation()) {
            return;
        }
        cancelVoiceDictationSession();
        if (floatingButtonsVisible) {
            lastVisibleFinishUptimeMs = SystemClock.uptimeMillis();
        }
        hideFloatingButtons();
    }

    private boolean shouldIgnoreHideDuringRotation() {
        boolean withinWindow = rotationIgnoreHideUntilMs > 0L
                && SystemClock.uptimeMillis() <= rotationIgnoreHideUntilMs;
        EditorInfo info = getCurrentInputEditorInfo();
        boolean hasConnection = getCurrentInputConnection() != null;
        int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
        String packageName = info != null ? info.packageName : null;
        return InputVisibilityPolicy.shouldIgnoreHideDuringRotation(
                withinWindow,
                info != null,
                inputType,
                hasConnection,
                packageName,
                lastVisiblePackageName
        );
    }

    private void updateLastVisiblePackage(EditorInfo info) {
        if (info != null && info.packageName != null && !info.packageName.isEmpty()) {
            lastVisiblePackageName = info.packageName;
        }
    }

    private boolean hasActiveTextInput() {
        EditorInfo info = getCurrentInputEditorInfo();
        boolean hasConnection = getCurrentInputConnection() != null;
        int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
        return FloatingBallLaunchPolicy.hasActiveTextInput(info != null, inputType, hasConnection);
    }

    private void showFromFloatingBall() {
        if (!FloatingBallLaunchPolicy.canLaunchFromFloatingBall(FloatingButtonService.isEditingActive())) {
            return;
        }
        Orientation orientation = OrientationLayoutResolver.resolveOrientation(getResources().getConfiguration());
        loadConfigFromRepository(orientation);
        boolean hasInput = hasActiveTextInput();
        KeyboardLayoutConfig activeLayout = null;
        if (configRepository != null) {
            activeLayout = KeyboardConfigRepository.resolveActiveLayout(configRepository.load(), orientation);
        }
        String targetLayerId = FloatingBallLaunchPolicy.resolveTargetLayerId(activeLayout, hasInput);
        openedManuallyWithoutInput = !hasInput;
        if (hasInput) {
            updateLastVisiblePackage(getCurrentInputEditorInfo());
        }
        showFloatingButtons(orientation, targetLayerId);
        if (hasInput) {
            refreshSuggestionState(getCurrentInputEditorInfo(), hasActiveSelection, true);
        }
    }

    private void showFloatingButtons() {
        showFloatingButtons(OrientationLayoutResolver.resolveOrientation(getResources().getConfiguration()), null);
    }

    private void showFloatingButtons(Orientation targetOrientation) {
        showFloatingButtons(targetOrientation, null);
    }

    private void showFloatingButtons(Orientation targetOrientation, String requestedLayerId) {
        reopenAfterConfigChangeUntilMs = 0L;
        lastVisibleFinishUptimeMs = 0L;
        Orientation orientation = targetOrientation != null
                ? targetOrientation
                : OrientationLayoutResolver.resolveOrientation(getResources().getConfiguration());
        loadConfigFromRepository(orientation);
        String resolvedLayerId;
        if (requestedLayerId != null && !requestedLayerId.isEmpty()
                && activeLayerController.switchToLayer(requestedLayerId)) {
            resolvedLayerId = activeLayerController.getActiveLayerId();
        } else {
            // Opción A aprobada por Troy: al abrir/reabrir el teclado vuelve siempre a Capa Base.
            openedManuallyWithoutInput = false;
            resolvedLayerId = activeLayerController.resetToBase();
        }
        clearAllModifiers();
        resetSwipeTypingMode();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(this, FloatingButtonService.class);
            intent.setAction(FloatingButtonService.ACTION_SHOW);
            intent.putIntegerArrayListExtra(MainActivity.DATA_LIST_KEY, new ArrayList<>(dataList));
            intent.putExtra(MainActivity.INITIAL_STATE_KEY, MainActivity.STATE_WORKING_VALUE);
            intent.putExtra(MainActivity.EXTRA_ORIENTATION, orientation.name());
            if (currentLayoutId != null) {
                intent.putExtra(MainActivity.EXTRA_LAYOUT_ID, currentLayoutId);
            }
            intent.putExtra(FloatingButtonService.EXTRA_ACTIVE_LAYER_ID, resolvedLayerId);
            startService(intent);
            floatingServiceRequested = true;
            floatingButtonsVisible = true;
            FloatingButtonService.updateActiveLayer(resolvedLayerId);
            syncModifierVisuals();
            syncSwipeTypingModeVisuals();
            FloatingButtonService.updateVoiceDictationListening(
                    voiceDictationCoordinator != null && voiceDictationCoordinator.isListening()
            );
            FloatingButtonService.updateSuggestion(currentSuggestion);
        }
    }

    private void hideFloatingButtons() {
        openedManuallyWithoutInput = false;
        cancelVoiceDictationSession();
        resetSwipeTypingMode();
        swipeAlternativeTracker.clear();
        if (!floatingButtonsVisible) {
            FloatingButtonService.closeClipboardPanel();
            return;
        }
        floatingButtonsVisible = false;
        FloatingButtonService.closeClipboardPanel();
        clearAllModifiers();
        activeLayerController.resetToBase();
        if (floatingServiceRequested) {
            Intent intent = new Intent(this, FloatingButtonService.class);
            intent.setAction(FloatingButtonService.ACTION_HIDE);
            startService(intent);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (clipboardMonitor != null) {
            clipboardMonitor.stop();
            clipboardMonitor = null;
        }
        clipboardHistoryManager = null;
        releaseVoiceDictationCoordinator();
        clearAllModifiers();
        resetSwipeTypingMode();
        // Al cambiar de teclado sin esconder este, quitar las teclas flotantes (SUG-27)
        stopService(new Intent(this, FloatingButtonService.class));
        floatingServiceRequested = false;
        floatingButtonsVisible = false;
        openedManuallyWithoutInput = false;
        reopenAfterConfigChangeUntilMs = 0L;
        lastVisibleFinishUptimeMs = 0L;
        rotationIgnoreHideUntilMs = 0L;
        lastVisiblePackageName = null;
        if (activeAppRef != null && activeAppRef.get() == this) {
            activeAppRef.clear();
            activeAppRef = null;
        }
        if (activeListenerRef != null && activeListenerRef.get() == keyActionListener) {
            activeListenerRef.clear();
            activeListenerRef = null;
        }
        keyActionListener = null;
        if (sharedPreferences != null && prefsListener != null) {
            sharedPreferences.unregisterOnSharedPreferenceChangeListener(prefsListener);
            prefsListener = null;
        }
        sharedPreferences = null;
        configRepository = null;
        currentLayoutId = null;
        clearSuggestionState();
        if (userWordStore != null) {
            userWordStore.flushAsync();
            userWordStore = null;
        }
        if (userBigramStore != null) {
            userBigramStore.flushAsync();
            userBigramStore = null;
        }
        activeLayerController.clear();
        dataList.clear();
    }

    private void loadConfigFromRepository() {
        Orientation orientation = OrientationLayoutResolver.resolveOrientation(getResources().getConfiguration());
        loadConfigFromRepository(orientation);
    }

    private void loadConfigFromRepository(Orientation orientation) {
        Orientation targetOrientation = orientation != null ? orientation : Orientation.PORTRAIT;
        currentOrientation = targetOrientation;
        currentLayoutId = null;
        dataList.clear();
        if (configRepository == null) {
            activeLayerController.clear();
            return;
        }
        KeyboardConfig config = configRepository.load();
        boolean previousLearningEnabled = userWordLearningEnabled;
        userWordLearningEnabled = config.isUserWordLearningEnabled();
        FloatingBallService.syncWithConfig(this);
        KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                config,
                targetOrientation
        );
        if (activeLayout == null) {
            activeLayerController.clear();
            if (previousLearningEnabled != userWordLearningEnabled) {
                syncLearningPreferenceChange();
            }
            return;
        }
        currentLayoutId = activeLayout.getId();
        activeLayerController.loadLayout(activeLayout);
        LayerConfig activeLayer = activeLayerController.getActiveLayer();
        List<ButtonConfig> sourceButtons = (activeLayer != null && !activeLayer.isTrackpad())
                ? activeLayer.getButtons()
                : activeLayout.getButtons();
        for (ButtonConfig button : sourceButtons) {
            if (button == null) {
                continue;
            }
            try {
                dataList.add(Integer.parseInt(button.getId().trim()));
            } catch (NumberFormatException e) {
                // Ignorar valores no numéricos si los hubiera
            }
        }
        if (previousLearningEnabled != userWordLearningEnabled) {
            syncLearningPreferenceChange();
        }
    }

    private void syncLearningPreferenceChange() {
        EditorInfo info = getCurrentInputEditorInfo();
        if (info != null || getCurrentInputConnection() != null) {
            refreshSuggestionState(info, hasActiveSelection, true);
        } else {
            learningAllowed = false;
        }
    }

    private void handleKeyClick(String buttonValue) {
        if (LayerConfig.TRACKPAD_SWITCH_BUTTON_ID.equals(buttonValue)
                && activeLayerController.isActiveLayerTrackpad()) {
            if (activeLayerController.switchFromTrackpadToTarget()) {
                FloatingButtonService.updateActiveLayer(activeLayerController.getActiveLayerId());
                syncModifierVisuals();
            }
            return;
        }
        KeyAction action = activeLayerController.resolveAction(buttonValue, GestureType.CLICK);
        executeAction(action);
    }

    private void handleKeyHold(String buttonValue) {
        KeyAction action = activeLayerController.resolveAction(buttonValue, GestureType.HOLD);
        executeAction(action);
    }

    private boolean isSwipeTypingModeButton(String buttonValue) {
        return activeLayerController != null
                && SwipeTypingPolicy.hasSwipeTypingModeAction(
                        activeLayerController.getActiveLayer(),
                        buttonValue
                );
    }

    private boolean isSuggestionPrimaryButton(String buttonValue) {
        if (activeLayerController == null || buttonValue == null) {
            return false;
        }
        KeyAction primary = activeLayerController.resolveAction(buttonValue, GestureType.CLICK);
        return primary != null && primary.getType() == ActionType.SUGGESTION;
    }

    private static boolean isVerticalDirection(StatefulButtonView.Direction direction) {
        return direction == StatefulButtonView.Direction.UP
                || direction == StatefulButtonView.Direction.DOWN;
    }

    private void cycleSuggestion(int delta) {
        if (!suggestionsAllowed || hasActiveSelection || delta == 0) {
            return;
        }
        if (swipeAlternativeTracker.isActive()) {
            String nextAlternative = swipeAlternativeTracker.stepAlternative(delta);
            if (!nextAlternative.equals(currentSuggestion)) {
                currentSuggestion = nextAlternative;
                EstadoPrueba.sugerencia(this, currentSuggestion.length(), 0L);
                FloatingButtonService.updateSuggestion(currentSuggestion);
            }
            return;
        }
        if (!suggestionCycleController.hasMultipleCandidates()) {
            return;
        }
        String nextSuggestion = suggestionCycleController.step(delta);
        if (!nextSuggestion.equals(currentSuggestion)) {
            currentSuggestion = nextSuggestion;
            EstadoPrueba.sugerencia(this, currentSuggestion.length(), 0L);
            FloatingButtonService.updateSuggestion(currentSuggestion);
        }
    }

    private void handleKeySwipe(String buttonValue, StatefulButtonView.Direction direction) {
        if (isSuggestionPrimaryButton(buttonValue) && isVerticalDirection(direction)) {
            int delta = (direction == StatefulButtonView.Direction.UP) ? 1 : -1;
            cycleSuggestion(delta);
            return;
        }
        if (!SwipeTypingPolicy.shouldAllowDirectionalSwipe(
                swipeTypingModeEnabled,
                isSwipeTypingModeButton(buttonValue)
        )) {
            return;
        }
        GestureType gesture = GestureType.fromName(direction.name());
        KeyAction action = activeLayerController.resolveAction(buttonValue, gesture);
        executeAction(action);
    }

    /**
     * Decodifica y escribe en el campo la palabra mas probable del trazo capturado en modo trazo (SUG-91).
     * Respeta la politica de sugerencias (SUG-80), Shift en 1x/FIJO, y aprendizaje local (SUG-84/85/86).
     * Nunca registra con Log lo que se escribe.
     */
    private SwipeTraceResult handleSwipeTrace(List<String> buttonIds, String layerId) {
        if (!swipeTypingModeEnabled) {
            return SwipeTraceResult.IGNORED_FIELD;
        }
        if (buttonIds == null || buttonIds.isEmpty()) {
            clearSwipeAlternativeAndRefresh();
            return SwipeTraceResult.NO_MATCH;
        }
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
        if (!isSuggestionsAllowed()
                || ic == null
                || !SuggestionPolicy.shouldSuggest(info != null, true, inputType)) {
            return SwipeTraceResult.IGNORED_FIELD;
        }
        GlideWordDecoder decoder = resolveGlideWordDecoder();
        if (decoder == null || decoder.isEmpty()) {
            clearSwipeAlternativeAndRefresh();
            return SwipeTraceResult.NO_MATCH;
        }
        LayerConfig activeLayer = activeLayerController.getActiveLayer();
        if (activeLayer == null) {
            clearSwipeAlternativeAndRefresh();
            return SwipeTraceResult.NO_MATCH;
        }
        List<String> candidates = decoder.decode(buttonIds, activeLayer, SWIPE_TRACE_CANDIDATE_LIMIT);
        if (candidates == null || candidates.isEmpty()) {
            clearSwipeAlternativeAndRefresh();
            return SwipeTraceResult.NO_MATCH;
        }
        String bestWord = candidates.get(0);
        if (bestWord == null || bestWord.trim().isEmpty()) {
            clearSwipeAlternativeAndRefresh();
            return SwipeTraceResult.NO_MATCH;
        }

        CharSequence charBeforeCursor = ic.getTextBeforeCursor(1, 0);
        String previousWordForBigram = "";
        if (learningAllowed && !hasActiveSelection && userBigramStore != null) {
            CharSequence beforeCursorForLearning = ic.getTextBeforeCursor(
                    CurrentWordExtractor.MAX_CONTEXT_LOOKBACK_CHARS,
                    0
            );
            CurrentWordExtractor.WordContext learningCtx =
                    CurrentWordExtractor.extractWordContext(beforeCursorForLearning);
            if (!learningCtx.getCurrentWord().isEmpty()) {
                previousWordForBigram = learningCtx.getCurrentWord();
            } else {
                previousWordForBigram = learningCtx.getPreviousWord();
            }
        }

        ModifierStateManager.ModifierState shiftState = modifierStateManager.getState(ModifierKey.SHIFT);
        String textToCommit = SwipeWordCommitFormatter.format(bestWord, charBeforeCursor, shiftState);
        if (textToCommit.isEmpty()) {
            clearSwipeAlternativeAndRefresh();
            return SwipeTraceResult.NO_MATCH;
        }
        String committedWord = textToCommit.trim();
        List<String> casedAlternatives = new ArrayList<>();
        for (int i = 1; i < candidates.size(); i++) {
            String rawAlt = candidates.get(i);
            if (rawAlt != null && !rawAlt.trim().isEmpty()) {
                casedAlternatives.add(
                        SwipeWordCommitFormatter.applyShiftCasing(rawAlt.trim(), shiftState)
                );
            }
        }
        String shownAlternative = swipeAlternativeTracker.recordSwipeAlternatives(committedWord, casedAlternatives);
        suggestionCycleController.clear();

        ic.beginBatchEdit();
        try {
            ic.commitText(textToCommit, 1);
        } finally {
            ic.endBatchEdit();
        }
        EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        consumeOneShotModifiers();
        onSwipeWordCommitted(committedWord, previousWordForBigram);
        hasActiveSelection = false;
        currentWordContext = CurrentWordExtractor.WordContext.EMPTY;
        currentWord = "";
        currentSuggestion = shownAlternative;
        EstadoPrueba.palabra(this, suggestionsAllowed, 0);
        EstadoPrueba.sugerencia(this, shownAlternative.length(), 0L);
        FloatingButtonService.updateSuggestion(shownAlternative);
        return SwipeTraceResult.COMMITTED;
    }

    private void onSwipeWordCommitted(String committedWord, String previousWord) {
        if (!learningAllowed || hasActiveSelection || committedWord == null || committedWord.isEmpty()) {
            return;
        }
        recordLearnedWord(committedWord);
        if (previousWord != null && !previousWord.isEmpty()) {
            recordLearnedBigram(previousWord, committedWord);
        }
    }

    private static List<String> buttonValueListOrEmpty(List<String> buttonIds) {
        return buttonIds != null ? buttonIds : Collections.emptyList();
    }

    private void handleModifierLock(String buttonValue) {
        KeyAction action = activeLayerController.resolveAction(buttonValue, GestureType.CLICK);
        if (action == null || action.getType() != ActionType.MODIFIER) {
            return;
        }
        ModifierKey modifier = ModifierKey.findByName(action.getValue());
        if (modifier != null) {
            modifierStateManager.lock(modifier);
            syncModifierVisuals();
        }
    }

    private void handleSwipeModifierLock(String buttonValue, StatefulButtonView.Direction direction) {
        if (!SwipeTypingPolicy.shouldAllowDirectionalModifierLock(
                swipeTypingModeEnabled,
                isSwipeTypingModeButton(buttonValue)
        )) {
            return;
        }
        if (direction == null || direction == StatefulButtonView.Direction.NONE) {
            return;
        }
        GestureType gesture = GestureType.fromName(direction.name());
        if (gesture == null) {
            return;
        }
        KeyAction action = activeLayerController.resolveAction(buttonValue, gesture);
        if (!SwipeModifierLockPolicy.isModifierDirectionAction(action)) {
            return;
        }
        ModifierKey modifier = ModifierKey.findByName(action.getValue());
        if (modifier != null) {
            modifierStateManager.lock(modifier);
            syncModifierVisuals();
        }
    }

    private boolean isDirectionModifierAction(String buttonValue, StatefulButtonView.Direction direction) {
        if (isSuggestionPrimaryButton(buttonValue) && isVerticalDirection(direction)) {
            return false;
        }
        if (!SwipeTypingPolicy.shouldAllowDirectionalModifierLock(
                swipeTypingModeEnabled,
                isSwipeTypingModeButton(buttonValue)
        )) {
            return false;
        }
        if (direction == null || direction == StatefulButtonView.Direction.NONE) {
            return false;
        }
        GestureType gesture = GestureType.fromName(direction.name());
        if (gesture == null) {
            return false;
        }
        KeyAction directionAction = activeLayerController.resolveAction(buttonValue, gesture);
        return SwipeModifierLockPolicy.canLockDirectionModifier(
                true,
                floatingButtonsVisible,
                direction,
                directionAction
        );
    }

    private boolean isButtonRepeatable(String buttonValue) {
        KeyAction holdAction = activeLayerController.resolveAction(buttonValue, GestureType.HOLD);
        KeyAction primaryAction = activeLayerController.resolveAction(buttonValue, GestureType.CLICK);
        return KeyRepeatPolicy.canRepeat(true, floatingButtonsVisible, holdAction, primaryAction);
    }

    private boolean isDirectionRepeatable(String buttonValue, StatefulButtonView.Direction direction) {
        if (isSuggestionPrimaryButton(buttonValue) && isVerticalDirection(direction)) {
            return false;
        }
        if (!SwipeTypingPolicy.shouldAllowDirectionalRepeat(
                swipeTypingModeEnabled,
                isSwipeTypingModeButton(buttonValue)
        )) {
            return false;
        }
        if (direction == null || direction == StatefulButtonView.Direction.NONE) {
            return false;
        }
        GestureType gesture = GestureType.fromName(direction.name());
        if (gesture == null) {
            return false;
        }
        KeyAction holdAction = activeLayerController.resolveAction(buttonValue, GestureType.HOLD);
        KeyAction directionAction = activeLayerController.resolveAction(buttonValue, gesture);
        return KeyRepeatPolicy.canRepeatDirection(true, floatingButtonsVisible, holdAction, directionAction);
    }

    private void executeAction(KeyAction action) {
        KeyAction safeAction = action != null ? action : KeyAction.none();
        ActionType type = safeAction.getType();
        if (type == ActionType.REPEAT_PRIMARY) {
            return;
        }
        if (type == ActionType.CLIPBOARD) {
            if (clipboardMonitor != null) {
                clipboardMonitor.captureCurrentClip();
            }
            FloatingButtonService.toggleClipboardPanel(clipboardHistoryManager);
            return;
        }
        if (type == ActionType.VOICE_DICTATION) {
            handleVoiceDictationAction();
            return;
        }
        if (type == ActionType.SUGGESTION) {
            handleSuggestionAction();
            return;
        }
        if (type == ActionType.HIDE_KEYBOARD) {
            openedManuallyWithoutInput = false;
            swipeAlternativeTracker.clear();
            reopenAfterConfigChangeUntilMs = 0L;
            rotationIgnoreHideUntilMs = 0L;
            lastVisibleFinishUptimeMs = 0L;
            hideFloatingButtons();
            requestHideSelf(0);
            return;
        }
        clearSwipeAlternativeAndRefresh();
        if (type == ActionType.SWIPE_TYPING_MODE) {
            setSwipeTypingModeEnabled(!swipeTypingModeEnabled);
            return;
        }
        if (type == ActionType.LAYER_SWITCH) {
            if (activeLayerController.switchToLayer(safeAction.getValue())) {
                cancelVoiceDictationSession();
                if (activeLayerController.isActiveLayerTrackpad()) {
                    resetSwipeTypingMode();
                }
                FloatingButtonService.updateActiveLayer(activeLayerController.getActiveLayerId());
                syncModifierVisuals();
            }
            return;
        }
        if (type == ActionType.MODIFIER) {
            ModifierKey modifier = ModifierKey.findByName(safeAction.getValue());
            if (modifier != null) {
                modifierStateManager.toggle(modifier);
                syncModifierVisuals();
            }
            return;
        }
        if (type == ActionType.KEY) {
            int metaState = modifierStateManager.getCombinedMetaState();
            dispatchSpecialKey(safeAction.getValue(), metaState);
            consumeOneShotModifiers();
            return;
        }
        if (type == ActionType.TEXT) {
            handleTextAction(safeAction.getValue());
            return;
        }
        commitKeyText("");
    }

    private void handleTextAction(String textToWrite) {
        if (textToWrite == null || textToWrite.isEmpty()) {
            commitKeyText("");
            return;
        }
        boolean hasCommandModifier = modifierStateManager.hasCommandModifierActive();
        boolean hasShift = modifierStateManager.isActive(ModifierKey.SHIFT);

        if (hasCommandModifier && textToWrite.length() == 1) {
            int keyCode = CharKeyMapper.resolveKeyCode(textToWrite.charAt(0));
            if (keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                int metaState = modifierStateManager.getCombinedMetaState();
                dispatchKeyCode(keyCode, metaState);
                consumeOneShotModifiers();
                return;
            }
        } else if (!hasCommandModifier && hasShift && textToWrite.length() == 1) {
            if (UserWordLearningPolicy.startsWithWordTerminator(textToWrite)) {
                learnCompletedWordBeforeCursor();
            }
            commitKeyText(textToWrite.toUpperCase(Locale.getDefault()));
            consumeOneShotModifiers();
            return;
        }

        if (!hasCommandModifier && UserWordLearningPolicy.startsWithWordTerminator(textToWrite)) {
            learnCompletedWordBeforeCursor();
        }
        commitKeyText(textToWrite);
        if (modifierStateManager.hasAnyActive()) {
            consumeOneShotModifiers();
        }
    }

    private void handleSuggestionAction() {
        if (swipeAlternativeTracker.isActive()) {
            handleSwipeAlternativeAction();
            return;
        }
        if (!suggestionsAllowed || currentSuggestion == null || currentSuggestion.isEmpty()) {
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        CharSequence selectedText = ic.getSelectedText(0);
        if (hasActiveSelection || (selectedText != null && selectedText.length() > 0)) {
            return;
        }
        CharSequence beforeCursor = ic.getTextBeforeCursor(CurrentWordExtractor.MAX_CONTEXT_LOOKBACK_CHARS, 0);
        CurrentWordExtractor.WordContext freshContext = CurrentWordExtractor.extractWordContext(beforeCursor);
        boolean staleNextWordContext = freshContext.getCurrentWord().isEmpty()
                && !freshContext.getPreviousWord().equals(currentWordContext.getPreviousWord());
        SuggestionCommitPlanner.CommitPlan plan = staleNextWordContext
                ? null
                : SuggestionCommitPlanner.planForContext(freshContext, currentSuggestion);
        if (plan == null) {
            currentWordContext = freshContext;
            currentWord = freshContext.getCurrentWord();
            EstadoPrueba.palabra(this, suggestionsAllowed, currentWord.length());
            updateCurrentSuggestion(false, false);
            return;
        }
        ic.beginBatchEdit();
        try {
            if (plan.getDeleteBeforeCount() > 0) {
                ic.deleteSurroundingText(plan.getDeleteBeforeCount(), 0);
            }
            ic.commitText(plan.getTextToCommit(), 1);
        } finally {
            ic.endBatchEdit();
        }
        EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        String committedWord = plan.getTextToCommit().trim();
        recordLearnedWord(committedWord);
        if (!freshContext.getPreviousWord().isEmpty()) {
            recordLearnedBigram(freshContext.getPreviousWord(), committedWord);
        }
        consumeOneShotModifiers();
        suggestionCycleController.clear();
        currentWordContext = CurrentWordExtractor.WordContext.EMPTY;
        currentWord = "";
        currentSuggestion = "";
        EstadoPrueba.palabra(this, suggestionsAllowed, 0);
        EstadoPrueba.sugerencia(this, 0, 0L);
        FloatingButtonService.updateSuggestion("");
    }

    private void handleSwipeAlternativeAction() {
        if (!suggestionsAllowed) {
            swipeAlternativeTracker.clear();
            currentSuggestion = "";
            EstadoPrueba.sugerencia(this, 0, 0L);
            FloatingButtonService.updateSuggestion("");
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            swipeAlternativeTracker.clear();
            currentSuggestion = "";
            EstadoPrueba.sugerencia(this, 0, 0L);
            FloatingButtonService.updateSuggestion("");
            return;
        }
        CharSequence selectedText = ic.getSelectedText(0);
        boolean selectionNow = hasActiveSelection || (selectedText != null && selectedText.length() > 0);
        CharSequence beforeCursor = ic.getTextBeforeCursor(swipeAlternativeTracker.getRequiredLookbackChars(), 0);
        SwipeAlternativeTracker.ReplacementPlan replacement =
                swipeAlternativeTracker.planReplacement(beforeCursor, selectionNow);
        if (replacement == null) {
            refreshSuggestionState(getCurrentInputEditorInfo(), selectionNow, true);
            return;
        }
        ic.beginBatchEdit();
        try {
            if (replacement.getDeleteBeforeCount() > 0) {
                ic.deleteSurroundingText(replacement.getDeleteBeforeCount(), 0);
            }
            ic.commitText(replacement.getTextToCommit(), 1);
        } finally {
            ic.endBatchEdit();
        }
        EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        recordLearnedWord(replacement.getReplacementWord());
        consumeOneShotModifiers();
        suggestionCycleController.clear();
        currentWordContext = CurrentWordExtractor.WordContext.EMPTY;
        currentWord = "";
        currentSuggestion = "";
        EstadoPrueba.palabra(this, suggestionsAllowed, 0);
        EstadoPrueba.sugerencia(this, 0, 0L);
        FloatingButtonService.updateSuggestion("");
    }

    private void clearSwipeAlternativeAndRefresh() {
        if (!swipeAlternativeTracker.isActive()) {
            return;
        }
        swipeAlternativeTracker.clear();
        refreshSuggestionState(getCurrentInputEditorInfo(), hasActiveSelection, true);
    }

    private void dispatchSpecialKey(String keyCodeName, int metaState) {
        KeyCatalog.SpecialKey specialKey = KeyCatalog.findByName(keyCodeName);
        if (specialKey == null) {
            return;
        }
        if (metaState == 0 && UserWordLearningPolicy.isWordTerminatorKeyCode(specialKey.getKeyCode())) {
            learnCompletedWordBeforeCursor();
        }
        dispatchKeyCode(specialKey.getKeyCode(), metaState);
    }

    private void dispatchKeyCode(int keyCode, int metaState) {
        InputConnection ic = getCurrentInputConnection();
        if (SpecialKeyDispatcher.dispatch(ic, keyCode, metaState)) {
            EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        }
    }

    private void consumeOneShotModifiers() {
        if (modifierStateManager.consumeOneShot()) {
            syncModifierVisuals();
        }
    }

    private void clearAllModifiers() {
        modifierStateManager.clearAll();
        syncModifierVisuals();
    }

    private void syncModifierVisuals() {
        FloatingButtonService.updateModifierStates(modifierStateManager.snapshotStates());
    }

    private void setSwipeTypingModeEnabled(boolean enabled) {
        swipeTypingModeEnabled = enabled;
        syncSwipeTypingModeVisuals();
    }

    private void resetSwipeTypingMode() {
        swipeTypingModeEnabled = false;
        syncSwipeTypingModeVisuals();
    }

    private void syncSwipeTypingModeVisuals() {
        FloatingButtonService.updateSwipeTypingMode(swipeTypingModeEnabled);
    }

    boolean isSwipeTypingModeEnabled() {
        return swipeTypingModeEnabled;
    }

    boolean isSuggestionsAllowed() {
        return suggestionsAllowed;
    }

    String getCurrentWord() {
        return currentWord;
    }

    String getCurrentSuggestion() {
        return currentSuggestion;
    }

    private GlideWordDecoder resolveGlideWordDecoder() {
        if (!SpanishDictionaryLoader.isLoaded()) {
            return null;
        }
        WordDictionary loaded = SpanishDictionaryLoader.getLoaded();
        if (loaded == null || loaded.isEmpty()) {
            return null;
        }
        GlideWordDecoder decoder = sharedGlideWordDecoder;
        if (decoder != null && sharedGlideDictionary == loaded) {
            return decoder;
        }
        synchronized (GLIDE_DECODER_LOCK) {
            decoder = sharedGlideWordDecoder;
            if (decoder != null && sharedGlideDictionary == loaded) {
                return decoder;
            }
            GlideWordDecoder built = new GlideWordDecoder(loaded);
            sharedGlideDictionary = loaded;
            sharedGlideWordDecoder = built;
            return built;
        }
    }

    private WordPrefixPredictor resolveWordPrefixPredictor() {
        if (!SpanishDictionaryLoader.isLoaded()) {
            schedulePredictorBuildAsync();
            return null;
        }
        WordDictionary loaded = SpanishDictionaryLoader.getLoaded();
        if (loaded == null || loaded.isEmpty()) {
            return null;
        }
        WordPrefixPredictor predictor = sharedWordPrefixPredictor;
        if (predictor != null && sharedPredictorDictionary == loaded) {
            return predictor;
        }
        schedulePredictorBuildAsync();
        return null;
    }

    private void schedulePredictorBuildAsync() {
        if (SpanishDictionaryLoader.isLoaded()) {
            WordDictionary loadedNow = SpanishDictionaryLoader.getLoaded();
            if (loadedNow != null && !loadedNow.isEmpty()
                    && sharedWordPrefixPredictor != null
                    && sharedPredictorDictionary == loadedNow) {
                return;
            }
        }
        synchronized (PREDICTOR_BUILD_LOCK) {
            if (predictorBuildInProgress) {
                return;
            }
            predictorBuildInProgress = true;
        }
        Thread builderThread = new Thread(() -> {
            try {
                long deadlineMs = SystemClock.uptimeMillis() + PREDICTOR_MAX_WAIT_MS;
                while (!SpanishDictionaryLoader.isLoaded()
                        && SpanishDictionaryLoader.isLoading()
                        && SystemClock.uptimeMillis() < deadlineMs) {
                    try {
                        Thread.sleep(PREDICTOR_WAIT_STEP_MS);
                    } catch (InterruptedException ignored) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                if (!SpanishDictionaryLoader.isLoaded()) {
                    return;
                }
                WordDictionary loaded = SpanishDictionaryLoader.getLoaded();
                if (loaded == null || loaded.isEmpty()) {
                    return;
                }
                if (sharedWordPrefixPredictor == null || sharedPredictorDictionary != loaded) {
                    WordPrefixPredictor built = new WordPrefixPredictor(loaded);
                    sharedPredictorDictionary = loaded;
                    sharedWordPrefixPredictor = built;
                    notifyPredictorReadyOnMainThread();
                }
                if (sharedGlideWordDecoder == null || sharedGlideDictionary != loaded) {
                    synchronized (GLIDE_DECODER_LOCK) {
                        if (sharedGlideWordDecoder == null || sharedGlideDictionary != loaded) {
                            GlideWordDecoder builtGlide = new GlideWordDecoder(loaded);
                            sharedGlideDictionary = loaded;
                            sharedGlideWordDecoder = builtGlide;
                        }
                    }
                }
            } finally {
                synchronized (PREDICTOR_BUILD_LOCK) {
                    predictorBuildInProgress = false;
                }
            }
        }, "SugarType-PredictorBuilder");
        builderThread.setDaemon(true);
        builderThread.start();
    }

    private static void notifyPredictorReadyOnMainThread() {
        new Handler(Looper.getMainLooper()).post(() -> {
            WeakReference<CustomKeyboardApp> ref = activeAppRef;
            CustomKeyboardApp app = ref != null ? ref.get() : null;
            if (app != null) {
                app.onPredictorReady();
            }
        });
    }

    private void onPredictorReady() {
        if (!suggestionsAllowed || hasActiveSelection) {
            return;
        }
        if (currentWord.isEmpty() && !currentWordContext.endsWithSpace()) {
            return;
        }
        updateCurrentSuggestion(hasActiveSelection, true);
    }

    private static boolean hasInitialSelection(EditorInfo info) {
        return info != null
                && info.initialSelStart >= 0
                && info.initialSelEnd >= 0
                && info.initialSelStart != info.initialSelEnd;
    }

    private void refreshSuggestionState(EditorInfo info, boolean hasSelection) {
        refreshSuggestionState(info, hasSelection, false);
    }

    private void refreshSuggestionState(EditorInfo info, boolean hasSelection, boolean forceSync) {
        swipeAlternativeTracker.clear();
        InputConnection ic = getCurrentInputConnection();
        boolean hasConnection = ic != null;
        int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
        int imeOptions = info != null ? info.imeOptions : 0;
        suggestionsAllowed = SuggestionPolicy.shouldSuggest(info != null, hasConnection, inputType);
        learningAllowed = UserWordLearningPolicy.canLearn(
                info != null,
                hasConnection,
                inputType,
                imeOptions,
                userWordLearningEnabled
        );
        if (!suggestionsAllowed || hasSelection) {
            currentWordContext = CurrentWordExtractor.WordContext.EMPTY;
            currentWord = "";
        } else {
            CharSequence beforeCursor = ic.getTextBeforeCursor(CurrentWordExtractor.MAX_CONTEXT_LOOKBACK_CHARS, 0);
            currentWordContext = CurrentWordExtractor.extractWordContext(beforeCursor);
            currentWord = currentWordContext.getCurrentWord();
        }
        EstadoPrueba.palabra(this, suggestionsAllowed, currentWord.length());
        updateCurrentSuggestion(hasSelection, forceSync);
    }

    private void updateCurrentSuggestion(boolean hasSelection, boolean forceSync) {
        long startNs = System.nanoTime();
        List<String> candidates;
        if (!suggestionsAllowed || hasSelection || (currentWord.isEmpty() && !currentWordContext.endsWithSpace())) {
            candidates = Collections.emptyList();
        } else {
            WordPrefixPredictor predictor = resolveWordPrefixPredictor();
            UserWordDictionary userDictionary = (userWordLearningEnabled && userWordStore != null)
                    ? userWordStore.getDictionary()
                    : null;
            UserBigramDictionary userBigramDictionary = (userWordLearningEnabled && userBigramStore != null)
                    ? userBigramStore.getDictionary()
                    : null;
            candidates = NextWordPredictor.resolveSuggestions(
                    predictor,
                    userDictionary,
                    userBigramDictionary,
                    suggestionsAllowed,
                    hasSelection,
                    currentWordContext,
                    NextWordPredictor.DEFAULT_SUGGESTION_LIMIT
            );
        }
        String nextSuggestion = suggestionCycleController.setCandidates(candidates);
        long durationUs = Math.max(0L, (System.nanoTime() - startNs) / 1_000L);
        EstadoPrueba.sugerencia(this, nextSuggestion.length(), durationUs);
        if (forceSync || !nextSuggestion.equals(currentSuggestion)) {
            currentSuggestion = nextSuggestion;
            FloatingButtonService.updateSuggestion(currentSuggestion);
        }
    }

    private void clearSuggestionState() {
        swipeAlternativeTracker.clear();
        suggestionCycleController.clear();
        suggestionsAllowed = false;
        learningAllowed = false;
        currentWordContext = CurrentWordExtractor.WordContext.EMPTY;
        currentWord = "";
        currentSuggestion = "";
        hasActiveSelection = false;
        EstadoPrueba.limpiarPalabra();
        FloatingButtonService.updateSuggestion("");
    }

    private void learnCompletedWordBeforeCursor() {
        if (!learningAllowed || hasActiveSelection || (userWordStore == null && userBigramStore == null)) {
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) {
            return;
        }
        CharSequence beforeCursor = ic.getTextBeforeCursor(CurrentWordExtractor.MAX_CONTEXT_LOOKBACK_CHARS, 0);
        String completedWord = UserWordLearningPolicy.extractCompletedWordBeforeTerminator(beforeCursor);
        if (!completedWord.isEmpty()) {
            if (userWordStore != null) {
                userWordStore.recordWord(completedWord);
            }
            CurrentWordExtractor.WordContext context = CurrentWordExtractor.extractWordContext(beforeCursor);
            if (!context.getPreviousWord().isEmpty() && completedWord.equals(context.getCurrentWord())) {
                recordLearnedBigram(context.getPreviousWord(), completedWord);
            }
        }
    }

    private void recordLearnedWord(String word) {
        if (!learningAllowed || userWordStore == null || word == null || word.isEmpty()) {
            return;
        }
        userWordStore.recordWord(word);
    }

    private void recordLearnedBigram(String previousWord, String completedWord) {
        if (!learningAllowed
                || userBigramStore == null
                || previousWord == null
                || previousWord.isEmpty()
                || completedWord == null
                || completedWord.isEmpty()) {
            return;
        }
        userBigramStore.recordBigram(previousWord, completedWord);
    }

    @Override
    protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
        super.dump(fd, writer, args);
        String lineaEstado = EstadoPrueba.linea(this);
        if (writer != null) {
            writer.println(lineaEstado);
        }
    }

    private void commitKeyText(String textToWrite) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(textToWrite, 1);
            EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        }
    }

    static void commitClipboardText(String textToWrite) {
        if (textToWrite == null || textToWrite.isEmpty()) {
            return;
        }
        WeakReference<CustomKeyboardApp> ref = activeAppRef;
        CustomKeyboardApp app = (ref != null) ? ref.get() : null;
        if (app == null) {
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            app.commitKeyText(textToWrite);
        } else {
            new Handler(Looper.getMainLooper()).post(() -> app.commitKeyText(textToWrite));
        }
    }

    static void cancelVoiceDictationOnEditing() {
        WeakReference<CustomKeyboardApp> ref = activeAppRef;
        CustomKeyboardApp app = (ref != null) ? ref.get() : null;
        if (app == null) {
            FloatingButtonService.updateVoiceDictationListening(false);
            return;
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            app.onEditingModeEntered();
        } else {
            new Handler(Looper.getMainLooper()).post(app::onEditingModeEntered);
        }
    }

    private void onEditingModeEntered() {
        if (voiceDictationCoordinator != null) {
            voiceDictationCoordinator.onButtonStateChanged(true);
        } else {
            FloatingButtonService.updateVoiceDictationListening(false);
        }
    }

    private void handleVoiceDictationAction() {
        if (voiceDictationCoordinator != null) {
            voiceDictationCoordinator.onTriggerDictation();
        }
    }

    private void cancelVoiceDictationSession() {
        if (voiceDictationCoordinator != null) {
            voiceDictationCoordinator.cancelSession();
        } else {
            FloatingButtonService.updateVoiceDictationListening(false);
        }
    }

    private void releaseVoiceDictationCoordinator() {
        if (voiceDictationToast != null) {
            voiceDictationToast.cancel();
            voiceDictationToast = null;
        }
        if (voiceDictationCoordinator != null) {
            voiceDictationCoordinator.release();
            voiceDictationCoordinator = null;
        } else {
            FloatingButtonService.updateVoiceDictationListening(false);
        }
    }

    @NonNull
    private VoiceDictationCoordinator.Host createVoiceDictationHost() {
        return new VoiceDictationCoordinator.Host() {
            @NonNull
            @Override
            public VoiceDictationPolicy.FieldStatus getFieldStatus() {
                if (FloatingButtonService.isEditingActive()) {
                    return VoiceDictationPolicy.FieldStatus.UNAVAILABLE;
                }
                EditorInfo info = getCurrentInputEditorInfo();
                InputConnection ic = getCurrentInputConnection();
                int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
                return VoiceDictationPolicy.evaluateField(info != null, ic != null, inputType);
            }

            @Override
            public boolean isEditingActive() {
                return FloatingButtonService.isEditingActive();
            }

            @Override
            public void setListeningIndicator(boolean listening) {
                FloatingButtonService.updateVoiceDictationListening(listening);
            }

            @Override
            public void commitDictatedText(@NonNull String text) {
                InputConnection ic = getCurrentInputConnection();
                EditorInfo info = getCurrentInputEditorInfo();
                int inputType = info != null ? info.inputType : InputType.TYPE_NULL;
                if (!VoiceDictationPolicy.canDictate(info != null, ic != null, inputType)) {
                    return;
                }
                if (text.isEmpty()) {
                    return;
                }
                swipeAlternativeTracker.clear();
                ic.beginBatchEdit();
                try {
                    ic.commitText(text, 1);
                } finally {
                    ic.endBatchEdit();
                }
                EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta, nunca guarda texto
                hasActiveSelection = false;
                refreshSuggestionState(info, false, true);
            }

            @Override
            public void requestRecordAudioPermission() {
                VoicePermissionHelper.requestRecordAudioPermission(CustomKeyboardApp.this);
            }

            @Override
            public void notifyUser(@NonNull VoiceDictationCoordinator.Notice notice) {
                int messageResId;
                switch (notice) {
                    case PERMISSION_REQUIRED:
                        messageResId = R.string.voice_dictation_permission_required;
                        break;
                    case SERVICE_UNAVAILABLE:
                        messageResId = R.string.voice_dictation_service_unavailable;
                        break;
                    case PASSWORD_BLOCKED:
                        messageResId = R.string.voice_dictation_password_blocked;
                        break;
                    case DICTATION_FAILED:
                    default:
                        messageResId = R.string.voice_dictation_error_generic;
                        break;
                }
                showVoiceDictationToast(messageResId);
            }
        };
    }

    private void showVoiceDictationToast(int messageResId) {
        Runnable show = () -> {
            if (voiceDictationToast != null) {
                voiceDictationToast.cancel();
            }
            voiceDictationToast = Toast.makeText(
                    getApplicationContext(),
                    messageResId,
                    Toast.LENGTH_SHORT
            );
            voiceDictationToast.show();
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show.run();
        } else {
            new Handler(Looper.getMainLooper()).post(show);
        }
    }
}
