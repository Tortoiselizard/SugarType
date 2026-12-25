package com.example.customkeyboardsystemlevel.config;

import java.util.Objects;

public final class KeyAction {
    private static final KeyAction NONE_INSTANCE = new KeyAction(ActionType.NONE, "");
    private static final KeyAction HIDE_KEYBOARD_INSTANCE = new KeyAction(ActionType.HIDE_KEYBOARD, "");
    private static final KeyAction REPEAT_PRIMARY_INSTANCE = new KeyAction(ActionType.REPEAT_PRIMARY, "");
    private static final KeyAction SUGGESTION_INSTANCE = new KeyAction(ActionType.SUGGESTION, "");
    private static final KeyAction SWIPE_TYPING_MODE_INSTANCE = new KeyAction(ActionType.SWIPE_TYPING_MODE, "");
    private static final KeyAction VOICE_DICTATION_INSTANCE = new KeyAction(ActionType.VOICE_DICTATION, "");
    private static final KeyAction CLIPBOARD_INSTANCE = new KeyAction(ActionType.CLIPBOARD, "");

    private final ActionType type;
    private final String value;

    public KeyAction(ActionType type, String value) {
        this.type = type != null ? type : ActionType.NONE;
        this.value = (this.type == ActionType.NONE
                || this.type == ActionType.HIDE_KEYBOARD
                || this.type == ActionType.REPEAT_PRIMARY
                || this.type == ActionType.SUGGESTION
                || this.type == ActionType.SWIPE_TYPING_MODE
                || this.type == ActionType.VOICE_DICTATION
                || this.type == ActionType.CLIPBOARD
                || value == null)
                ? ""
                : value;
    }

    public static KeyAction none() {
        return NONE_INSTANCE;
    }

    public static KeyAction text(String text) {
        if (text == null || text.isEmpty()) {
            return NONE_INSTANCE;
        }
        return new KeyAction(ActionType.TEXT, text);
    }

    public static KeyAction key(String keyCodeName) {
        if (keyCodeName == null || keyCodeName.isEmpty()) {
            return NONE_INSTANCE;
        }
        return new KeyAction(ActionType.KEY, keyCodeName);
    }

    public static KeyAction modifier(String modifierName) {
        if (modifierName == null || modifierName.isEmpty()) {
            return NONE_INSTANCE;
        }
        return new KeyAction(ActionType.MODIFIER, modifierName);
    }

    public static KeyAction layerSwitch(String targetLayerId) {
        if (targetLayerId == null || targetLayerId.isEmpty()) {
            return NONE_INSTANCE;
        }
        return new KeyAction(ActionType.LAYER_SWITCH, targetLayerId);
    }

    public static KeyAction hideKeyboard() {
        return HIDE_KEYBOARD_INSTANCE;
    }

    public static KeyAction repeatPrimary() {
        return REPEAT_PRIMARY_INSTANCE;
    }

    public static KeyAction suggestion() {
        return SUGGESTION_INSTANCE;
    }

    public static KeyAction swipeTypingMode() {
        return SWIPE_TYPING_MODE_INSTANCE;
    }

    public static KeyAction voiceDictation() {
        return VOICE_DICTATION_INSTANCE;
    }

    public static KeyAction clipboard() {
        return CLIPBOARD_INSTANCE;
    }

    public ActionType getType() {
        return type;
    }

    public String getValue() {
        return value;
    }

    public boolean isNone() {
        return type == ActionType.NONE;
    }

    public KeyAction copy() {
        return this;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof KeyAction)) {
            return false;
        }
        KeyAction keyAction = (KeyAction) o;
        return type == keyAction.type && Objects.equals(value, keyAction.value);
    }

    @Override
    public int hashCode() {
        return Objects.hash(type, value);
    }

    @Override
    public String toString() {
        // Nunca exponer el texto configurado en toString para evitar filtraciones en logs.
        return "KeyAction{type=" + type + "}";
    }
}
