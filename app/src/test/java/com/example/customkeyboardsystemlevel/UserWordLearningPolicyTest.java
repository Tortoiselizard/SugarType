package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class UserWordLearningPolicyTest {

    @Test
    public void allowsLearningInNormalTextFieldWithoutIncognito() {
        assertTrue(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT,
                0
        ));
    }

    @Test
    public void blocksLearningInPasswordNoSuggestionsAndIncognitoFields() {
        int textPassword = SuggestionPolicy.INPUT_TYPE_CLASS_TEXT
                | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_PASSWORD;
        int visiblePassword = SuggestionPolicy.INPUT_TYPE_CLASS_TEXT
                | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
        int webPassword = SuggestionPolicy.INPUT_TYPE_CLASS_TEXT
                | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_WEB_PASSWORD;
        int numberPassword = SuggestionPolicy.INPUT_TYPE_CLASS_NUMBER
                | SuggestionPolicy.INPUT_TYPE_NUMBER_VARIATION_PASSWORD;
        int noSuggestions = SuggestionPolicy.INPUT_TYPE_CLASS_TEXT
                | SuggestionPolicy.INPUT_TYPE_TEXT_FLAG_NO_SUGGESTIONS;

        assertFalse(UserWordLearningPolicy.canLearn(true, true, textPassword, 0));
        assertFalse(UserWordLearningPolicy.canLearn(true, true, visiblePassword, 0));
        assertFalse(UserWordLearningPolicy.canLearn(true, true, webPassword, 0));
        assertFalse(UserWordLearningPolicy.canLearn(true, true, numberPassword, 0));
        assertFalse(UserWordLearningPolicy.canLearn(true, true, noSuggestions, 0));
        assertFalse(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_NULL,
                0
        ));
        assertFalse(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT,
                UserWordLearningPolicy.IME_FLAG_NO_PERSONALIZED_LEARNING
        ));
        assertFalse(UserWordLearningPolicy.canLearn(
                false,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT,
                0
        ));
        assertFalse(UserWordLearningPolicy.canLearn(
                true,
                false,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT,
                0
        ));
    }

    @Test
    public void blocksLearningAlwaysWhenUserToggleIsDisabled() {
        assertFalse(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT,
                0,
                false
        ));
        assertFalse(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | 0x00008000,
                0,
                false
        ));
        assertTrue(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT,
                0,
                true
        ));
        assertFalse(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_PASSWORD,
                0,
                true
        ));
        assertFalse(UserWordLearningPolicy.canLearn(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT,
                UserWordLearningPolicy.IME_FLAG_NO_PERSONALIZED_LEARNING,
                true
        ));
    }

    @Test
    public void acceptsRealWordsAndRejectsNumbersEmailsLinksAndSingleLetters() {
        assertTrue(UserWordLearningPolicy.isLearnableWord("Pernía"));
        assertTrue(UserWordLearningPolicy.isLearnableWord("año"));
        assertTrue(UserWordLearningPolicy.isLearnableWord("d'artagnan"));
        assertTrue(UserWordLearningPolicy.isLearnableWord("franco-venezolano"));

        assertFalse(UserWordLearningPolicy.isLearnableWord(null));
        assertFalse(UserWordLearningPolicy.isLearnableWord(""));
        assertFalse(UserWordLearningPolicy.isLearnableWord("a"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("ñ"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("12345"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("abc123"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("troy@ejemplo.com"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("https://ejemplo.com"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("www.ejemplo.com"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("ejemplo.com"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("http"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("https"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("www"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("hola mundo"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("-hola"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("hola-"));
        assertFalse(UserWordLearningPolicy.isLearnableWord("ho--la"));
        assertFalse(UserWordLearningPolicy.isLearnableWord(
                "palabramuylargaaaaaaaaaaaaaaaaaaaaaaaaaaa"
        ));
    }

    @Test
    public void extractsOnlyCompletedValidWordsBeforeTerminator() {
        assertEquals("Pernía", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("Hola Pernía"));
        assertEquals("Pernía", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("Hola (Pernía"));
        assertEquals("Pernía", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("«Pernía"));
        assertEquals("", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("Hola Pernía."));
        assertEquals("", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("Hola Pernía "));
        assertEquals("", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("correo juan@mail.com"));
        assertEquals("", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("visita https://ejemplo.com/ruta"));
        assertEquals("", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("visita www.ejemplo"));
        assertEquals("", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("numero 12345"));
        assertEquals("", UserWordLearningPolicy.extractCompletedWordBeforeTerminator("letra a"));
    }

    @Test
    public void detectsWordTerminatorsSafely() {
        assertTrue(UserWordLearningPolicy.isWordTerminatorKeyCode(UserWordLearningPolicy.KEYCODE_SPACE));
        assertTrue(UserWordLearningPolicy.isWordTerminatorKeyCode(UserWordLearningPolicy.KEYCODE_ENTER));
        assertTrue(UserWordLearningPolicy.isWordTerminatorKeyCode(UserWordLearningPolicy.KEYCODE_NUMPAD_ENTER));
        assertTrue(UserWordLearningPolicy.isWordTerminatorKeyCode(UserWordLearningPolicy.KEYCODE_TAB));
        assertFalse(UserWordLearningPolicy.isWordTerminatorKeyCode(67)); // DEL

        assertTrue(UserWordLearningPolicy.startsWithWordTerminator(" "));
        assertTrue(UserWordLearningPolicy.startsWithWordTerminator("\n"));
        assertTrue(UserWordLearningPolicy.startsWithWordTerminator("."));
        assertTrue(UserWordLearningPolicy.startsWithWordTerminator(","));
        assertTrue(UserWordLearningPolicy.startsWithWordTerminator("!"));
        assertFalse(UserWordLearningPolicy.startsWithWordTerminator("@"));
        assertFalse(UserWordLearningPolicy.startsWithWordTerminator("/"));
        assertFalse(UserWordLearningPolicy.startsWithWordTerminator(":"));
        assertFalse(UserWordLearningPolicy.startsWithWordTerminator("a"));
    }
}
