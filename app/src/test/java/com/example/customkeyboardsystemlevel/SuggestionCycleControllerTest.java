package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Pruebas unitarias de {@link SuggestionCycleController} (SUG-106).
 */
public class SuggestionCycleControllerTest {

    @Test
    public void stepsForwardAndBackwardCircularlyAcrossCandidates() {
        SuggestionCycleController controller = new SuggestionCycleController();

        String initial = controller.setCandidates(Arrays.asList("casa", "cada", "caso"));

        assertEquals("casa", initial);
        assertEquals(0, controller.getCurrentIndex());
        assertEquals(3, controller.size());
        assertTrue(controller.hasMultipleCandidates());

        // Deslizar arriba (+1) avanza al siguiente y envuelve al llegar al final
        assertEquals("cada", controller.step(1));
        assertEquals(1, controller.getCurrentIndex());
        assertEquals("caso", controller.step(1));
        assertEquals(2, controller.getCurrentIndex());
        assertEquals("casa", controller.step(1));
        assertEquals(0, controller.getCurrentIndex());

        // Deslizar abajo (-1) retrocede y envuelve al final
        assertEquals("caso", controller.step(-1));
        assertEquals(2, controller.getCurrentIndex());
        assertEquals("cada", controller.step(-1));
        assertEquals(1, controller.getCurrentIndex());
        assertEquals("cada", controller.getCurrentSuggestion());
    }

    @Test
    public void handlesZeroAndOneCandidateSafelyWithoutCrashOrCorruption() {
        SuggestionCycleController controller = new SuggestionCycleController();

        assertEquals("", controller.getCurrentSuggestion());
        assertFalse(controller.hasMultipleCandidates());
        assertEquals("", controller.step(1));
        assertEquals("", controller.step(-1));
        assertEquals(0, controller.size());

        assertEquals("", controller.setCandidates(Collections.emptyList()));
        assertEquals("", controller.step(1));
        assertEquals("", controller.step(-1));

        assertEquals("hola", controller.setCandidates(Collections.singletonList("hola")));
        assertFalse(controller.hasMultipleCandidates());
        assertEquals("hola", controller.step(1));
        assertEquals("hola", controller.step(-1));
        assertEquals(0, controller.getCurrentIndex());
    }

    @Test
    public void resetsIndexToZeroWhenNewCandidateListArrives() {
        SuggestionCycleController controller = new SuggestionCycleController();
        controller.setCandidates(Arrays.asList("casa", "cada", "caso"));
        assertEquals("caso", controller.step(2));
        assertEquals(2, controller.getCurrentIndex());

        // Al escribir una nueva letra o cambiar de palabra llega una lista nueva
        String fresh = controller.setCandidates(Arrays.asList("casas", "casado", "casar"));
        assertEquals("casas", fresh);
        assertEquals(0, controller.getCurrentIndex());
        assertEquals("casas", controller.getCurrentSuggestion());
    }

    @Test
    public void deduplicatesAndIgnoresNullOrBlankEntries() {
        SuggestionCycleController controller = new SuggestionCycleController();

        String first = controller.setCandidates(
                Arrays.asList(null, "  ", "casa", "Casa", "cada", "", "cada ")
        );

        assertEquals("casa", first);
        assertEquals(Arrays.asList("casa", "cada"), controller.getCandidates());
        assertEquals("cada", controller.step(1));
        assertEquals("casa", controller.step(1));
    }

    @Test
    public void clearEmptiesStateAndResetsIndex() {
        SuggestionCycleController controller = new SuggestionCycleController();
        controller.setCandidates(Arrays.asList("casa", "cada"));
        controller.step(1);

        controller.clear();
        assertEquals(0, controller.size());
        assertEquals(0, controller.getCurrentIndex());
        assertEquals("", controller.getCurrentSuggestion());
        assertEquals("", controller.step(1));
    }
}
