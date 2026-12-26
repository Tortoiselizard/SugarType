package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import com.example.customkeyboardsystemlevel.config.GestureType;

import java.util.EnumMap;
import java.util.Map;

/**
 * Capa ligera y no táctil que dibuja las mini-etiquetas de los 8 gestos direccionales
 * sobre el anillo interior de un botón flotante circular (SUG-59).
 */
public class DirectionalHintsOverlayView extends View {

    private static final float RING_RADIUS_RATIO = 0.72f;
    private static final float DIAGONAL_FACTOR = 0.70710678f;
    private static final float BASE_HINT_RATIO = 0.165f;
    private static final float MIN_BASE_HINT_DP = 6.5f;
    private static final float MAX_BASE_HINT_DP = 15f;
    private static final float MIN_FINAL_HINT_DP = 6f;
    private static final float MIN_CLAMPED_HINT_DP = 5f;
    private static final float MAX_LABEL_WIDTH_RATIO = 0.34f;
    private static final float TWO_CHAR_SCALE = 0.88f;
    private static final float LONG_LABEL_SCALE = 0.76f;

    private static final int DEFAULT_HINT_COLOR = 0xD4FFFFFF;
    private static final int DEFAULT_SHADOW_COLOR = 0x8C000000;

    private final EnumMap<GestureType, String> hints = new EnumMap<>(GestureType.class);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean hasAnyHints = false;

    public DirectionalHintsOverlayView(Context context) {
        super(context);
        init();
    }

    public DirectionalHintsOverlayView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public DirectionalHintsOverlayView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setClickable(false);
        setFocusable(false);
        setFocusableInTouchMode(false);
        setOutlineProvider(null);
        setWillNotDraw(false);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        setHintStyle(DEFAULT_HINT_COLOR, true, DEFAULT_SHADOW_COLOR);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return false;
    }

    public void setHints(Map<GestureType, String> newHints) {
        hints.clear();
        if (newHints != null) {
            for (GestureType direction : GestureType.DIRECTIONS) {
                String label = newHints.get(direction);
                if (label != null && !label.isEmpty()) {
                    hints.put(direction, label);
                }
            }
        }
        hasAnyHints = !hints.isEmpty();
        invalidate();
    }

    public boolean hasHints() {
        return hasAnyHints;
    }

    public String getHint(GestureType direction) {
        return direction != null ? hints.get(direction) : null;
    }

    public void setHintStyle(int textColor, boolean withShadow, int shadowColor) {
        textPaint.setColor(textColor);
        if (withShadow && shadowColor != Color.TRANSPARENT) {
            float density = getResources().getDisplayMetrics().density;
            textPaint.setShadowLayer(2f * density, 0f, 1f * density, shadowColor);
        } else {
            textPaint.clearShadowLayer();
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!hasAnyHints) {
            return;
        }
        int width = getWidth();
        int height = getHeight();
        int sizePx = Math.min(width, height);
        if (sizePx <= 0) {
            return;
        }

        float density = getResources().getDisplayMetrics().density;
        float centerX = width / 2f;
        float centerY = height / 2f;
        float radius = sizePx / 2f;
        float ringRadius = radius * RING_RADIUS_RATIO;

        float baseTextPx = Math.max(
                MIN_BASE_HINT_DP * density,
                Math.min(MAX_BASE_HINT_DP * density, sizePx * BASE_HINT_RATIO)
        );
        float minTextPx = MIN_FINAL_HINT_DP * density;
        float minClampedPx = MIN_CLAMPED_HINT_DP * density;
        float maxLabelWidth = sizePx * MAX_LABEL_WIDTH_RATIO;

        for (GestureType direction : GestureType.DIRECTIONS) {
            String label = hints.get(direction);
            if (label == null || label.isEmpty()) {
                continue;
            }

            float scale;
            int len = label.length();
            if (len > 2) {
                scale = LONG_LABEL_SCALE;
            } else if (len == 2) {
                scale = TWO_CHAR_SCALE;
            } else {
                scale = 1f;
            }

            float textPx = Math.max(minTextPx, baseTextPx * scale);
            textPaint.setTextSize(textPx);

            float measuredWidth = textPaint.measureText(label);
            if (measuredWidth > maxLabelWidth && measuredWidth > 0f) {
                float fittedPx = Math.max(minClampedPx, textPx * (maxLabelWidth / measuredWidth));
                textPaint.setTextSize(fittedPx);
            }

            float dirX = directionX(direction);
            float dirY = directionY(direction);
            float x = centerX + dirX * ringRadius;
            float y = centerY + dirY * ringRadius;

            Paint.FontMetrics fm = textPaint.getFontMetrics();
            float baselineY = y - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(label, x, baselineY, textPaint);
        }
    }

    private static float directionX(GestureType direction) {
        switch (direction) {
            case LEFT:
                return -1f;
            case RIGHT:
                return 1f;
            case UP_LEFT:
            case DOWN_LEFT:
                return -DIAGONAL_FACTOR;
            case UP_RIGHT:
            case DOWN_RIGHT:
                return DIAGONAL_FACTOR;
            case UP:
            case DOWN:
            default:
                return 0f;
        }
    }

    private static float directionY(GestureType direction) {
        switch (direction) {
            case UP:
                return -1f;
            case DOWN:
                return 1f;
            case UP_LEFT:
            case UP_RIGHT:
                return -DIAGONAL_FACTOR;
            case DOWN_LEFT:
            case DOWN_RIGHT:
                return DIAGONAL_FACTOR;
            case LEFT:
            case RIGHT:
            default:
                return 0f;
        }
    }
}
