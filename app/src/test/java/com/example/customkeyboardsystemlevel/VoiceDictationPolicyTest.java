package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class VoiceDictationPolicyTest {

    private static final int TYPE_TEXT_VARIATION_EMAIL_ADDRESS = 0x00000020;
    private static final int TYPE_TEXT_FLAG_CAP_SENTENCES = 0x00004000;
    private static final int TYPE_TEXT_FLAG_MULTI_LINE = 0x00020000;

    @Test
    public void allowsStandardAndNonPasswordFieldsWhenEditorAndConnectionPresent() {
        assertEquals(
                VoiceDictationPolicy.FieldStatus.ALLOWED,
                VoiceDictationPolicy.evaluateField(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT)
        );
        assertTrue(VoiceDictationPolicy.canDictate(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | TYPE_TEXT_FLAG_CAP_SENTENCES | TYPE_TEXT_FLAG_MULTI_LINE
        ));
        assertTrue(VoiceDictationPolicy.canDictate(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        ));
        assertTrue(VoiceDictationPolicy.canDictate(
                true,
                true,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_FLAG_NO_SUGGESTIONS
        ));
        assertTrue(VoiceDictationPolicy.canDictate(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_NUMBER));
        assertTrue(VoiceDictationPolicy.canDictate(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_PHONE));
        assertTrue(VoiceDictationPolicy.canDictate(true, true, SuggestionPolicy.INPUT_TYPE_CLASS_DATETIME));
    }

    @Test
    public void blocksAllPasswordVariations() {
        int[] passwordTypes = {
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_PASSWORD,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
                SuggestionPolicy.INPUT_TYPE_CLASS_TEXT | SuggestionPolicy.INPUT_TYPE_TEXT_VARIATION_WEB_PASSWORD,
                SuggestionPolicy.INPUT_TYPE_CLASS_NUMBER | SuggestionPolicy.INPUT_TYPE_NUMBER_VARIATION_PASSWORD
        };

        for (int passwordType : passwordTypes) {
            assertTrue(VoiceDictationPolicy.isPasswordInputType(passwordType));
            assertEquals(
                    VoiceDictationPolicy.FieldStatus.PASSWORD_BLOCKED,
                    VoiceDictationPolicy.evaluateField(true, true, passwordType)
            );
            assertFalse(VoiceDictationPolicy.canDictate(true, true, passwordType));
        }
    }

    @Test
    public void blocksMissingEditorConnectionOrTypeNull() {
        assertEquals(
                VoiceDictationPolicy.FieldStatus.UNAVAILABLE,
                VoiceDictationPolicy.evaluateField(false, true, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT)
        );
        assertEquals(
                VoiceDictationPolicy.FieldStatus.UNAVAILABLE,
                VoiceDictationPolicy.evaluateField(true, false, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT)
        );
        assertEquals(
                VoiceDictationPolicy.FieldStatus.UNAVAILABLE,
                VoiceDictationPolicy.evaluateField(true, true, SuggestionPolicy.INPUT_TYPE_NULL)
        );
        assertFalse(VoiceDictationPolicy.canDictate(false, true, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT));
        assertFalse(VoiceDictationPolicy.canDictate(true, false, SuggestionPolicy.INPUT_TYPE_CLASS_TEXT));
        assertFalse(VoiceDictationPolicy.canDictate(true, true, SuggestionPolicy.INPUT_TYPE_NULL));
        assertFalse(VoiceDictationPolicy.isPasswordInputType(SuggestionPolicy.INPUT_TYPE_NULL));
    }

    @Test
    public void hasVoiceDictationActionDetectsClickHoldAndAllDirections() {
        LayerConfig layer = new LayerConfig("base", "Base");
        layer.setAction("1", GestureType.CLICK, KeyAction.text("a"));
        layer.setAction("2", GestureType.CLICK, KeyAction.voiceDictation());
        layer.setAction("3", GestureType.HOLD, KeyAction.voiceDictation());

        assertFalse(VoiceDictationPolicy.hasVoiceDictationAction(null, "2"));
        assertFalse(VoiceDictationPolicy.hasVoiceDictationAction(layer, null));
        assertFalse(VoiceDictationPolicy.hasVoiceDictationAction(layer, "  "));
        assertFalse(VoiceDictationPolicy.hasVoiceDictationAction(layer, "1"));
        assertTrue(VoiceDictationPolicy.hasVoiceDictationAction(layer, "2"));
        assertTrue(VoiceDictationPolicy.hasVoiceDictationAction(layer, "3"));

        int buttonNum = 4;
        for (GestureType direction : GestureType.DIRECTIONS) {
            String buttonId = String.valueOf(buttonNum++);
            layer.setAction(buttonId, GestureType.CLICK, KeyAction.text("x"));
            layer.setAction(buttonId, direction, KeyAction.voiceDictation());
            assertTrue(
                    "Expected direction " + direction + " to be detected",
                    VoiceDictationPolicy.hasVoiceDictationAction(layer, buttonId)
            );
        }
    }

    @Test
    public void shouldHighlightButtonOnlyWhenListeningInWorkingMode() {
        assertTrue(VoiceDictationPolicy.shouldHighlightButton(true, true, false));
        assertFalse(VoiceDictationPolicy.shouldHighlightButton(true, false, false));
        assertFalse(VoiceDictationPolicy.shouldHighlightButton(false, true, false));
        assertFalse(VoiceDictationPolicy.shouldHighlightButton(true, true, true));
        assertFalse(VoiceDictationPolicy.shouldHighlightButton(false, false, false));
    }

    @Test
    public void shouldCancelAndBlockListeningWhenEnteringEditingMode() {
        assertTrue(VoiceDictationPolicy.shouldCancelOnButtonState(true));
        assertFalse(VoiceDictationPolicy.shouldCancelOnButtonState(false));

        assertTrue(VoiceDictationPolicy.shouldAllowListeningInState(true, false));
        assertFalse(VoiceDictationPolicy.shouldAllowListeningInState(true, true));
        assertFalse(VoiceDictationPolicy.shouldAllowListeningInState(false, true));
        assertFalse(VoiceDictationPolicy.shouldAllowListeningInState(false, false));
    }
}
