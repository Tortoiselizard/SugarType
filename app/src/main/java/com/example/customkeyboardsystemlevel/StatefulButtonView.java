package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.res.TypedArray;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.widget.Button;
import android.widget.FrameLayout;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

public class StatefulButtonView extends FrameLayout {

    public enum State {
        WORKING,
        EDITING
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
    private Button button;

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
        button = findViewById(R.id.stateful_button);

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
     * Ejecuta la acción de deslizamiento (swipe) avisando directo al teclado cuando está en modo WORKING.
     */
    public void performSwipeAction(Direction direction) {
        if (currentState == State.WORKING) {
            CustomKeyboardApp.dispatchSwipe(buttonValue, direction);
        }
    }

    public void setState(State state) {
        this.currentState = state;
        updateButtonState();
    }

    public State getState() {
        return currentState;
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
        LayerConfig baseLayer = activeLayout != null ? activeLayout.getBaseLayer() : null;
        KeyAction action = baseLayer != null
                ? baseLayer.getAction(this.buttonValue, GestureType.CLICK)
                : KeyAction.none();
        String savedText = action.getType() == ActionType.TEXT ? action.getValue() : "";
        // Si el texto guardado está vacío, usa el número de ítem por defecto
        if (savedText == null || savedText.isEmpty()) {
            savedText = this.buttonValue;
        }
        button.setText(savedText);
    }
    
    public String getButtonValue() {
        return this.buttonValue;
    }

    private void updateButtonState() {
        // Establecer la opacidad al 100% (1.0f) para ambos estados.
        button.setAlpha(1.0f); 

        if (currentState == State.EDITING) {
            // Asignar el nuevo fondo con borde.
            // Asegúrate de que este Drawable exista en res/drawable/
            button.setBackgroundResource(R.drawable.floating_button_background_editing);
        } else {
            // Volver al fondo original para el estado normal "working".
            button.setBackgroundResource(R.drawable.floating_button_background);
        }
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
