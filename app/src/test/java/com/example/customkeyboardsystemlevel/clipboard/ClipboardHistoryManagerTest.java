package com.example.customkeyboardsystemlevel.clipboard;

import org.junit.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ClipboardHistoryManagerTest {

    private static final class InMemoryClipboardStorage implements ClipboardStorage {
        private String json;

        @Override
        public String getHistoryJson() {
            return json;
        }

        @Override
        public void saveHistoryJson(String json) {
            this.json = json;
        }
    }

    @Test
    public void addMultipleTextsOrdersMostRecentFirstAndMovesDuplicatesToTop() {
        InMemoryClipboardStorage storage = new InMemoryClipboardStorage();
        AtomicLong clock = new AtomicLong(1000L);
        ClipboardHistoryManager manager = new ClipboardHistoryManager(
                storage,
                20,
                10_000,
                clock::incrementAndGet
        );

        assertTrue(manager.addText("uno"));
        assertTrue(manager.addText("dos"));
        assertTrue(manager.addText("tres"));
        assertTrue(manager.addText("uno"));

        List<ClipboardEntry> entries = manager.getEntries();
        assertEquals(3, entries.size());
        assertEquals("uno", entries.get(0).getText());
        assertEquals("tres", entries.get(1).getText());
        assertEquals("dos", entries.get(2).getText());
    }

    @Test
    public void pinnedEntrySurvivesUnpinnedOverflowAndClearUnpinned() {
        InMemoryClipboardStorage storage = new InMemoryClipboardStorage();
        AtomicLong clock = new AtomicLong(1000L);
        ClipboardHistoryManager manager = new ClipboardHistoryManager(
                storage,
                3,
                10_000,
                clock::incrementAndGet
        );

        assertTrue(manager.addText("favorito"));
        String favId = manager.getEntries().get(0).getId();
        assertTrue(manager.setPinned(favId, true));

        assertTrue(manager.addText("a"));
        assertTrue(manager.addText("b"));
        assertTrue(manager.addText("c"));
        assertTrue(manager.addText("d"));

        List<ClipboardEntry> entries = manager.getEntries();
        assertEquals(4, entries.size());
        assertEquals("favorito", entries.get(0).getText());
        assertTrue(entries.get(0).isPinned());
        assertEquals("d", entries.get(1).getText());
        assertEquals("c", entries.get(2).getText());
        assertEquals("b", entries.get(3).getText());

        // Re-copying a pinned text keeps it pinned and avoids duplication
        assertTrue(manager.addText("favorito"));
        assertEquals(4, manager.getEntries().size());
        assertTrue(manager.getEntries().get(0).isPinned());

        manager.clearUnpinned();
        assertEquals(1, manager.getEntries().size());
        assertEquals("favorito", manager.getEntries().get(0).getText());
        assertTrue(manager.getEntries().get(0).isPinned());
    }

    @Test
    public void ignoresSensitiveEmptyAndNullEntries() {
        InMemoryClipboardStorage storage = new InMemoryClipboardStorage();
        ClipboardHistoryManager manager = new ClipboardHistoryManager(storage);

        assertFalse(manager.addText(null));
        assertFalse(manager.addText(""));
        assertFalse(manager.addText("secreto123", true));
        assertTrue(ClipboardMonitor.isSensitiveDescription(null));

        assertTrue(manager.getEntries().isEmpty());
    }

    @Test
    public void unpinningTrimsToMaxUnpinnedAndRemoveDeletesEntry() {
        InMemoryClipboardStorage storage = new InMemoryClipboardStorage();
        AtomicLong clock = new AtomicLong(1000L);
        ClipboardHistoryManager manager = new ClipboardHistoryManager(
                storage,
                2,
                10_000,
                clock::incrementAndGet
        );

        manager.addText("fijo");
        String fijoId = manager.getEntries().get(0).getId();
        manager.setPinned(fijoId, true);

        manager.addText("nuevo-1");
        manager.addText("nuevo-2");
        assertEquals(3, manager.getEntries().size());

        assertTrue(manager.setPinned(fijoId, false));
        List<ClipboardEntry> afterUnpin = manager.getEntries();
        assertEquals(2, afterUnpin.size());
        assertEquals("nuevo-2", afterUnpin.get(0).getText());
        assertEquals("nuevo-1", afterUnpin.get(1).getText());

        assertTrue(manager.removeEntry(afterUnpin.get(0).getId()));
        assertEquals(1, manager.getEntries().size());
        assertEquals("nuevo-1", manager.getEntries().get(0).getText());
    }

    @Test
    public void persistsAndReloadsFromStorageAndRecoversFromCorruptJson() {
        InMemoryClipboardStorage storage = new InMemoryClipboardStorage();
        AtomicLong clock = new AtomicLong(1000L);
        ClipboardHistoryManager first = new ClipboardHistoryManager(
                storage,
                20,
                5,
                clock::incrementAndGet
        );

        first.addText("123456789");
        first.addText("fijo");
        first.setPinned(first.getEntries().get(0).getId(), true);

        ClipboardHistoryManager reloaded = new ClipboardHistoryManager(storage);
        List<ClipboardEntry> loaded = reloaded.getEntries();
        assertEquals(2, loaded.size());
        assertEquals("fijo", loaded.get(0).getText());
        assertTrue(loaded.get(0).isPinned());
        assertEquals("12345", loaded.get(1).getText());
        assertFalse(loaded.get(1).isPinned());

        storage.saveHistoryJson("{not-valid-json");
        ClipboardHistoryManager recovered = new ClipboardHistoryManager(storage);
        assertTrue(recovered.getEntries().isEmpty());
    }
}
