package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.graphics.Color;
import android.view.MotionEvent;
import android.view.View;

/**
 * Ventana overlay transparente que rodea al panel Trackpad por fuera (SUG-114).
 * Se coloca detrás del panel y del botón de capa y consume los toques que empiezan
 * en ella para que no muevan la flechita ni lleguen a la app de debajo.
 */
public final class TrackpadEdgeStripView extends View {

    public interface TouchHandler {
        boolean onStripTouch(MotionEvent event);
    }

    private TouchHandler touchHandler;

    public TrackpadEdgeStripView(Context context) {
        super(context);
        setBackgroundColor(Color.TRANSPARENT);
        setWillNotDraw(true);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setTouchHandler(TouchHandler touchHandler) {
        this.touchHandler = touchHandler;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (event == null) {
            return false;
        }
        if (touchHandler != null) {
            return touchHandler.onStripTouch(event);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_UP) {
            performClick();
        }
        return true;
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }
}
