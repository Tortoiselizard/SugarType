package com.example.customkeyboardsystemlevel.clipboard;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ClipboardPanelPresenterTest {

    @Test
    public void buildModel_whenNullOrEmpty_returnsEmptyState() {
        ClipboardPanelPresenter.PanelModel nullModel = ClipboardPanelPresenter.buildModel(null);
        assertTrue(nullModel.isEmpty());
        assertEquals(0, nullModel.getTotalCount());
        assertFalse(nullModel.shouldShowClearUnpinned());
        assertTrue(nullModel.getPinnedEntries().isEmpty());
        assertTrue(nullModel.getRecentEntries().isEmpty());

        ClipboardPanelPresenter.PanelModel emptyModel =
                ClipboardPanelPresenter.buildModel(Collections.emptyList());
        assertTrue(emptyModel.isEmpty());
        assertEquals(0, emptyModel.getTotalCount());
        assertFalse(emptyModel.shouldShowClearUnpinned());
    }

    @Test
    public void buildModel_separatesPinnedAndRecentAndShowsClear() {
        List<ClipboardEntry> entries = Arrays.asList(
                new ClipboardEntry("1", "Fijado 1", true, 100L),
                new ClipboardEntry("2", "Reciente 1", false, 300L),
                new ClipboardEntry("3", "Fijado 2", true, 200L)
        );

        ClipboardPanelPresenter.PanelModel model = ClipboardPanelPresenter.buildModel(entries);
        assertFalse(model.isEmpty());
        assertEquals(3, model.getTotalCount());
        assertTrue(model.shouldShowClearUnpinned());
        assertEquals(2, model.getPinnedEntries().size());
        assertEquals("1", model.getPinnedEntries().get(0).getId());
        assertEquals("3", model.getPinnedEntries().get(1).getId());
        assertEquals(1, model.getRecentEntries().size());
        assertEquals("2", model.getRecentEntries().get(0).getId());
    }

    @Test
    public void buildModel_onlyPinnedEntries_hidesClearUnpinnedButton() {
        List<ClipboardEntry> entries = Collections.singletonList(
                new ClipboardEntry("1", "Solo fijado", true, 100L)
        );

        ClipboardPanelPresenter.PanelModel model = ClipboardPanelPresenter.buildModel(entries);
        assertFalse(model.isEmpty());
        assertEquals(1, model.getTotalCount());
        assertFalse(model.shouldShowClearUnpinned());
        assertEquals(1, model.getPinnedEntries().size());
        assertTrue(model.getRecentEntries().isEmpty());
    }

    @Test
    public void resolveMaxListHeightPx_capsForSmallOrLandscapeScreens() {
        int preferredPx = 780;
        assertEquals(780, ClipboardPanelPresenter.resolveMaxListHeightPx(2400, preferredPx));
        assertEquals(450, ClipboardPanelPresenter.resolveMaxListHeightPx(1000, preferredPx));
    }
}
