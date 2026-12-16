package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Decodificador de escritura por trazo (glide typing) para SugarType (SUG-90).
 *
 * <p>Dado el recorrido de botones por los que paso el dedo y las letras que contiene
 * cada boton en la capa activa, devuelve las palabras del diccionario que encajan
 * con ese recorrido ordenadas de mayor a menor frecuencia de uso.
 *
 * <p>Logica pura en Java sin dependencia de Android para poder probarla con JUnit.
 */
public final class GlideWordDecoder {

    public static final int DEFAULT_LIMIT = 5;

    // 26 letras ASCII (a-z) + ñ = 27 letras; caben en una mascara de bits de 32 bits.
    private static final int ALPHABET_SIZE = 27;
    private static final int ENYE_INDEX = 26;

    private static final Comparator<IndexedWord> RANK_ORDER = (a, b) -> {
        int freqCmp = Integer.compare(b.frequency, a.frequency);
        if (freqCmp != 0) {
            return freqCmp;
        }
        return a.word.compareTo(b.word);
    };

    private static final Comparator<ScoredCandidate> SCORED_ORDER = (a, b) -> {
        int covCmp = Integer.compare(b.coveredButtons, a.coveredButtons);
        if (covCmp != 0) {
            return covCmp;
        }
        return RANK_ORDER.compare(a.entry, b.entry);
    };

    private static final class ScoredCandidate {
        final IndexedWord entry;
        final int coveredButtons;

        ScoredCandidate(IndexedWord entry, int coveredButtons) {
            this.entry = entry;
            this.coveredButtons = coveredButtons;
        }
    }

    private static final class IndexedWord {
        final String word;
        final int frequency;
        final int[] letterBits;
        final int requiredMask;

        IndexedWord(String word, int frequency, int[] letterBits, int requiredMask) {
            this.word = word;
            this.frequency = frequency;
            this.letterBits = letterBits;
            this.requiredMask = requiredMask;
        }
    }

    private final IndexedWord[][] singleLetterBuckets;
    private final IndexedWord[][] multiLetterBuckets;
    private final int indexedCount;

    public GlideWordDecoder(WordDictionary dictionary) {
        this.singleLetterBuckets = new IndexedWord[ALPHABET_SIZE][];
        this.multiLetterBuckets = new IndexedWord[ALPHABET_SIZE * ALPHABET_SIZE][];

        if (dictionary == null || dictionary.isEmpty()) {
            this.indexedCount = 0;
            return;
        }

        List<List<IndexedWord>> singleLists = new ArrayList<>(ALPHABET_SIZE);
        for (int i = 0; i < ALPHABET_SIZE; i++) {
            singleLists.add(null);
        }

        List<List<IndexedWord>> multiLists = new ArrayList<>(ALPHABET_SIZE * ALPHABET_SIZE);
        for (int i = 0; i < ALPHABET_SIZE * ALPHABET_SIZE; i++) {
            multiLists.add(null);
        }

        int count = 0;
        for (WordDictionary.Entry entry : dictionary.getEntries()) {
            IndexedWord indexed = indexEntry(entry);
            if (indexed == null) {
                continue;
            }
            count++;
            int len = indexed.letterBits.length;
            if (len == 1) {
                int firstIdx = Integer.numberOfTrailingZeros(indexed.letterBits[0]);
                List<IndexedWord> bucket = singleLists.get(firstIdx);
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    singleLists.set(firstIdx, bucket);
                }
                bucket.add(indexed);
            } else {
                int firstIdx = Integer.numberOfTrailingZeros(indexed.letterBits[0]);
                int lastIdx = Integer.numberOfTrailingZeros(indexed.letterBits[len - 1]);
                int key = firstIdx * ALPHABET_SIZE + lastIdx;
                List<IndexedWord> bucket = multiLists.get(key);
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    multiLists.set(key, bucket);
                }
                bucket.add(indexed);
            }
        }

        for (int i = 0; i < ALPHABET_SIZE; i++) {
            List<IndexedWord> bucket = singleLists.get(i);
            if (bucket != null) {
                Collections.sort(bucket, RANK_ORDER);
                singleLetterBuckets[i] = bucket.toArray(new IndexedWord[0]);
            }
        }

        for (int i = 0; i < multiLists.size(); i++) {
            List<IndexedWord> bucket = multiLists.get(i);
            if (bucket != null) {
                Collections.sort(bucket, RANK_ORDER);
                multiLetterBuckets[i] = bucket.toArray(new IndexedWord[0]);
            }
        }

        this.indexedCount = count;
    }

    public int size() {
        return indexedCount;
    }

    public boolean isEmpty() {
        return indexedCount == 0;
    }

    /**
     * Extrae de una capa activa el conjunto de letras normalizadas asignadas a cada boton
     * (toque principal y todas las direcciones con acciones de tipo TEXT de una sola letra).
     */
    public static Map<String, Set<Character>> extractLettersByButton(LayerConfig layer) {
        if (layer == null) {
            return Collections.emptyMap();
        }
        Map<String, Map<GestureType, KeyAction>> actionsByButton = layer.getButtonActions();
        if (actionsByButton.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<String, Set<Character>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Map<GestureType, KeyAction>> buttonEntry : actionsByButton.entrySet()) {
            String buttonId = buttonEntry.getKey();
            Map<GestureType, KeyAction> gestures = buttonEntry.getValue();
            if (buttonId == null || gestures == null || gestures.isEmpty()) {
                continue;
            }
            Set<Character> letters = new LinkedHashSet<>();
            for (KeyAction action : gestures.values()) {
                if (action == null || action.getType() != ActionType.TEXT) {
                    continue;
                }
                String value = action.getValue();
                if (value == null || value.length() != 1) {
                    continue;
                }
                char normalized = normalizeChar(value.charAt(0));
                if (letterIndex(normalized) >= 0) {
                    letters.add(normalized);
                }
            }
            if (!letters.isEmpty()) {
                result.put(buttonId, Collections.unmodifiableSet(letters));
            }
        }
        return Collections.unmodifiableMap(result);
    }

    public List<String> decode(List<String> buttonPath, LayerConfig layer) {
        return decode(buttonPath, extractLettersByButton(layer), DEFAULT_LIMIT);
    }

    public List<String> decode(List<String> buttonPath, LayerConfig layer, int limit) {
        return decode(buttonPath, extractLettersByButton(layer), limit);
    }

    public List<String> decode(
            List<String> buttonPath,
            Map<String, ? extends Collection<Character>> lettersByButton
    ) {
        return decode(buttonPath, lettersByButton, DEFAULT_LIMIT);
    }

    /**
     * Devuelve hasta {@code limit} palabras del diccionario que encajan con {@code buttonPath},
     * ordenadas de la mas comun a la menos comun.
     */
    public List<String> decode(
            List<String> buttonPath,
            Map<String, ? extends Collection<Character>> lettersByButton,
            int limit
    ) {
        if (indexedCount == 0
                || limit <= 0
                || buttonPath == null
                || buttonPath.isEmpty()
                || lettersByButton == null
                || lettersByButton.isEmpty()) {
            return Collections.emptyList();
        }

        int pathLen = buttonPath.size();
        int[] pathMasks = new int[pathLen];
        Map<String, Integer> maskCache = new HashMap<>();
        int allPathMask = 0;
        int maxPossibleCoverage = 0;

        for (int i = 0; i < pathLen; i++) {
            String buttonId = buttonPath.get(i);
            int mask = 0;
            if (buttonId != null) {
                Integer cached = maskCache.get(buttonId);
                if (cached != null) {
                    mask = cached;
                } else {
                    mask = buildButtonMask(lettersByButton.get(buttonId));
                    maskCache.put(buttonId, mask);
                }
            }
            pathMasks[i] = mask;
            if (mask != 0) {
                allPathMask |= mask;
                maxPossibleCoverage++;
            }
        }

        int firstMask = pathMasks[0];
        int lastMask = pathMasks[pathLen - 1];
        if (firstMask == 0 || lastMask == 0) {
            return Collections.emptyList();
        }

        List<ScoredCandidate> top = new ArrayList<>(Math.min(limit, 16));

        // Palabras de 1 sola letra solo encajan en recorridos de 1 solo boton.
        if (pathLen == 1) {
            int rem = firstMask;
            while (rem != 0) {
                int bit = rem & -rem;
                int letterIdx = Integer.numberOfTrailingZeros(bit);
                rem ^= bit;

                IndexedWord[] singleBucket = singleLetterBuckets[letterIdx];
                if (singleBucket != null) {
                    scanBucket(singleBucket, pathMasks, allPathMask, maxPossibleCoverage, top, limit);
                }
            }
        }

        int remFirst = firstMask;
        while (remFirst != 0) {
            int firstBit = remFirst & -remFirst;
            int firstIdx = Integer.numberOfTrailingZeros(firstBit);
            remFirst ^= firstBit;

            int baseOffset = firstIdx * ALPHABET_SIZE;
            int remLast = lastMask;
            while (remLast != 0) {
                int lastBit = remLast & -remLast;
                int lastIdx = Integer.numberOfTrailingZeros(lastBit);
                remLast ^= lastBit;

                IndexedWord[] bucket = multiLetterBuckets[baseOffset + lastIdx];
                if (bucket != null) {
                    scanBucket(bucket, pathMasks, allPathMask, maxPossibleCoverage, top, limit);
                }
            }
        }

        if (top.isEmpty()) {
            return Collections.emptyList();
        }

        List<String> words = new ArrayList<>(top.size());
        for (ScoredCandidate scored : top) {
            words.add(scored.entry.word);
        }
        return words;
    }

    private static void scanBucket(
            IndexedWord[] bucket,
            int[] pathMasks,
            int allPathMask,
            int maxPossibleCoverage,
            List<ScoredCandidate> top,
            int limit
    ) {
        for (int i = 0; i < bucket.length; i++) {
            IndexedWord candidate = bucket[i];
            if (top.size() == limit) {
                ScoredCandidate worst = top.get(limit - 1);
                if (worst.coveredButtons >= maxPossibleCoverage
                        && RANK_ORDER.compare(candidate, worst.entry) >= 0) {
                    // El top ya esta lleno con cobertura maxima y el cajon esta ordenado por rango.
                    break;
                }
            }
            if ((candidate.requiredMask & allPathMask) != candidate.requiredMask) {
                continue;
            }
            int coveredButtons = countCoveredButtons(candidate.letterBits, pathMasks);
            if (coveredButtons > 0) {
                insertCandidate(top, candidate, coveredButtons, limit);
            }
        }
    }

    /**
     * Comprueba si las letras intermedias de la palabra aparecen en orden a lo largo del recorrido
     * y devuelve cuantos botones distintos del recorrido cubre la palabra (o -1 si no encaja).
     * La primera letra ya coincide con pathMasks[0] y la ultima con pathMasks[pathMasks.length - 1].
     * Dos letras consecutivas pueden salir del mismo boton (por ejemplo "ll", "rr" o MessagEase).
     */
    private static int countCoveredButtons(int[] letterBits, int[] pathMasks) {
        int wordLen = letterBits.length;
        int pathLen = pathMasks.length;
        if (wordLen == 1) {
            return 1;
        }
        int covered = 1; // primera letra en pathMasks[0]
        int lastCoveredPos = 0;
        int pathPos = 0;
        for (int i = 1; i < wordLen - 1; i++) {
            int neededBit = letterBits[i];
            while (pathPos < pathLen && (pathMasks[pathPos] & neededBit) == 0) {
                pathPos++;
            }
            if (pathPos >= pathLen) {
                return -1;
            }
            if (pathPos > lastCoveredPos) {
                covered++;
                lastCoveredPos = pathPos;
            }
        }
        int lastIndex = pathLen - 1;
        if (lastIndex > lastCoveredPos) {
            covered++;
        }
        return covered;
    }

    private static void insertCandidate(
            List<ScoredCandidate> top,
            IndexedWord candidate,
            int coveredButtons,
            int limit
    ) {
        ScoredCandidate scored = new ScoredCandidate(candidate, coveredButtons);
        int pos = top.size();
        while (pos > 0 && SCORED_ORDER.compare(scored, top.get(pos - 1)) < 0) {
            pos--;
        }
        if (pos >= limit) {
            return;
        }
        top.add(pos, scored);
        if (top.size() > limit) {
            top.remove(top.size() - 1);
        }
    }

    private static int buildButtonMask(Collection<Character> letters) {
        if (letters == null || letters.isEmpty()) {
            return 0;
        }
        int mask = 0;
        for (Character ch : letters) {
            if (ch == null) {
                continue;
            }
            int idx = letterIndex(normalizeChar(ch));
            if (idx >= 0) {
                mask |= (1 << idx);
            }
        }
        return mask;
    }

    private static IndexedWord indexEntry(WordDictionary.Entry entry) {
        String word = entry.getWord();
        if (word == null || word.isEmpty()) {
            return null;
        }
        String lower = word.toLowerCase(Locale.ROOT);
        int len = lower.length();
        int[] bits = new int[len];
        int requiredMask = 0;
        for (int i = 0; i < len; i++) {
            int idx = letterIndex(normalizeChar(lower.charAt(i)));
            if (idx < 0) {
                return null;
            }
            int bit = 1 << idx;
            bits[i] = bit;
            requiredMask |= bit;
        }
        return new IndexedWord(word, entry.getFrequency(), bits, requiredMask);
    }

    static char normalizeChar(char c) {
        char lower = Character.toLowerCase(c);
        switch (lower) {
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
                return lower;
        }
    }

    private static int letterIndex(char normalized) {
        if (normalized >= 'a' && normalized <= 'z') {
            return normalized - 'a';
        }
        if (normalized == 'ñ') {
            return ENYE_INDEX;
        }
        return -1;
    }
}
