package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ActionLabelFormatterTest {

    @Test
    public void formatButtonLabelHandlesAllActionTypes() {
        // NONE y null usan el número del botón como fallback
        assertEquals("1", ActionLabelFormatter.formatButtonLabel(null, "1"));
        assertEquals("2", ActionLabelFormatter.formatButtonLabel(KeyAction.none(), "2"));
        assertEquals("3", ActionLabelFormatter.formatButtonLabel(new KeyAction(ActionType.TEXT, ""), "3"));

        // TEXT muestra el texto tal cual
        assertEquals("b", ActionLabelFormatter.formatButtonLabel(KeyAction.text("b"), "1"));
        assertEquals("@", ActionLabelFormatter.formatButtonLabel(KeyAction.text("@"), "1"));

        // KEY muestra etiqueta corta del catálogo
        assertEquals("Esc", ActionLabelFormatter.formatButtonLabel(KeyAction.key("KEYCODE_ESCAPE"), "1"));
        assertEquals("←", ActionLabelFormatter.formatButtonLabel(KeyAction.key("KEYCODE_DPAD_LEFT"), "1"));
        assertEquals("⌫ Back", ActionLabelFormatter.formatButtonLabel(KeyAction.key("KEYCODE_DEL"), "2"));
        assertEquals("F12", ActionLabelFormatter.formatButtonLabel(KeyAction.key("KEYCODE_F12"), "1"));
        assertEquals("PgUp", ActionLabelFormatter.formatButtonLabel(KeyAction.key("KEYCODE_PAGE_UP"), "1"));

        // MODIFIER muestra etiqueta corta del modificador
        assertEquals("Ctrl", ActionLabelFormatter.formatButtonLabel(KeyAction.modifier("CTRL"), "1"));
        assertEquals("Alt", ActionLabelFormatter.formatButtonLabel(KeyAction.modifier("ALT"), "1"));
        assertEquals("Shift", ActionLabelFormatter.formatButtonLabel(KeyAction.modifier("SHIFT"), "3"));
        assertEquals("Meta", ActionLabelFormatter.formatButtonLabel(KeyAction.modifier("META"), "1"));
    }

    @Test
    public void formatListSummaryHandlesAllActionTypes() {
        assertEquals("Sin acción", ActionLabelFormatter.formatListSummary(null));
        assertEquals("Sin acción", ActionLabelFormatter.formatListSummary(KeyAction.none()));
        assertEquals("Sin acción", ActionLabelFormatter.formatListSummary(new KeyAction(ActionType.TEXT, "")));

        assertEquals("Texto: \"a\"", ActionLabelFormatter.formatListSummary(KeyAction.text("a")));
        assertEquals("Texto: \"hola\"", ActionLabelFormatter.formatListSummary(KeyAction.text("hola")));

        assertEquals("Tecla: Esc", ActionLabelFormatter.formatListSummary(KeyAction.key("KEYCODE_ESCAPE")));
        assertEquals("Tecla: →", ActionLabelFormatter.formatListSummary(KeyAction.key("KEYCODE_DPAD_RIGHT")));

        assertEquals("Mod: Ctrl", ActionLabelFormatter.formatListSummary(KeyAction.modifier("CTRL")));
        assertEquals("Mod: Shift", ActionLabelFormatter.formatListSummary(KeyAction.modifier("SHIFT")));
    }

    @Test
    public void formatLayerSwitchUsesLayoutLayerNameAndHandlesDeletedLayer() {
        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                java.util.Collections.emptyList(),
                java.util.Arrays.asList(
                        new LayerConfig("layer_base", "Base"),
                        new LayerConfig("layer_symbols", "Símbolos")
                ),
                "layer_base"
        );

        assertEquals("Base", ActionLabelFormatter.formatButtonLabel(
                KeyAction.layerSwitch("layer_base"), "3", layout));
        assertEquals("Símb.", ActionLabelFormatter.formatButtonLabel(
                KeyAction.layerSwitch("layer_symbols"), "3", layout));
        assertEquals("3", ActionLabelFormatter.formatButtonLabel(
                KeyAction.layerSwitch("layer_deleted"), "3", layout));

        assertEquals("Capa: Base", ActionLabelFormatter.formatListSummary(
                KeyAction.layerSwitch("layer_base"), layout));
        assertEquals("Capa: Símbolos", ActionLabelFormatter.formatListSummary(
                KeyAction.layerSwitch("layer_symbols"), layout));
        assertEquals("Capa: (eliminada)", ActionLabelFormatter.formatListSummary(
                KeyAction.layerSwitch("layer_deleted"), layout));
    }

    @Test
    public void effectiveTypeTreatsEmptyTextAndNullAsNone() {
        assertEquals(ActionType.NONE, ActionLabelFormatter.effectiveType(null));
        assertEquals(ActionType.NONE, ActionLabelFormatter.effectiveType(KeyAction.none()));
        assertEquals(ActionType.NONE, ActionLabelFormatter.effectiveType(new KeyAction(ActionType.TEXT, "")));
        assertEquals(ActionType.TEXT, ActionLabelFormatter.effectiveType(KeyAction.text("x")));
        assertEquals(ActionType.KEY, ActionLabelFormatter.effectiveType(KeyAction.key("KEYCODE_TAB")));
        assertEquals(ActionType.MODIFIER, ActionLabelFormatter.effectiveType(KeyAction.modifier("ALT")));
    }

    @Test
    public void keyCatalogCategoriesCoverAll33KeysWithoutDuplicates() {
        List<KeyCatalog.SpecialKey> nav = KeyCatalog.getKeysByCategory(KeyCatalog.Category.NAVIGATION);
        List<KeyCatalog.SpecialKey> edit = KeyCatalog.getKeysByCategory(KeyCatalog.Category.EDITING);
        List<KeyCatalog.SpecialKey> func = KeyCatalog.getKeysByCategory(KeyCatalog.Category.FUNCTION);

        assertEquals(8, nav.size());
        assertEquals(13, edit.size());
        assertEquals(12, func.size());
        assertEquals(33, nav.size() + edit.size() + func.size());
        assertTrue(KeyCatalog.getKeysByCategory(null).isEmpty());

        Set<String> seen = new HashSet<>();
        for (KeyCatalog.Category cat : KeyCatalog.Category.values()) {
            for (KeyCatalog.SpecialKey key : KeyCatalog.getKeysByCategory(cat)) {
                assertEquals(cat, key.getCategory());
                assertTrue("Duplicated key across categories: " + key.getCodeName(), seen.add(key.getCodeName()));
            }
        }
        assertEquals(KeyCatalog.getAll().size(), seen.size());
    }

    @Test
    public void formatDirectionalHintLabelProducesCompactLabels() {
        assertEquals("", ActionLabelFormatter.formatDirectionalHintLabel(null));
        assertEquals("", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.none()));
        assertEquals("", ActionLabelFormatter.formatDirectionalHintLabel(new KeyAction(ActionType.TEXT, "")));

        // Textos cortos y truncado de textos largos
        assertEquals("é", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.text("é")));
        assertEquals(",", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.text(",")));
        assertEquals("␣", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.text(" ")));
        assertEquals("hola", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.text("hola")));
        assertEquals("hol…", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.text("holamundo")));

        // Teclas frecuentes compactas y resto del catálogo
        assertEquals("␣", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_SPACE")));
        assertEquals("⌫", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_DEL")));
        assertEquals("↵", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_ENTER")));
        assertEquals("⌦", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_FORWARD_DEL")));
        assertEquals("⇥", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_TAB")));
        assertEquals("Esc", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_ESCAPE")));
        assertEquals("←", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_DPAD_LEFT")));
        assertEquals("PgUp", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_PAGE_UP")));
        assertEquals("Scr…", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.key("KEYCODE_SCROLL_LOCK")));

        // Modificadores (Shift compacto)
        assertEquals("⇧", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.modifier("SHIFT")));
        assertEquals("Ctrl", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.modifier("CTRL")));
        assertEquals("Alt", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.modifier("ALT")));
        assertEquals("Meta", ActionLabelFormatter.formatDirectionalHintLabel(KeyAction.modifier("META")));

        // Capas existentes y eliminadas
        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait",
                "Vertical",
                Orientation.PORTRAIT,
                ButtonStyle.defaultTranslucent(),
                java.util.Collections.emptyList(),
                java.util.Arrays.asList(
                        new LayerConfig("layer_base", "Base"),
                        new LayerConfig("layer_symbols", "Símbolos")
                ),
                "layer_base"
        );
        assertEquals("Base", ActionLabelFormatter.formatDirectionalHintLabel(
                KeyAction.layerSwitch("layer_base"), layout));
        assertEquals("Sím.", ActionLabelFormatter.formatDirectionalHintLabel(
                KeyAction.layerSwitch("layer_symbols"), layout));
        assertEquals("", ActionLabelFormatter.formatDirectionalHintLabel(
                KeyAction.layerSwitch("layer_deleted"), layout));
    }

    @Test
    public void formatHideKeyboardActionReturnsCompactSymbolAndReadableSummary() {
        KeyAction hideAction = KeyAction.hideKeyboard();
        assertEquals(ActionType.HIDE_KEYBOARD, hideAction.getType());
        assertEquals("", hideAction.getValue());
        assertEquals(ActionType.HIDE_KEYBOARD, ActionLabelFormatter.effectiveType(hideAction));
        assertEquals(hideAction, new KeyAction(ActionType.HIDE_KEYBOARD, "ignored"));

        assertEquals("▼", ActionLabelFormatter.formatButtonLabel(hideAction, "5"));
        assertEquals("▼", ActionLabelFormatter.formatDirectionalHintLabel(hideAction));
        assertEquals("Ocultar teclado", ActionLabelFormatter.formatListSummary(hideAction));
    }

    @Test
    public void formatRepeatPrimaryActionReturnsReadableSummaryAndSafeFallbackLabels() {
        KeyAction repeatAction = KeyAction.repeatPrimary();
        assertEquals(ActionType.REPEAT_PRIMARY, repeatAction.getType());
        assertEquals("", repeatAction.getValue());
        assertEquals(ActionType.REPEAT_PRIMARY, ActionLabelFormatter.effectiveType(repeatAction));
        assertEquals(repeatAction, new KeyAction(ActionType.REPEAT_PRIMARY, "ignored"));

        assertEquals("1", ActionLabelFormatter.formatButtonLabel(repeatAction, "1"));
        assertEquals("", ActionLabelFormatter.formatDirectionalHintLabel(repeatAction));
        assertEquals("Repetir tecla", ActionLabelFormatter.formatListSummary(repeatAction));
    }

    @Test
    public void formatSuggestionActionReturnsCompactSymbolAndReadableSummary() {
        KeyAction suggestionAction = KeyAction.suggestion();
        assertEquals(ActionType.SUGGESTION, suggestionAction.getType());
        assertEquals("", suggestionAction.getValue());
        assertEquals(ActionType.SUGGESTION, ActionLabelFormatter.effectiveType(suggestionAction));
        assertEquals(suggestionAction, new KeyAction(ActionType.SUGGESTION, "ignored"));

        assertEquals("✦", ActionLabelFormatter.formatButtonLabel(suggestionAction, "3"));
        assertEquals("✦", ActionLabelFormatter.formatDirectionalHintLabel(suggestionAction));
        assertEquals("Sugerencia", ActionLabelFormatter.formatListSummary(suggestionAction));
    }

    @Test
    public void formatSwipeTypingModeActionReturnsCompactSymbolAndReadableSummary() {
        KeyAction swipeAction = KeyAction.swipeTypingMode();
        assertEquals(ActionType.SWIPE_TYPING_MODE, swipeAction.getType());
        assertEquals("", swipeAction.getValue());
        assertEquals(ActionType.SWIPE_TYPING_MODE, ActionLabelFormatter.effectiveType(swipeAction));
        assertEquals(swipeAction, new KeyAction(ActionType.SWIPE_TYPING_MODE, "ignored"));

        assertEquals("〰", ActionLabelFormatter.formatButtonLabel(swipeAction, "4"));
        assertEquals("〰", ActionLabelFormatter.formatDirectionalHintLabel(swipeAction));
        assertEquals("Modo trazo", ActionLabelFormatter.formatListSummary(swipeAction));
    }

    @Test
    public void formatVoiceDictationActionReturnsCompactSymbolAndReadableSummary() {
        KeyAction voiceAction = KeyAction.voiceDictation();
        assertEquals(ActionType.VOICE_DICTATION, voiceAction.getType());
        assertEquals("", voiceAction.getValue());
        assertEquals(ActionType.VOICE_DICTATION, ActionLabelFormatter.effectiveType(voiceAction));
        assertEquals(voiceAction, new KeyAction(ActionType.VOICE_DICTATION, "ignored"));

        assertEquals("🎤", ActionLabelFormatter.formatButtonLabel(voiceAction, "5"));
        assertEquals("🎤", ActionLabelFormatter.formatDirectionalHintLabel(voiceAction));
        assertEquals("Dictado por voz", ActionLabelFormatter.formatListSummary(voiceAction));
    }

    @Test
    public void formatClipboardActionReturnsCompactSymbolAndReadableSummary() {
        KeyAction clipboardAction = KeyAction.clipboard();
        assertEquals(ActionType.CLIPBOARD, clipboardAction.getType());
        assertEquals("", clipboardAction.getValue());
        assertEquals(ActionType.CLIPBOARD, ActionLabelFormatter.effectiveType(clipboardAction));
        assertEquals(clipboardAction, new KeyAction(ActionType.CLIPBOARD, "ignored"));

        assertEquals("📋", ActionLabelFormatter.formatButtonLabel(clipboardAction, "6"));
        assertEquals("📋", ActionLabelFormatter.formatDirectionalHintLabel(clipboardAction));
        assertEquals("Portapapeles", ActionLabelFormatter.formatListSummary(clipboardAction));
    }
}
