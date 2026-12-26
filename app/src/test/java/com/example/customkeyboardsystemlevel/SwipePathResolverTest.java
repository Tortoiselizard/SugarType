package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SwipePathResolverTest {

    private static final float DENSITY = 3.0f; // xxhdpi: 6 dp = 18 px
    private static final String LAYER_BASE = "base";
    private static final String LAYER_SYMBOLS = "symbols";

    private List<SwipePathResolver.ButtonBounds> sampleRowBase() {
        return Arrays.asList(
                new SwipePathResolver.ButtonBounds("A", LAYER_BASE, 0f, 0f, 100f, 100f),
                new SwipePathResolver.ButtonBounds("B", LAYER_BASE, 120f, 0f, 220f, 100f),
                new SwipePathResolver.ButtonBounds("C", LAYER_BASE, 240f, 0f, 340f, 100f),
                new SwipePathResolver.ButtonBounds("D", LAYER_BASE, 360f, 0f, 460f, 100f)
        );
    }

    @Test
    public void pathAcrossThreeButtonsReturnsOrderedSequence() {
        List<SwipePathResolver.TracePoint> points = Arrays.asList(
                new SwipePathResolver.TracePoint(50f, 50f),
                new SwipePathResolver.TracePoint(110f, 50f), // hueco entre A y B
                new SwipePathResolver.TracePoint(170f, 50f),
                new SwipePathResolver.TracePoint(230f, 50f), // hueco entre B y C
                new SwipePathResolver.TracePoint(290f, 50f)
        );

        List<String> resolved = SwipePathResolver.resolveWithDp(
                "A",
                sampleRowBase(),
                LAYER_BASE,
                points,
                SwipePathResolver.DEFAULT_EDGE_INSET_DP,
                DENSITY
        );

        assertEquals(Arrays.asList("A", "B", "C"), resolved);
    }

    @Test
    public void dwellingOrJitterInsideSameButtonDoesNotDuplicateConsecutively() {
        List<SwipePathResolver.TracePoint> points = Arrays.asList(
                new SwipePathResolver.TracePoint(45f, 50f),
                new SwipePathResolver.TracePoint(52f, 48f),
                new SwipePathResolver.TracePoint(49f, 55f),
                new SwipePathResolver.TracePoint(58f, 51f),
                new SwipePathResolver.TracePoint(165f, 50f),
                new SwipePathResolver.TracePoint(172f, 53f),
                new SwipePathResolver.TracePoint(168f, 47f)
        );

        List<String> resolved = SwipePathResolver.resolveWithDp(
                "A",
                sampleRowBase(),
                LAYER_BASE,
                points,
                SwipePathResolver.DEFAULT_EDGE_INSET_DP,
                DENSITY
        );

        assertEquals(Arrays.asList("A", "B"), resolved);
    }

    @Test
    public void barelyGrazingButtonCornerBelowDpInsetIsIgnored() {
        // Con DENSITY = 3.0 y DEFAULT_EDGE_INSET_DP = 6 dp -> inset = 18 px.
        // Botón B ocupa [120, 0]..[220, 100]; zona interior = [138, 18]..[202, 82].
        List<SwipePathResolver.TracePoint> grazingPoints = Arrays.asList(
                new SwipePathResolver.TracePoint(50f, 50f),
                new SwipePathResolver.TracePoint(125f, 5f),   // roza esquina superior izquierda de B (< 18 px)
                new SwipePathResolver.TracePoint(130f, 12f),  // sigue fuera de la zona interior de B
                new SwipePathResolver.TracePoint(290f, 50f)   // entra bien en C
        );

        List<String> resolved = SwipePathResolver.resolveWithDp(
                "A",
                sampleRowBase(),
                LAYER_BASE,
                grazingPoints,
                SwipePathResolver.DEFAULT_EDGE_INSET_DP,
                DENSITY
        );

        assertEquals(Arrays.asList("A", "C"), resolved);
    }

    @Test
    public void enteringPastDpInsetRegistersButton() {
        // Zona interior de B: x in [138, 202], y in [18, 82].
        SwipePathResolver.ButtonBounds buttonB =
                new SwipePathResolver.ButtonBounds("B", LAYER_BASE, 120f, 0f, 220f, 100f);
        float insetPx = SwipePathResolver.dpToPx(SwipePathResolver.DEFAULT_EDGE_INSET_DP, DENSITY);

        assertFalse(SwipePathResolver.containsWithInset(buttonB, 137.9f, 50f, insetPx));
        assertFalse(SwipePathResolver.containsWithInset(buttonB, 150f, 17.9f, insetPx));
        assertTrue(SwipePathResolver.containsWithInset(buttonB, 138f, 18f, insetPx));
        assertTrue(SwipePathResolver.containsWithInset(buttonB, 170f, 50f, insetPx));
    }

    @Test
    public void smallButtonClampsInsetTo25PercentSoCenterRemainsReachable() {
        // Botón pequeño de 40x40 px; 6 dp @ 4.0 density = 24 px (> 50 % si no se acotara).
        // Acotado al 25 % -> inset = 10 px, zona interior [10, 30] x [10, 30].
        SwipePathResolver.ButtonBounds tiny =
                new SwipePathResolver.ButtonBounds("T", LAYER_BASE, 0f, 0f, 40f, 40f);
        float largeInsetPx = SwipePathResolver.dpToPx(6f, 4.0f); // 24 px

        assertFalse(SwipePathResolver.containsWithInset(tiny, 5f, 20f, largeInsetPx));
        assertTrue(SwipePathResolver.containsWithInset(tiny, 20f, 20f, largeInsetPx));
        assertTrue(SwipePathResolver.containsWithInset(tiny, 10f, 10f, largeInsetPx));
    }

    @Test
    public void returningToPreviousButtonKeepsABASequence() {
        List<SwipePathResolver.TracePoint> points = Arrays.asList(
                new SwipePathResolver.TracePoint(50f, 50f),
                new SwipePathResolver.TracePoint(170f, 50f),
                new SwipePathResolver.TracePoint(50f, 50f)
        );

        List<String> resolved = SwipePathResolver.resolveWithDp(
                "A",
                sampleRowBase(),
                LAYER_BASE,
                points,
                SwipePathResolver.DEFAULT_EDGE_INSET_DP,
                DENSITY
        );

        assertEquals(Arrays.asList("A", "B", "A"), resolved);
    }

    @Test
    public void onlyButtonsFromActiveLayerAreConsidered() {
        List<SwipePathResolver.ButtonBounds> mixedLayers = Arrays.asList(
                new SwipePathResolver.ButtonBounds("A", LAYER_BASE, 0f, 0f, 100f, 100f),
                new SwipePathResolver.ButtonBounds("B", LAYER_BASE, 120f, 0f, 220f, 100f),
                new SwipePathResolver.ButtonBounds("SYM_1", LAYER_SYMBOLS, 120f, 0f, 220f, 100f),
                new SwipePathResolver.ButtonBounds("SYM_2", LAYER_SYMBOLS, 240f, 0f, 340f, 100f)
        );
        List<SwipePathResolver.TracePoint> points = Arrays.asList(
                new SwipePathResolver.TracePoint(50f, 50f),
                new SwipePathResolver.TracePoint(170f, 50f),
                new SwipePathResolver.TracePoint(290f, 50f) // solo existe en LAYER_SYMBOLS
        );

        List<String> resolved = SwipePathResolver.resolveWithDp(
                "A",
                mixedLayers,
                LAYER_BASE,
                points,
                SwipePathResolver.DEFAULT_EDGE_INSET_DP,
                DENSITY
        );

        assertEquals(Arrays.asList("A", "B"), resolved);
    }

    @Test
    public void originButtonCountsFirstEvenWhenTouchStartsNearItsEdge() {
        List<SwipePathResolver.TracePoint> points = Arrays.asList(
                new SwipePathResolver.TracePoint(2f, 2f),     // borde de A (fuera de zona interior)
                new SwipePathResolver.TracePoint(170f, 50f),  // centro de B
                new SwipePathResolver.TracePoint(290f, 50f),  // centro de C
                new SwipePathResolver.TracePoint(410f, 50f)   // centro de D
        );

        List<String> resolved = SwipePathResolver.resolveWithDp(
                "A",
                sampleRowBase(),
                LAYER_BASE,
                points,
                SwipePathResolver.DEFAULT_EDGE_INSET_DP,
                DENSITY
        );

        assertEquals(Arrays.asList("A", "B", "C", "D"), resolved);
    }

    @Test
    public void overlappingButtonsPickNearestCenter() {
        List<SwipePathResolver.ButtonBounds> overlapping = Arrays.asList(
                new SwipePathResolver.ButtonBounds("1", LAYER_BASE, 0f, 0f, 100f, 100f),   // centro (50, 50)
                new SwipePathResolver.ButtonBounds("2", LAYER_BASE, 60f, 0f, 160f, 100f)   // centro (110, 50)
        );
        List<SwipePathResolver.TracePoint> points = Collections.singletonList(
                new SwipePathResolver.TracePoint(82f, 50f) // dentro de ambos con inset=6 px, más cerca de "2" (28 vs 32)
        );

        List<String> resolved = SwipePathResolver.resolve(
                "1",
                overlapping,
                LAYER_BASE,
                points,
                6f
        );

        assertEquals(Arrays.asList("1", "2"), resolved);
    }
}
