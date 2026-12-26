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
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Diccionario personal en memoria de palabras aprendidas del usuario (SUG-84).
 * Guarda únicamente pares {@code palabra -> conteo} (nunca frases, app ni hora).
 * Lógica pura de Java sin dependencias de Android y segura para acceso concurrente.
 */
public final class UserWordDictionary {

    public static final int MIN_USES_FOR_SUGGESTION = 2;
    public static final int DEFAULT_MAX_WORDS = 5000;

    private static final double LOG_SCALE_BASE = Math.log(50.0);

    public static final class Entry {
        private final String word;
        private final String normalized;
        private final int count;

        Entry(String word, String normalized, int count) {
            this.word = word;
            this.normalized = normalized;
            this.count = count;
        }

        public String getWord() {
            return word;
        }

        public String getNormalized() {
            return normalized;
        }

        public int getCount() {
            return count;
        }
    }

    private static final class MutableEntry {
        final String lowerKey;
        final String normalized;
        String displayWord;
        int count;
        long lastSeq;

        MutableEntry(String lowerKey, String displayWord, String normalized, int count, long lastSeq) {
            this.lowerKey = lowerKey;
            this.displayWord = displayWord;
            this.normalized = normalized;
            this.count = count;
            this.lastSeq = lastSeq;
        }
    }

    private final int maxWords;
    private final Map<String, MutableEntry> entriesByLower = new HashMap<>();
    private long sequence = 0L;
    private Entry[] eligibleByNormalized = new Entry[0];
    private boolean indexDirty = false;

    public UserWordDictionary() {
        this(DEFAULT_MAX_WORDS);
    }

    public UserWordDictionary(int maxWords) {
        if (maxWords <= 0) {
            throw new IllegalArgumentException("maxWords must be positive");
        }
        this.maxWords = maxWords;
    }

    /**
     * Registra un uso de {@code rawWord}. Si no es una palabra válida según
     * {@link UserWordLearningPolicy}, se ignora y devuelve {@code false}.
     */
    public synchronized boolean recordWord(String rawWord) {
        if (!UserWordLearningPolicy.isLearnableWord(rawWord)) {
            return false;
        }
        String lowerKey = rawWord.toLowerCase(Locale.ROOT);
        MutableEntry existing = entriesByLower.get(lowerKey);
        if (existing != null) {
            if (existing.count < Integer.MAX_VALUE) {
                existing.count++;
            }
            existing.displayWord = resolvePreferredCasing(existing.displayWord, rawWord, lowerKey);
            existing.lastSeq = ++sequence;
        } else {
            String normalized = WordPrefixPredictor.normalize(rawWord);
            if (normalized.isEmpty()) {
                return false;
            }
            entriesByLower.put(
                    lowerKey,
                    new MutableEntry(lowerKey, rawWord, normalized, 1, ++sequence)
            );
            if (entriesByLower.size() > maxWords) {
                evictLeastUsedLocked(lowerKey);
            }
        }
        indexDirty = true;
        return true;
    }

    /**
     * Fusiona en este diccionario las entradas cargadas desde disco, sumando conteos
     * si alguna palabra ya se había registrado en memoria durante el arranque.
     */
    public synchronized void mergeFrom(UserWordDictionary other) {
        if (other == null || other == this) {
            return;
        }
        List<Entry> incoming = other.snapshotEntries();
        if (incoming.isEmpty()) {
            return;
        }
        for (Entry entry : incoming) {
            String word = entry.getWord();
            if (!UserWordLearningPolicy.isLearnableWord(word) || entry.getCount() <= 0) {
                continue;
            }
            String lowerKey = word.toLowerCase(Locale.ROOT);
            MutableEntry existing = entriesByLower.get(lowerKey);
            if (existing != null) {
                long sum = (long) existing.count + (long) entry.getCount();
                existing.count = (int) Math.min(Integer.MAX_VALUE, sum);
                existing.displayWord = resolvePreferredCasing(existing.displayWord, word, lowerKey);
            } else {
                entriesByLower.put(
                        lowerKey,
                        new MutableEntry(lowerKey, word, entry.getNormalized(), entry.getCount(), ++sequence)
                );
            }
        }
        trimToMaxWordsLocked();
        indexDirty = true;
    }

    public synchronized int size() {
        return entriesByLower.size();
    }

    public synchronized boolean isEmpty() {
        return entriesByLower.isEmpty();
    }

    public int getMaxWords() {
        return maxWords;
    }

    public synchronized int getCount(String rawWord) {
        if (rawWord == null || rawWord.isEmpty()) {
            return 0;
        }
        MutableEntry entry = entriesByLower.get(rawWord.toLowerCase(Locale.ROOT));
        return entry != null ? entry.count : 0;
    }

    synchronized int getCountByLower(String lowerWord) {
        if (lowerWord == null || lowerWord.isEmpty()) {
            return 0;
        }
        MutableEntry entry = entriesByLower.get(lowerWord);
        return entry != null ? entry.count : 0;
    }

    public synchronized String getDisplayWord(String rawWord) {
        if (rawWord == null || rawWord.isEmpty()) {
            return null;
        }
        MutableEntry entry = entriesByLower.get(rawWord.toLowerCase(Locale.ROOT));
        return entry != null ? entry.displayWord : null;
    }

    public synchronized boolean isEligibleForSuggestion(String rawWord) {
        return getCount(rawWord) >= MIN_USES_FOR_SUGGESTION;
    }

    /**
     * Devuelve todas las palabras aprendidas elegibles ({@code count >= 2})
     * cuyo texto normalizado empieza por {@code cleanPrefix}.
     */
    public synchronized List<Entry> findEligibleByPrefix(String cleanPrefix) {
        if (cleanPrefix == null || cleanPrefix.isEmpty() || entriesByLower.isEmpty()) {
            return Collections.emptyList();
        }
        ensureIndexLocked();
        if (eligibleByNormalized.length == 0) {
            return Collections.emptyList();
        }
        int start = lowerBound(eligibleByNormalized, cleanPrefix);
        if (start >= eligibleByNormalized.length
                || !eligibleByNormalized[start].normalized.startsWith(cleanPrefix)) {
            return Collections.emptyList();
        }
        int end = upperBoundPrefix(eligibleByNormalized, start, cleanPrefix);
        List<Entry> matches = new ArrayList<>(end - start);
        for (int i = start; i < end; i++) {
            matches.add(eligibleByNormalized[i]);
        }
        return matches;
    }

    /**
     * Devuelve una copia inmutable de las entradas ordenadas por conteo descendente.
     */
    public synchronized List<Entry> snapshotEntries() {
        if (entriesByLower.isEmpty()) {
            return Collections.emptyList();
        }
        List<Entry> list = new ArrayList<>(entriesByLower.size());
        for (MutableEntry entry : entriesByLower.values()) {
            list.add(new Entry(entry.displayWord, entry.normalized, entry.count));
        }
        Collections.sort(list, (a, b) -> {
            int countCmp = Integer.compare(b.count, a.count);
            if (countCmp != 0) {
                return countCmp;
            }
            return a.word.compareTo(b.word);
        });
        return Collections.unmodifiableList(list);
    }

    /**
     * Guarda el diccionario en formato {@code palabra<TAB>conteo} (UTF-8),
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
            writer.write(entry.word);
            writer.write('\t');
            writer.write(Integer.toString(entry.count));
            writer.write('\n');
        }
        writer.flush();
    }

    public static UserWordDictionary load(InputStream inputStream) throws IOException {
        return load(inputStream, DEFAULT_MAX_WORDS);
    }

    /**
     * Carga un diccionario personal en formato {@code palabra<TAB>conteo} (UTF-8).
     * Ignora líneas vacías, inválidas o palabras que no pasen la política de aprendizaje.
     */
    public static UserWordDictionary load(InputStream inputStream, int maxWords) throws IOException {
        if (inputStream == null) {
            throw new IllegalArgumentException("inputStream must not be null");
        }
        UserWordDictionary dictionary = new UserWordDictionary(maxWords);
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
            int tabIndex = line.indexOf('\t');
            if (tabIndex <= 0) {
                continue;
            }
            String word = line.substring(0, tabIndex).trim();
            if (!UserWordLearningPolicy.isLearnableWord(word)) {
                continue;
            }
            int count = parsePositiveInt(line.substring(tabIndex + 1).trim());
            if (count <= 0) {
                continue;
            }
            String lowerKey = word.toLowerCase(Locale.ROOT);
            String normalized = WordPrefixPredictor.normalize(word);
            if (normalized.isEmpty()) {
                continue;
            }
            MutableEntry existing = dictionary.entriesByLower.get(lowerKey);
            if (existing != null) {
                existing.count = Math.max(existing.count, count);
                existing.displayWord = resolvePreferredCasing(existing.displayWord, word, lowerKey);
            } else {
                dictionary.entriesByLower.put(
                        lowerKey,
                        new MutableEntry(lowerKey, word, normalized, count, ++dictionary.sequence)
                );
            }
        }
        dictionary.trimToMaxWordsLocked();
        dictionary.indexDirty = true;
        return dictionary;
    }

    /**
     * Calcula el puntaje efectivo de una palabra nueva (no presente en el diccionario base)
     * relativo a la escala {@code [baseMinFreq, baseMaxFreq]} del diccionario base.
     * Con 2 usos queda muy por debajo de las palabras comunes; al usarse muchas veces sube.
     */
    public static int computeScoreForNewWord(int count, int baseMinFreq, int baseMaxFreq) {
        if (count < MIN_USES_FOR_SUGGESTION) {
            return 0;
        }
        int safeMin = baseMinFreq > 0 ? baseMinFreq : 50;
        int safeMax = baseMaxFreq > safeMin ? baseMaxFreq : safeMin + 150;
        int span = safeMax - safeMin;
        double ratio = Math.min(1.2, (Math.log(count) / LOG_SCALE_BASE) * 0.85);
        return safeMin + (int) Math.round(span * ratio);
    }

    /**
     * Calcula el bono de frecuencia para una palabra que ya existe en el diccionario base.
     * Con 1 uso el bono es moderado para no pasar por encima de palabras mucho más comunes;
     * con muchos usos permite que suba de puesto.
     */
    public static int computeBoostForExistingWord(int count, int baseMinFreq, int baseMaxFreq) {
        if (count <= 0) {
            return 0;
        }
        int safeMin = baseMinFreq > 0 ? baseMinFreq : 50;
        int safeMax = baseMaxFreq > safeMin ? baseMaxFreq : safeMin + 150;
        int span = safeMax - safeMin;
        double ratio = Math.min(0.85, (Math.log(1.0 + count) / LOG_SCALE_BASE) * 0.45);
        return Math.max(1, (int) Math.round(span * ratio));
    }

    private void ensureIndexLocked() {
        if (!indexDirty) {
            return;
        }
        List<Entry> eligible = new ArrayList<>(entriesByLower.size());
        for (MutableEntry entry : entriesByLower.values()) {
            if (entry.count >= MIN_USES_FOR_SUGGESTION) {
                eligible.add(new Entry(entry.displayWord, entry.normalized, entry.count));
            }
        }
        Entry[] array = eligible.toArray(new Entry[0]);
        Arrays.sort(array, (a, b) -> {
            int normCmp = a.normalized.compareTo(b.normalized);
            if (normCmp != 0) {
                return normCmp;
            }
            int countCmp = Integer.compare(b.count, a.count);
            if (countCmp != 0) {
                return countCmp;
            }
            return a.word.compareTo(b.word);
        });
        eligibleByNormalized = array;
        indexDirty = false;
    }

    private void evictLeastUsedLocked(String protectedLowerKey) {
        MutableEntry victim = null;
        for (MutableEntry candidate : entriesByLower.values()) {
            if (candidate.lowerKey.equals(protectedLowerKey)) {
                continue;
            }
            if (victim == null || isLessUsed(candidate, victim)) {
                victim = candidate;
            }
        }
        if (victim != null) {
            entriesByLower.remove(victim.lowerKey);
        }
    }

    private void trimToMaxWordsLocked() {
        if (entriesByLower.size() <= maxWords) {
            return;
        }
        List<MutableEntry> all = new ArrayList<>(entriesByLower.values());
        Collections.sort(all, (a, b) -> {
            int countCmp = Integer.compare(a.count, b.count);
            if (countCmp != 0) {
                return countCmp;
            }
            int seqCmp = Long.compare(a.lastSeq, b.lastSeq);
            if (seqCmp != 0) {
                return seqCmp;
            }
            return a.lowerKey.compareTo(b.lowerKey);
        });
        int toRemove = all.size() - maxWords;
        for (int i = 0; i < toRemove; i++) {
            entriesByLower.remove(all.get(i).lowerKey);
        }
    }

    private static boolean isLessUsed(MutableEntry a, MutableEntry b) {
        if (a.count != b.count) {
            return a.count < b.count;
        }
        if (a.lastSeq != b.lastSeq) {
            return a.lastSeq < b.lastSeq;
        }
        return a.lowerKey.compareTo(b.lowerKey) < 0;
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

    private static int lowerBound(Entry[] array, String cleanPrefix) {
        int low = 0;
        int high = array.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (array[mid].normalized.compareTo(cleanPrefix) < 0) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }

    private static int upperBoundPrefix(Entry[] array, int start, String cleanPrefix) {
        int low = start;
        int high = array.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (array[mid].normalized.startsWith(cleanPrefix)) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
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
