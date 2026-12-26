package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UserWordDictionaryTest {

    @Test
    public void requiresTwoUsesBeforeBecomingEligibleForSuggestion() {
        UserWordDictionary dict = new UserWordDictionary();

        assertTrue(dict.recordWord("Pernía"));
        assertEquals(1, dict.getCount("Pernía"));
        assertFalse(dict.isEligibleForSuggestion("Pernía"));
        assertTrue(dict.findEligibleByPrefix("pern").isEmpty());

        assertTrue(dict.recordWord("Pernía"));
        assertEquals(2, dict.getCount("Pernía"));
        assertTrue(dict.isEligibleForSuggestion("Pernía"));

        List<UserWordDictionary.Entry> matches = dict.findEligibleByPrefix("pern");
        assertEquals(1, matches.size());
        assertEquals("Pernía", matches.get(0).getWord());
        assertEquals(2, matches.get(0).getCount());
    }

    @Test
    public void preservesProperNounCapitalizationAndAdaptsToLowercaseWithoutDuplicates() {
        UserWordDictionary dict = new UserWordDictionary();

        dict.recordWord("Pernía");
        dict.recordWord("Pernía");
        assertEquals(1, dict.size());
        assertEquals("Pernía", dict.getDisplayWord("pernía"));

        dict.recordWord("pernía");
        assertEquals(1, dict.size());
        assertEquals(3, dict.getCount("Pernía"));
        assertEquals("pernía", dict.getDisplayWord("Pernía"));
    }

    @Test
    public void ignoresInvalidWordsWhenRecording() {
        UserWordDictionary dict = new UserWordDictionary();

        assertFalse(dict.recordWord("a"));
        assertFalse(dict.recordWord("1234"));
        assertFalse(dict.recordWord("user@mail.com"));
        assertFalse(dict.recordWord("https://ejemplo.com"));
        assertTrue(dict.isEmpty());
    }

    @Test
    public void evictsLeastUsedWordsWhenExceedingMaxCapacity() {
        UserWordDictionary dict = new UserWordDictionary(3);

        dict.recordWord("alfa");
        dict.recordWord("alfa");
        dict.recordWord("alfa"); // count = 3

        dict.recordWord("beta"); // count = 1 (la menos usada)

        dict.recordWord("gamma");
        dict.recordWord("gamma"); // count = 2

        dict.recordWord("delta"); // count = 1, debe sacar a "beta"

        assertEquals(3, dict.size());
        assertEquals(3, dict.getCount("alfa"));
        assertEquals(2, dict.getCount("gamma"));
        assertEquals(1, dict.getCount("delta"));
        assertEquals(0, dict.getCount("beta"));
    }

    @Test
    public void enforcesDefault5000WordCapKeepingMostUsedWords() {
        UserWordDictionary dict = new UserWordDictionary();
        assertEquals(5000, dict.getMaxWords());

        for (int i = 0; i < 5; i++) {
            dict.recordWord("Pernía");
        }
        for (int i = 0; i < 5010; i++) {
            dict.recordWord(indexToAlphaWord(i));
        }

        assertEquals(5000, dict.size());
        assertEquals(5, dict.getCount("Pernía"));
    }

    @Test
    public void survivesSaveAndReloadWithOnlyWordAndCount() throws IOException {
        UserWordDictionary original = new UserWordDictionary();
        original.recordWord("Pernía");
        original.recordWord("Pernía");
        original.recordWord("chamo");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        original.save(out);

        String serialized = new String(out.toByteArray(), StandardCharsets.UTF_8);
        assertEquals("Pernía\t2\nchamo\t1\n", serialized);

        UserWordDictionary reloaded = UserWordDictionary.load(
                new ByteArrayInputStream(out.toByteArray())
        );
        assertEquals(2, reloaded.size());
        assertEquals(2, reloaded.getCount("Pernía"));
        assertEquals("Pernía", reloaded.getDisplayWord("pernía"));
        assertEquals(1, reloaded.getCount("chamo"));
        assertTrue(reloaded.isEligibleForSuggestion("Pernía"));
        assertFalse(reloaded.isEligibleForSuggestion("chamo"));
    }

    @Test
    public void loadIgnoresCorruptAndDisallowedLines() throws IOException {
        String raw = "Pernía\t3\n"
                + "12345\t99\n"
                + "juan@correo.com\t50\n"
                + "https://ejemplo.com\t10\n"
                + "a\t20\n"
                + "linea_sin_tab\n"
                + "cero\t0\n"
                + "negativo\t-5\n"
                + "chévere\t2\n";

        UserWordDictionary loaded = UserWordDictionary.load(
                new ByteArrayInputStream(raw.getBytes(StandardCharsets.UTF_8))
        );
        assertEquals(2, loaded.size());
        assertEquals(3, loaded.getCount("Pernía"));
        assertEquals(2, loaded.getCount("chévere"));
    }

    @Test
    public void mergesDiskEntriesWithInMemoryEntriesSummingCounts() {
        UserWordDictionary inMemory = new UserWordDictionary();
        inMemory.recordWord("Pernía");

        UserWordDictionary fromDisk = new UserWordDictionary();
        fromDisk.recordWord("Pernía");
        fromDisk.recordWord("chévere");
        fromDisk.recordWord("chévere");

        inMemory.mergeFrom(fromDisk);
        assertEquals(2, inMemory.getCount("Pernía"));
        assertEquals(2, inMemory.getCount("chévere"));
        assertTrue(inMemory.isEligibleForSuggestion("Pernía"));
    }

    private static String indexToAlphaWord(int index) {
        StringBuilder sb = new StringBuilder("pal");
        int n = index;
        for (int i = 0; i < 4; i++) {
            sb.append((char) ('a' + (n % 26)));
            n /= 26;
        }
        return sb.toString();
    }
}
