package com.example.customkeyboardsystemlevel;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;

/**
 * Consulta si la app tiene permiso de micrófono ({@code RECORD_AUDIO}), inicia la solicitud
 * de permiso desde cualquier contexto (incluido un servicio del teclado) y abre Ajustes de
 * la app cuando el usuario lo bloqueó.
 */
public final class VoicePermissionHelper {

    private VoicePermissionHelper() {
    }

    public static boolean hasRecordAudioPermission(@NonNull Context context) {
        try {
            return ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                    == PackageManager.PERMISSION_GRANTED;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public static boolean requestRecordAudioPermission(@NonNull Context context) {
        Intent intent = new Intent(context, VoicePermissionActivity.class);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException | IllegalStateException e) {
            showToastSafely(context, R.string.voice_permission_activity_unavailable, Toast.LENGTH_SHORT);
            return false;
        }
    }

    public static boolean openAppDetailsSettings(@NonNull Context context) {
        Intent intent = new Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.getPackageName(), null)
        );
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            showToastSafely(context, R.string.voice_permission_settings_unavailable, Toast.LENGTH_LONG);
            return false;
        }
    }

    static void showToastSafely(
            @NonNull Context context,
            @StringRes int messageResId,
            int duration
    ) {
        final Context appContext = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;
        Runnable show = () -> Toast.makeText(appContext, messageResId, duration).show();
        if (Looper.myLooper() == Looper.getMainLooper()) {
            show.run();
        } else {
            new Handler(Looper.getMainLooper()).post(show);
        }
    }
}
