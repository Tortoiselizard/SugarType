package com.example.customkeyboardsystemlevel;

import android.content.Intent;
import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.inputmethodservice.Keyboard;
import android.inputmethodservice.KeyboardView;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.InputConnection;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

public class CustomKeyboardApp extends InputMethodService
        implements KeyboardView.OnKeyboardActionListener {

    private interface KeyActionListener {
        void onKeyClick(String buttonValue);
        void onKeySwipe(String buttonValue, StatefulButtonView.Direction direction);
    }

    private static WeakReference<KeyActionListener> activeListenerRef;

    private final Map<String, String> keyTexts = new HashMap<>();
    private final ArrayList<Integer> dataList = new ArrayList<>();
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

        sharedPreferences = getSharedPreferences(MainActivity.SHARED_PREFS_NAME, MODE_PRIVATE);
        loadKeyTextsFromPrefs();
        loadDataListFromPrefs();

        prefsListener = (prefs, key) -> {
            if (key == null) {
                loadKeyTextsFromPrefs();
                loadDataListFromPrefs();
            } else if (MainActivity.DATA_LIST_KEY.equals(key)) {
                loadDataListFromPrefs();
            } else if (key.startsWith(MyAdapter.TEXT_KEY_PREFIX)) {
                String updated = prefs.getString(key, null);
                if (updated != null) {
                    keyTexts.put(key, updated);
                } else {
                    keyTexts.remove(key);
                }
            }
        };
        sharedPreferences.registerOnSharedPreferenceChangeListener(prefsListener);

        keyActionListener = new KeyActionListener() {
            @Override
            public void onKeyClick(String buttonValue) {
                handleKeyClick(buttonValue);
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
        View inputView = getLayoutInflater().inflate(R.layout.custom_keyboard_layout, null);
        KeyboardView keyboardView = inputView.findViewById(R.id.keyboard_view);
        Keyboard keyboard = new Keyboard(this, R.xml.custom_keypad);
        keyboardView.setKeyboard(keyboard);
        keyboardView.setOnKeyboardActionListener(this);
        return inputView;
    }

    @Override
    public void onWindowShown() {
        super.onWindowShown();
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
        keyTexts.clear();
        dataList.clear();
    }

    // El resto de los métodos (onPress, onRelease, etc.) permanecen sin cambios...
    @Override
    public void onPress(int i) {}

    @Override
    public void onRelease(int i) {}

    @Override
    public void onKey(int i, int[] ints) {
        InputConnection inputConnection = getCurrentInputConnection();
        if (inputConnection == null) {
            return;
        }
        inputConnection.commitText(String.valueOf((char) i), 1);
    }

    @Override
    public void onText(CharSequence charSequence) {}

    @Override
    public void swipeLeft() {}

    @Override
    public void swipeRight() {}

    @Override
    public void swipeDown() {}

    @Override
    public void swipeUp() {}
    
    private void loadDataListFromPrefs() {
        dataList.clear();
        if (sharedPreferences == null) {
            return;
        }
        String savedList = sharedPreferences.getString(MainActivity.DATA_LIST_KEY, "");
        if (savedList != null && !savedList.isEmpty()) {
            String[] items = savedList.split(",");
            for (String item : items) {
                try {
                    dataList.add(Integer.parseInt(item.trim()));
                } catch (NumberFormatException e) {
                    // Ignorar valores no numéricos si los hubiera
                }
            }
        }
    }

    private void loadKeyTextsFromPrefs() {
        keyTexts.clear();
        if (sharedPreferences == null) {
            return;
        }
        Map<String, ?> allEntries = sharedPreferences.getAll();
        for (Map.Entry<String, ?> entry : allEntries.entrySet()) {
            String key = entry.getKey();
            Object value = entry.getValue();
            if (key != null && key.startsWith(MyAdapter.TEXT_KEY_PREFIX) && value instanceof String) {
                keyTexts.put(key, (String) value);
            }
        }
    }

    private void handleKeyClick(String buttonValue) {
        String textToWrite = keyTexts.get(MyAdapter.TEXT_KEY_PREFIX + buttonValue);
        if (textToWrite == null) {
            textToWrite = "";
        }
        commitKeyText(textToWrite);
    }

    private void handleKeySwipe(String buttonValue, StatefulButtonView.Direction direction) {
        String subItemKey = MyAdapter.TEXT_KEY_PREFIX + buttonValue + "." + direction.name();
        String textToWrite = keyTexts.get(subItemKey);
        if (textToWrite == null) {
            textToWrite = "";
        }
        commitKeyText(textToWrite);
    }

    private void commitKeyText(String textToWrite) {
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            ic.commitText(textToWrite, 1);
            EstadoPrueba.escrito(); // señal de pruebas (SUG-37): solo suma una cuenta
        }
    }
}
