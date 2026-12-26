package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.Button;
import android.widget.FrameLayout;

import com.example.customkeyboardsystemlevel.config.ActionLabelFormatter;
import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.LayerManager;
import com.example.customkeyboardsystemlevel.config.ModifierKey;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

public class StatefulButtonView extends FrameLayout {

    public enum State {
        WORKING,
        EDITING
    }

    public enum ModifierVisualState {
        OFF,
        ACTIVE,
        LOCKED
    }
    
    // NUEVO: Enumeración para las direcciones de deslizamiento
    public enum Direction {
        UP,
        DOWN,
        LEFT,
        RIGHT,
        UP_LEFT,
        UP_RIGHT,
        DOWN_LEFT,
        DOWN_RIGHT,
        NONE
    }

    private State currentState;
    private String buttonValue; // Este es el número del ítem, no el texto
    private View contentContainer;
    private Button button;
    private DirectionalHintsOverlayView hintsOverlay;
    private ButtonStyle buttonStyle = ButtonStyle.defaultTranslucent();
    private int sizeDp = ButtonConfig.DEFAULT_SIZE_DP;
    private int dynamicWidthPx = 0;
    private boolean selectedForEditing = false;
    private ModifierKey assignedModifier = null;
    private Set<ModifierKey> secondaryModifiers = Collections.emptySet();
    private ModifierVisualState modifierVisualState = ModifierVisualState.OFF;
    private ModifierVisualState primaryModifierVisualState = ModifierVisualState.OFF;
    private boolean modifierPressed = false;
    private boolean layerSwitchAction = false;
    private boolean suggestionAction = false;
    private boolean swipeTypingModeAction = false;
    private boolean swipeTypingModeActive = false;
    private boolean voiceDictationAction = false;
    private boolean voiceDictationListening = false;
    private String currentSuggestion = "";
    private String baseLabel = "";

    private static final int EDITING_BACKGROUND_COLOR = 0xFFF0F0F0;
    private static final int EDITING_BORDER_COLOR = 0xFF4DD0E1;
    private static final int EDITING_BORDER_WIDTH_DP = 2;
    private static final int EDITING_SELECTED_BORDER_COLOR = 0xFF6750A4;
    private static final float EDITING_SELECTED_BORDER_WIDTH_DP = 3.5f;
    private static final int EDITING_TEXT_COLOR = 0xFF1C1B1F;
    private static final int EDITING_HINT_TEXT_COLOR = 0xB81C1B1F;
    private static final int WORKING_TEXT_COLOR = 0xFFFFFFFF;
    private static final int WORKING_HINT_TEXT_COLOR = 0xD4FFFFFF;
    private static final int WORKING_TEXT_SHADOW_COLOR = 0x8C000000;
    static final float WORKING_HINT_NORMAL_ALPHA = 1f;
    static final float WORKING_HINT_SWIPE_TYPING_MUTED_ALPHA = 0.35f;
    private static final int MOD_PRESSED_BACKGROUND_COLOR = 0x4000ACC1;
    private static final int MOD_PRESSED_BORDER_COLOR = 0xD14DD0E1;
    private static final int MOD_PRESSED_GLOW_COLOR = 0x594DD0E1;
    private static final float MOD_PRESSED_BORDER_WIDTH_DP = 2.5f;
    private static final int MOD_ACTIVE_BACKGROUND_COLOR = 0x5900ACC1;
    private static final int MOD_ACTIVE_BORDER_COLOR = 0xFF4DD0E1;
    private static final int MOD_ACTIVE_GLOW_COLOR = 0x8C4DD0E1;
    private static final int MOD_ACTIVE_PRESSED_BACKGROUND_COLOR = 0x8500ACC1;
    private static final int MOD_ACTIVE_PRESSED_BORDER_COLOR = 0xFF80DEEA;
    private static final int MOD_ACTIVE_PRESSED_GLOW_COLOR = 0xA64DD0E1;
    private static final int MOD_LOCKED_BACKGROUND_COLOR = 0xEB0097A7;
    private static final int MOD_LOCKED_BORDER_COLOR = 0xFF80DEEA;
    private static final int MOD_LOCKED_GLOW_COLOR = 0xB300BCD4;
    private static final int MOD_LOCKED_PRESSED_BACKGROUND_COLOR = 0xFA0097A7;
    private static final int MOD_LOCKED_PRESSED_BORDER_COLOR = 0xFFB2EBF2;
    private static final int MOD_LOCKED_PRESSED_GLOW_COLOR = 0xD900BCD4;
    private static final float MOD_BORDER_WIDTH_DP = 3f;
    private static final int MOD_GLOW_INSET_DP = 3;
    private static final int MOD_PRESSED_GLOW_INSET_DP = 4;
    private static final int LAYER_SWITCH_BACKGROUND_COLOR = 0xDBD97706;
    private static final int LAYER_SWITCH_BORDER_COLOR = 0xD9FEF3C7;
    private static final int LAYER_SWITCH_BORDER_WIDTH_DP = 2;
    private static final float MIN_TEXT_SIZE_SP = 12f;
    private static final float MAX_TEXT_SIZE_SP = 36f;
    private static final float TEXT_SIZE_RATIO = 0.4f;
    private static final float HINTS_MIN_TEXT_SIZE_SP = 10.5f;
    private static final float HINTS_MAX_TEXT_SIZE_SP = 32f;
    private static final float HINTS_TEXT_SIZE_RATIO = 0.33f;
    private static final float MOD_MIN_TEXT_SIZE_SP = 10f;
    private static final float MOD_MAX_TEXT_SIZE_SP = 18f;
    private static final float MOD_TEXT_SIZE_RATIO = 0.24f;

    // Constante para el desplazamiento en DP
    private static final int MOVE_DOWN_DP = 10;
    
    // Variable para almacenar el desplazamiento en píxeles (calculado una vez)
    private float moveDownPx;

    public StatefulButtonView(Context context, AttributeSet attrs) {
        super(context, attrs);
        // Calcula la conversión aquí para asegurarte de que moveDownPx esté inicializado
        moveDownPx = dpToPx(context, MOVE_DOWN_DP);
        init(context, attrs);
    }

    public StatefulButtonView(Context context, String buttonValue, State initialState) {
        super(context);
        this.buttonValue = buttonValue;
        this.currentState = initialState;
        // Calcula la conversión aquí para asegurarte de que moveDownPx esté inicializado
        moveDownPx = dpToPx(context, MOVE_DOWN_DP);
        init(context, null);
    }

    private void init(Context context, AttributeSet attrs) {
        LayoutInflater.from(context).inflate(R.layout.stateful_button_layout, this, true);
        contentContainer = findViewById(R.id.stateful_button_content);
        button = findViewById(R.id.stateful_button);
        hintsOverlay = findViewById(R.id.stateful_button_hints);
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        setHapticFeedbackEnabled(true);

        if (attrs != null) {
            TypedArray a = context.getTheme().obtainStyledAttributes(
                    attrs,
                    R.styleable.StatefulButtonView,
                    0, 0);

            try {
                int stateIndex = a.getInt(R.styleable.StatefulButtonView_state, 0);
                currentState = State.values()[stateIndex];
                buttonValue = a.getString(R.styleable.StatefulButtonView_buttonValue);
            } finally {
                a.recycle();
            }
        }

        applySize();
        updateButtonState();
        // MODIFICACIÓN: Ya no se establece el texto del botón aquí. Se usará el nuevo método setButtonText.
        // button.setText(buttonValue);

        // MODIFICADO: Se elimina el OnClickListener. 
        // La acción de clic ahora se gestionará desde el FloatingButtonService.
        // Se puede dejar el botón 'clickable' para accesibilidad, pero se debe asegurar que
        // no consuma el evento 'ACTION_DOWN' si es posible, o que el Listener esté en el FrameLayout padre.
    }
    
    /**
     * Ejecuta la acción de clic avisando directo al teclado cuando está en modo WORKING.
     */
    public void performClickAction() {
        switch (currentState) {
            case WORKING:
                CustomKeyboardApp.dispatchClick(buttonValue);
                break;
            case EDITING:
                // Acción para el estado "editing"
                // Tocar no hace nada en edición; el arrastre lo maneja otra parte.
                break;
        }
    }
    
    /**
     * Ejecuta la acción de mantener presionado (hold) avisando directo al teclado cuando está en modo WORKING.
     */
    public void performHoldAction() {
        if (currentState == State.WORKING) {
            CustomKeyboardApp.dispatchHold(buttonValue);
        }
    }

    /**
     * Ejecuta la acción de deslizamiento (swipe) avisando directo al teclado cuando está en modo WORKING.
     */
    public void performSwipeAction(Direction direction) {
        if (currentState == State.WORKING) {
            CustomKeyboardApp.dispatchSwipe(buttonValue, direction);
        }
    }

    /**
     * Fija en vivo el modificador asignado (LOCKED / FIJO) al mantenerlo presionado en WORKING.
     */
    public void performModifierLockAction() {
        if (currentState == State.WORKING && assignedModifier != null) {
            CustomKeyboardApp.dispatchModifierLock(buttonValue);
        }
    }

    /**
     * Fija en vivo el modificador asignado a una dirección (LOCKED / FIJO)
     * al deslizar hacia esa dirección y mantener presionado en WORKING (SUG-76).
     */
    public void performSwipeModifierLockAction(Direction direction) {
        if (currentState == State.WORKING && direction != null && direction != Direction.NONE) {
            CustomKeyboardApp.dispatchSwipeModifierLock(buttonValue, direction);
        }
    }

    public void setState(State state) {
        this.currentState = state;
        if (state != State.EDITING) {
            this.selectedForEditing = false;
        }
        if (state != State.WORKING) {
            this.modifierPressed = false;
        }
        updateButtonState();
        applyTextPresentation();
        applySize();
        updateButtonLabel();
    }

    public State getState() {
        return currentState;
    }

    public void setSizeDp(int sizeDp) {
        this.sizeDp = ButtonConfig.clampSizeDp(sizeDp);
        applySize();
        if (suggestionAction) {
            updateButtonState();
        }
    }

    public int getSizeDp() {
        return sizeDp;
    }

    public void setDynamicWidthPx(int widthPx) {
        int next = Math.max(0, widthPx);
        if (this.dynamicWidthPx == next) {
            return;
        }
        this.dynamicWidthPx = next;
        applySize();
    }

    public int getDynamicWidthPx() {
        return dynamicWidthPx;
    }

    public int getBaseWidthPx() {
        int widthDp = SuggestionDisplayPolicy.calculateButtonWidthDp(sizeDp, suggestionAction);
        return Math.round(dpToPx(getContext(), widthDp));
    }

    public int getBaseHeightPx() {
        return Math.round(dpToPx(getContext(), sizeDp));
    }

    public int getCurrentWidthPx() {
        if (SuggestionDisplayPolicy.shouldUseSuggestionPresentation(
                suggestionAction,
                currentState == State.EDITING
        ) && dynamicWidthPx > 0) {
            return dynamicWidthPx;
        }
        return getBaseWidthPx();
    }

    public float measureSuggestionTextWidthPx(String text) {
        if (button == null || text == null || text.isEmpty()) {
            return 0f;
        }
        return button.getPaint().measureText(text);
    }

    public void setSelectedForEditing(boolean selected) {
        this.selectedForEditing = selected;
        updateButtonState();
    }

    public boolean isSelectedForEditing() {
        return currentState == State.EDITING && selectedForEditing;
    }

    public ModifierKey getAssignedModifier() {
        return assignedModifier;
    }

    public Set<ModifierKey> getSecondaryModifiers() {
        return secondaryModifiers;
    }

    public boolean hasAnyModifier() {
        return assignedModifier != null || !secondaryModifiers.isEmpty();
    }

    public void setModifierVisualState(ModifierVisualState state) {
        ModifierVisualState next = state != null ? state : ModifierVisualState.OFF;
        ModifierVisualState nextPrimary = assignedModifier != null ? next : ModifierVisualState.OFF;
        setModifierVisualStates(next, nextPrimary);
    }

    public void setModifierVisualStates(
            ModifierVisualState overallState,
            ModifierVisualState primaryState
    ) {
        ModifierVisualState nextOverall = overallState != null ? overallState : ModifierVisualState.OFF;
        ModifierVisualState nextPrimary = (assignedModifier != null && primaryState != null)
                ? primaryState
                : ModifierVisualState.OFF;
        if (this.modifierVisualState == nextOverall
                && this.primaryModifierVisualState == nextPrimary) {
            return;
        }
        this.modifierVisualState = nextOverall;
        this.primaryModifierVisualState = nextPrimary;
        updateButtonState();
        updateButtonLabel();
    }

    public ModifierVisualState getModifierVisualState() {
        return modifierVisualState;
    }

    public ModifierVisualState getPrimaryModifierVisualState() {
        return primaryModifierVisualState;
    }

    /**
     * Activa o desactiva el brillo de presión en vivo únicamente en teclas modificadoras
     * en modo WORKING. En teclas normales o en EDITING se ignora por completo.
     */
    public void setModifierPressed(boolean pressed) {
        boolean effective = pressed && assignedModifier != null && currentState == State.WORKING;
        if (this.modifierPressed == effective) {
            return;
        }
        this.modifierPressed = effective;
        updateButtonState();
    }

    public boolean isModifierPressed() {
        return modifierPressed;
    }

    public boolean isSuggestionAction() {
        return suggestionAction;
    }

    public boolean hasSwipeTypingModeAction() {
        return swipeTypingModeAction;
    }

    public boolean isSwipeTypingModeActive() {
        return swipeTypingModeActive;
    }

    /**
     * Activa o desactiva el modo trazo en este botón: ilumina estilo SUG-72 si tiene asignada
     * la acción «Modo trazo» y atenúa las mini-etiquetas direccionales en todas las teclas
     * únicamente en modo WORKING (nunca en EDITING).
     */
    public void setSwipeTypingModeActive(boolean active) {
        if (this.swipeTypingModeActive == active) {
            return;
        }
        this.swipeTypingModeActive = active;
        updateButtonState();
    }

    public boolean hasVoiceDictationAction() {
        return voiceDictationAction;
    }

    public boolean isVoiceDictationListening() {
        return voiceDictationListening;
    }

    /**
     * Activa o desactiva el brillo de escucha de dictado por voz cuando el botón tiene
     * asignada la acción {@code VOICE_DICTATION} en modo WORKING (nunca en EDITING).
     */
    public void setVoiceDictationListening(boolean listening) {
        if (this.voiceDictationListening == listening) {
            return;
        }
        this.voiceDictationListening = listening;
        updateButtonState();
    }

    static float resolveHintsAlpha(boolean swipeTypingModeActive, boolean isEditing) {
        return (swipeTypingModeActive && !isEditing)
                ? WORKING_HINT_SWIPE_TYPING_MUTED_ALPHA
                : WORKING_HINT_NORMAL_ALPHA;
    }

    /**
     * Actualiza la palabra sugerida en memoria y repinta solo si este botón es de tipo
     * «Sugerencia» en modo WORKING y el texto cambió (sin recrear vistas ni tocar WindowManager).
     */
    public void setSuggestionText(String suggestion) {
        String next = suggestion != null ? suggestion : "";
        if (next.equals(this.currentSuggestion)) {
            return;
        }
        this.currentSuggestion = next;
        if (SuggestionDisplayPolicy.shouldUseSuggestionPresentation(
                suggestionAction,
                currentState == State.EDITING
        )) {
            applyTextSize();
            updateButtonLabel();
        }
    }

    private void applySize() {
        if (button == null) {
            return;
        }
        int heightPx = getBaseHeightPx();
        int widthPx = getCurrentWidthPx();
        ViewGroup.LayoutParams lp = button.getLayoutParams();
        if (lp != null) {
            lp.width = widthPx;
            lp.height = heightPx;
            button.setLayoutParams(lp);
        }
        if (hintsOverlay != null) {
            ViewGroup.LayoutParams hintLp = hintsOverlay.getLayoutParams();
            if (hintLp != null) {
                hintLp.width = widthPx;
                hintLp.height = heightPx;
                hintsOverlay.setLayoutParams(hintLp);
            }
        }
        applyTextSize();
        requestLayout();
    }

    private void applyTextPresentation() {
        if (button == null) {
            return;
        }
        int horizontalPaddingDp = SuggestionDisplayPolicy.calculateHorizontalPaddingDp(suggestionAction);
        int horizontalPaddingPx = horizontalPaddingDp > 0
                ? Math.round(dpToPx(getContext(), horizontalPaddingDp))
                : 0;
        if (SuggestionDisplayPolicy.shouldUseSuggestionPresentation(
                suggestionAction,
                currentState == State.EDITING
        )) {
            button.setSingleLine(true);
            button.setMaxLines(1);
            button.setEllipsize(TextUtils.TruncateAt.END);
            button.setPadding(horizontalPaddingPx, 0, horizontalPaddingPx, 0);
        } else {
            button.setSingleLine(false);
            button.setMaxLines(Integer.MAX_VALUE);
            button.setEllipsize(null);
            button.setPadding(horizontalPaddingPx, 0, horizontalPaddingPx, 0);
        }
    }

    private void applyTextSize() {
        if (button == null) {
            return;
        }
        if (SuggestionDisplayPolicy.shouldUseSuggestionPresentation(
                suggestionAction,
                currentState == State.EDITING
        )) {
            float textSizeSp = SuggestionDisplayPolicy.calculateDynamicSuggestionTextSizeSp(sizeDp);
            button.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
            return;
        }
        boolean useCompactSize = assignedModifier != null
                || (baseLabel != null && baseLabel.length() > 2);
        float textSizeSp;
        if (useCompactSize) {
            textSizeSp = Math.max(
                    MOD_MIN_TEXT_SIZE_SP,
                    Math.min(MOD_MAX_TEXT_SIZE_SP, Math.round(sizeDp * MOD_TEXT_SIZE_RATIO))
            );
        } else if (hintsOverlay != null && hintsOverlay.hasHints()) {
            textSizeSp = Math.max(
                    HINTS_MIN_TEXT_SIZE_SP,
                    Math.min(HINTS_MAX_TEXT_SIZE_SP, Math.round(sizeDp * HINTS_TEXT_SIZE_RATIO))
            );
        } else {
            textSizeSp = Math.max(
                    MIN_TEXT_SIZE_SP,
                    Math.min(MAX_TEXT_SIZE_SP, Math.round(sizeDp * TEXT_SIZE_RATIO))
            );
        }
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp);
    }

    public void applyStyle(ButtonStyle style) {
        this.buttonStyle = style != null ? style.copy() : ButtonStyle.defaultTranslucent();
        updateButtonState();
    }

    public ButtonStyle getAppliedStyle() {
        return buttonStyle;
    }

    // MODIFICACIÓN: Método obsoleto. El texto debe cargarse con setButtonTextFromPrefs.
    // public void setButtonValue(String value) {
    //     this.buttonValue = value;
    //     button.setText(value);
    // }
    
    // Método para establecer el texto del botón leyendo desde el repositorio de configuración
    public void setButtonTextFromPrefs() {
        KeyboardConfigRepository repository = new KeyboardConfigRepository(getContext());
        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                config,
                KeyboardConfigRepository.resolveOrientation(getContext())
        );
        refreshForLayer(activeLayout, null);
    }

    /**
     * Actualiza la etiqueta y metadatos visuales del botón para la capa activa
     * sin recrear la vista ni tocar WindowManager (SUG-50).
     */
    public void refreshForLayer(KeyboardLayoutConfig activeLayout, String layerId) {
        LayerConfig layer = LayerManager.resolveLayer(activeLayout, layerId);
        KeyAction action = layer != null
                ? layer.getAction(this.buttonValue, GestureType.CLICK)
                : KeyAction.none();
        if (action.getType() == ActionType.MODIFIER) {
            this.assignedModifier = ModifierKey.findByName(action.getValue());
        } else {
            this.assignedModifier = null;
            this.primaryModifierVisualState = ModifierVisualState.OFF;
        }
        this.secondaryModifiers = ModifierVisualPolicy.extractSecondaryModifiers(layer, this.buttonValue);
        if (!hasAnyModifier()) {
            this.modifierVisualState = ModifierVisualState.OFF;
            this.primaryModifierVisualState = ModifierVisualState.OFF;
        }
        this.modifierPressed = false;
        this.layerSwitchAction = action.getType() == ActionType.LAYER_SWITCH
                && activeLayout != null
                && activeLayout.findLayerById(action.getValue()) != null;
        this.suggestionAction = action.getType() == ActionType.SUGGESTION;
        this.swipeTypingModeAction = SwipeTypingPolicy.hasSwipeTypingModeAction(layer, this.buttonValue);
        this.voiceDictationAction = VoiceDictationPolicy.hasVoiceDictationAction(layer, this.buttonValue);
        this.baseLabel = ActionLabelFormatter.formatButtonLabel(action, this.buttonValue, activeLayout);
        if (hintsOverlay != null) {
            Map<GestureType, String> directionalHints = new EnumMap<>(GestureType.class);
            if (layer != null) {
                for (GestureType direction : GestureType.DIRECTIONS) {
                    KeyAction dirAction = layer.getAction(this.buttonValue, direction);
                    String hint = ActionLabelFormatter.formatDirectionalHintLabel(dirAction, activeLayout);
                    if (!hint.isEmpty()) {
                        directionalHints.put(direction, hint);
                    }
                }
            }
            hintsOverlay.setHints(directionalHints);
        }
        applyTextPresentation();
        applySize();
        updateButtonLabel();
        updateButtonState();
    }
    
    public void setButtonText(String text) {
        this.baseLabel = text != null ? text : "";
        updateButtonLabel();
    }

    private void updateButtonLabel() {
        if (button == null) {
            return;
        }
        if (SuggestionDisplayPolicy.shouldUseSuggestionPresentation(
                suggestionAction,
                currentState == State.EDITING
        )) {
            button.setText(SuggestionDisplayPolicy.resolveDisplayText(
                    true,
                    false,
                    baseLabel,
                    currentSuggestion
            ));
            return;
        }
        String label = baseLabel != null ? baseLabel : "";
        if (assignedModifier != null && currentState == State.WORKING) {
            String badge = null;
            float badgeScale = 0.62f;
            if (primaryModifierVisualState == ModifierVisualState.ACTIVE) {
                badge = "1x";
            } else if (primaryModifierVisualState == ModifierVisualState.LOCKED) {
                badge = "FIJO";
                badgeScale = 0.56f;
            }
            if (badge != null) {
                String combined = label + "\n" + badge;
                SpannableString span = new SpannableString(combined);
                span.setSpan(
                        new RelativeSizeSpan(badgeScale),
                        label.length() + 1,
                        combined.length(),
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                );
                button.setText(span);
                return;
            }
        }
        button.setText(label);
    }

    public String getButtonValue() {
        return this.buttonValue;
    }

    public interface EnterCondition {
        boolean shouldStart();
    }

    private Runnable pendingEnterRunnable = null;
    private ViewTreeObserver.OnPreDrawListener pendingEnterPreDrawListener = null;
    private View pendingEnterPreDrawTarget = null;

    private View animationTarget() {
        return contentContainer != null ? contentContainer : this;
    }

    private void centerAnimationPivot(View target) {
        if (target.getWidth() > 0) {
            target.setPivotX(target.getWidth() / 2f);
        }
        if (target.getHeight() > 0) {
            target.setPivotY(target.getHeight() / 2f);
        }
    }

    private void cancelPendingEnterAnimation() {
        if (pendingEnterRunnable != null) {
            View target = animationTarget();
            target.removeCallbacks(pendingEnterRunnable);
            removeCallbacks(pendingEnterRunnable);
            pendingEnterRunnable = null;
        }
        if (pendingEnterPreDrawListener != null) {
            View observed = pendingEnterPreDrawTarget != null ? pendingEnterPreDrawTarget : animationTarget();
            ViewTreeObserver observer = observed.getViewTreeObserver();
            if (observer != null && observer.isAlive()) {
                observer.removeOnPreDrawListener(pendingEnterPreDrawListener);
            }
            pendingEnterPreDrawListener = null;
            pendingEnterPreDrawTarget = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        cancelPendingEnterAnimation();
        super.onDetachedFromWindow();
    }

    public void resetAnimationState() {
        cancelPendingEnterAnimation();
        View target = animationTarget();
        target.animate().cancel();
        target.animate().setListener(null);
        target.setAlpha(ButtonAnimationPolicy.ENTER_END_ALPHA);
        target.setScaleX(ButtonAnimationPolicy.ENTER_END_SCALE);
        target.setScaleY(ButtonAnimationPolicy.ENTER_END_SCALE);
    }

    public void prepareForEnterAnimation() {
        cancelPendingEnterAnimation();
        View target = animationTarget();
        target.animate().cancel();
        target.animate().setListener(null);
        centerAnimationPivot(target);
        target.setAlpha(ButtonAnimationPolicy.ENTER_START_ALPHA);
        target.setScaleX(ButtonAnimationPolicy.ENTER_START_SCALE);
        target.setScaleY(ButtonAnimationPolicy.ENTER_START_SCALE);
    }

    public void scheduleEnterAnimation(final EnterCondition shouldStart) {
        cancelPendingEnterAnimation();
        final View target = animationTarget();
        if (target.isLaidOut() && target.getWidth() > 0 && target.getHeight() > 0) {
            pendingEnterRunnable = () -> {
                pendingEnterRunnable = null;
                if (shouldStart != null && !shouldStart.shouldStart()) {
                    return;
                }
                animateEnter();
            };
            target.postOnAnimation(pendingEnterRunnable);
            return;
        }

        ViewTreeObserver observer = target.getViewTreeObserver();
        if (observer != null && observer.isAlive()) {
            pendingEnterPreDrawTarget = target;
            pendingEnterPreDrawListener = new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    ViewTreeObserver currentObserver = target.getViewTreeObserver();
                    if (currentObserver != null && currentObserver.isAlive()) {
                        currentObserver.removeOnPreDrawListener(this);
                    }
                    if (pendingEnterPreDrawListener == this) {
                        pendingEnterPreDrawListener = null;
                        pendingEnterPreDrawTarget = null;
                    }
                    if (shouldStart != null && !shouldStart.shouldStart()) {
                        return true;
                    }
                    pendingEnterRunnable = () -> {
                        pendingEnterRunnable = null;
                        if (shouldStart != null && !shouldStart.shouldStart()) {
                            return;
                        }
                        animateEnter();
                    };
                    target.postOnAnimation(pendingEnterRunnable);
                    return true;
                }
            };
            observer.addOnPreDrawListener(pendingEnterPreDrawListener);
        } else {
            pendingEnterRunnable = () -> {
                pendingEnterRunnable = null;
                if (shouldStart != null && !shouldStart.shouldStart()) {
                    return;
                }
                animateEnter();
            };
            target.postOnAnimation(pendingEnterRunnable);
        }
    }

    public void animateEnter() {
        cancelPendingEnterAnimation();
        View target = animationTarget();
        target.animate().cancel();
        centerAnimationPivot(target);
        target.animate()
                .setListener(null)
                .alpha(ButtonAnimationPolicy.ENTER_END_ALPHA)
                .scaleX(ButtonAnimationPolicy.ENTER_END_SCALE)
                .scaleY(ButtonAnimationPolicy.ENTER_END_SCALE)
                .setDuration(ButtonAnimationPolicy.ENTER_DURATION_MS)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .start();
    }

    public void animateExit(Runnable onEnd) {
        cancelPendingEnterAnimation();
        View target = animationTarget();
        target.animate().cancel();
        centerAnimationPivot(target);
        target.animate()
                .setListener(null)
                .alpha(ButtonAnimationPolicy.EXIT_END_ALPHA)
                .scaleX(ButtonAnimationPolicy.EXIT_END_SCALE)
                .scaleY(ButtonAnimationPolicy.EXIT_END_SCALE)
                .setDuration(ButtonAnimationPolicy.EXIT_DURATION_MS)
                .setInterpolator(new AccelerateDecelerateInterpolator())
                .withEndAction(onEnd)
                .start();
    }

    private void updateButtonState() {
        // Mantener el texto legible al 100% incluso cuando el fondo sea muy traslúcido.
        button.setAlpha(1.0f);
        float density = getResources().getDisplayMetrics().density;

        GradientDrawable background = new GradientDrawable();
        applyButtonShape(background, density, 0);

        boolean hasModifier = hasAnyModifier();

        if (currentState == State.EDITING) {
            background.setColor(EDITING_BACKGROUND_COLOR);
            if (selectedForEditing) {
                int strokePx = Math.max(1, Math.round(EDITING_SELECTED_BORDER_WIDTH_DP * density));
                background.setStroke(strokePx, EDITING_SELECTED_BORDER_COLOR);
                button.setElevation(4f * density);
            } else {
                int strokePx = ButtonStyle.borderWidthToPx(EDITING_BORDER_WIDTH_DP, density);
                background.setStroke(strokePx, EDITING_BORDER_COLOR);
                button.setElevation(2f * density);
            }
            button.setTextColor(EDITING_TEXT_COLOR);
            button.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            button.setBackground(background);
        } else if (assignedModifier != null && modifierVisualState == ModifierVisualState.LOCKED && modifierPressed) {
            button.setBackground(buildModifierDrawable(
                    MOD_LOCKED_PRESSED_BACKGROUND_COLOR,
                    MOD_LOCKED_PRESSED_BORDER_COLOR,
                    MOD_LOCKED_PRESSED_GLOW_COLOR,
                    MOD_BORDER_WIDTH_DP,
                    MOD_PRESSED_GLOW_INSET_DP,
                    density
            ));
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
        } else if (hasModifier && modifierVisualState == ModifierVisualState.LOCKED) {
            button.setBackground(buildModifierDrawable(
                    MOD_LOCKED_BACKGROUND_COLOR,
                    MOD_LOCKED_BORDER_COLOR,
                    MOD_LOCKED_GLOW_COLOR,
                    MOD_BORDER_WIDTH_DP,
                    MOD_GLOW_INSET_DP,
                    density
            ));
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
        } else if (assignedModifier != null && modifierVisualState == ModifierVisualState.ACTIVE && modifierPressed) {
            button.setBackground(buildModifierDrawable(
                    MOD_ACTIVE_PRESSED_BACKGROUND_COLOR,
                    MOD_ACTIVE_PRESSED_BORDER_COLOR,
                    MOD_ACTIVE_PRESSED_GLOW_COLOR,
                    MOD_BORDER_WIDTH_DP,
                    MOD_PRESSED_GLOW_INSET_DP,
                    density
            ));
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
        } else if (hasModifier && modifierVisualState == ModifierVisualState.ACTIVE) {
            button.setBackground(buildModifierDrawable(
                    MOD_ACTIVE_BACKGROUND_COLOR,
                    MOD_ACTIVE_BORDER_COLOR,
                    MOD_ACTIVE_GLOW_COLOR,
                    MOD_BORDER_WIDTH_DP,
                    MOD_GLOW_INSET_DP,
                    density
            ));
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
        } else if (assignedModifier != null && modifierPressed) {
            button.setBackground(buildModifierDrawable(
                    MOD_PRESSED_BACKGROUND_COLOR,
                    MOD_PRESSED_BORDER_COLOR,
                    MOD_PRESSED_GLOW_COLOR,
                    MOD_PRESSED_BORDER_WIDTH_DP,
                    MOD_GLOW_INSET_DP,
                    density
            ));
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
        } else if (SwipeTypingPolicy.shouldHighlightButton(
                swipeTypingModeAction,
                swipeTypingModeActive,
                currentState == State.EDITING
        ) || VoiceDictationPolicy.shouldHighlightButton(
                voiceDictationAction,
                voiceDictationListening,
                currentState == State.EDITING
        )) {
            button.setBackground(buildModifierDrawable(
                    MOD_LOCKED_BACKGROUND_COLOR,
                    MOD_LOCKED_BORDER_COLOR,
                    MOD_LOCKED_GLOW_COLOR,
                    MOD_BORDER_WIDTH_DP,
                    MOD_GLOW_INSET_DP,
                    density
            ));
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
        } else if (layerSwitchAction) {
            background.setColor(LAYER_SWITCH_BACKGROUND_COLOR);
            int strokePx = ButtonStyle.borderWidthToPx(LAYER_SWITCH_BORDER_WIDTH_DP, density);
            if (strokePx > 0) {
                background.setStroke(strokePx, LAYER_SWITCH_BORDER_COLOR);
            }
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
            button.setBackground(background);
        } else {
            ButtonStyle effectiveStyle = buttonStyle != null
                    ? buttonStyle
                    : ButtonStyle.defaultTranslucent();
            background.setColor(effectiveStyle.getBackgroundArgb());
            int strokePx = ButtonStyle.borderWidthToPx(effectiveStyle.getBorderWidthDp(), density);
            if (strokePx > 0) {
                background.setStroke(strokePx, effectiveStyle.getBorderArgb());
            }
            button.setTextColor(WORKING_TEXT_COLOR);
            button.setShadowLayer(2f * density, 0f, 1f * density, WORKING_TEXT_SHADOW_COLOR);
            button.setElevation(0f);
            button.setBackground(background);
        }

        if (hintsOverlay != null) {
            boolean isEditing = currentState == State.EDITING;
            if (isEditing) {
                hintsOverlay.setHintStyle(EDITING_HINT_TEXT_COLOR, false, Color.TRANSPARENT);
            } else {
                hintsOverlay.setHintStyle(WORKING_HINT_TEXT_COLOR, true, WORKING_TEXT_SHADOW_COLOR);
            }
            hintsOverlay.setAlpha(resolveHintsAlpha(swipeTypingModeActive, isEditing));
            hintsOverlay.setElevation(button.getElevation() + 1f);
        }
    }

    private void applyButtonShape(GradientDrawable drawable, float density, int insetPx) {
        if (suggestionAction) {
            drawable.setShape(GradientDrawable.RECTANGLE);
            float effectiveHeightPx = Math.max(0f, (sizeDp * density) - (2f * insetPx));
            drawable.setCornerRadius(
                    SuggestionDisplayPolicy.calculateCapsuleCornerRadius(effectiveHeightPx)
            );
        } else {
            drawable.setShape(GradientDrawable.OVAL);
        }
    }

    private Drawable buildModifierDrawable(
            int fillColor,
            int borderColor,
            int glowColor,
            float borderWidthDp,
            int glowInsetDp,
            float density
    ) {
        int insetPx = Math.max(1, Math.round(glowInsetDp * density));

        GradientDrawable glow = new GradientDrawable();
        applyButtonShape(glow, density, 0);
        glow.setColor(glowColor);

        GradientDrawable circle = new GradientDrawable();
        applyButtonShape(circle, density, insetPx);
        circle.setColor(fillColor);
        int strokePx = Math.max(1, Math.round(borderWidthDp * density));
        circle.setStroke(strokePx, borderColor);

        LayerDrawable layers = new LayerDrawable(new Drawable[]{glow, circle});
        layers.setLayerInset(1, insetPx, insetPx, insetPx, insetPx);
        return layers;
    }
    
    /**
     * Convierte DP a Píxeles usando TypedValue.
     * Este es el método recomendado por Android para la conversión de unidades.
     * * @param context El Context.
     * @param dp La dimensión en Density-independent Pixels (DP).
     * @return La dimensión convertida en píxeles.
     */
    private float dpToPx(Context context, int dp) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, 
                (float) dp, 
                context.getResources().getDisplayMetrics()
        );
    }
}
