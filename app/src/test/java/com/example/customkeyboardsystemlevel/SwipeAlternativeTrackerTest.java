package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Pruebas unitarias de {@link SwipeAlternativeTracker} (SUG-92).
 */
public class SwipeAlternativeTrackerTest {

    @Test
    public void twoCandidatesShowsSecondAndActivatesTracker() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();

        String shown = tracker.recordSwipe("hola", "bola");

        assertEquals("bola", shown);
        assertTrue(tracker.isActive());
        assertEquals("hola", tracker.getCommittedWord());
        assertEquals("bola", tracker.getAlternativeWord());
    }

    @Test
    public void singleCandidateLeavesButtonEmptyAndClearsPreviousState() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();
        tracker.recordSwipe("hola", "bola");

        assertEquals("", tracker.recordSwipe("casa", ""));
        assertFalse(tracker.isActive());
        assertEquals("", tracker.getAlternativeWord());

        tracker.recordSwipe("hola", "bola");
        assertEquals("", tracker.recordSwipe("casa", null));
        assertFalse(tracker.isActive());

        tracker.recordSwipe("hola", "bola");
        assertEquals("", tracker.recordSwipe("casa", "casa"));
        assertFalse(tracker.isActive());
    }

    @Test
    public void preservesShiftOneShotAndLockedCasing() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();

        String firstOneShot = SwipeWordCommitFormatter.applyShiftCasing(
                "hola", ModifierStateManager.ModifierState.ACTIVE);
        String secondOneShot = SwipeWordCommitFormatter.applyShiftCasing(
                "bola", ModifierStateManager.ModifierState.ACTIVE);
        assertEquals("Bola", tracker.recordSwipe(firstOneShot, secondOneShot));

        SwipeAlternativeTracker.ReplacementPlan oneShotPlan = tracker.planReplacement("Hola ", false);
        assertNotNull(oneShotPlan);
        assertEquals(5, oneShotPlan.getDeleteBeforeCount());
        assertEquals("Bola", oneShotPlan.getReplacementWord());
        assertEquals("Bola ", oneShotPlan.getTextToCommit());

        String firstLocked = SwipeWordCommitFormatter.applyShiftCasing(
                "año", ModifierStateManager.ModifierState.LOCKED);
        String secondLocked = SwipeWordCommitFormatter.applyShiftCasing(
                "amo", ModifierStateManager.ModifierState.LOCKED);
        assertEquals("AMO", tracker.recordSwipe(firstLocked, secondLocked));

        SwipeAlternativeTracker.ReplacementPlan lockedPlan = tracker.planReplacement("AÑO ", false);
        assertNotNull(lockedPlan);
        assertEquals(4, lockedPlan.getDeleteBeforeCount());
        assertEquals("AMO ", lockedPlan.getTextToCommit());
    }

    @Test
    public void replacementDeletesExactWordAndTrailingSpacePreservingLeadingSpace() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();
        tracker.recordSwipe("hola", "bola");

        String fieldBeforeTap = "casa hola ";
        SwipeAlternativeTracker.ReplacementPlan plan = tracker.planReplacement(fieldBeforeTap, false);

        assertNotNull(plan);
        assertEquals(5, plan.getDeleteBeforeCount());
        assertEquals("bola ", plan.getTextToCommit());

        String resultingField = fieldBeforeTap.substring(0, fieldBeforeTap.length() - plan.getDeleteBeforeCount())
                + plan.getTextToCommit();
        assertEquals("casa bola ", resultingField);

        // El reemplazo consume y limpia el estado: un segundo toque no repite
        assertFalse(tracker.isActive());
        assertNull(tracker.planReplacement(resultingField, false));
    }

    @Test
    public void replacementRejectedWhenSelectionActiveOrTextChanged() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();
        tracker.recordSwipe("hola", "bola");

        assertNull(tracker.planReplacement("hola ", true));
        assertFalse(tracker.isActive());

        tracker.recordSwipe("hola", "bola");
        assertNull(tracker.planReplacement("hola a", false));
        assertFalse(tracker.isActive());

        // Si hay una letra pegada antes, no coincide con el límite de palabra del trazo
        tracker.recordSwipe("ola", "ala");
        assertNull(tracker.planReplacement("hola ", false));
        assertFalse(tracker.isActive());
    }

    @Test
    public void immediateSelectionCallbackFromOwnSwipeKeepsAlternativeActive() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();
        tracker.recordSwipe("hola", "bola");

        assertTrue(tracker.onSelectionChanged("hola ", 5, 5));
        assertTrue(tracker.isActive());
        // Un callback repetido en la misma posición también la mantiene
        assertTrue(tracker.onSelectionChanged("hola ", 5, 5));
        assertTrue(tracker.isActive());
    }

    @Test
    public void movingCursorOrTypingOrSelectingClearsAlternative() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();

        // Mover cursor a otra ocurrencia de la misma palabra
        tracker.recordSwipe("hola", "bola");
        assertTrue(tracker.onSelectionChanged("hola hola ", 10, 10));
        assertFalse(tracker.onSelectionChanged("hola ", 5, 5));
        assertFalse(tracker.isActive());

        // Seleccionar texto
        tracker.recordSwipe("hola", "bola");
        assertTrue(tracker.onSelectionChanged("hola ", 5, 5));
        assertFalse(tracker.onSelectionChanged("hola ", 1, 4));
        assertFalse(tracker.isActive());

        // Escribir otra letra después del trazo
        tracker.recordSwipe("hola", "bola");
        assertTrue(tracker.onSelectionChanged("hola ", 5, 5));
        assertFalse(tracker.onSelectionChanged("hola x", 6, 6));
        assertFalse(tracker.isActive());
    }

    @Test
    public void clearResetsTracker() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();
        tracker.recordSwipe("hola", "bola");
        assertTrue(tracker.isActive());

        tracker.clear();
        assertFalse(tracker.isActive());
        assertEquals("", tracker.getCommittedWord());
        assertEquals("", tracker.getAlternativeWord());
        assertFalse(tracker.onSelectionChanged("hola ", 5, 5));
    }

    @Test
    public void multipleAlternativesCanCycleAndReplaceWithSelectedCandidate() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();

        String first = tracker.recordSwipeAlternatives(
                "casa",
                Arrays.asList("cada", "caso", "casa", "cara", "CADA")
        );

        assertEquals("cada", first);
        assertEquals(3, tracker.getAlternativeCount());
        assertEquals(Arrays.asList("cada", "caso", "cara"), tracker.getAlternativeWords());

        // Deslizar arriba (+1) recorre las alternativas en ciclo
        assertEquals("caso", tracker.stepAlternative(1));
        assertEquals("cara", tracker.stepAlternative(1));
        assertEquals("cada", tracker.stepAlternative(1));

        // Deslizar abajo (-1) retrocede a la última alternativa ("cara")
        assertEquals("cara", tracker.stepAlternative(-1));
        assertEquals("cara", tracker.getAlternativeWord());

        // Al tocar el botón, reemplaza usando la alternativa visible ("cara")
        SwipeAlternativeTracker.ReplacementPlan plan = tracker.planReplacement("mi casa ", false);
        assertNotNull(plan);
        assertEquals(5, plan.getDeleteBeforeCount());
        assertEquals("cara", plan.getReplacementWord());
        assertEquals("cara ", plan.getTextToCommit());
        assertFalse(tracker.isActive());
    }

    @Test
    public void steppingWithZeroOrOneAlternativeIsSafe() {
        SwipeAlternativeTracker tracker = new SwipeAlternativeTracker();

        assertEquals("", tracker.stepAlternative(1));
        assertEquals("", tracker.stepAlternative(-1));

        tracker.recordSwipeAlternatives("hola", Collections.singletonList("bola"));
        assertEquals("bola", tracker.stepAlternative(1));
        assertEquals("bola", tracker.stepAlternative(-1));
        assertEquals(0, tracker.getCurrentAlternativeIndex());
    }
}
