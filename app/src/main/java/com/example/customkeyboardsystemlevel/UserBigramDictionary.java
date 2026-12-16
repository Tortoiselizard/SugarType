package com.example.customkeyboardsystemlevel;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Diccionario personal en memoria de pares de palabras consecutivas aprendidos del usuario (SUG-86).
 * Guarda únicamente pares sueltos {@code (palabra1, palabra2) -> conteo} (nunca frases de 3 o más
 * palabras, ni app ni hora). Lógica pura de Java sin dependencias de Android y segura para
 * acceso concurrente.
 */
public final class UserBigramDictionary {

    public static final int MIN_USES_FOR_SUGGESTION = 2;
    public static final int DEFAULT_MAX_BIGRAMS = 5000;

    public static final class Entry {
        private final String firstWord;
        private final String secondWord;
        private final String secondNormalized;
        private final int count;

        Entry(String firstWord, String secondWord, String secondNormalized, int count) {
            this.firstWord = firstWord;
            this.secondWord = secondWord;
            this.secondNormalized = secondNormalized;
            this.count = count;
        }

        public String getFirstWord() {
            return firstWord;
        }

        public String getSecondWord() {
            return secondWord;
        }

        public String getSecondNormalized() {
            return secondNormalized;
        }

        public int getCount() {
            return count;
        }
    }

    private static final class MutableEntry {
        final String pairKey;
        final String firstLower;
        final String firstNormalized;
        final String secondLower;
        final String secondNormalized;
        String secondDisplay;
        int count;
        long lastSeq;

        MutableEntry(
                String pairKey,
                String firstLower,
                String firstNormalized,
                String secondLower,
                String secondDisplay,
                String secondNormalized,
                int count,
                long lastSeq
        ) {
            this.pairKey = pairKey;
            this.firstLower = firstLower;
            this.firstNormalized = firstNormalized;
            this.secondLower = secondLower;
            this.secondDisplay = secondDisplay;
            this.secondNormalized = secondNormalized;
            this.count = count;
            this.lastSeq = lastSeq;
        }
    }

    private final int maxBigrams;
    private final Map<String, MutableEntry> entriesByPairKey = new HashMap<>();
    private final Map<String, List<Entry>> eligibleByFirstNormalized = new HashMap<>();
    private long sequence = 0L;
    private boolean indexDirty = false;

    public UserBigramDictionary() {
        this(DEFAULT_MAX_BIGRAMS);
    }

    public UserBigramDictionary(int maxBigrams) {
        if (maxBigrams <= 0) {
            throw new IllegalArgumentException("maxBigrams must be positive");
        }
        this.maxBigrams = maxBigrams;
    }

    /**
     * Registra un uso del par {@code (rawFirstWord, rawSecondWord)}. Si alguna palabra
     * no cumple {@link UserWordLearningPolicy#isLearnableWord(String)}, se ignora.
     */
    public synchronized boolean recordBigram(String rawFirstWord, String rawSecondWord) {
        if (!UserWordLearningPolicy.isLearnableWord(rawFirstWord)
                || !UserWordLearningPolicy.isLearnableWord(rawSecondWord)) {
            return false;
        }
        String firstLower = rawFirstWord.toLowerCase(Locale.ROOT);
        String secondLower = rawSecondWord.toLowerCase(Locale.ROOT);
        String firstNormalized = WordPrefixPredictor.normalize(firstLower);
        String secondNormalized = WordPrefixPredictor.normalize(secondLower);
        if (firstNormalized.isEmpty() || secondNormalized.isEmpty()) {
            return false;
        }
        String pairKey = buildPairKey(firstNormalized, secondLower);
        MutableEntry existing = entriesByPairKey.get(pairKey);
        if (existing != null) {
            if (existing.count < Integer.MAX_VALUE) {
                existing.count++;
            }
            existing.secondDisplay = resolvePreferredCasing(
                    existing.secondDisplay, rawSecondWord, secondLower
            );
            existing.lastSeq = ++sequence;
        } else {
            entriesByPairKey.put(
                    pairKey,
                    new MutableEntry(
                            pairKey,
                            firstLower,
                            firstNormalized,
                            secondLower,
                            rawSecondWord,
                            secondNormalized,
                            1,
                            ++sequence
                    )
            );
            if (entriesByPairKey.size() > maxBigrams) {
                evictLeastUsedLocked(pairKey);
            }
        }
        indexDirty = true;
        return true;
    }

    /**
     * Fusiona en este diccionario las entradas cargadas desde disco, sumando conteos
     * si algún par ya se había registrado en memoria durante el arranque.
     */
    public synchronized void mergeFrom(UserBigramDictionary other) {
        if (other == null || other == this) {
            return;
        }
        List<Entry> incoming = other.snapshotEntries();
        if (incoming.isEmpty()) {
            return;
        }
        for (Entry entry : incoming) {
            String first = entry.getFirstWord();
            String second = entry.getSecondWord();
            if (!UserWordLearningPolicy.isLearnableWord(first)
                    || !UserWordLearningPolicy.isLearnableWord(second)
                    || entry.getCount() <= 0) {
                continue;
            }
            String firstLower = first.toLowerCase(Locale.ROOT);
            String secondLower = second.toLowerCase(Locale.ROOT);
            String firstNormalized = WordPrefixPredictor.normalize(firstLower);
            String secondNormalized = WordPrefixPredictor.normalize(secondLower);
            if (firstNormalized.isEmpty() || secondNormalized.isEmpty()) {
                continue;
            }
            String pairKey = buildPairKey(firstNormalized, secondLower);
            MutableEntry existing = entriesByPairKey.get(pairKey);
            if (existing != null) {
                long sum = (long) existing.count + (long) entry.getCount();
                existing.count = (int) Math.min(Integer.MAX_VALUE, sum);
                existing.secondDisplay = resolvePreferredCasing(
                        existing.secondDisplay, second, secondLower
                );
            } else {
                entriesByPairKey.put(
                        pairKey,
                        new MutableEntry(
                                pairKey,
                                firstLower,
                                firstNormalized,
                                secondLower,
                                second,
                                secondNormalized,
                                entry.getCount(),
                                ++sequence
                        )
                );
            }
        }
        trimToMaxBigramsLocked();
        indexDirty = true;
    }

    public synchronized int size() {
        return entriesByPairKey.size();
    }

    public synchronized boolean isEmpty() {
        return entriesByPairKey.isEmpty();
    }

    public int getMaxBigrams() {
        return maxBigrams;
    }

    public synchronized int getCount(String rawFirstWord, String rawSecondWord) {
        if (rawFirstWord == null || rawFirstWord.isEmpty()
                || rawSecondWord == null || rawSecondWord.isEmpty()) {
            return 0;
        }
        String firstNormalized = WordPrefixPredictor.normalize(rawFirstWord);
        if (firstNormalized.isEmpty()) {
            return 0;
        }
        String pairKey = buildPairKey(
                firstNormalized,
                rawSecondWord.toLowerCase(Locale.ROOT)
        );
        MutableEntry entry = entriesByPairKey.get(pairKey);
        return entry != null ? entry.count : 0;
    }

    public synchronized boolean isEligibleForSuggestion(String rawFirstWord, String rawSecondWord) {
        return getCount(rawFirstWord, rawSecondWord) >= MIN_USES_FOR_SUGGESTION;
    }

    /**
     * Devuelve todas las continuaciones elegibles ({@code count >= 2}) conocidas después de
     * {@code previousWord}, ordenadas de mayor a menor conteo.
     */
    public synchronized List<Entry> findEligibleNextWords(String previousWord) {
        if (previousWord == null || previousWord.isEmpty() || entriesByPairKey.isEmpty()) {
            return Collections.emptyList();
        }
        String normalizedPrevious = WordPrefixPredictor.normalize(previousWord);
        if (normalizedPrevious.isEmpty()) {
            return Collections.emptyList();
        }
        ensureIndexLocked();
        List<Entry> matches = eligibleByFirstNormalized.get(normalizedPrevious);
        return matches != null ? matches : Collections.emptyList();
    }

    /**
     * Devuelve la mejor siguiente palabra elegible para {@code previousWord}, o cadena vacía
     * si no hay pares elegibles conocidos.
     */
    public synchronized String suggestBestNextWord(String previousWord) {
        List<Entry> matches = findEligibleNextWords(previousWord);
        return matches.isEmpty() ? "" : matches.get(0).getSecondWord();
    }

    /**
     * Devuelve una copia inmutable de las entradas ordenadas por conteo descendente.
     */
    public synchronized List<Entry> snapshotEntries() {
        if (entriesByPairKey.isEmpty()) {
            return Collections.emptyList();
        }
        List<Entry> list = new ArrayList<>(entriesByPairKey.size());
        for (MutableEntry entry : entriesByPairKey.values()) {
            list.add(new Entry(entry.firstLower, entry.secondDisplay, entry.secondNormalized, entry.count));
        }
        Collections.sort(list, (a, b) -> {
            int countCmp = Integer.compare(b.count, a.count);
            if (countCmp != 0) {
                return countCmp;
            }
            int firstCmp = a.firstWord.compareTo(b.firstWord);
            if (firstCmp != 0) {
                return firstCmp;
            }
            return a.secondWord.compareTo(b.secondWord);
        });
        return Collections.unmodifiableList(list);
    }

    /**
     * Guarda el diccionario en formato {@code palabra1<TAB>palabra2<TAB>conteo} (UTF-8),
     * sin metadatos adicionales.
     */
    public void save(OutputStream outputStream) throws IOException {
        if (outputStream == null) {
            throw new IllegalArgumentException("outputStream must not be null");
        }
        List<Entry> snapshot = snapshotEntries();
        BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)
        );
        for (Entry entry : snapshot) {
            writer.write(entry.firstWord);
            writer.write('\t');
            writer.write(entry.secondWord);
            writer.write('\t');
            writer.write(Integer.toString(entry.count));
            writer.write('\n');
        }
        writer.flush();
    }

    public static UserBigramDictionary load(InputStream inputStream) throws IOException {
        return load(inputStream, DEFAULT_MAX_BIGRAMS);
    }

    /**
     * Carga un diccionario de pares en formato {@code palabra1<TAB>palabra2<TAB>conteo} (UTF-8).
     * Ignora líneas vacías, inválidas, con columnas de más o palabras no aprendibles.
     */
    public static UserBigramDictionary load(InputStream inputStream, int maxBigrams) throws IOException {
        if (inputStream == null) {
            throw new IllegalArgumentException("inputStream must not be null");
        }
        UserBigramDictionary dictionary = new UserBigramDictionary(maxBigrams);
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8)
        );
        String line;
        boolean firstLine = true;
        while ((line = reader.readLine()) != null) {
            if (firstLine) {
                firstLine = false;
                if (!line.isEmpty() && line.charAt(0) == '\uFEFF') {
                    line = line.substring(1);
                }
            }
            int firstTab = line.indexOf('\t');
            if (firstTab <= 0) {
                continue;
            }
            int secondTab = line.indexOf('\t', firstTab + 1);
            if (secondTab <= firstTab + 1) {
                continue;
            }
            if (line.indexOf('\t', secondTab + 1) != -1) {
                continue;
            }
            String firstWord = line.substring(0, firstTab).trim();
            String secondWord = line.substring(firstTab + 1, secondTab).trim();
            if (!UserWordLearningPolicy.isLearnableWord(firstWord)
                    || !UserWordLearningPolicy.isLearnableWord(secondWord)) {
                continue;
            }
            int count = parsePositiveInt(line.substring(secondTab + 1).trim());
            if (count <= 0) {
                continue;
            }
            String firstLower = firstWord.toLowerCase(Locale.ROOT);
            String secondLower = secondWord.toLowerCase(Locale.ROOT);
            String firstNormalized = WordPrefixPredictor.normalize(firstLower);
            String secondNormalized = WordPrefixPredictor.normalize(secondLower);
            if (firstNormalized.isEmpty() || secondNormalized.isEmpty()) {
                continue;
            }
            String pairKey = buildPairKey(firstNormalized, secondLower);
            MutableEntry existing = dictionary.entriesByPairKey.get(pairKey);
            if (existing != null) {
                existing.count = Math.max(existing.count, count);
                existing.secondDisplay = resolvePreferredCasing(
                        existing.secondDisplay, secondWord, secondLower
                );
            } else {
                dictionary.entriesByPairKey.put(
                        pairKey,
                        new MutableEntry(
                                pairKey,
                                firstLower,
                                firstNormalized,
                                secondLower,
                                secondWord,
                                secondNormalized,
                                count,
                                ++dictionary.sequence
                        )
                );
            }
        }
        dictionary.trimToMaxBigramsLocked();
        dictionary.indexDirty = true;
        return dictionary;
    }

    private void ensureIndexLocked() {
        if (!indexDirty) {
            return;
        }
        eligibleByFirstNormalized.clear();
        Map<String, List<MutableEntry>> grouped = new HashMap<>();
        for (MutableEntry entry : entriesByPairKey.values()) {
            if (entry.count < MIN_USES_FOR_SUGGESTION) {
                continue;
            }
            List<MutableEntry> bucket = grouped.get(entry.firstNormalized);
            if (bucket == null) {
                bucket = new ArrayList<>();
                grouped.put(entry.firstNormalized, bucket);
            }
            bucket.add(entry);
        }
        for (Map.Entry<String, List<MutableEntry>> group : grouped.entrySet()) {
            List<MutableEntry> bucket = group.getValue();
            Collections.sort(bucket, (a, b) -> {
                int countCmp = Integer.compare(b.count, a.count);
                if (countCmp != 0) {
                    return countCmp;
                }
                int seqCmp = Long.compare(b.lastSeq, a.lastSeq);
                if (seqCmp != 0) {
                    return seqCmp;
                }
                return a.secondDisplay.compareTo(b.secondDisplay);
            });
            List<Entry> immutable = new ArrayList<>(bucket.size());
            for (MutableEntry item : bucket) {
                immutable.add(new Entry(
                        item.firstLower,
                        item.secondDisplay,
                        item.secondNormalized,
                        item.count
                ));
            }
            eligibleByFirstNormalized.put(group.getKey(), Collections.unmodifiableList(immutable));
        }
        indexDirty = false;
    }

    private void evictLeastUsedLocked(String protectedPairKey) {
        MutableEntry victim = null;
        for (MutableEntry candidate : entriesByPairKey.values()) {
            if (candidate.pairKey.equals(protectedPairKey)) {
                continue;
            }
            if (victim == null || isLessUsed(candidate, victim)) {
                victim = candidate;
            }
        }
        if (victim != null) {
            entriesByPairKey.remove(victim.pairKey);
        }
    }

    private void trimToMaxBigramsLocked() {
        if (entriesByPairKey.size() <= maxBigrams) {
            return;
        }
        List<MutableEntry> all = new ArrayList<>(entriesByPairKey.values());
        Collections.sort(all, (a, b) -> {
            int countCmp = Integer.compare(a.count, b.count);
            if (countCmp != 0) {
                return countCmp;
            }
            int seqCmp = Long.compare(a.lastSeq, b.lastSeq);
            if (seqCmp != 0) {
                return seqCmp;
            }
            return a.pairKey.compareTo(b.pairKey);
        });
        int toRemove = all.size() - maxBigrams;
        for (int i = 0; i < toRemove; i++) {
            entriesByPairKey.remove(all.get(i).pairKey);
        }
    }

    private static boolean isLessUsed(MutableEntry a, MutableEntry b) {
        if (a.count != b.count) {
            return a.count < b.count;
        }
        if (a.lastSeq != b.lastSeq) {
            return a.lastSeq < b.lastSeq;
        }
        return a.pairKey.compareTo(b.pairKey) < 0;
    }

    private static String buildPairKey(String firstLower, String secondLower) {
        return firstLower + "\t" + secondLower;
    }

    private static String resolvePreferredCasing(String currentDisplay, String incomingWord, String lowerKey) {
        if (incomingWord.equals(lowerKey)) {
            return incomingWord;
        }
        if (isAllUpper(currentDisplay) && !isAllUpper(incomingWord)) {
            return incomingWord;
        }
        return currentDisplay;
    }

    private static boolean isAllUpper(String word) {
        int letters = 0;
        for (int i = 0; i < word.length(); i++) {
            char c = word.charAt(i);
            if (Character.isLetter(c)) {
                letters++;
                if (!Character.isUpperCase(c)) {
                    return false;
                }
            }
        }
        return letters >= 2;
    }

    private static int parsePositiveInt(String raw) {
        if (raw.isEmpty()) {
            return -1;
        }
        try {
            int value = Integer.parseInt(raw);
            return value > 0 ? value : -1;
        } catch (NumberFormatException ignored) {
            return -1;
        }
    }
}
