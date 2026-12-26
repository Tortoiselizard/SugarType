package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionLabelFormatter;
import com.example.customkeyboardsystemlevel.config.SuggestionAnchorEdge;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class SuggestionDisplayPolicyTest {

    private static WordPrefixPredictor bundledPredictor;

    @BeforeClass
    public static void setUpBundled() throws IOException {
        try (InputStream stream = new FileInputStream(resolveAssetFile())) {
            WordDictionary dictionary = WordDictionary.load(stream);
            bundledPredictor = new WordPrefixPredictor(dictionary);
        }
    }

    private static File resolveAssetFile() {
        File direct = new File("src/main/assets/" + SpanishDictionaryLoader.ASSET_PATH);
        if (direct.isFile()) {
            return direct;
        }
        File fromRoot = new File("app/src/main/assets/" + SpanishDictionaryLoader.ASSET_PATH);
        if (fromRoot.isFile()) {
            return fromRoot;
        }
        throw new AssertionError("No se encontro es_dictionary.tsv en assets");
    }

    @Test
    public void updatesBestWordLetterByLetterUpToCancion() {
        String s1 = SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, "c");
        String s2 = SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, "ca");
        String s3 = SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, "can");
        String s4 = SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, "cancio");

        assertFalse(s1.isEmpty());
        assertFalse(s2.isEmpty());
        assertFalse(s3.isEmpty());
        assertEquals("canción", s4);
        assertTrue(WordPrefixPredictor.normalize(s1).startsWith("c"));
        assertTrue(WordPrefixPredictor.normalize(s2).startsWith("ca"));
        assertTrue(WordPrefixPredictor.normalize(s3).startsWith("can"));
        assertNotEquals(s1, s4);
    }

    @Test
    public void returnsEmptyAfterSpacePunctuationOrDeletion() {
        String afterSpace = CurrentWordExtractor.extract("cancio ");
        String afterDot = CurrentWordExtractor.extract("cancio.");
        String afterComma = CurrentWordExtractor.extract("hola,");
        String afterDeleteAll = CurrentWordExtractor.extract("");

        assertEquals("", SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, afterSpace));
        assertEquals("", SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, afterDot));
        assertEquals("", SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, afterComma));
        assertEquals("", SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, afterDeleteAll));
    }

    @Test
    public void returnsEmptyWhenFieldBlocksSuggestionsHasSelectionOrPredictorNotReady() {
        assertEquals("", SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, false, false, "cancio"));
        assertEquals("", SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, true, "cancio"));
        assertEquals("", SuggestionDisplayPolicy.resolveBestSuggestion(null, true, false, "cancio"));
    }

    @Test
    public void showsNormalLabelInEditingModeAndSuggestionInWorkingMode() {
        String label = ActionLabelFormatter.LABEL_SUGGESTION;

        assertTrue(SuggestionDisplayPolicy.shouldUseSuggestionPresentation(true, false));
        assertFalse(SuggestionDisplayPolicy.shouldUseSuggestionPresentation(true, true));
        assertFalse(SuggestionDisplayPolicy.shouldUseSuggestionPresentation(false, false));

        assertEquals("canción", SuggestionDisplayPolicy.resolveDisplayText(true, false, label, "canción"));
        assertEquals("", SuggestionDisplayPolicy.resolveDisplayText(true, false, label, ""));
        assertEquals(label, SuggestionDisplayPolicy.resolveDisplayText(true, true, label, "canción"));
        assertEquals("a", SuggestionDisplayPolicy.resolveDisplayText(false, false, "a", "canción"));
    }

    @Test
    public void shrinksTextSizeForLongWordsWithoutExceedingBounds() {
        float shortSize = SuggestionDisplayPolicy.calculateSuggestionTextSizeSp(60, "con");
        float mediumSize = SuggestionDisplayPolicy.calculateSuggestionTextSizeSp(60, "casa");
        float normalSize = SuggestionDisplayPolicy.calculateSuggestionTextSizeSp(60, "canción");
        float longSize = SuggestionDisplayPolicy.calculateSuggestionTextSizeSp(60, "extraordinariamente");

        assertEquals(14.0f, shortSize, 0.01f);
        assertEquals(13.0f, mediumSize, 0.01f);
        assertEquals(11.5f, normalSize, 0.01f);
        assertEquals(9.5f, longSize, 0.01f);
        assertTrue(longSize < normalSize);

        float tinyButtonSize = SuggestionDisplayPolicy.calculateSuggestionTextSizeSp(40, "extraordinariamente");
        assertTrue(tinyButtonSize >= SuggestionDisplayPolicy.MIN_SUGGESTION_TEXT_SIZE_SP);

        float largeButtonSize = SuggestionDisplayPolicy.calculateSuggestionTextSizeSp(100, "con");
        assertTrue(largeButtonSize <= SuggestionDisplayPolicy.MAX_SUGGESTION_TEXT_SIZE_SP);
    }

    @Test
    public void lookupWithBundledDictionaryStaysUnderFiveMilliseconds() {
        String[] prefixes = {"c", "ca", "can", "canc", "canci", "cancio", "extraordinari"};
        // Warmup suficiente para JIT
        for (int i = 0; i < 300; i++) {
            for (String p : prefixes) {
                SuggestionDisplayPolicy.resolveBestSuggestion(bundledPredictor, true, p);
            }
        }

        int batches = 15;
        int runsPerBatch = prefixes.length * 10;
        double[] batchAvgMs = new double[batches];
        long totalNs = 0L;
        for (int b = 0; b < batches; b++) {
            long start = System.nanoTime();
            for (int i = 0; i < runsPerBatch; i++) {
                String result = SuggestionDisplayPolicy.resolveBestSuggestion(
                        bundledPredictor,
                        true,
                        prefixes[i % prefixes.length]
                );
                assertFalse(result.isEmpty());
            }
            long batchNs = System.nanoTime() - start;
            totalNs += batchNs;
            batchAvgMs[b] = (batchNs / (double) runsPerBatch) / 1_000_000.0;
        }
        Arrays.sort(batchAvgMs);
        double avgMs = (totalNs / (double) (batches * runsPerBatch)) / 1_000_000.0;
        double medianMs = batchAvgMs[batches / 2];
        double p90Ms = batchAvgMs[(int) Math.ceil(batches * 0.9) - 1];
        System.out.printf("SuggestionDisplayPolicyTest lookup: avg=%.4f ms, median=%.4f ms, p90=%.4f ms (%d runs)%n",
                avgMs, medianMs, p90Ms, batches * runsPerBatch);
        assertTrue("Promedio demasiado lento: " + avgMs + " ms", avgMs < 5.0);
        assertTrue("Mediana demasiado lenta: " + medianMs + " ms", medianMs < 5.0);
        assertTrue("P90 demasiado lento: " + p90Ms + " ms", p90Ms < 5.0);
    }

    @Test
    public void calculatesCapsuleWidthAndHalfHeightCornerRadiusForSuggestionButtons() {
        assertEquals(144, SuggestionDisplayPolicy.calculateButtonWidthDp(60, true));
        assertEquals(60, SuggestionDisplayPolicy.calculateButtonWidthDp(60, false));
        assertEquals(96, SuggestionDisplayPolicy.calculateButtonWidthDp(40, true));
        assertEquals(40, SuggestionDisplayPolicy.calculateButtonWidthDp(40, false));
        assertEquals(192, SuggestionDisplayPolicy.calculateButtonWidthDp(80, true));
        assertEquals(80, SuggestionDisplayPolicy.calculateButtonWidthDp(80, false));
        assertEquals(0, SuggestionDisplayPolicy.calculateButtonWidthDp(0, true));

        assertEquals(30.0f, SuggestionDisplayPolicy.calculateCapsuleCornerRadius(60.0f), 0.001f);
        assertEquals(90.0f, SuggestionDisplayPolicy.calculateCapsuleCornerRadius(180.0f), 0.001f);
        assertEquals(0.0f, SuggestionDisplayPolicy.calculateCapsuleCornerRadius(-10.0f), 0.001f);

        assertEquals(12, SuggestionDisplayPolicy.calculateHorizontalPaddingDp(true));
        assertEquals(0, SuggestionDisplayPolicy.calculateHorizontalPaddingDp(false));
    }

    @Test
    public void calculatesDynamicSuggestionWidthWithinMinWordAndScreenBounds() {
        float density = 3.0f;
        int heightPx = Math.round(60 * density); // 180 px -> 1.25x = 225 px; 76 dp = 228 px -> min = 228 px
        int screenWidthPx = 1080; // 90% = 972 px; 1080 - 2*24 = 1032 px -> max = 972 px

        int emptyWidth = SuggestionDisplayPolicy.calculateDynamicWidthPx(0f, heightPx, screenWidthPx, density);
        assertEquals(228, emptyWidth);

        int shortWordWidth = SuggestionDisplayPolicy.calculateDynamicWidthPx(40f, heightPx, screenWidthPx, density);
        assertEquals(228, shortWordWidth);

        int mediumWordWidth = SuggestionDisplayPolicy.calculateDynamicWidthPx(300f, heightPx, screenWidthPx, density);
        // 300 + (12*3)*2 + (6*3) = 300 + 72 + 18 = 390
        assertEquals(390, mediumWordWidth);
        assertTrue(mediumWordWidth > shortWordWidth);

        int overflowWordWidth = SuggestionDisplayPolicy.calculateDynamicWidthPx(1500f, heightPx, screenWidthPx, density);
        assertEquals(972, overflowWordWidth);
        assertTrue(overflowWordWidth < screenWidthPx);

        // Con botón alto (80 dp = 240 px -> 1.25x = 300 px > 76 dp = 228 px)
        int tallMinWidth = SuggestionDisplayPolicy.calculateDynamicWidthPx(0f, 240, screenWidthPx, density);
        assertEquals(300, tallMinWidth);

        // Tamaño de letra estable y legible en cápsula elástica
        assertEquals(14.0f, SuggestionDisplayPolicy.calculateDynamicSuggestionTextSizeSp(60), 0.01f);
        assertEquals(11.0f, SuggestionDisplayPolicy.calculateDynamicSuggestionTextSizeSp(36), 0.01f);
        assertEquals(18.0f, SuggestionDisplayPolicy.calculateDynamicSuggestionTextSizeSp(100), 0.01f);
    }

    @Test
    public void calculatesAnchoredXForLeftAndRightEdgesWithoutLeavingScreen() {
        int screenWidthPx = 1080;
        int baseLeftX = 120;
        int baseWidthPx = 432;
        int baseRightX = baseLeftX + baseWidthPx; // 552

        // Borde izquierdo fijo: x no cambia con palabras cortas ni largas que caben
        assertEquals(120, SuggestionDisplayPolicy.calculateAnchoredX(
                baseLeftX, baseRightX, 228, screenWidthPx, SuggestionAnchorEdge.LEFT));
        assertEquals(120, SuggestionDisplayPolicy.calculateAnchoredX(
                baseLeftX, baseRightX, 600, screenWidthPx, SuggestionAnchorEdge.LEFT));

        // Borde izquierdo muy a la derecha: se acota para no salirse por la derecha
        assertEquals(1080 - 600, SuggestionDisplayPolicy.calculateAnchoredX(
                800, 1000, 600, screenWidthPx, SuggestionAnchorEdge.LEFT));

        // Borde derecho fijo: x + ancho permanece exactamente igual a baseRightX
        int shortRightX = SuggestionDisplayPolicy.calculateAnchoredX(
                baseLeftX, baseRightX, 228, screenWidthPx, SuggestionAnchorEdge.RIGHT);
        assertEquals(baseRightX - 228, shortRightX);
        assertEquals(baseRightX, shortRightX + 228);

        int longRightX = SuggestionDisplayPolicy.calculateAnchoredX(
                baseLeftX, baseRightX, 500, screenWidthPx, SuggestionAnchorEdge.RIGHT);
        assertEquals(baseRightX - 500, longRightX);
        assertEquals(baseRightX, longRightX + 500);

        // Borde derecho con palabra más ancha que el espacio a la izquierda: se acota en 0
        int clampedLeftX = SuggestionDisplayPolicy.calculateAnchoredX(
                100, 300, 500, screenWidthPx, SuggestionAnchorEdge.RIGHT);
        assertEquals(0, clampedLeftX);

        // Anchor nulo cae a LEFT
        assertEquals(baseLeftX, SuggestionDisplayPolicy.calculateAnchoredX(
                baseLeftX, baseRightX, 300, screenWidthPx, null));
    }
}
