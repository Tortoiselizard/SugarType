package com.example.customkeyboardsystemlevel.clipboard;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.PixelFormat;
import android.os.Build;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.customkeyboardsystemlevel.R;

import java.util.List;

/**
 * Controls the floating clipboard panel overlay without stealing focus from the active text field.
 */
public final class ClipboardPanelController {

    public interface Listener {
        void onPasteText(String text);
    }

    private static final int PREFERRED_MAX_LIST_HEIGHT_DP = 260;
    private static final int MAX_PANEL_WIDTH_DP = 420;

    private final Context context;
    private final WindowManager windowManager;
    private final ClipboardHistoryManager historyManager;
    private final Listener listener;

    private View panelView;
    private WindowManager.LayoutParams panelParams;
    private TextView countBadgeView;
    private View clearButtonView;
    private ScrollView scrollView;
    private LinearLayout listContainer;
    private View emptyStateView;
    private boolean showing = false;

    public ClipboardPanelController(
            Context context,
            WindowManager windowManager,
            ClipboardHistoryManager historyManager,
            Listener listener
    ) {
        if (context == null || windowManager == null || historyManager == null || listener == null) {
            throw new IllegalArgumentException("ClipboardPanelController dependencies must not be null");
        }
        this.context = context;
        this.windowManager = windowManager;
        this.historyManager = historyManager;
        this.listener = listener;
    }

    public boolean isShowing() {
        return showing && panelView != null && panelView.getParent() != null;
    }

    public void toggle() {
        if (isShowing()) {
            hide();
        } else {
            show();
        }
    }

    public void show() {
        ensureViewCreated();
        updateLayoutBounds();
        render();
        if (panelView.getParent() == null) {
            try {
                windowManager.addView(panelView, panelParams);
                showing = true;
            } catch (RuntimeException ignored) {
                showing = false;
            }
        } else {
            try {
                windowManager.updateViewLayout(panelView, panelParams);
                showing = true;
            } catch (RuntimeException ignored) {
                // Ignorar si la ventana ya fue removida.
            }
        }
    }

    public void hide() {
        showing = false;
        if (panelView != null && panelView.getParent() != null) {
            try {
                windowManager.removeViewImmediate(panelView);
            } catch (RuntimeException ignored) {
                try {
                    windowManager.removeView(panelView);
                } catch (RuntimeException ignoredAgain) {
                    // Ignorar si ya no está adjunta.
                }
            }
        }
    }

    public void refreshIfShowing() {
        if (isShowing()) {
            render();
        }
    }

    private void ensureViewCreated() {
        if (panelView != null) {
            return;
        }
        LayoutInflater inflater = LayoutInflater.from(context);
        panelView = inflater.inflate(R.layout.panel_clipboard, new FrameLayout(context), false);
        countBadgeView = panelView.findViewById(R.id.clipboardCountBadge);
        clearButtonView = panelView.findViewById(R.id.clipboardClearButton);
        View closeButton = panelView.findViewById(R.id.clipboardCloseButton);
        scrollView = panelView.findViewById(R.id.clipboardScrollView);
        listContainer = panelView.findViewById(R.id.clipboardListContainer);
        emptyStateView = panelView.findViewById(R.id.clipboardEmptyState);

        clearButtonView.setOnClickListener(v -> {
            historyManager.clearUnpinned();
            render();
        });
        closeButton.setOnClickListener(v -> hide());

        int layoutType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                : WindowManager.LayoutParams.TYPE_PHONE;
        panelParams = new WindowManager.LayoutParams(
                resolvePanelWidthPx(),
                WindowManager.LayoutParams.WRAP_CONTENT,
                layoutType,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
        );
        panelParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        panelParams.x = 0;
        panelParams.y = resolvePanelTopOffsetPx();
    }

    private void updateLayoutBounds() {
        if (panelParams == null) {
            return;
        }
        panelParams.width = resolvePanelWidthPx();
        panelParams.y = resolvePanelTopOffsetPx();
    }

    private void render() {
        if (panelView == null || listContainer == null) {
            return;
        }
        ClipboardPanelPresenter.PanelModel model =
                ClipboardPanelPresenter.buildModel(historyManager.getEntries());

        countBadgeView.setText(String.valueOf(model.getTotalCount()));
        clearButtonView.setVisibility(model.shouldShowClearUnpinned() ? View.VISIBLE : View.GONE);

        listContainer.removeAllViews();
        if (model.isEmpty()) {
            scrollView.setVisibility(View.GONE);
            emptyStateView.setVisibility(View.VISIBLE);
            return;
        }

        emptyStateView.setVisibility(View.GONE);
        scrollView.setVisibility(View.VISIBLE);

        LayoutInflater inflater = LayoutInflater.from(context);
        List<ClipboardEntry> pinned = model.getPinnedEntries();
        if (!pinned.isEmpty()) {
            addSectionLabel(context.getString(R.string.clipboard_section_pinned));
            for (ClipboardEntry entry : pinned) {
                addEntryCard(inflater, entry);
            }
        }

        List<ClipboardEntry> recent = model.getRecentEntries();
        if (!recent.isEmpty()) {
            addSectionLabel(context.getString(R.string.clipboard_section_recent));
            for (ClipboardEntry entry : recent) {
                addEntryCard(inflater, entry);
            }
        }

        applyMaxScrollHeight();
    }

    private void addSectionLabel(String title) {
        TextView label = new TextView(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dpToPx(2);
        lp.bottomMargin = dpToPx(4);
        label.setLayoutParams(lp);
        label.setText(title);
        label.setAllCaps(true);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        label.setTypeface(label.getTypeface(), android.graphics.Typeface.BOLD);
        label.setLetterSpacing(0.04f);
        label.setTextColor(ContextCompat.getColor(context, R.color.style_text_muted));
        listContainer.addView(label);
    }

    private void addEntryCard(LayoutInflater inflater, ClipboardEntry entry) {
        View card = inflater.inflate(R.layout.item_clipboard_entry, listContainer, false);
        TextView textView = card.findViewById(R.id.clipboardEntryText);
        TextView pinButton = card.findViewById(R.id.clipboardEntryPinButton);
        View deleteButton = card.findViewById(R.id.clipboardEntryDeleteButton);

        textView.setText(entry.getText());
        if (entry.isPinned()) {
            card.setBackgroundResource(R.drawable.clipboard_card_pinned_bg);
            textView.setTextColor(ContextCompat.getColor(context, R.color.style_tonal_text));
            pinButton.setBackgroundResource(R.drawable.clipboard_pin_active_bg);
            pinButton.setTextColor(ContextCompat.getColor(context, R.color.style_on_primary));
        } else {
            card.setBackgroundResource(R.drawable.clipboard_card_bg);
            textView.setTextColor(ContextCompat.getColor(context, R.color.style_text_main));
            pinButton.setBackgroundResource(R.drawable.clipboard_action_btn_bg);
            pinButton.setTextColor(ContextCompat.getColor(context, R.color.style_text_muted));
        }

        card.setOnClickListener(v -> {
            listener.onPasteText(entry.getText());
            hide();
        });
        pinButton.setOnClickListener(v -> {
            historyManager.setPinned(entry.getId(), !entry.isPinned());
            render();
        });
        deleteButton.setOnClickListener(v -> {
            historyManager.removeEntry(entry.getId());
            render();
        });

        listContainer.addView(card);
    }

    private void applyMaxScrollHeight() {
        DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
        int maxListHeightPx = ClipboardPanelPresenter.resolveMaxListHeightPx(
                metrics.heightPixels,
                dpToPx(PREFERRED_MAX_LIST_HEIGHT_DP)
        );
        int widthSpec = View.MeasureSpec.makeMeasureSpec(
                Math.max(1, resolvePanelWidthPx() - dpToPx(48)),
                View.MeasureSpec.AT_MOST
        );
        int heightSpec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        listContainer.measure(widthSpec, heightSpec);
        int measuredHeight = listContainer.getMeasuredHeight();
        ViewGroup.LayoutParams lp = scrollView.getLayoutParams();
        lp.height = measuredHeight > maxListHeightPx
                ? maxListHeightPx
                : ViewGroup.LayoutParams.WRAP_CONTENT;
        scrollView.setLayoutParams(lp);
    }

    private int resolvePanelWidthPx() {
        DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
        return Math.min(metrics.widthPixels, dpToPx(MAX_PANEL_WIDTH_DP));
    }

    private int resolvePanelTopOffsetPx() {
        DisplayMetrics metrics = Resources.getSystem().getDisplayMetrics();
        return Math.max(dpToPx(24), metrics.heightPixels / 8);
    }

    private int dpToPx(int dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                dp,
                context.getResources().getDisplayMetrics()
        ));
    }
}
