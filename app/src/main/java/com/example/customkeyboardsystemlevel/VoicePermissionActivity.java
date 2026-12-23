package com.example.customkeyboardsystemlevel;

import android.Manifest;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

/**
 * Actividad mínima y transparente para solicitar el permiso {@code RECORD_AUDIO}
 * cuando se dispara el dictado desde un servicio (como el teclado o los botones flotantes).
 */
public class VoicePermissionActivity extends AppCompatActivity {

    private static final String PREFS_NAME = "VoicePermissionPrefs";
    private static final String KEY_RECORD_AUDIO_REQUESTED = "record_audio_requested";
    private static final String STATE_REQUEST_IN_FLIGHT = "request_in_flight";
    private static final String STATE_RATIONALE_BEFORE = "rationale_before";
    private static final String STATE_ASKED_BEFORE = "asked_before";

    private boolean requestInFlight = false;
    private boolean rationaleBeforeRequest = false;
    private boolean askedBeforeRequest = false;

    @Nullable
    private AlertDialog settingsFallbackDialog;

    private final ActivityResultLauncher<String> requestPermissionLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.RequestPermission(),
                    this::handlePermissionResult
            );

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        if (VoicePermissionHelper.hasRecordAudioPermission(this)) {
            finish();
            return;
        }

        if (savedInstanceState != null) {
            requestInFlight = savedInstanceState.getBoolean(STATE_REQUEST_IN_FLIGHT, false);
            rationaleBeforeRequest = savedInstanceState.getBoolean(STATE_RATIONALE_BEFORE, false);
            askedBeforeRequest = savedInstanceState.getBoolean(STATE_ASKED_BEFORE, false);
        }

        if (!requestInFlight) {
            launchRecordAudioPrompt();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (VoicePermissionHelper.hasRecordAudioPermission(this)) {
            finish();
            return;
        }
        if (!requestInFlight && (settingsFallbackDialog == null || !settingsFallbackDialog.isShowing())) {
            launchRecordAudioPrompt();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_REQUEST_IN_FLIGHT, requestInFlight);
        outState.putBoolean(STATE_RATIONALE_BEFORE, rationaleBeforeRequest);
        outState.putBoolean(STATE_ASKED_BEFORE, askedBeforeRequest);
    }

    @Override
    protected void onDestroy() {
        if (settingsFallbackDialog != null && settingsFallbackDialog.isShowing()) {
            settingsFallbackDialog.dismiss();
        }
        settingsFallbackDialog = null;
        super.onDestroy();
    }

    private void launchRecordAudioPrompt() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        askedBeforeRequest = prefs.getBoolean(KEY_RECORD_AUDIO_REQUESTED, false);
        rationaleBeforeRequest = ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.RECORD_AUDIO
        );
        prefs.edit().putBoolean(KEY_RECORD_AUDIO_REQUESTED, true).apply();
        requestInFlight = true;
        try {
            requestPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO);
        } catch (RuntimeException e) {
            requestInFlight = false;
            VoicePermissionHelper.showToastSafely(
                    this,
                    R.string.voice_permission_activity_unavailable,
                    Toast.LENGTH_SHORT
            );
            finish();
        }
    }

    private void handlePermissionResult(boolean granted) {
        requestInFlight = false;
        if (granted || VoicePermissionHelper.hasRecordAudioPermission(this)) {
            VoicePermissionHelper.showToastSafely(
                    this,
                    R.string.voice_permission_granted,
                    Toast.LENGTH_SHORT
            );
            finish();
            return;
        }

        boolean rationaleAfter = ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.RECORD_AUDIO
        );
        if (isPermanentlyDeniedAfterResult(
                false,
                rationaleBeforeRequest,
                rationaleAfter,
                askedBeforeRequest
        )) {
            showOpenSettingsDialog();
        } else {
            VoicePermissionHelper.showToastSafely(
                    this,
                    R.string.voice_permission_denied,
                    Toast.LENGTH_SHORT
            );
            finish();
        }
    }

    static boolean isPermanentlyDeniedAfterResult(
            boolean granted,
            boolean rationaleBefore,
            boolean rationaleAfter,
            boolean askedBefore
    ) {
        if (granted || rationaleAfter) {
            return false;
        }
        return rationaleBefore || askedBefore;
    }

    private void showOpenSettingsDialog() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        settingsFallbackDialog = new AlertDialog.Builder(this)
                .setTitle(R.string.voice_permission_permanently_denied_title)
                .setMessage(R.string.voice_permission_permanently_denied_message)
                .setPositiveButton(R.string.voice_permission_open_settings, (dialog, which) -> {
                    VoicePermissionHelper.openAppDetailsSettings(this);
                    finish();
                })
                .setNegativeButton(R.string.voice_permission_cancel, (dialog, which) -> finish())
                .setOnCancelListener(dialog -> finish())
                .setOnDismissListener(dialog -> finish())
                .create();
        settingsFallbackDialog.show();
    }
}
