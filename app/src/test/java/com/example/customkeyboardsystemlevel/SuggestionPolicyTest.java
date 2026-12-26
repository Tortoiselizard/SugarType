package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SuggestionPolicyTest {

    private static final int TYPE_TEXT_VARIATION_EMAIL_ADDRESS = 0x00000020;
    private static final int TYPE_TEXT_FLAG_CAP_SENTENCES = 0x00004000;

    @Test
    public void allowsStandardTextFieldsWhenEditorAndConnectionPresent() {
        assertTrue(SuggestionPolicy.shouldSuggest(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT));
        assertTrue(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | TYPE_TEXT_FLAG_CAP_SENTENCES
        ));
        assertTrue(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        ));
    }

    @Test
    public void blocksAllPasswordVariations() {
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_WEB_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_NUMBER | SuggestionPolicy.INPUT_TYPE_NUMBER_VARIATION_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_NUMBER_VARIATION_PASSWORD
        ));
    }

    @Test
    public void blocksNoSuggestionsFlagAndTypeNullAndMissingInputConnection() {
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_FLAG_NO_SUGGESTIONS
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_NULL
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(false, true, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT));
        assertFalse(SuggestionPolicy.shouldSuggest(true, false, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT));
    }

    @Test
    public void blocksNonTextClasses() {
        assertFalse(SuggestionPolicy.shouldSuggest(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_NUMBER));
        assertFalse(SuggestionPolicy.shouldSuggest(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_PHONE));
        assertFalse(SuggestionPolicy.shouldSuggest(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_DATETIME));
    }
}
