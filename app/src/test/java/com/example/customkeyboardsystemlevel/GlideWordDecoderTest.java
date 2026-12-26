package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GlideWordDecoderTest {

    private static WordDictionary dictionaryOf(String... lines) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            sb.append(line).append('\n');
        }
        try (InputStream in = new ByteArrayInputStream(sb.toString().getBytes(StandardCharsets.UTF_8))) {
            return WordDictionary.load(in);
        }
    }

    private static Set<Character> chars(String letters) {
        Set<Character> set = new LinkedHashSet<>();
        for (int i = 0; i < letters.length(); i++) {
            set.add(letters.charAt(i));
        }
        return set;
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

    private static WordDictionary loadBundledDictionary() throws IOException {
        try (InputStream stream = new FileInputStream(resolveAssetFile())) {
            return WordDictionary.load(stream);
        }
    }

    private static Map<String, Set<Character>> buildSampleMultiLetterLayout() {
        Map<String, Set<Character>> layout = new LinkedHashMap<>();
        layout.put("b1", chars("hqz"));
        layout.put("b2", chars("omv"));
        layout.put("b3", chars("lpr"));
        layout.put("b4", chars("ast"));
        layout.put("b5", chars("xyz"));
        layout.put("b6", chars("cde"));
        layout.put("b7", chars("inñ"));
        layout.put("b8", chars("ufg"));
        layout.put("b9", chars("bjk"));
        return layout;
    }

    @Test
    public void exactPathReturnsMostCommonMatchingWordFirst() throws IOException {
        WordDictionary dict = dictionaryOf(
                "hola\t5000",
                "hila\t200",
                "hoya\t300",
                "hota\t1000",
                "hmpa\t4000"
        );
        GlideWordDecoder decoder = new GlideWordDecoder(dict);
        Map<String, Set<Character>> layout = buildSampleMultiLetterLayout();

        List<String> results = decoder.decode(Arrays.asList("b1", "b2", "b3", "b4"), layout, 5);

        assertEquals(Arrays.asList("hola", "hmpa", "hota"), results);
    }

    @Test
    public void pathWithPassThroughButtonsStillFindsHolaFirst() throws IOException {
        WordDictionary dict = dictionaryOf(
                "hola\t8000",
                "hota\t2000",
                "casa\t9000"
        );
        GlideWordDecoder decoder = new GlideWordDecoder(dict);
        Map<String, Set<Character>> layout = buildSampleMultiLetterLayout();

        // b5 (xyz) y "space" (sin letras) son botones de paso entre h, o, l, a.
        List<String> pathWithDetours = Arrays.asList("b1", "b5", "b2", "space", "b3", "b9", "b4");
        List<String> results = decoder.decode(pathWithDetours, layout, 5);

        assertFalse(results.isEmpty());
        assertEquals("hola", results.get(0));
        assertFalse("casa no empieza en b1", results.contains("casa"));

        // Si el ultimo boton no tiene 'a', 'hola' no debe coincidir.
        List<String> wrongEndPath = Arrays.asList("b1", "b2", "b3", "b4", "b5");
        assertFalse(decoder.decode(wrongEndPath, layout, 5).contains("hola"));
    }

    @Test
    public void consecutiveLettersOnSameButtonMatchSingleVisit() throws IOException {
        WordDictionary dict = dictionaryOf(
                "calle\t3000",
                "perro\t2500",
                "hola\t4000"
        );
        GlideWordDecoder decoder = new GlideWordDecoder(dict);

        Map<String, Set<Character>> layout = new LinkedHashMap<>();
        layout.put("bC", chars("ck"));
        layout.put("bA", chars("ae"));
        layout.put("bL", chars("lr"));
        layout.put("bE", chars("ep"));
        layout.put("bO", chars("oh"));

        // "calle" repite 'l' en bL una sola vez.
        List<String> calle = decoder.decode(Arrays.asList("bC", "bA", "bL", "bE"), layout, 5);
        assertTrue(calle.contains("calle"));

        // "perro" tiene 'p' y 'e' en bE (dos letras distintas del mismo boton) y 'r'+'r' en bL.
        List<String> perro = decoder.decode(Arrays.asList("bE", "bL", "bO"), layout, 5);
        assertTrue(perro.contains("perro"));

        // "hola" tiene 'h' y 'o' en el mismo boton bO (estilo MessagEase).
        List<String> hola = decoder.decode(Arrays.asList("bO", "bL", "bA"), layout, 5);
        assertEquals(Collections.singletonList("hola"), hola);
    }

    @Test
    public void accentedWordsMatchUnaccentedButtonLettersAndPreserveEnye() throws IOException {
        WordDictionary dict = dictionaryOf(
                "está\t9000",
                "esta\t7000",
                "pingüino\t500",
                "año\t6000",
                "ano\t100"
        );
        GlideWordDecoder decoder = new GlideWordDecoder(dict);

        Map<String, Set<Character>> layout = new LinkedHashMap<>();
        layout.put("bE", chars("e"));
        layout.put("bS", chars("st"));
        layout.put("bA", chars("a"));
        layout.put("bN", chars("n"));
        layout.put("bEnye", chars("ñ"));
        layout.put("bO", chars("o"));
        layout.put("bP", chars("pi"));
        layout.put("bG", chars("gu"));

        // "está" encaja con botones sin tilde y sale antes que "esta" por frecuencia.
        List<String> estaResults = decoder.decode(Arrays.asList("bE", "bS", "bA"), layout, 5);
        assertEquals(Arrays.asList("está", "esta"), estaResults);

        // "pingüino" encaja con 'u' sin dieresis.
        List<String> pinguinoResults = decoder.decode(
                Arrays.asList("bP", "bN", "bG", "bP", "bN", "bO"), layout, 5
        );
        assertEquals(Collections.singletonList("pingüino"), pinguinoResults);

        // La ñ no se confunde con la n.
        List<String> anioResults = decoder.decode(Arrays.asList("bA", "bEnye", "bO"), layout, 5);
        assertEquals(Collections.singletonList("año"), anioResults);

        List<String> anoResults = decoder.decode(Arrays.asList("bA", "bN", "bO"), layout, 5);
        assertEquals(Collections.singletonList("ano"), anoResults);
    }

    @Test
    public void missingLetterExcludesWordAndDuplicateLetterAcrossButtonsWorks() throws IOException {
        WordDictionary dict = dictionaryOf(
                "hola\t5000",
                "hilo\t3000"
        );
        GlideWordDecoder decoder = new GlideWordDecoder(dict);

        Map<String, Set<Character>> layoutWithoutL = new LinkedHashMap<>();
        layoutWithoutL.put("b1", chars("h"));
        layoutWithoutL.put("b2", chars("o"));
        layoutWithoutL.put("b3", chars("a"));

        // Ningun boton tiene 'l' -> "hola" no sale.
        assertTrue(decoder.decode(Arrays.asList("b1", "b2", "b3"), layoutWithoutL, 5).isEmpty());

        // 'o' repetida en dos botones distintos: encaja por cualquiera de los dos.
        Map<String, Set<Character>> duplicatedLetterLayout = new LinkedHashMap<>();
        duplicatedLetterLayout.put("bH", chars("h"));
        duplicatedLetterLayout.put("bO1", chars("o"));
        duplicatedLetterLayout.put("bO2", chars("o"));
        duplicatedLetterLayout.put("bL", chars("l"));
        duplicatedLetterLayout.put("bA", chars("a"));

        assertEquals(
                Collections.singletonList("hola"),
                decoder.decode(Arrays.asList("bH", "bO1", "bL", "bA"), duplicatedLetterLayout, 5)
        );
        assertEquals(
                Collections.singletonList("hola"),
                decoder.decode(Arrays.asList("bH", "bO2", "bL", "bA"), duplicatedLetterLayout, 5)
        );
    }

    @Test
    public void singleLetterWordsOnlyMatchSingleButtonPaths() throws IOException {
        WordDictionary dict = dictionaryOf(
                "a\t99999",
                "ama\t500"
        );
        GlideWordDecoder decoder = new GlideWordDecoder(dict);

        Map<String, Set<Character>> layout = new LinkedHashMap<>();
        layout.put("b1", chars("a"));
        layout.put("b2", chars("m"));
        layout.put("b3", chars("a"));

        // En recorrido de varios botones, "a" no se cuela.
        assertEquals(
                Collections.singletonList("ama"),
                decoder.decode(Arrays.asList("b1", "b2", "b3"), layout, 5)
        );

        // En recorrido de 1 solo boton, "a" si encaja.
        assertEquals(
                Collections.singletonList("a"),
                decoder.decode(Collections.singletonList("b1"), layout, 5)
        );
    }

    @Test
    public void extractsLettersFromLayerConfigIgnoringNonLetterActions() throws IOException {
        LayerConfig layer = new LayerConfig("main", "Principal");
        layer.setAction("btn_1", GestureType.CLICK, KeyAction.text("H"));
        layer.setAction("btn_1", GestureType.UP, KeyAction.text("Á"));
        layer.setAction("btn_1", GestureType.LEFT, KeyAction.key("KEYCODE_DEL"));
        layer.setAction("btn_1", GestureType.RIGHT, KeyAction.text(".com"));
        layer.setAction("btn_2", GestureType.CLICK, KeyAction.text("o"));
        layer.setAction("btn_2", GestureType.DOWN, KeyAction.text(" "));
        layer.setAction("btn_3", GestureType.CLICK, KeyAction.text("l"));
        layer.setAction("btn_3", GestureType.UP_RIGHT, KeyAction.modifier("SHIFT"));
        layer.setAction("btn_4", GestureType.CLICK, KeyAction.text("a"));

        Map<String, Set<Character>> extracted = GlideWordDecoder.extractLettersByButton(layer);
        assertEquals(chars("ha"), extracted.get("btn_1"));
        assertEquals(chars("o"), extracted.get("btn_2"));
        assertEquals(chars("l"), extracted.get("btn_3"));
        assertEquals(chars("a"), extracted.get("btn_4"));

        WordDictionary dict = dictionaryOf("hola\t5000", "hala\t1000");
        GlideWordDecoder decoder = new GlideWordDecoder(dict);
        assertEquals(
                Arrays.asList("hola", "hala"),
                decoder.decode(Arrays.asList("btn_1", "btn_2", "btn_3", "btn_4"), layer, 5)
        );
    }

    @Test
    public void handlesEmptyAndInvalidInputsGracefully() throws IOException {
        WordDictionary dict = dictionaryOf("hola\t5000");
        GlideWordDecoder decoder = new GlideWordDecoder(dict);
        GlideWordDecoder emptyDecoder = new GlideWordDecoder(WordDictionary.empty());
        Map<String, Set<Character>> layout = buildSampleMultiLetterLayout();

        assertTrue(emptyDecoder.isEmpty());
        assertTrue(emptyDecoder.decode(Arrays.asList("b1", "b2", "b3", "b4"), layout, 5).isEmpty());
        assertTrue(decoder.decode(null, layout, 5).isEmpty());
        assertTrue(decoder.decode(Collections.emptyList(), layout, 5).isEmpty());
        assertTrue(decoder.decode(Arrays.asList("b1", "b4"), (Map<String, Set<Character>>) null, 5).isEmpty());
        assertTrue(decoder.decode(Arrays.asList("b1", "b4"), (LayerConfig) null, 5).isEmpty());
        assertTrue(decoder.decode(Arrays.asList("b1", "b4"), layout, 0).isEmpty());
        assertTrue(decoder.decode(Arrays.asList("unknown", "b4"), layout, 5).isEmpty());
    }

    @Test
    public void eightButtonPathOverFullBundledDictionaryResolvesUnder50Ms() throws IOException {
        WordDictionary fullDictionary = loadBundledDictionary();
        GlideWordDecoder decoder = new GlideWordDecoder(fullDictionary);
        assertTrue("El diccionario completo debe indexar mas de 30000 palabras", decoder.size() >= 30_000);

        // Distribucion de 9 botones multi-letra tipo MessagEase/SugarType cubriendo las 27 letras.
        Map<String, Set<Character>> layout = new LinkedHashMap<>();
        layout.put("k1", chars("aqt"));
        layout.put("k2", chars("nwy"));
        layout.put("k3", chars("ipz"));
        layout.put("k4", chars("hfg"));
        layout.put("k5", chars("oju"));
        layout.put("k6", chars("rdk"));
        layout.put("k7", chars("txb"));
        layout.put("k8", chars("ecm"));
        layout.put("k9", chars("slñv"));

        // Recorrido de 8 botones que contiene "historia" (h-i-s-t-o-r-i-a) y otras candidatas.
        List<String> path8 = Arrays.asList("k4", "k3", "k9", "k7", "k5", "k6", "k3", "k1");

        // Calentamiento breve del JIT y verificacion funcional.
        List<String> warmup = decoder.decode(path8, layout, 10);
        assertFalse("Debe encontrar palabras reales en el diccionario completo", warmup.isEmpty());
        assertTrue("Debe encontrar 'historia' en el diccionario completo", warmup.contains("historia"));

        long startNs = System.nanoTime();
        List<String> results = decoder.decode(path8, layout, 10);
        long elapsedNs = System.nanoTime() - startNs;
        double elapsedMs = elapsedNs / 1_000_000.0;

        System.out.printf(
                "SUG-90 benchmark: diccionario=%d palabras, recorrido=8 botones, tiempo=%.3f ms, top=%s%n",
                decoder.size(),
                elapsedMs,
                results
        );

        assertTrue("El recorrido de 8 botones debe resolverse en menos de 50 ms (fue " + elapsedMs + " ms)",
                elapsedMs < 50.0);
    }

    @Test
    public void bundledDictionaryPrioritizesPathCoverageOverShortHighFrequencyWords() throws IOException {
        WordDictionary fullDictionary = loadBundledDictionary();
        GlideWordDecoder decoder = new GlideWordDecoder(fullDictionary);

        Map<String, Set<Character>> layout = new LinkedHashMap<>();
        layout.put("bH", chars("h"));
        layout.put("bO", chars("o"));
        layout.put("bL", chars("l"));
        layout.put("bA", chars("a"));
        layout.put("bC", chars("c"));
        layout.put("bS", chars("s"));
        layout.put("bX", chars("x"));

        // Recorrido directo h->o->l->a: "hola" cubre 4 botones y debe ganar a "ha" (solo 2).
        List<String> holaResults = decoder.decode(Arrays.asList("bH", "bO", "bL", "bA"), layout, 5);
        assertFalse(holaResults.isEmpty());
        assertEquals("hola", holaResults.get(0));

        // Con boton de paso h->x->o->l->a: "hola" sigue ganando a "ha".
        List<String> holaDetour = decoder.decode(Arrays.asList("bH", "bX", "bO", "bL", "bA"), layout, 5);
        assertFalse(holaDetour.isEmpty());
        assertEquals("hola", holaDetour.get(0));

        // Recorrido c->a->s->a: "casa" cubre 4 botones y debe ganar a palabras de 2 letras como "ca".
        List<String> casaResults = decoder.decode(Arrays.asList("bC", "bA", "bS", "bA"), layout, 5);
        assertFalse(casaResults.isEmpty());
        assertEquals("casa", casaResults.get(0));
    }
}
