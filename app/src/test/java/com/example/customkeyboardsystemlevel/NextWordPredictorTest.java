package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class NextWordPredictorTest {

    private static WordPrefixPredictor buildSamplePrefixPredictor() throws Exception {
        String sampleTsv = ""
                + "de\t200\n"
                + "del\t190\n"
                + "donde\t175\n"
                + "días\t160\n"
                + "dinero\t150\n"
                + "casa\t180\n"
                + "como\t170\n"
                + "cuando\t165\n"
                + "cerca\t140\n"
                + "camino\t130\n"
                + "cielo\t120\n"
                + "campo\t110\n"
                + "carta\t100\n"
                + "cuerpo\t95\n"
                + "cuenta\t90\n"
                + "clase\t85\n"
                + "color\t80\n"
                + "ciudad\t75\n"
                + "cráter\t20\n";
        WordDictionary dict = WordDictionary.load(
                new ByteArrayInputStream(sampleTsv.getBytes(StandardCharsets.UTF_8))
        );
        return new WordPrefixPredictor(dict);
    }

    @Test
    public void suggestsLearnedNextWordAfterSpace() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        UserBigramDictionary bigrams = new UserBigramDictionary();
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "días");

        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("buenos ");
        String suggestion = NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, false, ctx
        );

        assertEquals("días", suggestion);
    }

    @Test
    public void returnsEmptyAfterSpaceWhenPreviousWordHasNoKnownPairs() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        UserBigramDictionary bigrams = new UserBigramDictionary();
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "días");

        CurrentWordExtractor.WordContext unknown = CurrentWordExtractor.extractWordContext("hola ");
        assertEquals("", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, false, unknown
        ));

        CurrentWordExtractor.WordContext afterPeriod = CurrentWordExtractor.extractWordContext("buenos. ");
        assertEquals("", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, false, afterPeriod
        ));
    }

    @Test
    public void prioritizesBigramContinuationWhenTypingPrefix() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        UserBigramDictionary bigrams = new UserBigramDictionary();
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "días");

        // Sin contexto previo, "d" sugiere "de" (la más frecuente del diccionario base)
        CurrentWordExtractor.WordContext noPrev = CurrentWordExtractor.extractWordContext("d");
        assertEquals("de", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, false, noPrev
        ));

        // Después de "buenos ", escribir "d" prioriza "días" gracias al bono de bigrama
        CurrentWordExtractor.WordContext withPrev = CurrentWordExtractor.extractWordContext("buenos d");
        assertEquals("días", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, false, withPrev
        ));

        // Respeta mayúsculas del prefijo
        CurrentWordExtractor.WordContext capitalized = CurrentWordExtractor.extractWordContext("buenos D");
        assertEquals("Días", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, false, capitalized
        ));
    }

    @Test
    public void keepsBigramBonusBoundedSoRarePairDoesNotOverrideVeryCommonWord() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        UserBigramDictionary bigrams = new UserBigramDictionary();
        // "cráter" está fuera del top 12 de palabras que empiezan por "c" y solo tiene 2 usos
        bigrams.recordBigram("buenos", "cráter");
        bigrams.recordBigram("buenos", "cráter");

        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("buenos c");
        assertEquals("casa", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, false, ctx
        ));
    }

    @Test
    public void returnsEmptyInBlockedFieldsSelectionOrLearningDisabled() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        UserBigramDictionary bigrams = new UserBigramDictionary();
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "días");

        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("buenos ");

        // Contraseña o «sin sugerencias» -> suggestionsAllowed = false
        assertEquals("", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, false, false, ctx
        ));
        // Con selección activa -> vacío
        assertEquals("", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, bigrams, true, true, ctx
        ));
        // Con interruptor de aprendizaje apagado (bigrams == null) -> vacío tras espacio
        assertEquals("", NextWordPredictor.resolveBestSuggestion(
                prefixPredictor, null, null, true, false, ctx
        ));
    }

    @Test
    public void learningPolicyBlocksPasswordsNoSuggestionsIncognitoAndDisabledToggle() {
        int normalText = SuggestionPolicy.INPUT_TYPE_CLASS_TEXT;
        int password = SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_PASSWORD;
        int noSuggestions = SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_FLAG_NO_SUGGESTIONS;

        assertTrue(UserWordLearningPolicy.canLearn(true, true, normalText, 0, true));
        assertFalse(UserWordLearningPolicy.canLearn(true, true, password, 0, true));
        assertFalse(UserWordLearningPolicy.canLearn(true, true, noSuggestions, 0, true));
        assertFalse(UserWordLearningPolicy.canLearn(
                true, true, normalText, UserWordLearningPolicy.IME_FLAG_NO_PERSONALIZED_LEARNING, true
        ));
        assertFalse(UserWordLearningPolicy.canLearn(true, true, normalText, 0, false));
    }

    @Test
    public void resolveSuggestionsReturnsOrderedPrefixListWithoutDuplicates() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("ca");

        List<String> suggestions = NextWordPredictor.resolveSuggestions(
                prefixPredictor, null, null, true, false, ctx, 5
        );

        assertEquals(Arrays.asList("casa", "camino", "campo", "carta"), suggestions);
    }

    @Test
    public void resolveSuggestionsReturnsOrderedNextWordsAfterSpace() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        UserBigramDictionary bigrams = new UserBigramDictionary();
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "aires");
        bigrams.recordBigram("buenos", "aires");

        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("buenos ");
        List<String> suggestions = NextWordPredictor.resolveSuggestions(
                prefixPredictor, null, bigrams, true, false, ctx, 5
        );

        assertEquals(Arrays.asList("días", "aires"), suggestions);
    }

    @Test
    public void resolveSuggestionsOrdersPrefixWithBigramBoostAndRespectsLimit() throws Exception {
        WordPrefixPredictor prefixPredictor = buildSamplePrefixPredictor();
        UserBigramDictionary bigrams = new UserBigramDictionary();
        bigrams.recordBigram("buenos", "días");
        bigrams.recordBigram("buenos", "días");

        CurrentWordExtractor.WordContext ctx = CurrentWordExtractor.extractWordContext("buenos d");
        List<String> suggestions = NextWordPredictor.resolveSuggestions(
                prefixPredictor, null, bigrams, true, false, ctx, 3
        );

        assertEquals(3, suggestions.size());
        assertEquals("días", suggestions.get(0));
        assertEquals("de", suggestions.get(1));
        assertEquals("del", suggestions.get(2));
    }
}
