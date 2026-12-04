package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

public final class ButtonStyleEditorDialog {

    public interface OnStyleSavedListener {
        void onStyleSaved(ButtonStyle style);
    }

    public static final int MAX_BORDER_WIDTH_DP = 8;

    static final int[] PALETTE_COLORS = new int[] {
            ButtonStyle.DEFAULT_BACKGROUND_COLOR,
            0x000000,
            0xFFFFFF,
            0x1976D2,
            0x009688,
            0x6750A4,
            0xE91E63,
            0xD32F2F,
            0xFFA000,
            0x388E3C
    };

    private static final int[] PALETTE_NAME_RES = new int[] {
            R.string.style_color_graphite,
            R.string.style_color_black,
            R.string.style_color_white,
            R.string.style_color_blue,
            R.string.style_color_teal,
            R.string.style_color_purple,
            R.string.style_color_pink,
            R.string.style_color_red,
            R.string.style_color_amber,
            R.string.style_color_green
    };

    private static final int SWATCH_COLUMNS = 5;

    private final Context context;
    private final String title;
    private final String subtitle;
    private final OnStyleSavedListener listener;

    private int draftBgColor;
    private int draftBgOpacity;
    private int draftBorderColor;
    private int draftBorderOpacity;
    private int draftBorderWidthDp;
    private boolean updatingControls = false;

    private StatefulButtonView previewButton;
    private LinearLayout bgSwatchContainer;
    private LinearLayout borderSwatchContainer;
    private TextView textBgOpacityValue;
    private SeekBar seekBarBgOpacity;
    private TextView textBorderOpacityValue;
    private SeekBar seekBarBorderOpacity;
    private TextView textBorderWidthValue;
    private SeekBar seekBarBorderWidth;

    private ButtonStyleEditorDialog(
            Context context,
            String title,
            String subtitle,
            ButtonStyle initialStyle,
            OnStyleSavedListener listener
    ) {
        this.context = context;
        this.title = title;
        this.subtitle = subtitle;
        this.listener = listener;
        loadDraftFromStyle(initialStyle);
    }

    public static BottomSheetDialog show(
            Context context,
            ButtonStyle initialStyle,
            OnStyleSavedListener listener
    ) {
        return show(
                context,
                context.getString(R.string.style_editor_title),
                context.getString(R.string.style_editor_subtitle),
                initialStyle,
                listener
        );
    }

    public static BottomSheetDialog show(
            Context context,
            String title,
            String subtitle,
            ButtonStyle initialStyle,
            OnStyleSavedListener listener
    ) {
        ButtonStyleEditorDialog editor = new ButtonStyleEditorDialog(
                context, title, subtitle, initialStyle, listener
        );
        return editor.createAndShow();
    }

    public static int opacityToPercent(int opacity) {
        int clamped = Math.max(0, Math.min(255, opacity));
        return Math.round(clamped * 100f / 255f);
    }

    public static int percentToOpacity(int percent) {
        int clamped = Math.max(0, Math.min(100, percent));
        return Math.round(clamped * 255f / 100f);
    }

    public static int clampBorderWidthDp(int borderWidthDp) {
        return Math.max(0, Math.min(MAX_BORDER_WIDTH_DP, borderWidthDp));
    }

    private void loadDraftFromStyle(ButtonStyle style) {
        ButtonStyle safe = style != null ? style : ButtonStyle.defaultTranslucent();
        this.draftBgColor = safe.getBackgroundColor();
        this.draftBgOpacity = safe.getBackgroundOpacity();
        this.draftBorderColor = safe.getBorderColor();
        this.draftBorderOpacity = safe.getBorderOpacity();
        this.draftBorderWidthDp = clampBorderWidthDp(safe.getBorderWidthDp());
    }

    private ButtonStyle buildDraftStyle() {
        return new ButtonStyle(
                draftBgColor,
                draftBgOpacity,
                draftBorderColor,
                draftBorderOpacity,
                draftBorderWidthDp
        );
    }

    private BottomSheetDialog createAndShow() {
        BottomSheetDialog dialog = new BottomSheetDialog(context);
        View contentView = LayoutInflater.from(context).inflate(
                R.layout.dialog_button_style,
                new FrameLayout(context),
                false
        );
        dialog.setContentView(contentView);

        TextView titleView = contentView.findViewById(R.id.textStyleEditorTitle);
        TextView subtitleView = contentView.findViewById(R.id.textStyleEditorSubtitle);
        titleView.setText(title);
        subtitleView.setText(subtitle);

        FrameLayout previewStage = contentView.findViewById(R.id.previewStage);
        previewStage.setBackground(new CheckerboardDrawable(
                ContextCompat.getColor(context, R.color.style_checker_a),
                ContextCompat.getColor(context, R.color.style_checker_b),
                ContextCompat.getColor(context, R.color.style_border_soft),
                dpToPx(10),
                dpToPx(14),
                dpToPx(1)
        ));

        previewButton = contentView.findViewById(R.id.previewStatefulButton);
        previewButton.setState(StatefulButtonView.State.WORKING);
        previewButton.setSizeDp(ButtonConfig.DEFAULT_SIZE_DP);
        previewButton.setButtonText(context.getString(R.string.style_editor_preview_sample));

        bgSwatchContainer = contentView.findViewById(R.id.bgSwatchContainer);
        borderSwatchContainer = contentView.findViewById(R.id.borderSwatchContainer);
        textBgOpacityValue = contentView.findViewById(R.id.textBgOpacityValue);
        seekBarBgOpacity = contentView.findViewById(R.id.seekBarBgOpacity);
        textBorderOpacityValue = contentView.findViewById(R.id.textBorderOpacityValue);
        seekBarBorderOpacity = contentView.findViewById(R.id.seekBarBorderOpacity);
        textBorderWidthValue = contentView.findViewById(R.id.textBorderWidthValue);
        seekBarBorderWidth = contentView.findViewById(R.id.seekBarBorderWidth);

        MaterialButton resetButton = contentView.findViewById(R.id.buttonResetStyle);
        MaterialButton cancelButton = contentView.findViewById(R.id.buttonCancelStyle);
        MaterialButton saveButton = contentView.findViewById(R.id.buttonSaveStyle);

        seekBarBgOpacity.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingControls || !fromUser) {
                    return;
                }
                draftBgOpacity = percentToOpacity(progress);
                updateLabelsAndPreview();
            }
        });

        seekBarBorderOpacity.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingControls || !fromUser) {
                    return;
                }
                draftBorderOpacity = percentToOpacity(progress);
                updateLabelsAndPreview();
            }
        });

        seekBarBorderWidth.setOnSeekBarChangeListener(new SimpleSeekBarListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (updatingControls || !fromUser) {
                    return;
                }
                draftBorderWidthDp = clampBorderWidthDp(progress);
                updateLabelsAndPreview();
            }
        });

        resetButton.setOnClickListener(v -> {
            loadDraftFromStyle(ButtonStyle.defaultTranslucent());
            renderAll();
        });

        cancelButton.setOnClickListener(v -> dialog.dismiss());

        saveButton.setOnClickListener(v -> {
            if (listener != null) {
                listener.onStyleSaved(buildDraftStyle());
            }
            dialog.dismiss();
        });

        dialog.setOnShowListener(dialogInterface -> {
            FrameLayout bottomSheet = dialog.findViewById(
                    com.google.android.material.R.id.design_bottom_sheet
            );
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setSkipCollapsed(true);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
        });

        renderAll();
        dialog.show();
        return dialog;
    }

    private void renderAll() {
        renderSwatchGrid(bgSwatchContainer, draftBgColor, color -> {
            draftBgColor = color;
            renderAll();
        });
        renderSwatchGrid(borderSwatchContainer, draftBorderColor, color -> {
            draftBorderColor = color;
            renderAll();
        });

        updatingControls = true;
        try {
            seekBarBgOpacity.setProgress(opacityToPercent(draftBgOpacity));
            seekBarBorderOpacity.setProgress(opacityToPercent(draftBorderOpacity));
            seekBarBorderWidth.setProgress(draftBorderWidthDp);
        } finally {
            updatingControls = false;
        }
        updateLabelsAndPreview();
    }

    private void updateLabelsAndPreview() {
        textBgOpacityValue.setText(context.getString(
                R.string.style_editor_percent_value,
                opacityToPercent(draftBgOpacity)
        ));
        textBorderOpacityValue.setText(context.getString(
                R.string.style_editor_percent_value,
                opacityToPercent(draftBorderOpacity)
        ));
        if (draftBorderWidthDp <= 0) {
            textBorderWidthValue.setText(R.string.style_editor_no_border);
        } else {
            textBorderWidthValue.setText(context.getString(
                    R.string.style_editor_dp_value,
                    draftBorderWidthDp
            ));
        }
        previewButton.applyStyle(buildDraftStyle());
    }

    private interface OnColorSelected {
        void onSelect(int rgbColor);
    }

    private void renderSwatchGrid(
            LinearLayout container,
            int selectedRgbColor,
            OnColorSelected onColorSelected
    ) {
        container.removeAllViews();
        int borderSoftColor = ContextCompat.getColor(context, R.color.style_border_soft);
        int ringColor = ContextCompat.getColor(context, R.color.style_primary);

        int touchSizePx = dpToPx(44);
        int ringSizePx = dpToPx(42);
        int swatchSizePx = dpToPx(34);
        int ringStrokePx = dpToPx(3);
        int swatchStrokePx = dpToPx(2);
        int rowSpacingPx = dpToPx(6);

        int rows = (PALETTE_COLORS.length + SWATCH_COLUMNS - 1) / SWATCH_COLUMNS;
        for (int row = 0; row < rows; row++) {
            LinearLayout rowLayout = new LinearLayout(context);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            rowLayout.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
            );
            if (row > 0) {
                rowLp.topMargin = rowSpacingPx;
            }
            rowLayout.setLayoutParams(rowLp);

            for (int col = 0; col < SWATCH_COLUMNS; col++) {
                int idx = row * SWATCH_COLUMNS + col;
                FrameLayout cell = new FrameLayout(context);
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                        0,
                        touchSizePx,
                        1f
                );
                cell.setLayoutParams(cellLp);

                if (idx < PALETTE_COLORS.length) {
                    final int colorRgb = PALETTE_COLORS[idx];
                    boolean isSelected = (colorRgb == selectedRgbColor);

                    if (isSelected) {
                        View ringView = new View(context);
                        FrameLayout.LayoutParams ringLp = new FrameLayout.LayoutParams(
                                ringSizePx,
                                ringSizePx,
                                Gravity.CENTER
                        );
                        ringView.setLayoutParams(ringLp);
                        GradientDrawable ringDrawable = new GradientDrawable();
                        ringDrawable.setShape(GradientDrawable.OVAL);
                        ringDrawable.setColor(Color.TRANSPARENT);
                        ringDrawable.setStroke(ringStrokePx, ringColor);
                        ringView.setBackground(ringDrawable);
                        cell.addView(ringView);
                    }

                    View swatchView = new View(context);
                    FrameLayout.LayoutParams swatchLp = new FrameLayout.LayoutParams(
                            swatchSizePx,
                            swatchSizePx,
                            Gravity.CENTER
                    );
                    swatchView.setLayoutParams(swatchLp);
                    GradientDrawable swatchDrawable = new GradientDrawable();
                    swatchDrawable.setShape(GradientDrawable.OVAL);
                    swatchDrawable.setColor(0xFF000000 | colorRgb);
                    swatchDrawable.setStroke(swatchStrokePx, borderSoftColor);
                    swatchView.setBackground(swatchDrawable);
                    cell.addView(swatchView);

                    cell.setClickable(true);
                    cell.setFocusable(true);
                    cell.setContentDescription(context.getString(PALETTE_NAME_RES[idx]));
                    cell.setOnClickListener(v -> onColorSelected.onSelect(colorRgb));
                }

                rowLayout.addView(cell);
            }
            container.addView(rowLayout);
        }
    }

    private int dpToPx(int dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    private abstract static class SimpleSeekBarListener implements SeekBar.OnSeekBarChangeListener {
        @Override
        public void onStartTrackingTouch(SeekBar seekBar) {
        }

        @Override
        public void onStopTrackingTouch(SeekBar seekBar) {
        }
    }

    private static final class CheckerboardDrawable extends Drawable {
        private final Paint paintA = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintB = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int tileSizePx;
        private final float cornerRadiusPx;
        private final Path clipPath = new Path();
        private final RectF boundsRect = new RectF();

        CheckerboardDrawable(
                int colorA,
                int colorB,
                int borderColor,
                int tileSizePx,
                int cornerRadiusPx,
                int borderWidthPx
        ) {
            this.paintA.setColor(colorA);
            this.paintB.setColor(colorB);
            this.borderPaint.setColor(borderColor);
            this.borderPaint.setStyle(Paint.Style.STROKE);
            this.borderPaint.setStrokeWidth(Math.max(1, borderWidthPx));
            this.tileSizePx = Math.max(4, tileSizePx);
            this.cornerRadiusPx = cornerRadiusPx;
        }

        @Override
        public void draw(@NonNull Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            boundsRect.set(bounds);
            clipPath.reset();
            clipPath.addRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW);

            int saveCount = canvas.save();
            canvas.clipPath(clipPath);
            canvas.drawRect(boundsRect, paintB);

            int row = 0;
            for (int y = bounds.top; y < bounds.bottom; y += tileSizePx, row++) {
                int col = 0;
                for (int x = bounds.left; x < bounds.right; x += tileSizePx, col++) {
                    if ((row + col) % 2 == 0) {
                        canvas.drawRect(
                                x,
                                y,
                                Math.min(x + tileSizePx, bounds.right),
                                Math.min(y + tileSizePx, bounds.bottom),
                                paintA
                        );
                    }
                }
            }
            canvas.restoreToCount(saveCount);

            float halfStroke = borderPaint.getStrokeWidth() / 2f;
            boundsRect.inset(halfStroke, halfStroke);
            canvas.drawRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, borderPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            paintA.setAlpha(alpha);
            paintB.setAlpha(alpha);
            borderPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
            paintA.setColorFilter(colorFilter);
            paintB.setColorFilter(colorFilter);
            borderPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
