package com.example.customkeyboardsystemlevel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Predictor rapido por prefijo sobre un {@link WordDictionary} (SUG-79).
 * Logica pura de Java sin dependencia de Android ni registro de texto tecleado.
 */
public final class WordPrefixPredictor {

    private static final class IndexedEntry {
        final String normalized;
        final String word;
        final int frequency;

        IndexedEntry(String normalized, String word, int frequency) {
            this.normalized = normalized;
            this.word = word;
            this.frequency = frequency;
        }
    }

    private enum CaseStyle {
        ORIGINAL,
        CAPITALIZED,
        ALL_UPPER
    }

    private final IndexedEntry[] entries;
    private final int minFrequency;
    private final int maxFrequency;

    public WordPrefixPredictor(WordDictionary dictionary) {
        if (dictionary == null) {
            throw new IllegalArgumentException("dictionary must not be null");
        }
        List<WordDictionary.Entry> source = dictionary.getEntries();
        IndexedEntry[] indexed = new IndexedEntry[source.size()];
        int minFreq = Integer.MAX_VALUE;
        int maxFreq = 0;
        for (int i = 0; i < source.size(); i++) {
            WordDictionary.Entry entry = source.get(i);
            String word = entry.getWord();
            int frequency = entry.getFrequency();
            if (frequency < minFreq) {
                minFreq = frequency;
            }
            if (frequency > maxFreq) {
                maxFreq = frequency;
            }
            indexed[i] = new IndexedEntry(normalize(word), word, frequency);
        }
        Arrays.sort(indexed, (a, b) -> {
            int normCmp = a.normalized.compareTo(b.normalized);
            if (normCmp != 0) {
                return normCmp;
            }
            return compareByRank(a, b);
        });
        this.entries = indexed;
        this.minFrequency = source.isEmpty() ? 0 : minFreq;
        this.maxFrequency = source.isEmpty() ? 0 : maxFreq;
    }

    /**
     * Devuelve hasta {@code limit} palabras que empiezan por {@code prefix},
     * ordenadas de mayor a menor frecuencia y con el estilo de mayusculas del prefijo.
     */
    public List<String> suggest(String prefix, int limit) {
        return suggest(prefix, limit, null);
    }

    /**
     * Devuelve hasta {@code limit} palabras que empiezan por {@code prefix},
     * mezclando el diccionario base con las palabras aprendidas elegibles de
     * {@code userDictionary} (si no es {@code null}).
     */
    public List<String> suggest(String prefix, int limit, UserWordDictionary userDictionary) {
        if (prefix == null || limit <= 0) {
            return Collections.emptyList();
        }
        String trimmed = prefix.trim();
        if (trimmed.isEmpty()) {
            return Collections.emptyList();
        }
        String cleanPrefix = normalize(trimmed);
        if (cleanPrefix.isEmpty()) {
            return Collections.emptyList();
        }

        if (userDictionary == null || userDictionary.isEmpty()) {
            return suggestFromBaseOnly(trimmed, cleanPrefix, limit);
        }
        return suggestWithUserDictionary(trimmed, cleanPrefix, limit, userDictionary);
    }

    private List<String> suggestFromBaseOnly(String trimmed, String cleanPrefix, int limit) {
        if (entries.length == 0) {
            return Collections.emptyList();
        }
        int start = lowerBound(cleanPrefix);
        if (start >= entries.length || !entries[start].normalized.startsWith(cleanPrefix)) {
            return Collections.emptyList();
        }
        int end = upperBoundPrefix(start, cleanPrefix);

        CaseStyle caseStyle = detectCaseStyle(trimmed);
        int matchCount = end - start;
        if (limit == 1 || matchCount == 1) {
            IndexedEntry best = entries[start];
            for (int i = start + 1; i < end; i++) {
                IndexedEntry candidate = entries[i];
                if (candidate.frequency >= best.frequency && compareByRank(candidate, best) < 0) {
                    best = candidate;
                }
            }
            return Collections.singletonList(applyCaseStyle(best.word, caseStyle));
        }

        if (limit == 2) {
            IndexedEntry first = entries[start];
            IndexedEntry second = entries[start + 1];
            if (compareByRank(second, first) < 0) {
                IndexedEntry tmp = first;
                first = second;
                second = tmp;
            }
            for (int i = start + 2; i < end; i++) {
                IndexedEntry candidate = entries[i];
                if (candidate.frequency >= second.frequency && compareByRank(candidate, second) < 0) {
                    if (compareByRank(candidate, first) < 0) {
                        second = first;
                        first = candidate;
                    } else {
                        second = candidate;
                    }
                }
            }
            return Collections.unmodifiableList(Arrays.asList(
                    applyCaseStyle(first.word, caseStyle),
                    applyCaseStyle(second.word, caseStyle)
            ));
        }

        int initialCapacity = Math.min(limit, matchCount);
        PriorityQueue<IndexedEntry> top = new PriorityQueue<>(initialCapacity, (a, b) -> compareByRank(b, a));
        for (int i = start; i < end; i++) {
            IndexedEntry candidate = entries[i];
            if (top.size() < limit) {
                top.offer(candidate);
            } else if (candidate.frequency >= top.peek().frequency
                    && compareByRank(candidate, top.peek()) < 0) {
                top.poll();
                top.offer(candidate);
            }
        }

        List<IndexedEntry> ordered = new ArrayList<>(top);
        Collections.sort(ordered, WordPrefixPredictor::compareByRank);

        List<String> result = new ArrayList<>(ordered.size());
        for (IndexedEntry entry : ordered) {
            result.add(applyCaseStyle(entry.word, caseStyle));
        }
        return Collections.unmodifiableList(result);
    }

    private List<String> suggestWithUserDictionary(
            String trimmed,
            String cleanPrefix,
            int limit,
            UserWordDictionary userDictionary
    ) {
        int start = 0;
        int end = 0;
        if (entries.length > 0) {
            int candidateStart = lowerBound(cleanPrefix);
            if (candidateStart < entries.length
                    && entries[candidateStart].normalized.startsWith(cleanPrefix)) {
                start = candidateStart;
                end = upperBoundPrefix(candidateStart, cleanPrefix);
            }
        }

        List<UserWordDictionary.Entry> userMatches = userDictionary.findEligibleByPrefix(cleanPrefix);
        int baseCount = end - start;
        if (baseCount == 0 && userMatches.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> seenBaseLower = !userMatches.isEmpty() && baseCount > 0
                ? new HashSet<>(Math.max(16, baseCount * 2))
                : null;
        CaseStyle caseStyle = detectCaseStyle(trimmed);

        if (limit == 1) {
            IndexedEntry best = null;
            for (int i = start; i < end; i++) {
                IndexedEntry baseEntry = entries[i];
                String lower = baseEntry.word.toLowerCase(Locale.ROOT);
                if (seenBaseLower != null) {
                    seenBaseLower.add(lower);
                }
                IndexedEntry scored = applyUserBoostIfPresent(baseEntry, lower, userDictionary);
                if (best == null || (scored.frequency >= best.frequency && compareByRank(scored, best) < 0)) {
                    best = scored;
                }
            }
            for (int i = 0; i < userMatches.size(); i++) {
                UserWordDictionary.Entry userEntry = userMatches.get(i);
                String lower = userEntry.getWord().toLowerCase(Locale.ROOT);
                if (seenBaseLower != null && seenBaseLower.contains(lower)) {
                    continue;
                }
                int score = UserWordDictionary.computeScoreForNewWord(
                        userEntry.getCount(), minFrequency, maxFrequency
                );
                if (score <= 0) {
                    continue;
                }
                IndexedEntry candidate = new IndexedEntry(userEntry.getNormalized(), userEntry.getWord(), score);
                if (best == null || (candidate.frequency >= best.frequency && compareByRank(candidate, best) < 0)) {
                    best = candidate;
                }
            }
            return best != null
                    ? Collections.singletonList(applyCaseStyle(best.word, caseStyle))
                    : Collections.emptyList();
        }

        int totalUpperBound = baseCount + userMatches.size();
        int initialCapacity = Math.max(1, Math.min(limit, totalUpperBound));
        PriorityQueue<IndexedEntry> top = new PriorityQueue<>(initialCapacity, (a, b) -> compareByRank(b, a));

        for (int i = start; i < end; i++) {
            IndexedEntry baseEntry = entries[i];
            String lower = baseEntry.word.toLowerCase(Locale.ROOT);
            if (seenBaseLower != null) {
                seenBaseLower.add(lower);
            }
            IndexedEntry scored = applyUserBoostIfPresent(baseEntry, lower, userDictionary);
            offerCandidate(top, scored, limit);
        }

        for (int i = 0; i < userMatches.size(); i++) {
            UserWordDictionary.Entry userEntry = userMatches.get(i);
            String lower = userEntry.getWord().toLowerCase(Locale.ROOT);
            if (seenBaseLower != null && seenBaseLower.contains(lower)) {
                continue;
            }
            int score = UserWordDictionary.computeScoreForNewWord(
                    userEntry.getCount(), minFrequency, maxFrequency
            );
            if (score <= 0) {
                continue;
            }
            IndexedEntry candidate = new IndexedEntry(userEntry.getNormalized(), userEntry.getWord(), score);
            offerCandidate(top, candidate, limit);
        }

        if (top.isEmpty()) {
            return Collections.emptyList();
        }
        List<IndexedEntry> ordered = new ArrayList<>(top);
        Collections.sort(ordered, WordPrefixPredictor::compareByRank);

        List<String> result = new ArrayList<>(ordered.size());
        for (IndexedEntry entry : ordered) {
            result.add(applyCaseStyle(entry.word, caseStyle));
        }
        return Collections.unmodifiableList(result);
    }

    private IndexedEntry applyUserBoostIfPresent(
            IndexedEntry baseEntry,
            String lowerWord,
            UserWordDictionary userDictionary
    ) {
        int userCount = userDictionary.getCountByLower(lowerWord);
        if (userCount <= 0) {
            return baseEntry;
        }
        int boost = UserWordDictionary.computeBoostForExistingWord(userCount, minFrequency, maxFrequency);
        long combined = (long) baseEntry.frequency + (long) boost;
        int safeScore = (int) Math.min(Integer.MAX_VALUE, combined);
        return new IndexedEntry(baseEntry.normalized, baseEntry.word, safeScore);
    }

    private static void offerCandidate(PriorityQueue<IndexedEntry> top, IndexedEntry candidate, int limit) {
        if (top.size() < limit) {
            top.offer(candidate);
        } else if (candidate.frequency >= top.peek().frequency
                && compareByRank(candidate, top.peek()) < 0) {
            top.poll();
            top.offer(candidate);
        }
    }

    public int size() {
        return entries.length;
    }

    public boolean isEmpty() {
        return entries.length == 0;
    }

    private int lowerBound(String cleanPrefix) {
        int low = 0;
        int high = entries.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (entries[mid].normalized.compareTo(cleanPrefix) < 0) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }

    private int upperBoundPrefix(int start, String cleanPrefix) {
        int low = start;
        int high = entries.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (entries[mid].normalized.startsWith(cleanPrefix)) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        return low;
    }

    private static int compareByRank(IndexedEntry a, IndexedEntry b) {
        int freqCmp = Integer.compare(b.frequency, a.frequency);
        if (freqCmp != 0) {
            return freqCmp;
        }
        int lenCmp = Integer.compare(a.normalized.length(), b.normalized.length());
        if (lenCmp != 0) {
            return lenCmp;
        }
        return a.word.compareTo(b.word);
    }

    static String normalize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder sb = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            sb.append(stripAccentsPreservingEnye(lower.charAt(i)));
        }
        return sb.toString();
    }

    private static char stripAccentsPreservingEnye(char c) {
        switch (c) {
            case 'á':
            case 'à':
            case 'ä':
            case 'â':
                return 'a';
            case 'é':
            case 'è':
            case 'ë':
            case 'ê':
                return 'e';
            case 'í':
            case 'ì':
            case 'ï':
            case 'î':
                return 'i';
            case 'ó':
            case 'ò':
            case 'ö':
            case 'ô':
                return 'o';
            case 'ú':
            case 'ù':
            case 'ü':
            case 'û':
                return 'u';
            default:
                return c;
        }
    }

    private static CaseStyle detectCaseStyle(String rawPrefix) {
        int letterCount = 0;
        boolean allUpper = true;
        for (int i = 0; i < rawPrefix.length(); i++) {
            char c = rawPrefix.charAt(i);
            if (Character.isLetter(c)) {
                letterCount++;
                if (!Character.isUpperCase(c)) {
                    allUpper = false;
                }
            }
        }
        if (letterCount >= 2 && allUpper) {
            return CaseStyle.ALL_UPPER;
        }
        if (Character.isUpperCase(rawPrefix.charAt(0))) {
            return CaseStyle.CAPITALIZED;
        }
        return CaseStyle.ORIGINAL;
    }

    private static String applyCaseStyle(String word, CaseStyle style) {
        if (word.isEmpty() || style == CaseStyle.ORIGINAL) {
            return word;
        }
        if (style == CaseStyle.ALL_UPPER) {
            return word.toUpperCase(Locale.ROOT);
        }
        return Character.toUpperCase(word.charAt(0)) + word.substring(1);
    }
}
