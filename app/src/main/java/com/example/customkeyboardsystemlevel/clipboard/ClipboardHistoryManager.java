package com.example.customkeyboardsystemlevel.clipboard;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Manages the local clipboard history: ordering, deduplication, pinning, max unpinned limit,
 * sensitive/empty filtering, and JSON persistence without logging copied content.
 */
public final class ClipboardHistoryManager {
    public static final int DEFAULT_MAX_UNPINNED_ENTRIES = 20;
    public static final int DEFAULT_MAX_TEXT_LENGTH = 10_000;

    private static final String JSON_ID = "id";
    private static final String JSON_TEXT = "text";
    private static final String JSON_PINNED = "pinned";
    private static final String JSON_COPIED_AT_MS = "copiedAtMs";

    private static final Comparator<ClipboardEntry> ENTRY_COMPARATOR = (a, b) -> {
        if (a.isPinned() != b.isPinned()) {
            return a.isPinned() ? -1 : 1;
        }
        return Long.compare(b.getCopiedAtMs(), a.getCopiedAtMs());
    };

    public interface Clock {
        long nowMs();
    }

    private final ClipboardStorage storage;
    private final int maxUnpinnedEntries;
    private final int maxTextLength;
    private final Clock clock;
    private final List<ClipboardEntry> entries = new ArrayList<>();

    public ClipboardHistoryManager(ClipboardStorage storage) {
        this(storage, DEFAULT_MAX_UNPINNED_ENTRIES, DEFAULT_MAX_TEXT_LENGTH, System::currentTimeMillis);
    }

    public ClipboardHistoryManager(
            ClipboardStorage storage,
            int maxUnpinnedEntries,
            int maxTextLength,
            Clock clock
    ) {
        if (storage == null) {
            throw new IllegalArgumentException("ClipboardStorage must not be null");
        }
        if (maxUnpinnedEntries < 0) {
            throw new IllegalArgumentException("maxUnpinnedEntries must be >= 0");
        }
        if (maxTextLength <= 0) {
            throw new IllegalArgumentException("maxTextLength must be > 0");
        }
        if (clock == null) {
            throw new IllegalArgumentException("Clock must not be null");
        }
        this.storage = storage;
        this.maxUnpinnedEntries = maxUnpinnedEntries;
        this.maxTextLength = maxTextLength;
        this.clock = clock;
        loadFromStorage();
    }

    public synchronized List<ClipboardEntry> getEntries() {
        return Collections.unmodifiableList(new ArrayList<>(entries));
    }

    public synchronized boolean addText(String text) {
        return addText(text, false);
    }

    public synchronized boolean addText(String text, boolean isSensitive) {
        if (isSensitive || text == null || text.isEmpty()) {
            return false;
        }
        String normalized = text.length() > maxTextLength
                ? text.substring(0, maxTextLength)
                : text;

        long now = clock.nowMs();
        ClipboardEntry existing = removeByText(normalized);
        ClipboardEntry updated = (existing != null)
                ? existing.withCopiedAtMs(now)
                : new ClipboardEntry(UUID.randomUUID().toString(), normalized, false, now);

        insertAtGroupHead(updated);
        trimUnpinnedToLimit();
        persist();
        return true;
    }

    public synchronized boolean setPinned(String id, boolean pinned) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        int index = findIndexById(id);
        if (index < 0) {
            return false;
        }
        ClipboardEntry current = entries.get(index);
        if (current.isPinned() == pinned) {
            return true;
        }
        entries.remove(index);
        entries.add(current.withPinned(pinned));
        Collections.sort(entries, ENTRY_COMPARATOR);
        trimUnpinnedToLimit();
        persist();
        return true;
    }

    public synchronized boolean removeEntry(String id) {
        if (id == null || id.isEmpty()) {
            return false;
        }
        int index = findIndexById(id);
        if (index < 0) {
            return false;
        }
        entries.remove(index);
        persist();
        return true;
    }

    public synchronized void clearUnpinned() {
        boolean changed = false;
        for (int i = entries.size() - 1; i >= 0; i--) {
            if (!entries.get(i).isPinned()) {
                entries.remove(i);
                changed = true;
            }
        }
        if (changed) {
            persist();
        }
    }

    public synchronized void clearAll() {
        if (entries.isEmpty()) {
            return;
        }
        entries.clear();
        persist();
    }

    private ClipboardEntry removeByText(String text) {
        for (int i = 0; i < entries.size(); i++) {
            ClipboardEntry entry = entries.get(i);
            if (entry.getText().equals(text)) {
                entries.remove(i);
                return entry;
            }
        }
        return null;
    }

    private int findIndexById(String id) {
        for (int i = 0; i < entries.size(); i++) {
            if (entries.get(i).getId().equals(id)) {
                return i;
            }
        }
        return -1;
    }

    private void insertAtGroupHead(ClipboardEntry entry) {
        if (entry.isPinned()) {
            entries.add(0, entry);
            return;
        }
        int insertIndex = 0;
        while (insertIndex < entries.size() && entries.get(insertIndex).isPinned()) {
            insertIndex++;
        }
        entries.add(insertIndex, entry);
    }

    private void trimUnpinnedToLimit() {
        int unpinnedCount = 0;
        for (ClipboardEntry entry : entries) {
            if (!entry.isPinned()) {
                unpinnedCount++;
            }
        }
        for (int i = entries.size() - 1; i >= 0 && unpinnedCount > maxUnpinnedEntries; i--) {
            if (!entries.get(i).isPinned()) {
                entries.remove(i);
                unpinnedCount--;
            }
        }
    }

    private void loadFromStorage() {
        entries.clear();
        String json = storage.getHistoryJson();
        if (json == null || json.isEmpty()) {
            return;
        }
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) {
                    continue;
                }
                String id = obj.optString(JSON_ID, "");
                String text = obj.optString(JSON_TEXT, "");
                boolean pinned = obj.optBoolean(JSON_PINNED, false);
                long copiedAtMs = obj.optLong(JSON_COPIED_AT_MS, 0L);
                if (id.isEmpty() || text.isEmpty()) {
                    continue;
                }
                if (text.length() > maxTextLength) {
                    text = text.substring(0, maxTextLength);
                }
                entries.add(new ClipboardEntry(id, text, pinned, copiedAtMs));
            }
            Collections.sort(entries, ENTRY_COMPARATOR);
            trimUnpinnedToLimit();
        } catch (JSONException ignored) {
            entries.clear();
        }
    }

    private void persist() {
        JSONArray array = new JSONArray();
        for (ClipboardEntry entry : entries) {
            JSONObject obj = new JSONObject();
            try {
                obj.put(JSON_ID, entry.getId());
                obj.put(JSON_TEXT, entry.getText());
                obj.put(JSON_PINNED, entry.isPinned());
                obj.put(JSON_COPIED_AT_MS, entry.getCopiedAtMs());
                array.put(obj);
            } catch (JSONException ignored) {
                // Unreachable for valid primitive/String values
            }
        }
        storage.saveHistoryJson(array.toString());
    }
}
