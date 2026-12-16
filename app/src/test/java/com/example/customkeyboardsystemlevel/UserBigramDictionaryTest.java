package com.example.customkeyboardsystemlevel;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UserBigramDictionaryTest {

    @Rule
    public TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void requiresTwoUsesBeforeSuggestingNextWord() {
        UserBigramDictionary dict = new UserBigramDictionary();

        assertTrue(dict.recordBigram("buenos", "días"));
        assertEquals(1, dict.getCount("buenos", "días"));
        assertFalse(dict.isEligibleForSuggestion("buenos", "días"));
        assertEquals("", dict.suggestBestNextWord("buenos"));

        assertTrue(dict.recordBigram("buenos", "días"));
        assertEquals(2, dict.getCount("buenos", "días"));
        assertTrue(dict.isEligibleForSuggestion("buenos", "días"));
        assertEquals("días", dict.suggestBestNextWord("buenos"));
    }

    @Test
    public void returnsEmptyForUnknownPreviousWord() {
        UserBigramDictionary dict = new UserBigramDictionary();
        dict.recordBigram("buenos", "días");
        dict.recordBigram("buenos", "días");

        assertEquals("", dict.suggestBestNextWord("desconocida"));
        assertEquals("", dict.suggestBestNextWord(""));
        assertEquals("", dict.suggestBestNextWord(null));
    }

    @Test
    public void ranksContinuationsByFrequencyAndMatchesCaseAndAccents() {
        UserBigramDictionary dict = new UserBigramDictionary();
        dict.recordBigram("Buenos", "días");
        dict.recordBigram("buenos", "días");
        dict.recordBigram("buenos", "tardes");
        dict.recordBigram("buenos", "tardes");
        dict.recordBigram("buenos", "tardes");

        assertEquals("tardes", dict.suggestBestNextWord("BUENOS"));
        assertEquals("tardes", dict.suggestBestNextWord("Buenos"));
        List<UserBigramDictionary.Entry> list = dict.findEligibleNextWords("buenos");
        assertEquals(2, list.size());
        assertEquals("tardes", list.get(0).getSecondWord());
        assertEquals(3, list.get(0).getCount());
        assertEquals("días", list.get(1).getSecondWord());
        assertEquals(2, list.get(1).getCount());

        dict.recordBigram("cómo", "estás");
        dict.recordBigram("como", "estás");
        assertEquals("estás", dict.suggestBestNextWord("como"));
        assertEquals("estás", dict.suggestBestNextWord("cómo"));
    }

    @Test
    public void rejectsNonLearnableWords() {
        UserBigramDictionary dict = new UserBigramDictionary();

        assertFalse(dict.recordBigram("a", "casa"));
        assertFalse(dict.recordBigram("casa", "y"));
        assertFalse(dict.recordBigram("buenos", "1234"));
        assertFalse(dict.recordBigram("https", "ejemplo"));
        assertFalse(dict.recordBigram("buenos", "user@mail.com"));
        assertFalse(dict.recordBigram("buenos días", "amigos"));
        assertFalse(dict.recordBigram("", "días"));
        assertFalse(dict.recordBigram("buenos", null));
        assertTrue(dict.isEmpty());
    }

    @Test
    public void evictsLeastUsedWhenExceedingMaxBigrams() {
        UserBigramDictionary dict = new UserBigramDictionary(2);

        dict.recordBigram("buenos", "días");
        dict.recordBigram("buenos", "días");
        dict.recordBigram("muchas", "gracias");
        // Ahora entra un tercer par: debe desalojar ("muchas", "gracias") que solo tiene 1 uso
        dict.recordBigram("hasta", "luego");

        assertEquals(2, dict.size());
        assertEquals(2, dict.getCount("buenos", "días"));
        assertEquals(0, dict.getCount("muchas", "gracias"));
        assertEquals(1, dict.getCount("hasta", "luego"));
    }

    @Test
    public void saveAndLoadPreserveOnlyPairAndCountWithoutPhrases() throws Exception {
        UserBigramDictionary original = new UserBigramDictionary();
        original.recordBigram("Buenos", "días");
        original.recordBigram("buenos", "días");
        original.recordBigram("por", "favor");
        original.recordBigram("por", "favor");
        original.recordBigram("por", "favor");

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        original.save(out);
        String tsv = out.toString(StandardCharsets.UTF_8.name());

        String[] lines = tsv.trim().split("\n");
        assertEquals(2, lines.length);
        assertEquals("por\tfavor\t3", lines[0]);
        assertEquals("buenos\tdías\t2", lines[1]);

        String dirtyInput = "\uFEFF"
                + tsv
                + "\n"
                + "una\tfrase\tde\tcuatro\t5\n"
                + "buenos\t1234\t10\n"
                + "solo_una_columna\n"
                + "buenos\tnoches\t0\n";
        UserBigramDictionary loaded = UserBigramDictionary.load(
                new ByteArrayInputStream(dirtyInput.getBytes(StandardCharsets.UTF_8))
        );

        assertEquals(2, loaded.size());
        assertEquals("días", loaded.suggestBestNextWord("buenos"));
        assertEquals("favor", loaded.suggestBestNextWord("por"));
    }

    @Test
    public void storePersistsPrivateTsvFileAndReloads() throws Exception {
        File dir = tempFolder.newFolder("no_backup");
        UserBigramStore store = new UserBigramStore(dir);
        for (int i = 0; i < 5; i++) {
            store.recordBigram("buenos", "días");
        }
        store.flushAsync();

        File target = store.getStorageFile();
        assertEquals(UserBigramStore.FILE_NAME, target.getName());

        long deadline = System.currentTimeMillis() + 3000L;
        while (!target.isFile() && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        assertTrue(target.isFile());

        try (FileInputStream in = new FileInputStream(target)) {
            UserBigramDictionary reloaded = UserBigramDictionary.load(in);
            assertEquals("días", reloaded.suggestBestNextWord("buenos"));
            assertEquals(5, reloaded.getCount("buenos", "días"));
        }
    }
}
