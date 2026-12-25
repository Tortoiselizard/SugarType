package com.example.customkeyboardsystemlevel;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.example.customkeyboardsystemlevel.config.ActionLabelFormatter;
import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyCatalog;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.ModifierKey;
import com.example.customkeyboardsystemlevel.config.SuggestionAnchorEdge;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Diálogo modal para elegir la acción de un botón o gesto:
 * Sin acción, Texto libre, Tecla especial (organizada en 3 categorías), Modificador o Cambiar de capa.
 */
public final class ActionPickerDialog {

    public interface OnActionSavedListener {
        void onActionSaved(@NonNull KeyAction action);
    }

    public interface OnActionWithAnchorSavedListener {
        void onActionSaved(@NonNull KeyAction action, @NonNull SuggestionAnchorEdge suggestionAnchorEdge);
    }

    private static final int KEY_GRID_COLUMNS = 4;
    private static final int MOD_GRID_COLUMNS = 2;

    private final Context context;
    private final String buttonId;
    private final GestureType gesture;
    private final List<LayerConfig> availableLayers;
    private final String editingLayerId;
    private final OnActionWithAnchorSavedListener listener;

    private ActionType draftType;
    private String draftTextValue;
    private String draftKeyCodeName;
    private String draftModifierName;
    private String draftTargetLayerId;
    private KeyCatalog.Category draftCategory;
    private SuggestionAnchorEdge draftSuggestionAnchorEdge;

    private TextView buttonTypeNone;
    private TextView buttonTypeText;
    private TextView buttonTypeKey;
    private TextView buttonTypeModifier;
    private TextView buttonTypeLayerSwitch;
    private TextView buttonTypeHideKeyboard;
    private TextView buttonTypeSuggestion;
    private TextView buttonTypeSwipeTypingMode;
    private TextView buttonTypeVoiceDictation;
    private TextView buttonTypeClipboard;
    private TextView buttonTypeRepeatPrimary;

    private View panelNone;
    private View panelText;
    private View panelKey;
    private View panelModifier;
    private View panelLayerSwitch;
    private View panelHideKeyboard;
    private View panelRepeatPrimary;
    private View panelSuggestion;
    private View panelSwipeTypingMode;
    private View panelVoiceDictation;
    private View panelClipboard;

    private EditText editTextActionValue;
    private TextView tabKeyNav;
    private TextView tabKeyEditing;
    private TextView tabKeyFunction;
    private LinearLayout gridSpecialKeys;
    private LinearLayout gridModifiers;
    private LinearLayout listTargetLayers;
    private View panelSuggestionAnchorBlock;
    private TextView buttonSuggestionAnchorLeft;
    private TextView buttonSuggestionAnchorRight;
    private TextView textSuggestionAnchorHelp;

    private ActionPickerDialog(
            Context context,
            String buttonId,
            GestureType gesture,
            KeyAction initialAction,
            List<LayerConfig> availableLayers,
            String editingLayerId,
            SuggestionAnchorEdge initialAnchorEdge,
            OnActionWithAnchorSavedListener listener
    ) {
        this.context = context;
        this.buttonId = buttonId != null ? buttonId : "";
        this.gesture = gesture != null ? gesture : GestureType.CLICK;
        this.availableLayers = availableLayers != null
                ? new ArrayList<>(availableLayers)
                : Collections.emptyList();
        this.editingLayerId = editingLayerId;
        this.draftSuggestionAnchorEdge = initialAnchorEdge != null
                ? initialAnchorEdge
                : ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE;
        this.listener = listener;
        initDraft(initialAction);
    }

    public static Dialog show(
            @NonNull Context context,
            @NonNull String buttonId,
            @NonNull GestureType gesture,
            KeyAction initialAction,
            @NonNull OnActionSavedListener listener
    ) {
        return show(context, buttonId, gesture, initialAction, Collections.emptyList(), null, listener);
    }

    public static Dialog show(
            @NonNull Context context,
            @NonNull String buttonId,
            @NonNull GestureType gesture,
            KeyAction initialAction,
            List<LayerConfig> availableLayers,
            String editingLayerId,
            @NonNull OnActionSavedListener listener
    ) {
        return show(
                context,
                buttonId,
                gesture,
                initialAction,
                availableLayers,
                editingLayerId,
                ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE,
                (action, anchorEdge) -> listener.onActionSaved(action)
        );
    }

    public static Dialog show(
            @NonNull Context context,
            @NonNull String buttonId,
            @NonNull GestureType gesture,
            KeyAction initialAction,
            List<LayerConfig> availableLayers,
            String editingLayerId,
            SuggestionAnchorEdge initialAnchorEdge,
            @NonNull OnActionWithAnchorSavedListener listener
    ) {
        return new ActionPickerDialog(
                context,
                buttonId,
                gesture,
                initialAction,
                availableLayers,
                editingLayerId,
                initialAnchorEdge,
                listener
        ).createAndShow();
    }

    private void initDraft(KeyAction initialAction) {
        ActionType effective = ActionLabelFormatter.effectiveType(initialAction);
        if (effective == ActionType.REPEAT_PRIMARY && gesture != GestureType.HOLD) {
            effective = ActionType.NONE;
        }
        this.draftType = effective;
        this.draftTextValue = "";
        this.draftKeyCodeName = KeyCatalog.getKeysByCategory(KeyCatalog.Category.NAVIGATION)
                .get(0).getCodeName();
        this.draftModifierName = ModifierKey.CTRL.name();
        this.draftTargetLayerId = pickDefaultTargetLayerId();
        this.draftCategory = KeyCatalog.Category.NAVIGATION;

        if (initialAction == null) {
            return;
        }
        if (effective == ActionType.TEXT) {
            this.draftTextValue = initialAction.getValue();
        } else if (effective == ActionType.KEY) {
            KeyCatalog.SpecialKey found = KeyCatalog.findByName(initialAction.getValue());
            if (found != null) {
                this.draftKeyCodeName = found.getCodeName();
                this.draftCategory = found.getCategory();
            }
        } else if (effective == ActionType.MODIFIER) {
            ModifierKey mod = ModifierKey.findByName(initialAction.getValue());
            if (mod != null) {
                this.draftModifierName = mod.name();
            }
        } else if (effective == ActionType.LAYER_SWITCH) {
            String initialTarget = initialAction.getValue();
            if (hasLayer(initialTarget)) {
                this.draftTargetLayerId = initialTarget;
            }
        }
    }

    private boolean hasLayer(String layerId) {
        if (layerId == null || layerId.isEmpty()) {
            return false;
        }
        for (LayerConfig layer : availableLayers) {
            if (layerId.equals(layer.getId())) {
                return true;
            }
        }
        return false;
    }

    private String pickDefaultTargetLayerId() {
        for (LayerConfig layer : availableLayers) {
            if (editingLayerId == null || !editingLayerId.equals(layer.getId())) {
                return layer.getId();
            }
        }
        return availableLayers.isEmpty() ? "" : availableLayers.get(0).getId();
    }

    private Dialog createAndShow() {
        Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        View content = LayoutInflater.from(context).inflate(R.layout.dialog_action_picker, null, false);
        dialog.setContentView(content);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
            int dialogWidth = Math.min(Math.round(screenWidth * 0.92f), dpToPx(380));
            window.setLayout(dialogWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        }

        bindViews(content, dialog);
        renderAll();
        dialog.show();
        return dialog;
    }

    private void bindViews(View root, Dialog dialog) {
        View pickerRoot = root.findViewById(R.id.actionPickerRoot);
        pickerRoot.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.style_border_soft),
                1,
                16
        ));

        TextView titleView = root.findViewById(R.id.textActionPickerTitle);
        titleView.setText(context.getString(
                R.string.action_picker_title,
                buttonId,
                formatGestureLabel(gesture)
        ));

        buttonTypeNone = root.findViewById(R.id.buttonTypeNone);
        buttonTypeText = root.findViewById(R.id.buttonTypeText);
        buttonTypeKey = root.findViewById(R.id.buttonTypeKey);
        buttonTypeModifier = root.findViewById(R.id.buttonTypeModifier);
        buttonTypeLayerSwitch = root.findViewById(R.id.buttonTypeLayerSwitch);
        buttonTypeHideKeyboard = root.findViewById(R.id.buttonTypeHideKeyboard);
        buttonTypeSuggestion = root.findViewById(R.id.buttonTypeSuggestion);
        buttonTypeSwipeTypingMode = root.findViewById(R.id.buttonTypeSwipeTypingMode);
        buttonTypeVoiceDictation = root.findViewById(R.id.buttonTypeVoiceDictation);
        buttonTypeClipboard = root.findViewById(R.id.buttonTypeClipboard);
        buttonTypeRepeatPrimary = root.findViewById(R.id.buttonTypeRepeatPrimary);
        View typeGridRow6 = root.findViewById(R.id.typeGridRow6);

        buttonTypeNone.setOnClickListener(v -> selectType(ActionType.NONE));
        buttonTypeText.setOnClickListener(v -> selectType(ActionType.TEXT));
        buttonTypeKey.setOnClickListener(v -> selectType(ActionType.KEY));
        buttonTypeModifier.setOnClickListener(v -> selectType(ActionType.MODIFIER));
        buttonTypeLayerSwitch.setOnClickListener(v -> selectType(ActionType.LAYER_SWITCH));
        buttonTypeHideKeyboard.setOnClickListener(v -> selectType(ActionType.HIDE_KEYBOARD));
        buttonTypeSuggestion.setOnClickListener(v -> selectType(ActionType.SUGGESTION));
        buttonTypeSwipeTypingMode.setOnClickListener(v -> selectType(ActionType.SWIPE_TYPING_MODE));
        buttonTypeVoiceDictation.setOnClickListener(v -> selectType(ActionType.VOICE_DICTATION));
        buttonTypeClipboard.setOnClickListener(v -> selectType(ActionType.CLIPBOARD));
        buttonTypeRepeatPrimary.setOnClickListener(v -> selectType(ActionType.REPEAT_PRIMARY));
        boolean isHoldGesture = gesture == GestureType.HOLD;
        if (typeGridRow6 != null) {
            typeGridRow6.setVisibility(isHoldGesture ? View.VISIBLE : View.GONE);
        }
        buttonTypeRepeatPrimary.setVisibility(isHoldGesture ? View.VISIBLE : View.GONE);

        View panelConfig = root.findViewById(R.id.panelActionConfig);
        panelConfig.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_surface_bg),
                ContextCompat.getColor(context, R.color.style_border_soft),
                1,
                12
        ));

        panelNone = root.findViewById(R.id.panelNone);
        panelText = root.findViewById(R.id.panelText);
        panelKey = root.findViewById(R.id.panelKey);
        panelModifier = root.findViewById(R.id.panelModifier);
        panelLayerSwitch = root.findViewById(R.id.panelLayerSwitch);
        panelHideKeyboard = root.findViewById(R.id.panelHideKeyboard);
        panelRepeatPrimary = root.findViewById(R.id.panelRepeatPrimary);
        panelSuggestion = root.findViewById(R.id.panelSuggestion);
        panelSwipeTypingMode = root.findViewById(R.id.panelSwipeTypingMode);
        panelVoiceDictation = root.findViewById(R.id.panelVoiceDictation);
        panelClipboard = root.findViewById(R.id.panelClipboard);

        View panelHideHighlight = root.findViewById(R.id.panelHideKeyboardHighlight);
        panelHideHighlight.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.action_chip_hide_bg),
                ContextCompat.getColor(context, R.color.action_chip_hide_border),
                1,
                10
        ));
        View panelHideIcon = root.findViewById(R.id.panelHideKeyboardIcon);
        panelHideIcon.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.action_chip_hide_border),
                1,
                999
        ));

        View panelRepeatHighlight = root.findViewById(R.id.panelRepeatPrimaryHighlight);
        panelRepeatHighlight.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.action_chip_repeat_bg),
                ContextCompat.getColor(context, R.color.action_chip_repeat_border),
                1,
                10
        ));
        View panelRepeatIcon = root.findViewById(R.id.panelRepeatPrimaryIcon);
        panelRepeatIcon.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.action_chip_repeat_border),
                1,
                999
        ));

        View panelSuggestionHighlight = root.findViewById(R.id.panelSuggestionHighlight);
        panelSuggestionHighlight.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.action_chip_suggestion_bg),
                ContextCompat.getColor(context, R.color.action_chip_suggestion_border),
                1,
                10
        ));
        View panelSuggestionIcon = root.findViewById(R.id.panelSuggestionIcon);
        panelSuggestionIcon.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.action_chip_suggestion_border),
                1,
                999
        ));
        panelSuggestionAnchorBlock = root.findViewById(R.id.panelSuggestionAnchorBlock);
        if (panelSuggestionAnchorBlock != null) {
            panelSuggestionAnchorBlock.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.style_sheet_bg),
                    ContextCompat.getColor(context, R.color.style_primary),
                    1.5f,
                    10
            ));
            panelSuggestionAnchorBlock.setVisibility(
                    gesture == GestureType.CLICK ? View.VISIBLE : View.GONE
            );
        }
        buttonSuggestionAnchorLeft = root.findViewById(R.id.buttonSuggestionAnchorLeft);
        buttonSuggestionAnchorRight = root.findViewById(R.id.buttonSuggestionAnchorRight);
        textSuggestionAnchorHelp = root.findViewById(R.id.textSuggestionAnchorHelp);
        if (buttonSuggestionAnchorLeft != null) {
            buttonSuggestionAnchorLeft.setOnClickListener(v -> {
                draftSuggestionAnchorEdge = SuggestionAnchorEdge.LEFT;
                renderSuggestionAnchorPanel();
            });
        }
        if (buttonSuggestionAnchorRight != null) {
            buttonSuggestionAnchorRight.setOnClickListener(v -> {
                draftSuggestionAnchorEdge = SuggestionAnchorEdge.RIGHT;
                renderSuggestionAnchorPanel();
            });
        }

        View panelSwipeHighlight = root.findViewById(R.id.panelSwipeTypingModeHighlight);
        panelSwipeHighlight.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.action_chip_swipe_bg),
                ContextCompat.getColor(context, R.color.action_chip_swipe_border),
                1,
                10
        ));
        View panelSwipeIcon = root.findViewById(R.id.panelSwipeTypingModeIcon);
        panelSwipeIcon.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.action_chip_swipe_border),
                1,
                999
        ));

        View panelVoiceHighlight = root.findViewById(R.id.panelVoiceDictationHighlight);
        panelVoiceHighlight.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.action_chip_voice_bg),
                ContextCompat.getColor(context, R.color.action_chip_voice_border),
                1,
                10
        ));
        View panelVoiceIcon = root.findViewById(R.id.panelVoiceDictationIcon);
        panelVoiceIcon.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.action_chip_voice_border),
                1,
                999
        ));

        View panelClipboardHighlight = root.findViewById(R.id.panelClipboardHighlight);
        panelClipboardHighlight.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.action_chip_clipboard_bg),
                ContextCompat.getColor(context, R.color.action_chip_clipboard_border),
                1,
                10
        ));
        View panelClipboardIcon = root.findViewById(R.id.panelClipboardIcon);
        panelClipboardIcon.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.action_chip_clipboard_border),
                1,
                999
        ));

        editTextActionValue = root.findViewById(R.id.editTextActionValue);
        editTextActionValue.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_sheet_bg),
                ContextCompat.getColor(context, R.color.style_border_soft),
                1.5f,
                8
        ));
        editTextActionValue.setText(draftTextValue);
        editTextActionValue.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                draftTextValue = s != null ? s.toString() : "";
            }
        });

        tabKeyNav = root.findViewById(R.id.tabKeyNav);
        tabKeyEditing = root.findViewById(R.id.tabKeyEditing);
        tabKeyFunction = root.findViewById(R.id.tabKeyFunction);

        tabKeyNav.setOnClickListener(v -> selectCategory(KeyCatalog.Category.NAVIGATION));
        tabKeyEditing.setOnClickListener(v -> selectCategory(KeyCatalog.Category.EDITING));
        tabKeyFunction.setOnClickListener(v -> selectCategory(KeyCatalog.Category.FUNCTION));

        gridSpecialKeys = root.findViewById(R.id.gridSpecialKeys);
        gridModifiers = root.findViewById(R.id.gridModifiers);
        listTargetLayers = root.findViewById(R.id.listTargetLayers);

        TextView cancelBtn = root.findViewById(R.id.buttonCancelAction);
        cancelBtn.setBackground(makeRoundedDrawable(
                Color.TRANSPARENT,
                ContextCompat.getColor(context, R.color.style_border_soft),
                1,
                18
        ));
        cancelBtn.setOnClickListener(v -> dialog.dismiss());

        TextView saveBtn = root.findViewById(R.id.buttonSaveAction);
        saveBtn.setBackground(makeRoundedDrawable(
                ContextCompat.getColor(context, R.color.style_primary),
                Color.TRANSPARENT,
                0,
                18
        ));
        saveBtn.setOnClickListener(v -> {
            listener.onActionSaved(buildSelectedAction(), draftSuggestionAnchorEdge);
            dialog.dismiss();
        });
    }

    private void selectType(ActionType type) {
        this.draftType = type;
        if (type == ActionType.LAYER_SWITCH && !hasLayer(draftTargetLayerId)) {
            this.draftTargetLayerId = pickDefaultTargetLayerId();
        }
        renderAll();
        if (type == ActionType.TEXT && editTextActionValue != null) {
            editTextActionValue.requestFocus();
            editTextActionValue.setSelection(editTextActionValue.getText().length());
        }
    }

    private void selectCategory(KeyCatalog.Category category) {
        this.draftCategory = category;
        renderKeyPanel();
    }

    private KeyAction buildSelectedAction() {
        switch (draftType) {
            case TEXT:
                return KeyAction.text(draftTextValue);
            case KEY:
                return KeyAction.key(draftKeyCodeName);
            case MODIFIER:
                return KeyAction.modifier(draftModifierName);
            case LAYER_SWITCH:
                return KeyAction.layerSwitch(draftTargetLayerId);
            case HIDE_KEYBOARD:
                return KeyAction.hideKeyboard();
            case REPEAT_PRIMARY:
                return gesture == GestureType.HOLD ? KeyAction.repeatPrimary() : KeyAction.none();
            case SUGGESTION:
                return KeyAction.suggestion();
            case SWIPE_TYPING_MODE:
                return KeyAction.swipeTypingMode();
            case VOICE_DICTATION:
                return KeyAction.voiceDictation();
            case CLIPBOARD:
                return KeyAction.clipboard();
            case NONE:
            default:
                return KeyAction.none();
        }
    }

    private void renderAll() {
        styleTypeOption(buttonTypeNone, draftType == ActionType.NONE);
        styleTypeOption(buttonTypeText, draftType == ActionType.TEXT);
        styleTypeOption(buttonTypeKey, draftType == ActionType.KEY);
        styleTypeOption(buttonTypeModifier, draftType == ActionType.MODIFIER);
        styleLayerTypeOption(buttonTypeLayerSwitch, draftType == ActionType.LAYER_SWITCH);
        styleHideKeyboardTypeOption(buttonTypeHideKeyboard, draftType == ActionType.HIDE_KEYBOARD);
        styleSuggestionTypeOption(buttonTypeSuggestion, draftType == ActionType.SUGGESTION);
        styleSwipeTypingModeTypeOption(buttonTypeSwipeTypingMode, draftType == ActionType.SWIPE_TYPING_MODE);
        styleVoiceDictationTypeOption(buttonTypeVoiceDictation, draftType == ActionType.VOICE_DICTATION);
        styleClipboardTypeOption(buttonTypeClipboard, draftType == ActionType.CLIPBOARD);
        styleRepeatPrimaryTypeOption(buttonTypeRepeatPrimary, draftType == ActionType.REPEAT_PRIMARY);

        panelNone.setVisibility(draftType == ActionType.NONE ? View.VISIBLE : View.GONE);
        panelText.setVisibility(draftType == ActionType.TEXT ? View.VISIBLE : View.GONE);
        panelKey.setVisibility(draftType == ActionType.KEY ? View.VISIBLE : View.GONE);
        panelModifier.setVisibility(draftType == ActionType.MODIFIER ? View.VISIBLE : View.GONE);
        panelLayerSwitch.setVisibility(draftType == ActionType.LAYER_SWITCH ? View.VISIBLE : View.GONE);
        panelHideKeyboard.setVisibility(draftType == ActionType.HIDE_KEYBOARD ? View.VISIBLE : View.GONE);
        panelRepeatPrimary.setVisibility(draftType == ActionType.REPEAT_PRIMARY ? View.VISIBLE : View.GONE);
        panelSuggestion.setVisibility(draftType == ActionType.SUGGESTION ? View.VISIBLE : View.GONE);
        panelSwipeTypingMode.setVisibility(draftType == ActionType.SWIPE_TYPING_MODE ? View.VISIBLE : View.GONE);
        panelVoiceDictation.setVisibility(draftType == ActionType.VOICE_DICTATION ? View.VISIBLE : View.GONE);
        panelClipboard.setVisibility(draftType == ActionType.CLIPBOARD ? View.VISIBLE : View.GONE);

        if (draftType == ActionType.KEY) {
            renderKeyPanel();
        } else if (draftType == ActionType.MODIFIER) {
            renderModifierPanel();
        } else if (draftType == ActionType.LAYER_SWITCH) {
            renderLayerSwitchPanel();
        } else if (draftType == ActionType.SUGGESTION) {
            renderSuggestionAnchorPanel();
        }
    }

    private void renderSuggestionAnchorPanel() {
        if (panelSuggestionAnchorBlock == null || gesture != GestureType.CLICK) {
            return;
        }
        boolean isLeft = draftSuggestionAnchorEdge != SuggestionAnchorEdge.RIGHT;
        if (buttonSuggestionAnchorLeft != null) {
            styleSuggestionTypeOption(buttonSuggestionAnchorLeft, isLeft);
        }
        if (buttonSuggestionAnchorRight != null) {
            styleSuggestionTypeOption(buttonSuggestionAnchorRight, !isLeft);
        }
        if (textSuggestionAnchorHelp != null) {
            textSuggestionAnchorHelp.setText(isLeft
                    ? R.string.action_panel_suggestion_anchor_help_left
                    : R.string.action_panel_suggestion_anchor_help_right);
        }
    }

    private void styleLayerTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.action_chip_layer_bg),
                    ContextCompat.getColor(context, R.color.action_chip_layer_border),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.action_chip_layer_text));
        } else {
            styleTypeOption(button, false);
        }
    }

    private void styleHideKeyboardTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.action_chip_hide_bg),
                    ContextCompat.getColor(context, R.color.action_chip_hide_border),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.action_chip_hide_text));
        } else {
            styleTypeOption(button, false);
        }
    }

    private void styleRepeatPrimaryTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.action_chip_repeat_bg),
                    ContextCompat.getColor(context, R.color.action_chip_repeat_border),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.action_chip_repeat_text));
        } else {
            styleTypeOption(button, false);
        }
    }

    private void styleSuggestionTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.action_chip_suggestion_bg),
                    ContextCompat.getColor(context, R.color.action_chip_suggestion_border),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.action_chip_suggestion_text));
        } else {
            styleTypeOption(button, false);
        }
    }

    private void styleSwipeTypingModeTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.action_chip_swipe_bg),
                    ContextCompat.getColor(context, R.color.action_chip_swipe_border),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.action_chip_swipe_text));
        } else {
            styleTypeOption(button, false);
        }
    }

    private void styleVoiceDictationTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.action_chip_voice_bg),
                    ContextCompat.getColor(context, R.color.action_chip_voice_border),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.action_chip_voice_text));
        } else {
            styleTypeOption(button, false);
        }
    }

    private void styleClipboardTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.action_chip_clipboard_bg),
                    ContextCompat.getColor(context, R.color.action_chip_clipboard_border),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.action_chip_clipboard_text));
        } else {
            styleTypeOption(button, false);
        }
    }

    private void renderLayerSwitchPanel() {
        listTargetLayers.removeAllViews();
        int gapPx = dpToPx(6);
        int padH = dpToPx(12);
        int padV = dpToPx(10);

        for (int i = 0; i < availableLayers.size(); i++) {
            final LayerConfig layer = availableLayers.get(i);
            boolean selected = layer.getId().equals(draftTargetLayerId);

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setClickable(true);
            row.setFocusable(true);
            row.setMinimumHeight(dpToPx(44));
            row.setPadding(padH, padV, padH, padV);
            row.setContentDescription(context.getString(R.string.action_layer_choice_desc, layer.getName()));

            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) {
                rowLp.topMargin = gapPx;
            }
            row.setLayoutParams(rowLp);

            int textColor;
            if (selected) {
                row.setBackground(makeRoundedDrawable(
                        ContextCompat.getColor(context, R.color.action_chip_layer_bg),
                        ContextCompat.getColor(context, R.color.action_chip_layer_border),
                        1.5f,
                        10
                ));
                textColor = ContextCompat.getColor(context, R.color.action_chip_layer_text);
            } else {
                row.setBackground(makeRoundedDrawable(
                        ContextCompat.getColor(context, R.color.style_sheet_bg),
                        ContextCompat.getColor(context, R.color.style_border_soft),
                        1.5f,
                        10
                ));
                textColor = ContextCompat.getColor(context, R.color.style_text_main);
            }

            TextView nameView = new TextView(context);
            nameView.setText(layer.getName());
            nameView.setTextSize(13.5f);
            nameView.setTypeface(null, Typeface.BOLD);
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            nameView.setTextColor(textColor);
            LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                    0,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    1f
            );
            nameView.setLayoutParams(nameLp);

            TextView markView = new TextView(context);
            markView.setText(selected
                    ? R.string.action_layer_selected_mark
                    : R.string.action_layer_arrow_mark);
            markView.setTextSize(14f);
            markView.setTypeface(null, Typeface.BOLD);
            markView.setTextColor(textColor);

            row.addView(nameView);
            row.addView(markView);
            row.setOnClickListener(v -> {
                draftTargetLayerId = layer.getId();
                renderLayerSwitchPanel();
            });
            listTargetLayers.addView(row);
        }
    }

    private void styleTypeOption(TextView button, boolean selected) {
        if (selected) {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.style_tonal_bg),
                    ContextCompat.getColor(context, R.color.style_primary),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.style_primary));
        } else {
            button.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.style_surface_bg),
                    ContextCompat.getColor(context, R.color.style_border_soft),
                    1.5f,
                    10
            ));
            button.setTextColor(ContextCompat.getColor(context, R.color.style_text_main));
        }
    }

    private void renderKeyPanel() {
        styleCategoryTab(tabKeyNav, draftCategory == KeyCatalog.Category.NAVIGATION);
        styleCategoryTab(tabKeyEditing, draftCategory == KeyCatalog.Category.EDITING);
        styleCategoryTab(tabKeyFunction, draftCategory == KeyCatalog.Category.FUNCTION);

        gridSpecialKeys.removeAllViews();
        List<KeyCatalog.SpecialKey> keys = KeyCatalog.getKeysByCategory(draftCategory);
        int gapPx = dpToPx(6);

        for (int i = 0; i < keys.size(); i += KEY_GRID_COLUMNS) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) {
                rowLp.topMargin = gapPx;
            }
            row.setLayoutParams(rowLp);

            for (int col = 0; col < KEY_GRID_COLUMNS; col++) {
                int index = i + col;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                );
                if (col < KEY_GRID_COLUMNS - 1) {
                    cellLp.setMarginEnd(gapPx);
                }

                if (index < keys.size()) {
                    KeyCatalog.SpecialKey key = keys.get(index);
                    TextView cell = createChoiceCell(
                            key.getShortLabel(),
                            key.getCodeName().equals(draftKeyCodeName),
                            R.color.action_chip_key_bg,
                            R.color.action_chip_key_text,
                            12f,
                            8,
                            8
                    );
                    cell.setLayoutParams(cellLp);
                    cell.setContentDescription(key.getLabel());
                    cell.setOnClickListener(v -> {
                        draftKeyCodeName = key.getCodeName();
                        renderKeyPanel();
                    });
                    row.addView(cell);
                } else {
                    View spacer = new View(context);
                    spacer.setLayoutParams(cellLp);
                    row.addView(spacer);
                }
            }
            gridSpecialKeys.addView(row);
        }
    }

    private void renderModifierPanel() {
        gridModifiers.removeAllViews();
        ModifierKey[] modifiers = ModifierKey.values();
        int gapPx = dpToPx(8);

        for (int i = 0; i < modifiers.length; i += MOD_GRID_COLUMNS) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) {
                rowLp.topMargin = gapPx;
            }
            row.setLayoutParams(rowLp);

            for (int col = 0; col < MOD_GRID_COLUMNS; col++) {
                int index = i + col;
                LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                        0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1f
                );
                if (col < MOD_GRID_COLUMNS - 1) {
                    cellLp.setMarginEnd(gapPx);
                }

                if (index < modifiers.length) {
                    ModifierKey mod = modifiers[index];
                    TextView cell = createChoiceCell(
                            mod.getLabel(),
                            mod.name().equals(draftModifierName),
                            R.color.action_chip_mod_bg,
                            R.color.action_chip_mod_text,
                            14f,
                            12,
                            10
                    );
                    cell.setLayoutParams(cellLp);
                    cell.setOnClickListener(v -> {
                        draftModifierName = mod.name();
                        renderModifierPanel();
                    });
                    row.addView(cell);
                } else {
                    View spacer = new View(context);
                    spacer.setLayoutParams(cellLp);
                    row.addView(spacer);
                }
            }
            gridModifiers.addView(row);
        }
    }

    private TextView createChoiceCell(
            String label,
            boolean selected,
            int selectedBgColorRes,
            int selectedTextColorRes,
            float textSizeSp,
            int verticalPaddingDp,
            int radiusDp
    ) {
        TextView cell = new TextView(context);
        cell.setText(label);
        cell.setTextSize(textSizeSp);
        cell.setTypeface(null, Typeface.BOLD);
        cell.setGravity(Gravity.CENTER);
        cell.setSingleLine(true);
        cell.setEllipsize(TextUtils.TruncateAt.END);
        cell.setClickable(true);
        cell.setFocusable(true);
        int padH = dpToPx(4);
        int padV = dpToPx(verticalPaddingDp);
        cell.setPadding(padH, padV, padH, padV);

        if (selected) {
            int selColor = ContextCompat.getColor(context, selectedTextColorRes);
            cell.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, selectedBgColorRes),
                    selColor,
                    1.5f,
                    radiusDp
            ));
            cell.setTextColor(selColor);
        } else {
            cell.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.style_sheet_bg),
                    ContextCompat.getColor(context, R.color.style_border_soft),
                    1f,
                    radiusDp
            ));
            cell.setTextColor(ContextCompat.getColor(context, R.color.style_text_main));
        }
        return cell;
    }

    private void styleCategoryTab(TextView tab, boolean active) {
        if (active) {
            tab.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.style_primary),
                    ContextCompat.getColor(context, R.color.style_primary),
                    1f,
                    999
            ));
            tab.setTextColor(ContextCompat.getColor(context, R.color.style_on_primary));
        } else {
            tab.setBackground(makeRoundedDrawable(
                    ContextCompat.getColor(context, R.color.style_sheet_bg),
                    ContextCompat.getColor(context, R.color.style_border_soft),
                    1f,
                    999
            ));
            tab.setTextColor(ContextCompat.getColor(context, R.color.style_text_muted));
        }
    }

    private String formatGestureLabel(GestureType gestureType) {
        if (gestureType == GestureType.CLICK) {
            return context.getString(R.string.action_gesture_click);
        }
        if (gestureType == GestureType.HOLD) {
            return context.getString(R.string.action_gesture_hold);
        }
        return context.getString(R.string.action_gesture_swipe, gestureType.name());
    }

    private GradientDrawable makeRoundedDrawable(
            int fillColor,
            int strokeColor,
            float strokeWidthDp,
            int radiusDp
    ) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dpToPx(radiusDp));
        if (strokeWidthDp > 0f && strokeColor != Color.TRANSPARENT) {
            float density = context.getResources().getDisplayMetrics().density;
            drawable.setStroke(Math.max(1, Math.round(strokeWidthDp * density)), strokeColor);
        }
        return drawable;
    }

    private int dpToPx(int dp) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }
}
