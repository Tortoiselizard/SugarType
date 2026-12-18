package com.example.customkeyboardsystemlevel;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Consulta si Android tiene encendido algún servicio de Accesibilidad de SugarType
 * y abre de forma segura la pantalla de ajustes de Accesibilidad del sistema.
 */
public final class AccessibilityPermissionHelper {

    private AccessibilityPermissionHelper() {
    }

    public static boolean isAccessibilityServiceEnabled(@NonNull Context context) {
        try {
            int enabled = Settings.Secure.getInt(
                    context.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED,
                    0
            );
            String enabledServices = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            );
            return isPackageEnabledInServices(
                    context.getPackageName(),
                    enabled == 1,
                    enabledServices
            );
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static boolean isPackageEnabledInServices(
            @Nullable String packageName,
            boolean accessibilityEnabled,
            @Nullable String enabledServices
    ) {
        if (!accessibilityEnabled) {
            return false;
        }
        return isPackageListedInServices(packageName, enabledServices);
    }

    public static boolean isPackageListedInServices(
            @Nullable String packageName,
            @Nullable String enabledServices
    ) {
        if (packageName == null || packageName.trim().isEmpty()
                || enabledServices == null || enabledServices.trim().isEmpty()) {
            return false;
        }
        String targetPackage = packageName.trim();
        String[] entries = enabledServices.split(":");
        for (String rawEntry : entries) {
            if (rawEntry == null) {
                continue;
            }
            String entry = rawEntry.trim();
            if (entry.isEmpty()) {
                continue;
            }
            int slashIndex = entry.indexOf('/');
            if (slashIndex <= 0) {
                continue;
            }
            String entryPackage = entry.substring(0, slashIndex).trim();
            if (targetPackage.equals(entryPackage)) {
                return true;
            }
        }
        return false;
    }

    public static boolean openAccessibilitySettings(@NonNull Context context) {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(
                    context,
                    R.string.trackpad_accessibility_settings_unavailable,
                    Toast.LENGTH_LONG
            ).show();
            return false;
        }
    }
}
