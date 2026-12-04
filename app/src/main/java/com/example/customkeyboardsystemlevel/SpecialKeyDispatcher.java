package com.example.customkeyboardsystemlevel;

import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.inputmethod.InputConnection;

/**
 * Envía pulsaciones reales de teclas especiales (ACTION_DOWN seguido de ACTION_UP)
 * a la app o campo de texto enfocado a través de InputConnection.
 */
public final class SpecialKeyDispatcher {

    public interface KeyEventSink {
        boolean send(long downTime, long eventTime, int action, int keyCode, int repeat, int metaState);
    }

    private SpecialKeyDispatcher() {
    }

    public static boolean dispatch(InputConnection ic, int keyCode, int metaState) {
        if (ic == null || keyCode <= KeyEvent.KEYCODE_UNKNOWN) {
            return false;
        }
        long eventTime = SystemClock.uptimeMillis();
        return dispatchTo(
                (downTime, time, action, code, repeat, meta) ->
                        ic.sendKeyEvent(new KeyEvent(downTime, time, action, code, repeat, meta)),
                eventTime,
                keyCode,
                metaState
        );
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
