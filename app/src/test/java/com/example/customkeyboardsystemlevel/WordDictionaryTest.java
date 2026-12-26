package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class WordDictionaryTest {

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

    private static WordDictionary loadBundledDictionary() throws IOException {
        try (InputStream stream = new FileInputStream(resolveAssetFile())) {
            return WordDictionary.load(stream);
        }
    }

    @Test
    public void bundledDictionaryHasAtLeast30000UniqueNonEmptyEntriesSortedByFrequency() throws IOException {
        WordDictionary dictionary = loadBundledDictionary();
        List<WordDictionary.Entry> entries = dictionary.getEntries();

        assertTrue("Se esperaban >= 30.000 palabras, habia " + entries.size(), entries.size() >= 30_000);
        assertEquals(entries.size(), dictionary.size());

        Set<String> seen = new HashSet<>(entries.size() * 2);
        int previousFreq = Integer.MAX_VALUE;
        for (WordDictionary.Entry entry : entries) {
            String word = entry.getWord();
            assertFalse("Palabra vacia en diccionario", word == null || word.trim().isEmpty());
            assertTrue("Frecuencia invalida para " + word, entry.getFrequency() > 0);
            assertTrue("Palabra repetida: " + word, seen.add(word));
            assertTrue("Orden de frecuencia roto en " + word, entry.getFrequency() <= previousFreq);
            previousFreq = entry.getFrequency();
        }
    }

    @Test
    public void bundledDictionaryHasDeQueAndLaInTop20() throws IOException {
        WordDictionary dictionary = loadBundledDictionary();
        List<WordDictionary.Entry> top20 = dictionary.getTopEntries(20);
        assertEquals(20, top20.size());

        Set<String> topWords = new HashSet<>();
        for (WordDictionary.Entry entry : top20) {
            topWords.add(entry.getWord());
        }

        assertTrue("Falta 'de' en el top 20", topWords.contains("de"));
        assertTrue("Falta 'que' en el top 20", topWords.contains("que"));
        assertTrue("Falta 'la' en el top 20", topWords.contains("la"));
    }

    @Test
    public void bundledDictionaryPreservesAccentedSpanishWords() throws IOException {
        WordDictionary dictionary = loadBundledDictionary();

        assertTrue("Debe existir 'canción' con tilde", dictionary.contains("canción"));
        assertTrue("Debe existir 'está' con tilde", dictionary.contains("está"));
        assertTrue("Debe existir 'niño' con ñ", dictionary.contains("niño"));
        assertTrue(dictionary.getFrequency("canción") > 0);
        assertTrue(dictionary.getFrequency("está") > 0);
    }

    @Test
    public void loadHandlesEdgeCasesDeduplicatesAndReturnsImmutableCollections() throws IOException {
        String sample = "\uFEFF"
                + "\n"
                + "   \n"
                + "linea_sin_tab\n"
                + "\t50\n"
                + "invalida\tno_es_numero\n"
                + "cero\t0\n"
                + "negativa\t-5\n"
                + "Canción\t40\n"
                + "canción\t90\n"
                + "hola\t120\n";

        WordDictionary dictionary = WordDictionary.load(
                new ByteArrayInputStream(sample.getBytes(StandardCharsets.UTF_8))
        );

        assertEquals(2, dictionary.size());
        assertEquals("hola", dictionary.getEntries().get(0).getWord());
        assertEquals(120, dictionary.getFrequency("HOLA"));
        assertEquals(90, dictionary.getFrequency("canción"));
        assertEquals(0, dictionary.getFrequency("desconocida"));
        assertFalse(dictionary.contains(null));
        assertFalse(dictionary.contains("  "));
    }

    @Test(expected = UnsupportedOperationException.class)
    public void entriesListIsUnmodifiable() throws IOException {
        WordDictionary dictionary = WordDictionary.load(
                new ByteArrayInputStream("hola\t10\n".getBytes(StandardCharsets.UTF_8))
        );
        dictionary.getEntries().add(new WordDictionary.Entry("adios", 5));
    }

    @Test
    public void loaderRunsOffCallingThreadAndOnlyLoadsOncePerInstance() throws Exception {
        SpanishDictionaryLoader loader = new SpanishDictionaryLoader();
        assertTrue(loader.getDictionary().isEmpty());
        assertFalse(loader.hasLoaded());

        String callerThreadName = Thread.currentThread().getName();
        AtomicReference<String> loaderThreadName = new AtomicReference<>();
        AtomicInteger openCalls = new AtomicInteger(0);
        CountDownLatch finished = new CountDownLatch(1);
        CountDownLatch releaseSource = new CountDownLatch(1);
        CountDownLatch sourceStarted = new CountDownLatch(1);

        SpanishDictionaryLoader.DictionarySource source = () -> {
            openCalls.incrementAndGet();
            loaderThreadName.set(Thread.currentThread().getName());
            sourceStarted.countDown();
            try {
                releaseSource.await(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            return new ByteArrayInputStream("de\t225\nque\t207\n".getBytes(StandardCharsets.UTF_8));
        };

        SpanishDictionaryLoader.LoadObserver observer = new SpanishDictionaryLoader.LoadObserver() {
            @Override
            public void onLoaded(int wordCount, long durationMs) {
                finished.countDown();
            }

            @Override
            public void onError(Exception error) {
                finished.countDown();
            }
        };

        assertTrue(loader.startPreload(source, observer));
        assertTrue("El hilo de carga debio arrancar", sourceStarted.await(5, TimeUnit.SECONDS));
        assertTrue("Mientras carga no debe bloquear y devuelve vacio", loader.getDictionary().isEmpty());
        assertFalse("Segunda llamada simultanea no debe recargar", loader.startPreload(source, observer));

        releaseSource.countDown();
        assertTrue("La carga debio terminar", finished.await(5, TimeUnit.SECONDS));
        assertFalse("Tercera llamada tras terminar tampoco debe recargar", loader.startPreload(source, observer));

        assertEquals(1, openCalls.get());
        assertNotEquals(callerThreadName, loaderThreadName.get());
        assertTrue(loader.hasLoaded());
        assertEquals(2, loader.getDictionary().size());
        assertTrue(loader.getLoadDurationMs() >= 0L);
    }

    @Test
    public void loaderRecoversCleanlyWhenSourceFails() throws Exception {
        SpanishDictionaryLoader loader = new SpanishDictionaryLoader();
        CountDownLatch finished = new CountDownLatch(1);
        AtomicReference<Exception> capturedError = new AtomicReference<>();

        loader.startPreload(
                () -> {
                    throw new IOException("simulated failure");
                },
                new SpanishDictionaryLoader.LoadObserver() {
                    @Override
                    public void onLoaded(int wordCount, long durationMs) {
                        finished.countDown();
                    }

                    @Override
                    public void onError(Exception error) {
                        capturedError.set(error);
                        finished.countDown();
                    }
                }
        );

        assertTrue(finished.await(5, TimeUnit.SECONDS));
        assertFalse(loader.hasLoaded());
        assertTrue(loader.getDictionary().isEmpty());
        assertTrue(capturedError.get() instanceof IOException);
    }
}
