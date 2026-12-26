package com.example.customkeyboardsystemlevel;

import android.text.InputType;

import com.example.customkeyboardsystemlevel.config.ModifierKey;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SwipeWordCommitFormatterTest {

    @Test
    public void emptyOrNullBeforeCursorDoesNotPrependSpace() {
        assertEquals("hola ", SwipeWordCommitFormatter.format(
                "hola",
                "",
                ModifierStateManager.ModifierState.OFF
        ));
        assertEquals("hola ", SwipeWordCommitFormatter.format(
                "hola",
                null,
                ModifierStateManager.ModifierState.OFF
        ));
        assertFalse(SwipeWordCommitFormatter.needsLeadingSpace(""));
        assertFalse(SwipeWordCommitFormatter.needsLeadingSpace(null));
    }

    @Test
    public void trailingSpaceOrNewlineDoesNotPrependSpace() {
        assertEquals("casa ", SwipeWordCommitFormatter.format(
                "casa",
                "hola ",
                ModifierStateManager.ModifierState.OFF
        ));
        assertEquals("casa ", SwipeWordCommitFormatter.format(
                "casa",
                " ",
                ModifierStateManager.ModifierState.OFF
        ));
        assertEquals("casa ", SwipeWordCommitFormatter.format(
                "casa",
                "\n",
                ModifierStateManager.ModifierState.OFF
        ));
        assertFalse(SwipeWordCommitFormatter.needsLeadingSpace("hola "));
    }

    @Test
    public void twoConsecutiveSwipeWordsProduceHolaCasaWithTrailingSpace() {
        StringBuilder field = new StringBuilder();
        field.append(SwipeWordCommitFormatter.format(
                "hola",
                field.toString(),
                ModifierStateManager.ModifierState.OFF
        ));
        field.append(SwipeWordCommitFormatter.format(
                "casa",
                field.toString(),
                ModifierStateManager.ModifierState.OFF
        ));
        assertEquals("hola casa ", field.toString());
    }

    @Test
    public void trailingLetterPrependsLeadingSpace() {
        assertTrue(SwipeWordCommitFormatter.needsLeadingSpace("a"));
        assertTrue(SwipeWordCommitFormatter.needsLeadingSpace("hola"));
        assertTrue(SwipeWordCommitFormatter.needsLeadingSpace("niñ"));
        assertTrue(SwipeWordCommitFormatter.needsLeadingSpace("café"));

        assertEquals(" casa ", SwipeWordCommitFormatter.format(
                "casa",
                "hola",
                ModifierStateManager.ModifierState.OFF
        ));
    }

    @Test
    public void shiftOneShotCapitalizesInitialLetterIncludingAccentsAndEnye() {
        assertEquals("Hola ", SwipeWordCommitFormatter.format(
                "hola",
                "",
                ModifierStateManager.ModifierState.ACTIVE
        ));
        assertEquals("Árbol ", SwipeWordCommitFormatter.format(
                "árbol",
                " ",
                ModifierStateManager.ModifierState.ACTIVE
        ));
        assertEquals(" Ñandú ", SwipeWordCommitFormatter.format(
                "ñandú",
                "el",
                ModifierStateManager.ModifierState.ACTIVE
        ));
    }

    @Test
    public void shiftLockedUppercasesWholeWordIncludingAccentsAndEnye() {
        assertEquals("HOLA ", SwipeWordCommitFormatter.format(
                "hola",
                "",
                ModifierStateManager.ModifierState.LOCKED
        ));
        assertEquals("CANCIÓN ", SwipeWordCommitFormatter.format(
                "canción",
                "la ",
                ModifierStateManager.ModifierState.LOCKED
        ));
        assertEquals(" NIÑO ", SwipeWordCommitFormatter.format(
                "niño",
                "el",
                ModifierStateManager.ModifierState.LOCKED
        ));
    }

    @Test
    public void shiftOneShotIsConsumedWhileLockedRemainsAfterCommit() {
        ModifierStateManager manager = new ModifierStateManager();
        manager.toggle(ModifierKey.SHIFT);
        assertEquals(ModifierStateManager.ModifierState.ACTIVE, manager.getState(ModifierKey.SHIFT));
        String formatted = SwipeWordCommitFormatter.format(
                "hola",
                "",
                manager.getState(ModifierKey.SHIFT)
        );
        assertEquals("Hola ", formatted);
        assertTrue(manager.consumeOneShot());
        assertEquals(ModifierStateManager.ModifierState.OFF, manager.getState(ModifierKey.SHIFT));

        manager.lock(ModifierKey.SHIFT);
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.getState(ModifierKey.SHIFT));
        String lockedFormatted = SwipeWordCommitFormatter.format(
                "casa",
                "Hola ",
                manager.getState(ModifierKey.SHIFT)
        );
        assertEquals("CASA ", lockedFormatted);
        assertFalse(manager.consumeOneShot());
        assertEquals(ModifierStateManager.ModifierState.LOCKED, manager.getState(ModifierKey.SHIFT));
    }

    @Test
    public void nullOrBlankWordReturnsEmptyString() {
        assertEquals("", SwipeWordCommitFormatter.format(
                null,
                "hola",
                ModifierStateManager.ModifierState.ACTIVE
        ));
        assertEquals("", SwipeWordCommitFormatter.format(
                "",
                "hola",
                ModifierStateManager.ModifierState.LOCKED
        ));
        assertEquals("", SwipeWordCommitFormatter.format(
                "   ",
                "",
                ModifierStateManager.ModifierState.OFF
        ));
    }

    @Test
    public void passwordAndNoSuggestionsFieldsBlockSwipeCommitViaSuggestionPolicy() {
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD
        ));
        assertFalse(SuggestionPolicy.shouldSuggest(
                true,
                true,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        ));
        assertTrue(SuggestionPolicy.shouldSuggest(
                true,
                true,
                InputType.TYPE_CLASS_TEXT
        ));
    }
}
