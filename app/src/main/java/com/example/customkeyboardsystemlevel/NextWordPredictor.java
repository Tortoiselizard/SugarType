package com.example.customkeyboardsystemlevel;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Predictor puro de Java que combina la sugerencia por prefijo ({@link WordPrefixPredictor})
 * con los pares de palabras consecutivas aprendidos localmente ({@link UserBigramDictionary})
 * para predecir la siguiente palabra después de un espacio y priorizar continuaciones
 * probables al empezar a escribir letras (SUG-86).
 *
 * Sin dependencias de Android y sin registrar nunca texto tecleado ni sugerido.
 */
public final class NextWordPredictor {

    private static final int PREFIX_CANDIDATE_POOL = 12;
    private static final int RANK_STEP_SCORE = 10;
    private static final int BIGRAM_BASE_BONUS = 35;
    private static final int BIGRAM_LOG_WEIGHT = 25;
    private static final int MAX_BIGRAM_BONUS = 125;

    private enum CaseStyle {
        ORIGINAL,
        CAPITALIZED,
        ALL_UPPER
    }

    private NextWordPredictor() {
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
        if (!suggestionsAllowed || hasSelection || context == null) {
            return "";
        }
        String currentWord = context.getCurrentWord();
        String previousWord = context.getPreviousWord();

        if (currentWord.isEmpty()) {
            if (!context.endsWithSpace() || previousWord.isEmpty() || userBigramDictionary == null) {
                return "";
            }
            return userBigramDictionary.suggestBestNextWord(previousWord);
        }

        if (userBigramDictionary == null || previousWord.isEmpty()) {
            return SuggestionDisplayPolicy.resolveBestSuggestion(
                    prefixPredictor,
                    userWordDictionary,
                    true,
                    false,
                    currentWord
            );
        }

        return resolvePrefixWithBigramBoost(
                prefixPredictor,
                userWordDictionary,
                userBigramDictionary,
                previousWord,
                currentWord
        );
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

    private static String resolvePrefixWithBigramBoost(
            WordPrefixPredictor prefixPredictor,
            UserWordDictionary userWordDictionary,
            UserBigramDictionary userBigramDictionary,
            String previousWord,
            String currentWord
    ) {
        String cleanPrefix = WordPrefixPredictor.normalize(currentWord);
        if (cleanPrefix.isEmpty()) {
            return "";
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
            return SuggestionDisplayPolicy.resolveBestSuggestion(
                    prefixPredictor,
                    userWordDictionary,
                    true,
                    false,
                    currentWord
            );
        }

        CaseStyle caseStyle = detectCaseStyle(currentWord);
        List<String> prefixCandidates = prefixPredictor != null
                ? prefixPredictor.suggest(currentWord, PREFIX_CANDIDATE_POOL, userWordDictionary)
                : null;

        String bestWord = "";
        int bestScore = Integer.MIN_VALUE;
        int bestRank = Integer.MAX_VALUE;
        Map<String, Boolean> evaluatedLower = new HashMap<>();

        if (prefixCandidates != null) {
            for (int rank = 0; rank < prefixCandidates.size(); rank++) {
                String candidate = prefixCandidates.get(rank);
                if (candidate == null || candidate.isEmpty()) {
                    continue;
                }
                String lower = candidate.toLowerCase(Locale.ROOT);
                evaluatedLower.put(lower, Boolean.TRUE);
                int score = (PREFIX_CANDIDATE_POOL - rank) * RANK_STEP_SCORE;
                UserBigramDictionary.Entry bigramMatch = matchingBigramsByLower.get(lower);
                if (bigramMatch != null) {
                    score += computeBigramBonus(bigramMatch.getCount());
                }
                if (score > bestScore || (score == bestScore && rank < bestRank)) {
                    bestScore = score;
                    bestRank = rank;
                    bestWord = candidate;
                }
            }
        }

        for (Map.Entry<String, UserBigramDictionary.Entry> mapEntry : matchingBigramsByLower.entrySet()) {
            if (evaluatedLower.containsKey(mapEntry.getKey())) {
                continue;
            }
            UserBigramDictionary.Entry bigramEntry = mapEntry.getValue();
            int score = computeBigramBonus(bigramEntry.getCount());
            String cased = applyCaseStyle(bigramEntry.getSecondWord(), caseStyle);
            if (score > bestScore
                    || (score == bestScore && bestWord.isEmpty())
                    || (score == bestScore && bestRank == Integer.MAX_VALUE && cased.compareTo(bestWord) < 0)) {
                bestScore = score;
                bestRank = Integer.MAX_VALUE;
                bestWord = cased;
            }
        }

        return bestWord;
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
