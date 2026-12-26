package com.example.customkeyboardsystemlevel;

import android.os.SystemClock;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.inputmethod.InputConnection;

/**
 * Envía pulsaciones reales de teclas especiales (ACTION_DOWN seguido de ACTION_UP)
 * a la app o campo de texto enfocado a través de InputConnection.
 */
public final class SpecialKeyDispatcher {

    private static final int SOFT_KEY_FLAGS =
            KeyEvent.FLAG_SOFT_KEYBOARD | KeyEvent.FLAG_KEEP_TOUCH_MODE;

    public interface KeyEventSink {
        boolean send(long downTime, long eventTime, int action, int keyCode, int repeat, int metaState);
    }

    private SpecialKeyDispatcher() {
    }

    public static boolean dispatch(InputConnection ic, int keyCode, int metaState) {
        if (ic == null || keyCode <= KeyEvent.KEYCODE_UNKNOWN) {
            return false;
        }
        int normalizedMeta = metaState != 0 ? KeyEvent.normalizeMetaState(metaState) : 0;
        long eventTime = SystemClock.uptimeMillis();
        boolean wrapShift = (normalizedMeta & KeyEvent.META_SHIFT_ON) != 0
                && keyCode != KeyEvent.KEYCODE_SHIFT_LEFT
                && keyCode != KeyEvent.KEYCODE_SHIFT_RIGHT;

        if (wrapShift) {
            ic.sendKeyEvent(new KeyEvent(
                    eventTime, eventTime, KeyEvent.ACTION_DOWN,
                    KeyEvent.KEYCODE_SHIFT_LEFT, 0, normalizedMeta,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, SOFT_KEY_FLAGS));
        }

        boolean sent = dispatchTo(
                (downTime, time, action, code, repeat, meta) ->
                        ic.sendKeyEvent(new KeyEvent(
                                downTime, time, action, code, repeat, meta,
                                KeyCharacterMap.VIRTUAL_KEYBOARD, 0, SOFT_KEY_FLAGS)),
                eventTime,
                keyCode,
                normalizedMeta
        );

        if (wrapShift) {
            int metaWithoutShift = normalizedMeta
                    & ~(KeyEvent.META_SHIFT_ON | KeyEvent.META_SHIFT_LEFT_ON | KeyEvent.META_SHIFT_RIGHT_ON);
            ic.sendKeyEvent(new KeyEvent(
                    eventTime, eventTime, KeyEvent.ACTION_UP,
                    KeyEvent.KEYCODE_SHIFT_LEFT, 0, metaWithoutShift,
                    KeyCharacterMap.VIRTUAL_KEYBOARD, 0, SOFT_KEY_FLAGS));
        }

        return sent;
    }

    public static boolean dispatchTo(KeyEventSink sink, long eventTime, int keyCode, int metaState) {
        if (sink == null || keyCode <= KeyEvent.KEYCODE_UNKNOWN) {
            return false;
        }
        boolean downSent = sink.send(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0, metaState);
        if (!downSent) {
            return false;
        }
        return sink.send(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0, metaState);
    }
}
