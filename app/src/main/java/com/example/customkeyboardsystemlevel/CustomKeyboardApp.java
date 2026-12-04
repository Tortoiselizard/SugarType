package com.example.customkeyboardsystemlevel;

import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputConnection;
import android.widget.FrameLayout;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyCatalog;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.SharedPrefsConfigStorage;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

public class CustomKeyboardApp extends InputMethodService {

    private interface KeyActionListener {
        void onKeyClick(String buttonValue);
        void onKeyHold(String buttonValue);
        void onKeySwipe(String buttonValue, StatefulButtonView.Direction direction);
    }

    private static WeakReference<KeyActionListener> activeListenerRef;

    private final ArrayList<Integer> dataList = new ArrayList<>();
    private KeyboardConfigRepository configRepository;
    private LayerConfig activeBaseLayer;
    private SharedPreferences sharedPreferences;
    private SharedPreferences.OnSharedPreferenceChangeListener prefsListener;
    private KeyActionListener keyActionListener;
    private boolean floatingServiceRequested = false;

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

    @Override
    public void onCreate() {
        super.onCreate();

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
        };
        activeListenerRef = new WeakReference<>(keyActionListener);
    }

    @Override
    public View onCreateInputView() {
        FrameLayout container = new FrameLayout(this);
        container.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        int heightPx = Math.max(1, (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 1f, getResources().getDisplayMetrics()));
        View minimalView = new View(this);
        minimalView.setBackgroundColor(Color.TRANSPARENT);
        minimalView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                heightPx));
        container.addView(minimalView);
        return container;
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
        loadConfigFromRepository();
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(this, FloatingButtonService.class);
            intent.setAction(FloatingButtonService.ACTION_SHOW);
            intent.putIntegerArrayListExtra(MainActivity.DATA_LIST_KEY, new ArrayList<>(dataList));
            intent.putExtra(MainActivity.INITIAL_STATE_KEY, MainActivity.STATE_WORKING_VALUE);
            startService(intent);
            floatingServiceRequested = true;
        }
    }

    @Override
    public void onWindowHidden() {
        super.onWindowHidden();
        if (floatingServiceRequested) {
            Intent intent = new Intent(this, FloatingButtonService.class);
            intent.setAction(FloatingButtonService.ACTION_HIDE);
            startService(intent);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        // Al cambiar de teclado sin esconder este, quitar las teclas flotantes (SUG-27)
        stopService(new Intent(this, FloatingButtonService.class));
        floatingServiceRequested = false;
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
        activeBaseLayer = null;
        dataList.clear();
    }

    private void loadConfigFromRepository() {
        dataList.clear();
        activeBaseLayer = null;
        if (configRepository == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                config,
                KeyboardConfigRepository.resolveOrientation(this)
        );
        if (activeLayout == null) {
            return;
        }
        for (ButtonConfig button : activeLayout.getButtons()) {
            try {
                dataList.add(Integer.parseInt(button.getId().trim()));
            } catch (NumberFormatException e) {
                // Ignorar valores no numéricos si los hubiera
            }
        }
        activeBaseLayer = activeLayout.getBaseLayer();
    }

    private void handleKeyClick(String buttonValue) {
        KeyAction action = activeBaseLayer != null
                ? activeBaseLayer.getAction(buttonValue, GestureType.CLICK)
                : KeyAction.none();
        executeAction(action);
    }

    private void handleKeyHold(String buttonValue) {
        KeyAction action = activeBaseLayer != null
                ? activeBaseLayer.getAction(buttonValue, GestureType.HOLD)
                : KeyAction.none();
        executeAction(action);
    }

    private void handleKeySwipe(String buttonValue, StatefulButtonView.Direction direction) {
        GestureType gesture = GestureType.fromName(direction.name());
        KeyAction action = (activeBaseLayer != null && gesture != null)
                ? activeBaseLayer.getAction(buttonValue, gesture)
                : KeyAction.none();
        executeAction(action);
    }

    private void executeAction(KeyAction action) {
        KeyAction safeAction = action != null ? action : KeyAction.none();
        if (safeAction.getType() == ActionType.KEY) {
            dispatchSpecialKey(safeAction.getValue());
            return;
        }
        String textToWrite = safeAction.getType() == ActionType.TEXT ? safeAction.getValue() : "";
        commitKeyText(textToWrite);
    }

    private void dispatchSpecialKey(String keyCodeName) {
        KeyCatalog.SpecialKey specialKey = KeyCatalog.findByName(keyCodeName);
        if (specialKey == null) {
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        if (SpecialKeyDispatcher.dispatch(ic, specialKey.getKeyCode(), 0)) {
            EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        }
    }

    private void commitKeyText(String textToWrite) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(textToWrite, 1);
            EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        }
    }
}
