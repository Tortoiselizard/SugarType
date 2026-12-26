package com.example.customkeyboardsystemlevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Predictor puro de Java que combina la sugerencia por prefijo ({@link WordPrefixPredictor})
 * con los pares de palabras consecutivas aprendidos localmente ({@link UserBigramDictionary})
 * para predecir la siguiente palabra después de un espacio y priorizar continuaciones
 * probables al empezar a escribir letras (SUG-86).
 *
 * Sin dependencias de Android y sin registrar nunca texto tecleado ni sugerido.
 */
public final class NextWordPredictor {

    public static final int DEFAULT_SUGGESTION_LIMIT = SuggestionDisplayPolicy.DEFAULT_SUGGESTION_LIMIT;
    private static final int PREFIX_CANDIDATE_POOL = 12;
    private static final int RANK_STEP_SCORE = 10;
    private static final int BIGRAM_BASE_BONUS = 35;
    private static final int BIGRAM_LOG_WEIGHT = 25;
    private static final int MAX_BIGRAM_BONUS = 125;

    private static final class ScoredCandidate {
        final String word;
        final String lower;
        final int score;
        final int rank;

        ScoredCandidate(String word, String lower, int score, int rank) {
            this.word = word;
            this.lower = lower;
            this.score = score;
            this.rank = rank;
        }
    }

    private enum CaseStyle {
        ORIGINAL,
        CAPITALIZED,
        ALL_UPPER
    }

    private NextWordPredictor() {
    }

    /**
     * Resuelve la lista ordenada de sugerencias (hasta {@link #DEFAULT_SUGGESTION_LIMIT}, sin repetidos)
     * para el contexto actual del cursor (SUG-106).
     */
    public static List<String> resolveSuggestions(
            WordPrefixPredictor prefixPredictor,
            UserWordDictionary userWordDictionary,
            UserBigramDictionary userBigramDictionary,
            boolean suggestionsAllowed,
            boolean hasSelection,
            CurrentWordExtractor.WordContext context
    ) {
        return resolveSuggestions(
                prefixPredictor,
                userWordDictionary,
                userBigramDictionary,
                suggestionsAllowed,
                hasSelection,
                context,
                DEFAULT_SUGGESTION_LIMIT
        );
    }

    /**
     * Resuelve la lista ordenada de sugerencias (hasta {@code limit}, sin repetidos)
     * para el contexto actual del cursor:
     * - En campos bloqueados, con selección activa o sin contexto: lista vacía.
     * - Sin palabra a medias y terminando en espacio: siguientes palabras aprendidas por frecuencia.
     * - Con palabra a medias: candidatas por prefijo combinadas con bono acotado de bigramas.
     */
    public static List<String> resolveSuggestions(
            WordPrefixPredictor prefixPredictor,
            UserWordDictionary userWordDictionary,
            UserBigramDictionary userBigramDictionary,
            boolean suggestionsAllowed,
            boolean hasSelection,
            CurrentWordExtractor.WordContext context,
            int limit
    ) {
        if (!suggestionsAllowed || hasSelection || context == null || limit <= 0) {
            return Collections.emptyList();
        }
        String currentWord = context.getCurrentWord();
        String previousWord = context.getPreviousWord();

        if (currentWord.isEmpty()) {
            if (!context.endsWithSpace() || previousWord.isEmpty() || userBigramDictionary == null) {
                return Collections.emptyList();
            }
            return resolveNextWordSuggestions(userBigramDictionary, previousWord, limit);
        }

        if (userBigramDictionary == null || previousWord.isEmpty()) {
            return SuggestionDisplayPolicy.resolveSuggestions(
                    prefixPredictor,
                    userWordDictionary,
                    true,
                    false,
                    currentWord,
                    limit
            );
        }

        return resolvePrefixSuggestionsWithBigramBoost(
                prefixPredictor,
                userWordDictionary,
                userBigramDictionary,
                previousWord,
                currentWord,
                limit
        );
    }

    /**
     * Resuelve la mejor sugerencia para el contexto actual del cursor:
     * - En campos bloqueados o con selección activa: devuelve cadena vacía.
     * - Sin palabra a medias y terminando en espacio: devuelve la mejor siguiente palabra
     *   aprendida para la palabra anterior (o vacío si no hay pares elegibles).
     * - Con palabra a medias: busca por prefijo y aplica un bono acotado a las continuaciones
     *   aprendidas que suelen ir después de la palabra anterior.
     */
    public static String resolveBestSuggestion(
            WordPrefixPredictor prefixPredictor,
            UserWordDictionary userWordDictionary,
            UserBigramDictionary userBigramDictionary,
            boolean suggestionsAllowed,
            boolean hasSelection,
            CurrentWordExtractor.WordContext context
    ) {
        List<String> suggestions = resolveSuggestions(
                prefixPredictor,
                userWordDictionary,
                userBigramDictionary,
                suggestionsAllowed,
                hasSelection,
                context,
                1
        );
        return suggestions.isEmpty() ? "" : suggestions.get(0);
    }

    /**
     * Calcula el bono acotado de prioridad que recibe una continuación aprendida
     * según cuántas veces apareció después de la palabra anterior.
     */
    static int computeBigramBonus(int count) {
        if (count < UserBigramDictionary.MIN_USES_FOR_SUGGESTION) {
            return 0;
        }
        int raw = BIGRAM_BASE_BONUS + (int) Math.round(Math.log(count) * BIGRAM_LOG_WEIGHT);
        return Math.min(MAX_BIGRAM_BONUS, raw);
    }

    private static List<String> resolveNextWordSuggestions(
            UserBigramDictionary userBigramDictionary,
            String previousWord,
            int limit
    ) {
        List<UserBigramDictionary.Entry> entries = userBigramDictionary.findEligibleNextWords(previousWord);
        if (entries == null || entries.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> results = new ArrayList<>(Math.min(limit, entries.size()));
        Set<String> seenLower = new HashSet<>();
        for (int i = 0; i < entries.size() && results.size() < limit; i++) {
            UserBigramDictionary.Entry entry = entries.get(i);
            String word = entry != null ? entry.getSecondWord() : null;
            if (word == null || word.isEmpty()) {
                continue;
            }
            String lower = word.toLowerCase(Locale.ROOT);
            if (seenLower.add(lower)) {
                results.add(word);
            }
        }
        return results.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(results);
    }

    private static List<String> resolvePrefixSuggestionsWithBigramBoost(
            WordPrefixPredictor prefixPredictor,
            UserWordDictionary userWordDictionary,
            UserBigramDictionary userBigramDictionary,
            String previousWord,
            String currentWord,
            int limit
    ) {
        String cleanPrefix = WordPrefixPredictor.normalize(currentWord);
        if (cleanPrefix.isEmpty()) {
            return Collections.emptyList();
        }

        List<UserBigramDictionary.Entry> bigramEntries =
                userBigramDictionary.findEligibleNextWords(previousWord);

        Map<String, UserBigramDictionary.Entry> matchingBigramsByLower = null;
        for (int i = 0; i < bigramEntries.size(); i++) {
            UserBigramDictionary.Entry entry = bigramEntries.get(i);
            if (entry.getSecondNormalized().startsWith(cleanPrefix)) {
                if (matchingBigramsByLower == null) {
                    matchingBigramsByLower = new HashMap<>();
                }
                String lower = entry.getSecondWord().toLowerCase(Locale.ROOT);
                UserBigramDictionary.Entry existing = matchingBigramsByLower.get(lower);
                if (existing == null || entry.getCount() > existing.getCount()) {
                    matchingBigramsByLower.put(lower, entry);
                }
            }
        }

        if (matchingBigramsByLower == null || matchingBigramsByLower.isEmpty()) {
            return SuggestionDisplayPolicy.resolveSuggestions(
                    prefixPredictor,
                    userWordDictionary,
                    true,
                    false,
                    currentWord,
                    limit
            );
        }

        int poolSize = Math.max(PREFIX_CANDIDATE_POOL, limit);
        CaseStyle caseStyle = detectCaseStyle(currentWord);
        List<String> prefixCandidates = prefixPredictor != null
                ? prefixPredictor.suggest(currentWord, poolSize, userWordDictionary)
                : null;

        List<ScoredCandidate> scored = new ArrayList<>();
        Map<String, Boolean> evaluatedLower = new HashMap<>();

        if (prefixCandidates != null) {
            for (int rank = 0; rank < prefixCandidates.size(); rank++) {
                String candidate = prefixCandidates.get(rank);
                if (candidate == null || candidate.isEmpty()) {
                    continue;
                }
                String lower = candidate.toLowerCase(Locale.ROOT);
                if (evaluatedLower.containsKey(lower)) {
                    continue;
                }
                evaluatedLower.put(lower, Boolean.TRUE);
                int score = (poolSize - rank) * RANK_STEP_SCORE;
                UserBigramDictionary.Entry bigramMatch = matchingBigramsByLower.get(lower);
                if (bigramMatch != null) {
                    score += computeBigramBonus(bigramMatch.getCount());
                }
                scored.add(new ScoredCandidate(candidate, lower, score, rank));
            }
        }

        for (Map.Entry<String, UserBigramDictionary.Entry> mapEntry : matchingBigramsByLower.entrySet()) {
            if (evaluatedLower.containsKey(mapEntry.getKey())) {
                continue;
            }
            UserBigramDictionary.Entry bigramEntry = mapEntry.getValue();
            int score = computeBigramBonus(bigramEntry.getCount());
            String cased = applyCaseStyle(bigramEntry.getSecondWord(), caseStyle);
            if (!cased.isEmpty()) {
                scored.add(new ScoredCandidate(cased, mapEntry.getKey(), score, Integer.MAX_VALUE));
            }
        }

        if (scored.isEmpty()) {
            return Collections.emptyList();
        }

        Collections.sort(scored, (a, b) -> {
            int scoreCmp = Integer.compare(b.score, a.score);
            if (scoreCmp != 0) {
                return scoreCmp;
            }
            int rankCmp = Integer.compare(a.rank, b.rank);
            if (rankCmp != 0) {
                return rankCmp;
            }
            return a.word.compareTo(b.word);
        });

        List<String> ordered = new ArrayList<>(Math.min(limit, scored.size()));
        Set<String> seenLower = new HashSet<>();
        for (int i = 0; i < scored.size() && ordered.size() < limit; i++) {
            ScoredCandidate item = scored.get(i);
            if (seenLower.add(item.lower)) {
                ordered.add(item.word);
            }
        }
        return ordered.isEmpty()
                ? Collections.emptyList()
                : Collections.unmodifiableList(ordered);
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
