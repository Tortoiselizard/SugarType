package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.View;

import java.util.List;

/**
 * Vista ligera y transparente que dibuja la estela turquesa del dedo durante un trazo (SUG-93).
 * No captura toques ni foco; se retira automáticamente cuando termina el desvanecimiento.
 */
public class SwipeTrailOverlayView extends View {

    // Colores del mockup aprobado (Mockups/sug-93-estela-del-trazo.html)
    private static final int HALO_COLOR_RGB = Color.rgb(0, 188, 212);   // #00BCD4
    private static final int CORE_COLOR_RGB = Color.rgb(128, 222, 234); // #80DEEA

    private final float density;
    private final SwipeTrailModel model;
    private final Paint haloPaint;
    private final Paint corePaint;
    private final int[] screenLocation = new int[2];

    private boolean animationScheduled = false;
    private Runnable onTrailFinishedListener = null;

    private final Runnable frameRunnable = new Runnable() {
        @Override
        public void run() {
            animationScheduled = false;
            long now = SystemClock.uptimeMillis();
            boolean keepRunning = model.update(now);
            invalidate();
            if (keepRunning) {
                scheduleNextFrame();
            } else {
                notifyTrailFinished();
            }
        }
    };

    public SwipeTrailOverlayView(Context context) {
        super(context);
        this.density = Math.max(0.5f, context.getResources().getDisplayMetrics().density);
        this.model = new SwipeTrailModel(this.density);

        this.haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.haloPaint.setStyle(Paint.Style.STROKE);
        this.haloPaint.setStrokeCap(Paint.Cap.ROUND);
        this.haloPaint.setStrokeJoin(Paint.Join.ROUND);
        this.haloPaint.setColor(HALO_COLOR_RGB);

        this.corePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        this.corePaint.setStyle(Paint.Style.STROKE);
        this.corePaint.setStrokeCap(Paint.Cap.ROUND);
        this.corePaint.setStrokeJoin(Paint.Join.ROUND);
        this.corePaint.setColor(CORE_COLOR_RGB);

        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    public void setOnTrailFinishedListener(Runnable listener) {
        this.onTrailFinishedListener = listener;
    }

    public void startTrail(float rawX, float rawY) {
        long now = SystemClock.uptimeMillis();
        model.start(rawX, rawY, now);
        invalidate();
        scheduleNextFrame();
    }

    public void addTrailPoint(float rawX, float rawY) {
        long now = SystemClock.uptimeMillis();
        if (model.addPoint(rawX, rawY, now)) {
            invalidate();
        }
        if (model.isActive()) {
            scheduleNextFrame();
        }
    }

    public void finishTrail() {
        long now = SystemClock.uptimeMillis();
        boolean startedFade = model.end(now);
        invalidate();
        if (startedFade) {
            scheduleNextFrame();
        } else {
            cancelScheduledFrame();
            notifyTrailFinished();
        }
    }

    public void clearImmediate() {
        cancelScheduledFrame();
        model.clear();
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        List<SwipeTrailModel.TrailPoint> points = model.getPoints();
        int count = points.size();
        if (count < 2) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        float globalAlpha = model.computeGlobalAlpha(now);
        if (globalAlpha <= SwipeTrailModel.ALPHA_CUTOFF) {
            return;
        }

        // Hallazgo SUG-87: restar la posición real de esta ventana evita desfase bajo barra/cámara.
        getLocationOnScreen(screenLocation);
        float offsetX = screenLocation[0];
        float offsetY = screenLocation[1];

        for (int i = 1; i < count; i++) {
            SwipeTrailModel.TrailPoint p0 = points.get(i - 1);
            SwipeTrailModel.TrailPoint p1 = points.get(i);

            float progress = SwipeTrailModel.computeSegmentProgress(i, count);
            float segAlpha = SwipeTrailModel.computeSegmentAlpha(progress, globalAlpha);
            float coreWidth = SwipeTrailModel.computeCoreWidthPx(progress, density);
            float haloWidth = SwipeTrailModel.computeHaloWidthPx(coreWidth, density);

            float x0 = p0.x - offsetX;
            float y0 = p0.y - offsetY;
            float x1 = p1.x - offsetX;
            float y1 = p1.y - offsetY;

            int haloAlpha = Math.round(255f * SwipeTrailModel.HALO_ALPHA_MULTIPLIER * segAlpha);
            if (haloAlpha > 0) {
                haloPaint.setAlpha(haloAlpha);
                haloPaint.setStrokeWidth(haloWidth);
                canvas.drawLine(x0, y0, x1, y1, haloPaint);
            }

            int coreAlpha = Math.round(255f * SwipeTrailModel.CORE_ALPHA_MULTIPLIER * segAlpha);
            if (coreAlpha > 0) {
                corePaint.setAlpha(coreAlpha);
                corePaint.setStrokeWidth(coreWidth);
                canvas.drawLine(x0, y0, x1, y1, corePaint);
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelScheduledFrame();
        super.onDetachedFromWindow();
    }

    private void scheduleNextFrame() {
        if (!animationScheduled) {
            animationScheduled = true;
            postOnAnimation(frameRunnable);
        }
    }

    private void cancelScheduledFrame() {
        if (animationScheduled) {
            removeCallbacks(frameRunnable);
            animationScheduled = false;
        }
    }

    private void notifyTrailFinished() {
        if (onTrailFinishedListener != null) {
            onTrailFinishedListener.run();
        }
    }
}
