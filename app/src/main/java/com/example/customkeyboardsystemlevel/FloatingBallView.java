package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.example.customkeyboardsystemlevel.config.ButtonStyle;

import java.util.Collections;

/**
 * Vista de dos estados para la bola flotante lateral de SugarType:
 * - COMPRESSED: pastilla discreta pegada al borde izquierdo o derecho con barrita central.
 * - ACTIVATED: botón circular traslúcido (60 dp) con el estilo general de SugarType e ícono de teclado.
 */
public class FloatingBallView extends View {

    private static final int COMPRESSED_BG_ALPHA = 122;      // ~48%
    private static final int COMPRESSED_BORDER_ALPHA = 133;  // ~52%
    private static final int COMPRESSED_GRIP_COLOR = 0xD9FFFFFF; // ~85% blanco
    private static final int ICON_SHADOW_COLOR = 0x8C000000;
    private static final int ICON_TINT_COLOR = Color.WHITE;

    private static final float COMPRESSED_RADIUS_DP = 12f;
    private static final float COMPRESSED_BORDER_WIDTH_DP = 1f;
    private static final float GRIP_WIDTH_DP = 3f;
    private static final float GRIP_HEIGHT_DP = 18f;
    private static final float ACTIVATED_ICON_SIZE_DP = 28f;

    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gripPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF drawRect = new RectF();
    private final RectF gripRect = new RectF();
    private final Rect gestureExclusionRect = new Rect();
    private final Path pillPath = new Path();
    private final float[] cornerRadii = new float[8];

    private final Drawable keyboardIcon;
    private final Drawable keyboardIconShadow;

    private FloatingBallPolicy.State ballState = FloatingBallPolicy.State.COMPRESSED;
    private FloatingBallPolicy.Edge anchorEdge = FloatingBallPolicy.DEFAULT_EDGE;
    private ButtonStyle buttonStyle = ButtonStyle.defaultTranslucent();

    public FloatingBallView(Context context) {
        super(context);
        fillPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);
        gripPaint.setStyle(Paint.Style.FILL);
        gripPaint.setColor(COMPRESSED_GRIP_COLOR);

        Drawable baseIcon = ContextCompat.getDrawable(context, R.drawable.ic_floating_ball_keyboard);
        if (baseIcon != null) {
            keyboardIcon = baseIcon.mutate();
            keyboardIcon.setColorFilter(new PorterDuffColorFilter(ICON_TINT_COLOR, PorterDuff.Mode.SRC_IN));
            Drawable.ConstantState cs = baseIcon.getConstantState();
            keyboardIconShadow = cs != null ? cs.newDrawable(context.getResources()).mutate() : null;
            if (keyboardIconShadow != null) {
                keyboardIconShadow.setColorFilter(
                        new PorterDuffColorFilter(ICON_SHADOW_COLOR, PorterDuff.Mode.SRC_IN)
                );
            }
        } else {
            keyboardIcon = null;
            keyboardIconShadow = null;
        }

        setClickable(true);
        setFocusable(false);
        updateContentDescription();
    }

    public FloatingBallPolicy.State getBallState() {
        return ballState;
    }

    public FloatingBallPolicy.Edge getAnchorEdge() {
        return anchorEdge;
    }

    public void setBallState(FloatingBallPolicy.State state) {
        FloatingBallPolicy.State target = state != null ? state : FloatingBallPolicy.State.COMPRESSED;
        if (this.ballState != target) {
            this.ballState = target;
            updateContentDescription();
            requestLayout();
            invalidate();
        }
    }

    public void setAnchorEdge(FloatingBallPolicy.Edge edge) {
        FloatingBallPolicy.Edge target = edge != null ? edge : FloatingBallPolicy.DEFAULT_EDGE;
        if (this.anchorEdge != target) {
            this.anchorEdge = target;
            invalidate();
        }
    }

    public void applyStyle(ButtonStyle style) {
        this.buttonStyle = style != null ? style.copy() : ButtonStyle.defaultTranslucent();
        invalidate();
    }

    public int getDesiredWidthPx() {
        int dp = (ballState == FloatingBallPolicy.State.ACTIVATED)
                ? FloatingBallPolicy.ACTIVATED_SIZE_DP
                : FloatingBallPolicy.COMPRESSED_WIDTH_DP;
        return dpToPx(dp);
    }

    public int getDesiredHeightPx() {
        int dp = (ballState == FloatingBallPolicy.State.ACTIVATED)
                ? FloatingBallPolicy.ACTIVATED_SIZE_DP
                : FloatingBallPolicy.COMPRESSED_HEIGHT_DP;
        return dpToPx(dp);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(getDesiredWidthPx(), getDesiredHeightPx());
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            gestureExclusionRect.set(0, 0, right - left, bottom - top);
            setSystemGestureExclusionRects(Collections.singletonList(gestureExclusionRect));
        }
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (ballState == FloatingBallPolicy.State.ACTIVATED) {
            drawActivated(canvas, w, h);
        } else {
            drawCompressed(canvas, w, h);
        }
    }

    private void drawCompressed(Canvas canvas, int w, int h) {
        float strokePx = dpToPxFloat(COMPRESSED_BORDER_WIDTH_DP);
        float halfStroke = strokePx / 2f;
        float radius = dpToPxFloat(COMPRESSED_RADIUS_DP);

        // El borde pegado al lateral de la pantalla se dibuja fuera de la vista para que no aparezca línea ahí.
        if (anchorEdge == FloatingBallPolicy.Edge.LEFT) {
            drawRect.set(-strokePx, halfStroke, w - halfStroke, h - halfStroke);
            cornerRadii[0] = 0f;
            cornerRadii[1] = 0f;
            cornerRadii[2] = radius;
            cornerRadii[3] = radius;
            cornerRadii[4] = radius;
            cornerRadii[5] = radius;
            cornerRadii[6] = 0f;
            cornerRadii[7] = 0f;
        } else {
            drawRect.set(halfStroke, halfStroke, w + strokePx, h - halfStroke);
            cornerRadii[0] = radius;
            cornerRadii[1] = radius;
            cornerRadii[2] = 0f;
            cornerRadii[3] = 0f;
            cornerRadii[4] = 0f;
            cornerRadii[5] = 0f;
            cornerRadii[6] = radius;
            cornerRadii[7] = radius;
        }

        pillPath.reset();
        pillPath.addRoundRect(drawRect, cornerRadii, Path.Direction.CW);

        int bgRgb = buttonStyle.getBackgroundColor() & 0x00FFFFFF;
        fillPaint.setColor((COMPRESSED_BG_ALPHA << 24) | bgRgb);
        canvas.drawPath(pillPath, fillPaint);

        int borderRgb = buttonStyle.getBorderColor() & 0x00FFFFFF;
        borderPaint.setColor((COMPRESSED_BORDER_ALPHA << 24) | borderRgb);
        borderPaint.setStrokeWidth(strokePx);
        canvas.drawPath(pillPath, borderPaint);

        float gripW = dpToPxFloat(GRIP_WIDTH_DP);
        float gripH = dpToPxFloat(GRIP_HEIGHT_DP);
        float cx = w / 2f;
        float cy = h / 2f;
        gripRect.set(cx - gripW / 2f, cy - gripH / 2f, cx + gripW / 2f, cy + gripH / 2f);
        canvas.drawRoundRect(gripRect, gripW / 2f, gripW / 2f, gripPaint);
    }

    private void drawActivated(Canvas canvas, int w, int h) {
        float strokePx = dpToPxFloat(buttonStyle.getBorderWidthDp());
        float halfStroke = strokePx / 2f;
        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.max(1f, Math.min(w, h) / 2f - halfStroke);

        fillPaint.setColor(buttonStyle.getBackgroundArgb());
        canvas.drawCircle(cx, cy, radius, fillPaint);

        if (strokePx > 0f && buttonStyle.getBorderOpacity() > 0) {
            borderPaint.setColor(buttonStyle.getBorderArgb());
            borderPaint.setStrokeWidth(strokePx);
            canvas.drawCircle(cx, cy, radius, borderPaint);
        }

        if (keyboardIcon != null) {
            int iconSize = dpToPx(Math.round(ACTIVATED_ICON_SIZE_DP));
            int left = Math.round(cx - iconSize / 2f);
            int top = Math.round(cy - iconSize / 2f);
            int right = left + iconSize;
            int bottom = top + iconSize;

            if (keyboardIconShadow != null) {
                int shadowOffset = Math.max(1, dpToPx(1));
                keyboardIconShadow.setBounds(left, top + shadowOffset, right, bottom + shadowOffset);
                keyboardIconShadow.draw(canvas);
            }

            keyboardIcon.setBounds(left, top, right, bottom);
            keyboardIcon.draw(canvas);
        }
    }

    private void updateContentDescription() {
        int resId = (ballState == FloatingBallPolicy.State.ACTIVATED)
                ? R.string.floating_ball_desc_activated
                : R.string.floating_ball_desc_compressed;
        setContentDescription(getContext().getString(resId));
    }

    private int dpToPx(int dp) {
        return Math.max(1, Math.round(dp * getResources().getDisplayMetrics().density));
    }

    private float dpToPxFloat(float dp) {
        return dp * getResources().getDisplayMetrics().density;
    }
}
