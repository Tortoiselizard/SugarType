package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.TrackpadPanelConfig;

import java.util.Locale;

/**
 * Panel táctil flotante traslúcido para la capa Trackpad (SUG-100).
 * En WORKING reutiliza el estilo traslúcido general de los botones; en EDITING
 * usa el mismo estilo de edición que las teclas y muestra sus dimensiones actuales.
 */
public class TrackpadPanelView extends View {

    private static final float CORNER_RADIUS_DP = 18f;
    private static final float INNER_INSET_DP = 12f;
    private static final float INNER_CORNER_RADIUS_DP = 10f;
    private static final float WORKING_MIN_BORDER_DP = 1.5f;
    private static final float EDITING_BORDER_DP = 2f;
    private static final float EDITING_SELECTED_BORDER_DP = 3.5f;

    private static final int EDITING_BACKGROUND_COLOR = 0xFFF0F0F0;
    private static final int EDITING_BORDER_COLOR = 0xFF4DD0E1;
    private static final int EDITING_SELECTED_BORDER_COLOR = 0xFF6750A4;
    private static final int EDITING_INNER_BORDER_COLOR = 0x476750A4;
    private static final int EDITING_TITLE_COLOR = 0xFF1C1B1F;
    private static final int EDITING_SUBTITLE_COLOR = 0xFF5A5864;

    private static final int WORKING_INNER_BORDER_COLOR = 0x3DFFFFFF;
    private static final int WORKING_TITLE_COLOR = 0xD1FFFFFF;
    private static final int WORKING_SUBTITLE_COLOR = 0xB8FFFFFF;
    private static final int WORKING_TEXT_SHADOW_COLOR = 0x73000000;

    private final float density;
    private final float scaledDensity;
    private final Paint backgroundPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint subtitlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF outerRect = new RectF();
    private final RectF innerRect = new RectF();

    private StatefulButtonView.State currentState = StatefulButtonView.State.WORKING;
    private ButtonStyle buttonStyle = ButtonStyle.defaultTranslucent();
    private boolean selectedForEditing = false;
    private int widthDp = TrackpadPanelConfig.DEFAULT_WIDTH_DP;
    private int heightDp = TrackpadPanelConfig.DEFAULT_HEIGHT_DP;

    public TrackpadPanelView(Context context) {
        super(context);
        this.density = Math.max(0.5f, context.getResources().getDisplayMetrics().density);
        this.scaledDensity = Math.max(0.5f, context.getResources().getDisplayMetrics().scaledDensity);

        backgroundPaint.setStyle(Paint.Style.FILL);
        borderPaint.setStyle(Paint.Style.STROKE);

        innerBorderPaint.setStyle(Paint.Style.STROKE);
        innerBorderPaint.setStrokeWidth(Math.max(1f, density));
        innerBorderPaint.setPathEffect(new DashPathEffect(
                new float[]{5f * density, 4f * density},
                0f
        ));

        titlePaint.setTextAlign(Paint.Align.CENTER);
        titlePaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titlePaint.setTextSize(12f * scaledDensity);

        subtitlePaint.setTextAlign(Paint.Align.CENTER);
        subtitlePaint.setTypeface(Typeface.DEFAULT);
        subtitlePaint.setTextSize(11f * scaledDensity);

        setWillNotDraw(false);
        setHapticFeedbackEnabled(true);
        syncPaints();
    }

    public void setState(StatefulButtonView.State state) {
        if (state == null) {
            return;
        }
        this.currentState = state;
        if (state != StatefulButtonView.State.EDITING) {
            this.selectedForEditing = false;
        }
        syncPaints();
        invalidate();
    }

    public StatefulButtonView.State getState() {
        return currentState;
    }

    public void setSelectedForEditing(boolean selected) {
        boolean effective = currentState == StatefulButtonView.State.EDITING && selected;
        if (this.selectedForEditing != effective) {
            this.selectedForEditing = effective;
            syncPaints();
            invalidate();
        }
    }

    public boolean isSelectedForEditing() {
        return selectedForEditing;
    }

    public void applyStyle(ButtonStyle style) {
        this.buttonStyle = style != null ? style.copy() : ButtonStyle.defaultTranslucent();
        syncPaints();
        invalidate();
    }

    public void setPanelSizeDp(int widthDp, int heightDp) {
        int clampedW = TrackpadPanelConfig.clampWidthDp(widthDp);
        int clampedH = TrackpadPanelConfig.clampHeightDp(heightDp);
        if (this.widthDp != clampedW || this.heightDp != clampedH) {
            this.widthDp = clampedW;
            this.heightDp = clampedH;
            requestLayout();
            invalidate();
        }
    }

    public int getPanelWidthDp() {
        return widthDp;
    }

    public int getPanelHeightDp() {
        return heightDp;
    }

    public int getPanelWidthPx() {
        return Math.max(1, Math.round(widthDp * density));
    }

    public int getPanelHeightPx() {
        return Math.max(1, Math.round(heightDp * density));
    }

    private void syncPaints() {
        if (currentState == StatefulButtonView.State.EDITING) {
            backgroundPaint.setColor(EDITING_BACKGROUND_COLOR);
            borderPaint.setColor(selectedForEditing ? EDITING_SELECTED_BORDER_COLOR : EDITING_BORDER_COLOR);
            borderPaint.setStrokeWidth(
                    (selectedForEditing ? EDITING_SELECTED_BORDER_DP : EDITING_BORDER_DP) * density
            );
            innerBorderPaint.setColor(EDITING_INNER_BORDER_COLOR);
            titlePaint.setColor(EDITING_TITLE_COLOR);
            titlePaint.clearShadowLayer();
            subtitlePaint.setColor(EDITING_SUBTITLE_COLOR);
        } else {
            ButtonStyle effectiveStyle = buttonStyle != null ? buttonStyle : ButtonStyle.defaultTranslucent();
            backgroundPaint.setColor(effectiveStyle.getBackgroundArgb());
            borderPaint.setColor(effectiveStyle.getBorderArgb());
            float borderPx = Math.max(
                    WORKING_MIN_BORDER_DP * density,
                    ButtonStyle.borderWidthToPx(effectiveStyle.getBorderWidthDp(), density)
            );
            borderPaint.setStrokeWidth(effectiveStyle.getBorderWidthDp() > 0 ? borderPx : 0f);
            innerBorderPaint.setColor(WORKING_INNER_BORDER_COLOR);
            titlePaint.setColor(WORKING_TITLE_COLOR);
            titlePaint.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            subtitlePaint.setColor(WORKING_SUBTITLE_COLOR);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(getPanelWidthPx(), getPanelHeightPx());
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) {
            return;
        }

        float halfStroke = borderPaint.getStrokeWidth() / 2f;
        outerRect.set(halfStroke, halfStroke, w - halfStroke, h - halfStroke);
        float cornerRadius = CORNER_RADIUS_DP * density;
        canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, backgroundPaint);
        if (borderPaint.getStrokeWidth() > 0f) {
            canvas.drawRoundRect(outerRect, cornerRadius, cornerRadius, borderPaint);
        }

        float inset = INNER_INSET_DP * density;
        if (w > inset * 2.5f && h > inset * 2.5f) {
            innerRect.set(inset, inset, w - inset, h - inset);
            float innerRadius = INNER_CORNER_RADIUS_DP * density;
            canvas.drawRoundRect(innerRect, innerRadius, innerRadius, innerBorderPaint);
        }

        String title;
        String subtitle;
        if (currentState == StatefulButtonView.State.EDITING) {
            title = getContext().getString(R.string.trackpad_panel_edit_title);
            subtitle = getContext().getString(R.string.trackpad_panel_size_format, widthDp, heightDp);
        } else {
            title = getContext().getString(R.string.trackpad_panel_title).toUpperCase(Locale.getDefault());
            subtitle = getContext().getString(R.string.trackpad_panel_hint);
        }

        Paint.FontMetrics titleFm = titlePaint.getFontMetrics();
        Paint.FontMetrics subFm = subtitlePaint.getFontMetrics();
        float titleHeight = titleFm.descent - titleFm.ascent;
        float subHeight = subFm.descent - subFm.ascent;
        float gap = 4f * density;
        float totalHeight = titleHeight + gap + subHeight;

        float centerX = w / 2f;
        float startY = (h - totalHeight) / 2f;
        float titleBaseline = startY - titleFm.ascent;
        float subBaseline = startY + titleHeight + gap - subFm.ascent;

        canvas.drawText(title, centerX, titleBaseline, titlePaint);
        canvas.drawText(subtitle, centerX, subBaseline, subtitlePaint);
    }
}
