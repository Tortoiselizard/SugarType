package com.example.customkeyboardsystemlevel;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WordPrefixPredictorTest {

    private static WordDictionary bundledDictionary;
    private static WordPrefixPredictor bundledPredictor;

    @BeforeClass
    public static void setUpBundled() throws IOException {
        try (InputStream stream = new FileInputStream(resolveAssetFile())) {
            bundledDictionary = WordDictionary.load(stream);
        }
        bundledPredictor = new WordPrefixPredictor(bundledDictionary);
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

    private static WordPrefixPredictor predictorFrom(String tsv) throws IOException {
        WordDictionary dict = WordDictionary.load(
                new ByteArrayInputStream(tsv.getBytes(StandardCharsets.UTF_8))
        );
        return new WordPrefixPredictor(dict);
    }

    @Test
    public void suggestsAccentedWordWhenPrefixHasNoAccent() throws IOException {
        WordPrefixPredictor small = predictorFrom(
                "canción\t900\n"
                        + "canciones\t300\n"
                        + "cancha\t100\n"
        );
        List<String> smallResult = small.suggest("cancio", 3);
        assertEquals(2, smallResult.size());
        assertEquals("canción", smallResult.get(0));
        assertEquals("canciones", smallResult.get(1));

        List<String> bundledResult = bundledPredictor.suggest("cancio", 3);
        assertFalse(bundledResult.isEmpty());
        assertEquals("canción", bundledResult.get(0));
    }

    @Test
    public void preservesInitialCapitalAndAllCapsCasing() throws IOException {
        WordPrefixPredictor small = predictorFrom(
                "hola\t1000\n"
                        + "holanda\t200\n"
                        + "canción\t500\n"
        );

        assertEquals("Hola", small.suggest("Hol", 1).get(0));
        assertEquals("Hola", small.suggest("H", 1).get(0));
        assertEquals("HOLA", small.suggest("HOL", 1).get(0));
        assertEquals("CANCIÓN", small.suggest("CANCIO", 1).get(0));

        List<String> bundledCap = bundledPredictor.suggest("Hol", 2);
        assertFalse(bundledCap.isEmpty());
        String firstCap = bundledCap.get(0);
        assertTrue("Debe empezar por 'Hol': " + firstCap, firstCap.startsWith("Hol"));
        assertTrue(Character.isUpperCase(firstCap.charAt(0)));
        assertTrue(Character.isLowerCase(firstCap.charAt(1)));

        List<String> bundledUpper = bundledPredictor.suggest("HOL", 2);
        assertFalse(bundledUpper.isEmpty());
        String firstUpper = bundledUpper.get(0);
        assertTrue("Debe empezar por 'HOL': " + firstUpper, firstUpper.startsWith("HOL"));
        assertEquals(firstUpper.toUpperCase(Locale.ROOT), firstUpper);
    }

    @Test
    public void exactWordAppearsFirstFollowedByLongerMatches() throws IOException {
        WordPrefixPredictor small = predictorFrom(
                "casa\t1000\n"
                        + "casas\t600\n"
                        + "casado\t300\n"
                        + "casamiento\t100\n"
        );

        List<String> smallResult = small.suggest("casa", 4);
        assertEquals("casa", smallResult.get(0));
        assertTrue(smallResult.get(1).startsWith("casa") && smallResult.get(1).length() > 4);

        List<String> bundledResult = bundledPredictor.suggest("casa", 5);
        assertTrue(bundledResult.size() >= 2);
        assertEquals("casa", bundledResult.get(0));
        for (int i = 1; i < bundledResult.size(); i++) {
            assertTrue(
                    "Se esperaba palabra mas larga que 'casa': " + bundledResult.get(i),
                    bundledResult.get(i).length() > "casa".length()
            );
        }
    }

    @Test
    public void returnsEmptyForUnknownEmptyOrInvalidLimit() {
        assertTrue(bundledPredictor.suggest("zzzq", 5).isEmpty());
        assertTrue(bundledPredictor.suggest("", 5).isEmpty());
        assertTrue(bundledPredictor.suggest("   ", 5).isEmpty());
        assertTrue(bundledPredictor.suggest(null, 5).isEmpty());
        assertTrue(bundledPredictor.suggest("hola", 0).isEmpty());
        assertTrue(bundledPredictor.suggest("hola", -2).isEmpty());

        WordPrefixPredictor emptyPredictor = new WordPrefixPredictor(WordDictionary.empty());
        assertTrue(emptyPredictor.isEmpty());
        assertTrue(emptyPredictor.suggest("hola", 3).isEmpty());
    }

    @Test
    public void keepsEnyeSeparateFromNAndRespectsLimit() throws IOException {
        WordPrefixPredictor small = predictorFrom(
                "ano\t800\n"
                        + "anotar\t400\n"
                        + "año\t900\n"
                        + "años\t700\n"
                        + "esta\t1000\n"
                        + "está\t950\n"
        );

        List<String> withEnye = small.suggest("añ", 5);
        assertEquals(2, withEnye.size());
        assertEquals("año", withEnye.get(0));
        assertEquals("años", withEnye.get(1));

        List<String> withN = small.suggest("an", 5);
        assertEquals(2, withN.size());
        assertEquals("ano", withN.get(0));
        assertEquals("anotar", withN.get(1));

        List<String> sameNormalized = small.suggest("est", 1);
        assertEquals(1, sameNormalized.size());
        assertEquals("esta", sameNormalized.get(0));

        List<String> twoResults = small.suggest("est", 2);
        assertEquals(2, twoResults.size());
        assertEquals("esta", twoResults.get(0));
        assertEquals("está", twoResults.get(1));
    }

    @Test
    public void handlesVeryLargeLimitWithoutOutOfMemory() throws IOException {
        WordPrefixPredictor small = predictorFrom(
                "casa\t1000\n"
                        + "casas\t600\n"
                        + "casado\t300\n"
        );
        List<String> smallAll = small.suggest("cas", Integer.MAX_VALUE);
        assertEquals(Arrays.asList("casa", "casas", "casado"), smallAll);

        List<String> bundledAll = bundledPredictor.suggest("cancio", Integer.MAX_VALUE);
        assertFalse(bundledAll.isEmpty());
        assertEquals("canción", bundledAll.get(0));
    }

    @Test
    public void bundledDictionaryLookupTakesUnder5MsPerQuery() {
        String[] queries = {
                "a", "c", "d", "e", "p",
                "ca", "co", "de", "es", "pa",
                "cancio", "casa", "hol", "trabaj", "zzzq"
        };

        // Calentamiento suficiente de JIT antes de medir
        for (int i = 0; i < 2000; i++) {
            String query = queries[i % queries.length];
            bundledPredictor.suggest(query, 1);
            bundledPredictor.suggest(query, 2);
            bundledPredictor.suggest(query, 5);
        }

        int batches = 15;
        int queriesPerBatch = queries.length * 10; // 150 consultas por lote
        double[] batchAvgMs = new double[batches];
        long totalNs = 0L;

        for (int b = 0; b < batches; b++) {
            long startNs = System.nanoTime();
            for (int i = 0; i < queriesPerBatch; i++) {
                bundledPredictor.suggest(queries[i % queries.length], 2);
            }
            long batchNs = System.nanoTime() - startNs;
            totalNs += batchNs;
            batchAvgMs[b] = (batchNs / (double) queriesPerBatch) / 1_000_000.0;
        }

        Arrays.sort(batchAvgMs);
        double avgMs = (totalNs / (double) (batches * queriesPerBatch)) / 1_000_000.0;
        double medianBatchMs = batchAvgMs[batches / 2];
        double p90BatchMs = batchAvgMs[(int) Math.ceil(batches * 0.9) - 1];

        System.out.printf(
                "WordPrefixPredictor benchmark (%d palabras, %d lotes x %d consultas): avg=%.4f ms, medianBatch=%.4f ms, p90Batch=%.4f ms%n",
                bundledPredictor.size(), batches, queriesPerBatch, avgMs, medianBatchMs, p90BatchMs
        );

        assertTrue(
                String.format("Promedio %.4f ms supero 5 ms", avgMs),
                avgMs < 5.0
        );
        assertTrue(
                String.format("Mediana por lote %.4f ms supero 5 ms", medianBatchMs),
                medianBatchMs < 5.0
        );
        assertTrue(
                String.format("Percentil 90 por lote %.4f ms supero 5 ms", p90BatchMs),
                p90BatchMs < 5.0
        );
    }
}
