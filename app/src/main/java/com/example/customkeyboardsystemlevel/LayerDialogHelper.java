package com.example.customkeyboardsystemlevel;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.example.customkeyboardsystemlevel.config.LayerType;
import com.google.android.material.button.MaterialButton;

/**
 * Diálogos reutilizables para crear, renombrar y eliminar capas
 * siguiendo el estilo visual aprobado en los mockups del proyecto.
 */
public final class LayerDialogHelper {

    public interface OnLayerNameConfirmedListener {
        void onConfirmed(@NonNull String cleanName);
    }

    public interface OnLayerCreatedListener {
        void onConfirmed(@NonNull String cleanName, @NonNull LayerType layerType);
    }

    public interface OnLayerDeleteConfirmedListener {
        void onConfirmed();
    }

    private LayerDialogHelper() {
    }

    public static Dialog showCreateDialog(
            @NonNull Context context,
            @NonNull OnLayerNameConfirmedListener listener
    ) {
        return showCreateDialog(context, (cleanName, layerType) -> listener.onConfirmed(cleanName));
    }

    public static Dialog showCreateDialog(
            @NonNull Context context,
            @NonNull OnLayerCreatedListener listener
    ) {
        return showNameDialog(
                context,
                context.getString(R.string.layer_dialog_create_title),
                context.getString(R.string.layer_dialog_create_subtitle),
                context.getString(R.string.layer_dialog_create_confirm),
                "",
                true,
                listener
        );
    }

    public static Dialog showRenameDialog(
            @NonNull Context context,
            @NonNull String currentName,
            @NonNull OnLayerNameConfirmedListener listener
    ) {
        return showNameDialog(
                context,
                context.getString(R.string.layer_dialog_rename_title),
                context.getString(R.string.layer_dialog_rename_subtitle),
                context.getString(R.string.layer_dialog_rename_confirm),
                currentName,
                false,
                (cleanName, layerType) -> listener.onConfirmed(cleanName)
        );
    }

    public static Dialog showDeleteDialog(
            @NonNull Context context,
            @NonNull String layerName,
            @NonNull OnLayerDeleteConfirmedListener listener
    ) {
        Dialog dialog = createStyledDialog(context);
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_layer_name, null, false);
        applyCardBackground(context, content);

        TextView titleView = content.findViewById(R.id.textViewLayerDialogTitle);
        TextView subtitleView = content.findViewById(R.id.textViewLayerDialogSubtitle);
        View typeSection = content.findViewById(R.id.layerTypeSection);
        EditText inputView = content.findViewById(R.id.editTextLayerName);
        TextView errorView = content.findViewById(R.id.textViewLayerNameError);
        MaterialButton cancelButton = content.findViewById(R.id.buttonLayerDialogCancel);
        MaterialButton confirmButton = content.findViewById(R.id.buttonLayerDialogConfirm);

        titleView.setText(R.string.layer_dialog_delete_title);
        subtitleView.setText(context.getString(R.string.layer_dialog_delete_message, layerName));
        if (typeSection != null) {
            typeSection.setVisibility(View.GONE);
        }
        inputView.setVisibility(View.GONE);
        errorView.setVisibility(View.GONE);

        confirmButton.setText(R.string.layer_dialog_delete_confirm);
        confirmButton.setBackgroundTintList(
                ColorStateList.valueOf(ContextCompat.getColor(context, R.color.layer_danger_btn_bg))
        );
        confirmButton.setTextColor(ContextCompat.getColor(context, R.color.layer_danger_btn_text));

        cancelButton.setOnClickListener(v -> dialog.dismiss());
        confirmButton.setOnClickListener(v -> {
            dialog.dismiss();
            listener.onConfirmed();
        });

        dialog.setContentView(content);
        dialog.show();
        configureDialogWindowWidth(context, dialog);
        return dialog;
    }

    private static Dialog showNameDialog(
            @NonNull Context context,
            @NonNull String title,
            @NonNull String subtitle,
            @NonNull String confirmLabel,
            @NonNull String initialValue,
            boolean showTypeSelector,
            @NonNull OnLayerCreatedListener listener
    ) {
        Dialog dialog = createStyledDialog(context);
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_layer_name, null, false);
        applyCardBackground(context, content);

        TextView titleView = content.findViewById(R.id.textViewLayerDialogTitle);
        TextView subtitleView = content.findViewById(R.id.textViewLayerDialogSubtitle);
        View typeSection = content.findViewById(R.id.layerTypeSection);
        View optionNormal = content.findViewById(R.id.optionLayerTypeNormal);
        View optionTrackpad = content.findViewById(R.id.optionLayerTypeTrackpad);
        TextView normalTitleView = content.findViewById(R.id.textViewLayerTypeNormalTitle);
        TextView trackpadTitleView = content.findViewById(R.id.textViewLayerTypeTrackpadTitle);
        EditText inputView = content.findViewById(R.id.editTextLayerName);
        TextView errorView = content.findViewById(R.id.textViewLayerNameError);
        MaterialButton cancelButton = content.findViewById(R.id.buttonLayerDialogCancel);
        MaterialButton confirmButton = content.findViewById(R.id.buttonLayerDialogConfirm);

        titleView.setText(title);
        subtitleView.setText(subtitle);
        confirmButton.setText(confirmLabel);

        final LayerType[] selectedType = {LayerType.NORMAL};
        if (typeSection != null) {
            typeSection.setVisibility(showTypeSelector ? View.VISIBLE : View.GONE);
        }
        if (showTypeSelector && optionNormal != null && optionTrackpad != null
                && normalTitleView != null && trackpadTitleView != null) {
            Runnable applyTypeStyles = () -> {
                boolean isTrackpad = selectedType[0] == LayerType.TRACKPAD;
                optionNormal.setSelected(!isTrackpad);
                optionTrackpad.setSelected(isTrackpad);
                optionNormal.setBackground(makeTypeOptionBackground(context, !isTrackpad, false));
                optionTrackpad.setBackground(makeTypeOptionBackground(context, isTrackpad, true));
                normalTitleView.setTextColor(ContextCompat.getColor(context, R.color.style_text_main));
                trackpadTitleView.setTextColor(ContextCompat.getColor(
                        context,
                        isTrackpad ? R.color.layer_trackpad_text : R.color.style_text_main
                ));
                inputView.setHint(isTrackpad
                        ? R.string.layer_dialog_trackpad_name_hint
                        : R.string.layer_dialog_name_hint);
            };
            applyTypeStyles.run();
            optionNormal.setOnClickListener(v -> {
                selectedType[0] = LayerType.NORMAL;
                applyTypeStyles.run();
            });
            optionTrackpad.setOnClickListener(v -> {
                selectedType[0] = LayerType.TRACKPAD;
                applyTypeStyles.run();
            });
        }

        inputView.setBackground(makeInputBackground(context));
        inputView.setText(initialValue);
        if (!initialValue.isEmpty()) {
            inputView.setSelection(initialValue.length());
        }

        inputView.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (errorView.getVisibility() == View.VISIBLE && s != null && !s.toString().trim().isEmpty()) {
                    errorView.setVisibility(View.GONE);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        cancelButton.setOnClickListener(v -> dialog.dismiss());
        confirmButton.setOnClickListener(v -> {
            String clean = inputView.getText() != null ? inputView.getText().toString().trim() : "";
            if (clean.isEmpty()) {
                errorView.setVisibility(View.VISIBLE);
                inputView.requestFocus();
                return;
            }
            dialog.dismiss();
            listener.onConfirmed(clean, selectedType[0]);
        });

        dialog.setContentView(content);
        dialog.show();
        configureDialogWindowWidth(context, dialog);
        inputView.requestFocus();
        return dialog;
    }

    private static GradientDrawable makeTypeOptionBackground(
            Context context,
            boolean isSelected,
            boolean isTrackpadOption
    ) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dpToPx(context, 12));
        int strokeWidth = Math.max(1, Math.round(1.5f * context.getResources().getDisplayMetrics().density));
        if (isSelected) {
            int bgColorRes = isTrackpadOption ? R.color.layer_trackpad_bg : R.color.style_tonal_bg;
            int strokeColorRes = isTrackpadOption ? R.color.layer_trackpad_border : R.color.style_primary;
            bg.setColor(ContextCompat.getColor(context, bgColorRes));
            bg.setStroke(strokeWidth, ContextCompat.getColor(context, strokeColorRes));
        } else {
            bg.setColor(ContextCompat.getColor(context, R.color.style_surface_bg));
            bg.setStroke(strokeWidth, ContextCompat.getColor(context, R.color.style_border_soft));
        }
        return bg;
    }

    private static Dialog createStyledDialog(Context context) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        return dialog;
    }

    private static void configureDialogWindowWidth(Context context, Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) {
            return;
        }
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
        int marginPx = dpToPx(context, 32);
        int maxWidthPx = dpToPx(context, 360);
        int targetWidth = Math.min(screenWidth - marginPx, maxWidthPx);
        window.setLayout(targetWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private static void applyCardBackground(Context context, View root) {
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setColor(ContextCompat.getColor(context, R.color.style_sheet_bg));
        cardBg.setCornerRadius(dpToPx(context, 16));
        cardBg.setStroke(dpToPx(context, 1), ContextCompat.getColor(context, R.color.style_border_soft));
        root.setBackground(cardBg);
    }

    private static GradientDrawable makeInputBackground(Context context) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setColor(ContextCompat.getColor(context, R.color.style_surface_bg));
        bg.setCornerRadius(dpToPx(context, 8));
        bg.setStroke(dpToPx(context, 1), ContextCompat.getColor(context, R.color.style_border_soft));
        return bg;
    }

    private static int dpToPx(Context context, int dp) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.max(1, Math.round(dp * density));
    }
}
