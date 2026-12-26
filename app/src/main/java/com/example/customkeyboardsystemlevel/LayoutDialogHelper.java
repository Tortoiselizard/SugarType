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

import com.example.customkeyboardsystemlevel.config.Orientation;
import com.google.android.material.button.MaterialButton;

/**
 * Diálogos reutilizables para crear, renombrar y eliminar distribuciones por orientación
 * siguiendo el diseño aprobado en Mockups/sug-51-distribuciones-por-orientacion.html.
 */
public final class LayoutDialogHelper {

    public interface OnLayoutNameConfirmedListener {
        void onConfirmed(@NonNull String cleanName);
    }

    public interface OnLayoutDeleteConfirmedListener {
        void onConfirmed();
    }

    private LayoutDialogHelper() {
    }

    public static Dialog showCreateDialog(
            @NonNull Context context,
            @NonNull Orientation orientation,
            @NonNull OnLayoutNameConfirmedListener listener
    ) {
        String orientationLabel = orientation == Orientation.LANDSCAPE
                ? context.getString(R.string.layout_orientation_landscape)
                : context.getString(R.string.layout_orientation_portrait);
        return showNameDialog(
                context,
                context.getString(R.string.layout_dialog_create_title, orientationLabel),
                context.getString(R.string.layout_dialog_create_subtitle),
                context.getString(R.string.layout_dialog_create_confirm),
                "",
                listener
        );
    }

    public static Dialog showRenameDialog(
            @NonNull Context context,
            @NonNull String currentName,
            @NonNull OnLayoutNameConfirmedListener listener
    ) {
        return showNameDialog(
                context,
                context.getString(R.string.layout_dialog_rename_title),
                context.getString(R.string.layout_dialog_rename_subtitle),
                context.getString(R.string.layout_dialog_rename_confirm),
                currentName,
                listener
        );
    }

    public static Dialog showDeleteDialog(
            @NonNull Context context,
            @NonNull String layoutName,
            @NonNull OnLayoutDeleteConfirmedListener listener
    ) {
        Dialog dialog = createStyledDialog(context);
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_layout_name, null, false);
        applyCardBackground(context, content);

        TextView titleView = content.findViewById(R.id.textViewLayoutDialogTitle);
        TextView subtitleView = content.findViewById(R.id.textViewLayoutDialogSubtitle);
        EditText inputView = content.findViewById(R.id.editTextLayoutName);
        TextView errorView = content.findViewById(R.id.textViewLayoutNameError);
        MaterialButton cancelButton = content.findViewById(R.id.buttonLayoutDialogCancel);
        MaterialButton confirmButton = content.findViewById(R.id.buttonLayoutDialogConfirm);

        titleView.setText(R.string.layout_dialog_delete_title);
        subtitleView.setText(context.getString(R.string.layout_dialog_delete_message, layoutName));
        inputView.setVisibility(View.GONE);
        errorView.setVisibility(View.GONE);

        confirmButton.setText(R.string.layout_dialog_delete_confirm);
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
            @NonNull OnLayoutNameConfirmedListener listener
    ) {
        Dialog dialog = createStyledDialog(context);
        View content = LayoutInflater.from(context).inflate(R.layout.dialog_layout_name, null, false);
        applyCardBackground(context, content);

        TextView titleView = content.findViewById(R.id.textViewLayoutDialogTitle);
        TextView subtitleView = content.findViewById(R.id.textViewLayoutDialogSubtitle);
        EditText inputView = content.findViewById(R.id.editTextLayoutName);
        TextView errorView = content.findViewById(R.id.textViewLayoutNameError);
        MaterialButton cancelButton = content.findViewById(R.id.buttonLayoutDialogCancel);
        MaterialButton confirmButton = content.findViewById(R.id.buttonLayoutDialogConfirm);

        titleView.setText(title);
        subtitleView.setText(subtitle);
        confirmButton.setText(confirmLabel);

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
            listener.onConfirmed(clean);
        });

        dialog.setContentView(content);
        dialog.show();
        configureDialogWindowWidth(context, dialog);
        inputView.requestFocus();
        return dialog;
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
