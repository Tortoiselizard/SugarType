package com.example.customkeyboardsystemlevel.clipboard;

import java.util.Objects;

/**
 * Immutable model representing a single entry in the local clipboard history.
 */
public final class ClipboardEntry {
    private final String id;
    private final String text;
    private final boolean pinned;
    private final long copiedAtMs;

    public ClipboardEntry(String id, String text, boolean pinned, long copiedAtMs) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("ClipboardEntry id must not be empty");
        }
        if (text == null) {
            throw new IllegalArgumentException("ClipboardEntry text must not be null");
        }
        this.id = id;
        this.text = text;
        this.pinned = pinned;
        this.copiedAtMs = copiedAtMs;
    }

    public String getId() {
        return id;
    }

    public String getText() {
        return text;
    }

    public boolean isPinned() {
        return pinned;
    }

    public long getCopiedAtMs() {
        return copiedAtMs;
    }

    public ClipboardEntry withPinned(boolean pinned) {
        return new ClipboardEntry(id, text, pinned, copiedAtMs);
    }

    public ClipboardEntry withCopiedAtMs(long copiedAtMs) {
        return new ClipboardEntry(id, text, pinned, copiedAtMs);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ClipboardEntry)) {
            return false;
        }
        ClipboardEntry that = (ClipboardEntry) o;
        return pinned == that.pinned
                && copiedAtMs == that.copiedAtMs
                && id.equals(that.id)
                && text.equals(that.text);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, text, pinned, copiedAtMs);
    }
}
