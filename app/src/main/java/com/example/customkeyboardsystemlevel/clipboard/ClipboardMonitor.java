package com.example.customkeyboardsystemlevel.clipboard;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.PersistableBundle;

/**
 * Listens to Android's system clipboard and forwards non-empty, non-sensitive text entries
 * to {@link ClipboardHistoryManager}. Never logs clipboard contents.
 */
public final class ClipboardMonitor {
    static final String EXTRA_IS_SENSITIVE_COMPAT = "android.content.extra.IS_SENSITIVE";

    private final Context appContext;
    private final ClipboardHistoryManager historyManager;
    private final ClipboardManager clipboardManager;
    private final ClipboardManager.OnPrimaryClipChangedListener listener = this::captureCurrentClip;
    private boolean started = false;

    public ClipboardMonitor(Context context, ClipboardHistoryManager historyManager) {
        if (context == null) {
            throw new IllegalArgumentException("Context must not be null");
        }
        if (historyManager == null) {
            throw new IllegalArgumentException("ClipboardHistoryManager must not be null");
        }
        this.appContext = context.getApplicationContext();
        this.historyManager = historyManager;
        this.clipboardManager = (ClipboardManager) appContext.getSystemService(Context.CLIPBOARD_SERVICE);
    }

    public void start() {
        if (started || clipboardManager == null) {
            return;
        }
        clipboardManager.addPrimaryClipChangedListener(listener);
        started = true;
    }

    public void stop() {
        if (!started || clipboardManager == null) {
            return;
        }
        clipboardManager.removePrimaryClipChangedListener(listener);
        started = false;
    }

    public void captureCurrentClip() {
        if (clipboardManager == null) {
            return;
        }
        try {
            ClipData clip = clipboardManager.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                return;
            }
            if (isSensitiveDescription(clip.getDescription())) {
                return;
            }
            ClipData.Item item = clip.getItemAt(0);
            if (item == null) {
                return;
            }
            CharSequence text = item.getText();
            if (text == null) {
                return;
            }
            historyManager.addText(text.toString(), false);
        } catch (RuntimeException ignored) {
            // Android 10+ may deny background clipboard reads or URI coercion; ignore safely without logging.
        }
    }

    static boolean isSensitiveDescription(ClipDescription description) {
        if (description == null) {
            return true;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            PersistableBundle extras = description.getExtras();
            if (extras != null) {
                String sensitiveKey = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
                        ? ClipDescription.EXTRA_IS_SENSITIVE
                        : EXTRA_IS_SENSITIVE_COMPAT;
                return extras.getBoolean(sensitiveKey, false);
            }
        }
        return false;
    }
}
