package com.example.customkeyboardsystemlevel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Diccionario inmutable de palabras con su frecuencia relativa de uso (SUG-78).
 * Logica pura de Java sin dependencia de Android para poder probarla directo con JUnit.
 */
public final class WordDictionary {

    public static final class Entry {
        private final String word;
        private final int frequency;

        public Entry(String word, int frequency) {
            if (word == null || word.trim().isEmpty()) {
                throw new IllegalArgumentException("word must not be blank");
            }
            if (frequency <= 0) {
                throw new IllegalArgumentException("frequency must be positive");
            }
            this.word = word;
            this.frequency = frequency;
        }

        public String getWord() {
            return word;
        }

        public int getFrequency() {
            return frequency;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof Entry)) {
                return false;
            }
            Entry that = (Entry) other;
            return frequency == that.frequency && word.equals(that.word);
        }

        @Override
        public int hashCode() {
            return Objects.hash(word, frequency);
        }

        @Override
        public String toString() {
            return word + "\t" + frequency;
        }
    }

    private static final WordDictionary EMPTY =
            new WordDictionary(Collections.emptyList(), Collections.emptyMap());

    private final List<Entry> entries;
    private final Map<String, Integer> frequenciesByWord;

    private WordDictionary(List<Entry> entries, Map<String, Integer> frequenciesByWord) {
        this.entries = entries;
        this.frequenciesByWord = frequenciesByWord;
    }

    public static WordDictionary empty() {
        return EMPTY;
    }

    /**
     * Carga un diccionario en formato {@code palabra<TAB>frecuencia} desde UTF-8.
     * Ignora lineas vacias o invalidas, deduplica por palabra en minusculas conservando
     * la mayor frecuencia y ordena de mayor a menor frecuencia.
     */
    public static WordDictionary load(InputStream inputStream) throws IOException {
        if (inputStream == null) {
            throw new IllegalArgumentException("inputStream must not be null");
        }

        Map<String, Integer> freqMap = new HashMap<>();
        BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8));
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
            String word = normalize(line.substring(0, tabIndex));
            if (word.isEmpty()) {
                continue;
            }
            int frequency = parsePositiveInt(line.substring(tabIndex + 1).trim());
            if (frequency <= 0) {
                continue;
            }
            Integer existing = freqMap.get(word);
            if (existing == null || frequency > existing) {
                freqMap.put(word, frequency);
            }
        }

        if (freqMap.isEmpty()) {
            return EMPTY;
        }

        List<Entry> sorted = new ArrayList<>(freqMap.size());
        for (Map.Entry<String, Integer> mapEntry : freqMap.entrySet()) {
            sorted.add(new Entry(mapEntry.getKey(), mapEntry.getValue()));
        }
        Collections.sort(sorted, (a, b) -> {
            int freqCmp = Integer.compare(b.frequency, a.frequency);
            return freqCmp != 0 ? freqCmp : a.word.compareTo(b.word);
        });

        return new WordDictionary(
                Collections.unmodifiableList(sorted),
                Collections.unmodifiableMap(freqMap)
        );
    }

    public List<Entry> getEntries() {
        return entries;
    }

    public List<Entry> getTopEntries(int limit) {
        if (limit <= 0 || entries.isEmpty()) {
            return Collections.emptyList();
        }
        int end = Math.min(limit, entries.size());
        return entries.subList(0, end);
    }

    public int size() {
        return entries.size();
    }

    public boolean isEmpty() {
        return entries.isEmpty();
    }

    public boolean contains(String word) {
        String normalized = normalize(word);
        return !normalized.isEmpty() && frequenciesByWord.containsKey(normalized);
    }

    public int getFrequency(String word) {
        String normalized = normalize(word);
        if (normalized.isEmpty()) {
            return 0;
        }
        Integer freq = frequenciesByWord.get(normalized);
        return freq != null ? freq : 0;
    }

    private static String normalize(String word) {
        if (word == null) {
            return "";
        }
        return word.trim().toLowerCase(Locale.ROOT);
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
