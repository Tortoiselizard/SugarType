package com.example.customkeyboardsystemlevel.clipboard;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pure presentation logic for the floating clipboard panel: splits entries into
 * pinned and recent sections, computes badge count, empty state, and clear-button visibility.
 */
public final class ClipboardPanelPresenter {

    public static final class PanelModel {
        private final int totalCount;
        private final boolean empty;
        private final boolean showClearUnpinned;
        private final List<ClipboardEntry> pinnedEntries;
        private final List<ClipboardEntry> recentEntries;

        public PanelModel(
                int totalCount,
                boolean empty,
                boolean showClearUnpinned,
                List<ClipboardEntry> pinnedEntries,
                List<ClipboardEntry> recentEntries
        ) {
            this.totalCount = totalCount;
            this.empty = empty;
            this.showClearUnpinned = showClearUnpinned;
            this.pinnedEntries = Collections.unmodifiableList(new ArrayList<>(pinnedEntries));
            this.recentEntries = Collections.unmodifiableList(new ArrayList<>(recentEntries));
        }

        public int getTotalCount() {
            return totalCount;
        }

        public boolean isEmpty() {
            return empty;
        }

        public boolean shouldShowClearUnpinned() {
            return showClearUnpinned;
        }

        public List<ClipboardEntry> getPinnedEntries() {
            return pinnedEntries;
        }

        public List<ClipboardEntry> getRecentEntries() {
            return recentEntries;
        }
    }

    private ClipboardPanelPresenter() {
    }

    public static PanelModel buildModel(List<ClipboardEntry> entries) {
        if (entries == null || entries.isEmpty()) {
            return new PanelModel(
                    0,
                    true,
                    false,
                    Collections.emptyList(),
                    Collections.emptyList()
            );
        }

        List<ClipboardEntry> pinned = new ArrayList<>();
        List<ClipboardEntry> recent = new ArrayList<>();
        for (ClipboardEntry entry : entries) {
            if (entry == null) {
                continue;
            }
            if (entry.isPinned()) {
                pinned.add(entry);
            } else {
                recent.add(entry);
            }
        }

        int total = pinned.size() + recent.size();
        boolean empty = total == 0;
        boolean showClear = !recent.isEmpty();
        return new PanelModel(total, empty, showClear, pinned, recent);
    }

    public static int resolveMaxListHeightPx(int screenHeightPx, int preferredMaxHeightPx) {
        if (preferredMaxHeightPx <= 0) {
            return 0;
        }
        if (screenHeightPx <= 0) {
            return preferredMaxHeightPx;
        }
        int screenCap = Math.max(1, (int) (screenHeightPx * 0.45f));
        return Math.min(preferredMaxHeightPx, screenCap);
    }
}
