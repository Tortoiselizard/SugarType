package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SwipeTrailModelTest {

    private static final float DENSITY = 3.0f; // xxhdpi: 2 dp = 6 px

    @Test
    public void filtersNearbyDuplicatePointsUsingMinDistance() {
        SwipeTrailModel model = new SwipeTrailModel(DENSITY);
        model.start(100f, 200f, 1000L);

        // Movimiento menor a 2 dp (6 px) debe ignorarse
        assertFalse(model.addPoint(102f, 203f, 1010L));
        assertEquals(1, model.getPointCount());

        // Movimiento mayor o igual a 6 px debe aceptarse
        assertTrue(model.addPoint(108f, 200f, 1020L));
        assertEquals(2, model.getPointCount());
    }

    @Test
    public void enforcesMaxPointCapKeepingMostRecentPoints() {
        SwipeTrailModel model = new SwipeTrailModel(1f, 5, 1000L, 260L);
        model.start(0f, 0f, 0L);

        for (int i = 1; i <= 10; i++) {
            assertTrue(model.addPoint(i * 10f, 0f, i * 10L));
        }

        assertEquals(5, model.getPointCount());
        assertEquals(60f, model.getPoints().get(0).x, 0.01f);
        assertEquals(100f, model.getPoints().get(4).x, 0.01f);
    }

    @Test
    public void prunesOldTailPointsDuringActiveDrag() {
        SwipeTrailModel model = new SwipeTrailModel(DENSITY);
        model.start(0f, 0f, 1000L);
        assertTrue(model.addPoint(20f, 0f, 1050L));
        assertTrue(model.addPoint(40f, 0f, 1180L));

        // En t = 1300 ms, los puntos de 1000 y 1050 superan los 220 ms de vida; el de 1180 sigue vivo.
        assertTrue(model.addPoint(60f, 0f, 1300L));
        assertEquals(2, model.getPointCount());
        assertEquals(40f, model.getPoints().get(0).x, 0.01f);
        assertEquals(60f, model.getPoints().get(1).x, 0.01f);
    }

    @Test
    public void progressiveWidthAndAlphaIncreaseFromTailToTip() {
        int totalPoints = 6;
        float tailProgress = SwipeTrailModel.computeSegmentProgress(1, totalPoints);
        float tipProgress = SwipeTrailModel.computeSegmentProgress(totalPoints - 1, totalPoints);

        float tailWidth = SwipeTrailModel.computeCoreWidthPx(tailProgress, DENSITY);
        float tipWidth = SwipeTrailModel.computeCoreWidthPx(tipProgress, DENSITY);
        float tipHalo = SwipeTrailModel.computeHaloWidthPx(tipWidth, DENSITY);

        assertTrue(tipWidth > tailWidth);
        assertTrue(tipHalo > tipWidth);
        assertEquals(SwipeTrailModel.MAX_CORE_WIDTH_DP * DENSITY, tipWidth, 0.01f);

        float tailAlpha = SwipeTrailModel.computeSegmentAlpha(tailProgress, 1.0f);
        float tipAlpha = SwipeTrailModel.computeSegmentAlpha(tipProgress, 1.0f);
        assertTrue(tipAlpha > tailAlpha);
        assertEquals(1.0f, tipAlpha, 0.001f);
    }

    @Test
    public void fadeCompletesUnderHalfSecondAndCleansUpPoints() {
        SwipeTrailModel model = new SwipeTrailModel(DENSITY);
        assertTrue(model.getFadeDurationMs() < 500L);

        model.start(10f, 10f, 1000L);
        assertTrue(model.addPoint(30f, 10f, 1020L));
        assertTrue(model.addPoint(60f, 20f, 1040L));

        assertTrue(model.end(1050L));
        assertFalse(model.isActive());
        assertTrue(model.isFading());

        // A mitad del desvanecimiento sigue visible con opacidad intermedia
        assertTrue(model.update(1180L));
        float midAlpha = model.computeGlobalAlpha(1180L);
        assertTrue(midAlpha > 0.3f && midAlpha < 0.7f);

        // Al cumplirse los 260 ms (mucho antes de 500 ms), desaparece y no deja puntos pendientes
        long endFadeTime = 1050L + model.getFadeDurationMs();
        assertFalse(model.update(endFadeTime));
        assertTrue(model.isIdle());
        assertEquals(0, model.getPointCount());
        assertEquals(0.0f, model.computeGlobalAlpha(endFadeTime), 0.001f);
    }

    @Test
    public void clearRemovesAllPointsAndResetsStateImmediately() {
        SwipeTrailModel model = new SwipeTrailModel(DENSITY);
        model.start(10f, 10f, 100L);
        model.addPoint(40f, 40f, 120L);
        model.end(130L);

        model.clear();

        assertTrue(model.isIdle());
        assertFalse(model.isActive());
        assertFalse(model.isFading());
        assertEquals(0, model.getPointCount());
        assertEquals(0.0f, model.computeGlobalAlpha(140L), 0.001f);
    }

    @Test
    public void endingWithSinglePointClearsImmediatelyWithoutFading() {
        SwipeTrailModel model = new SwipeTrailModel(DENSITY);
        model.start(10f, 10f, 100L);

        assertFalse(model.end(120L));
        assertTrue(model.isIdle());
        assertEquals(0, model.getPointCount());
    }
}
