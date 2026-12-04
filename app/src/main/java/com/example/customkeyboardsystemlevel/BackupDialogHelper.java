package com.example.customkeyboardsystemlevel;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;

/**
 * Diálogo de confirmación para importar una configuración JSON de respaldo,
 * siguiendo el diseño aprobado en Mockups/sug-57-importar-configuracion-json-con-confirmacion.html.
 */
public final class BackupDialogHelper {

    public interface OnImportConfirmedListener {
        void onConfirmed();
    }

    private BackupDialogHelper() {
    }

    public static Dialog showImportConfirmDialog(
            @NonNull Context context,
            int layoutCount,
            int buttonCount,
            @NonNull OnImportConfirmedListener listener
    ) {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        View content = LayoutInflater.from(context)
                .inflate(R.layout.dialog_backup_import_confirm, null, false);
        applyCardBackground(context, content);

        View summaryBox = content.findViewById(R.id.backupImportSummaryBox);
        applySummaryBoxBackground(context, summaryBox);

        TextView summaryCountsView = content.findViewById(R.id.textViewBackupImportSummaryCounts);
        String layoutsPart = layoutCount == 1
                ? context.getString(R.string.backup_import_layout_count_single)
                : context.getString(R.string.backup_import_layout_count_multiple, layoutCount);
        String buttonsPart = buttonCount == 1
                ? context.getString(R.string.layout_button_count_single)
                : context.getString(R.string.layout_button_count_multiple, buttonCount);
        summaryCountsView.setText(context.getString(R.string.layout_meta_format, layoutsPart, buttonsPart));

        MaterialButton cancelButton = content.findViewById(R.id.buttonBackupImportCancel);
        MaterialButton confirmButton = content.findViewById(R.id.buttonBackupImportConfirm);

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

    private static void applySummaryBoxBackground(Context context, View box) {
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setShape(GradientDrawable.RECTANGLE);
        boxBg.setColor(ContextCompat.getColor(context, R.color.style_surface_bg));
        boxBg.setCornerRadius(dpToPx(context, 10));
        boxBg.setStroke(dpToPx(context, 1), ContextCompat.getColor(context, R.color.style_border_soft));
        box.setBackground(boxBg);
    }

    private static int dpToPx(Context context, int dp) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.max(1, Math.round(dp * density));
    }
}
