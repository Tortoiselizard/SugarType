package com.example.customkeyboardsystemlevel;

import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.IBinder;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;
import android.widget.LinearLayout;

import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;

import java.io.FileDescriptor;
import java.io.PrintWriter;
import java.util.ArrayList;

public class FloatingButtonService extends Service {

    public static final String ACTION_SHOW = "com.example.customkeyboardsystemlevel.ACTION_SHOW";
    public static final String ACTION_HIDE = "com.example.customkeyboardsystemlevel.ACTION_HIDE";

    private static final class FloatingButtonEntry {
        final StatefulButtonView view;
        final WindowManager.LayoutParams params;

        FloatingButtonEntry(StatefulButtonView view, WindowManager.LayoutParams params) {
            this.view = view;
            this.params = params;
        }
    }

    private WindowManager windowManager;

    // Lista para rastrear cada vista flotante junto con sus parámetros de ventana.
    private final ArrayList<FloatingButtonEntry> floatingButtons = new ArrayList<>();
    private ArrayList<Integer> currentItems = null;
    private boolean buttonsVisible = false;
    private int viewCreationCount = 0;
    
    private DataUpdateReceiver dataUpdateReceiver;
    // NUEVO: Receiver para la actualización del texto
    private TextUpdateReceiver textUpdateReceiver; 
    
    // Para almacenar el estado actual (WORKING o EDITING)
    private StatefulButtonView.State currentButtonState = StatefulButtonView.State.WORKING;
    private KeyboardConfigRepository configRepository;

    // Posición inicial por defecto si no se encuentra ninguna guardada.
    private static final int DEFAULT_INITIAL_X = 0;
    private static final int DEFAULT_INITIAL_Y_OFFSET = 100;
    
    // Constantes para la detección de gestos (en dp, independientes de la densidad de pantalla)
    private static final float SWIPE_MIN_DISTANCE_DP = 36f; // Mínima distancia para considerarlo un deslizamiento
    private static final float DRAG_MAX_DISTANCE_DP = 36f; // Máxima distancia permitida para un click o arrastre en modo WORKING (evita mover el botón accidentalmente)

    // Umbrales de gestos calculados en píxeles reales para la pantalla actual
    private float swipeMinDistancePx;
    private float dragMaxDistancePx;
    private int touchSlopPx;

    public FloatingButtonService() {
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        configRepository = new KeyboardConfigRepository(this);
        updateGestureThresholds();

        dataUpdateReceiver = new DataUpdateReceiver();
        LocalBroadcastManager.getInstance(this).registerReceiver(
                dataUpdateReceiver, new IntentFilter(MainActivity.ACTION_DATA_UPDATE));
        
        // *** NUEVA MODIFICACIÓN: Registrar el TextUpdateReceiver ***
        textUpdateReceiver = new TextUpdateReceiver();
        LocalBroadcastManager.getInstance(this).registerReceiver(
            textUpdateReceiver, new IntentFilter(MyAdapter.ACTION_TEXT_UPDATE));
        // ***********************************************************
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateGestureThresholds();
    }

    private void updateGestureThresholds() {
        float density = getResources().getDisplayMetrics().density;
        swipeMinDistancePx = SWIPE_MIN_DISTANCE_DP * density;
        dragMaxDistancePx = DRAG_MAX_DISTANCE_DP * density;
        touchSlopPx = ViewConfiguration.get(this).getScaledTouchSlop();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_HIDE.equals(action)) {
                hideButtons();
                return START_NOT_STICKY;
            }

            // Leer el estado del Intent y actualizar la variable de clase
            if (intent.hasExtra(MainActivity.INITIAL_STATE_KEY)) {
                int stateIndex = intent.getIntExtra(MainActivity.INITIAL_STATE_KEY, MainActivity.STATE_WORKING_VALUE);
                StatefulButtonView.State[] states = StatefulButtonView.State.values();
                if (stateIndex >= 0 && stateIndex < states.length) {
                    this.currentButtonState = states[stateIndex];
                }
            }

            if (intent.hasExtra(MainActivity.DATA_LIST_KEY)) {
                ArrayList<Integer> dataList = intent.getIntegerArrayListExtra(MainActivity.DATA_LIST_KEY);
                if (dataList != null) {
                    showButtons(dataList);
                }
            }
        }
        return START_NOT_STICKY;
    }

    private int flagsForState(StatefulButtonView.State state, boolean visible) {
        int flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE;
        if (!visible) {
            return flags | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        }
        if (state == StatefulButtonView.State.WORKING) {
            flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        }
        return flags;
    }

    private ButtonStyle resolveButtonStyle(KeyboardLayoutConfig activeLayout, String buttonId) {
        if (activeLayout == null) {
            return ButtonStyle.defaultTranslucent();
        }
        return activeLayout.resolveStyle(activeLayout.findButtonById(buttonId));
    }

    private void showButtons(ArrayList<Integer> items) {
        if (!floatingButtons.isEmpty() && items.equals(currentItems)) {
            KeyboardConfig config = configRepository.load();
            KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                    config,
                    KeyboardConfigRepository.resolveOrientation(this)
            );
            for (FloatingButtonEntry entry : floatingButtons) {
                entry.view.setState(currentButtonState);
                entry.view.applyStyle(resolveButtonStyle(activeLayout, entry.view.getButtonValue()));
                entry.view.setButtonTextFromPrefs();
                entry.params.flags = flagsForState(currentButtonState, true);
                entry.view.setVisibility(View.VISIBLE);
                if (entry.view.getParent() != null) {
                    windowManager.updateViewLayout(entry.view, entry.params);
                }
            }
            buttonsVisible = true;
            return;
        }
        updateButtons(items);
    }

    private void hideButtons() {
        buttonsVisible = false;
        EstadoPrueba.limpiar();
        if (floatingButtons.isEmpty()) {
            stopSelf();
            return;
        }
        for (FloatingButtonEntry entry : floatingButtons) {
            entry.view.setVisibility(View.GONE);
            entry.params.flags = flagsForState(currentButtonState, false);
            if (entry.view.getParent() != null) {
                windowManager.updateViewLayout(entry.view, entry.params);
            }
        }
    }

    private void removeAllFloatingViews() {
        for (FloatingButtonEntry entry : floatingButtons) {
            if (entry.view != null && entry.view.getParent() != null) {
                windowManager.removeView(entry.view);
            }
        }
        floatingButtons.clear();
        currentItems = null;
    }

    /**
     * MODIFICADO: Ahora crea instancias de StatefulButtonView, carga su posición
     * guardada, *carga el texto asociado* y añade cada una como una ventana flotante
     * separada al WindowManager.
     */
    private void updateButtons(ArrayList<Integer> items) {
        // PASO 1: Remover todas las vistas flotantes actuales.
        removeAllFloatingViews();

        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                config,
                KeyboardConfigRepository.resolveOrientation(this)
        );

        StatefulButtonView.State initialState = this.currentButtonState;
        int verticalOffset = 0; // Para espaciar los botones verticalmente
        final int OFFSET_INCREMENT = 150; // Espaciado vertical entre botones

        int layout_parms;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            layout_parms = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY;
        } else {
            layout_parms = WindowManager.LayoutParams.TYPE_PHONE;
        }

        for (Integer itemNumber : items) {
            String buttonId = String.valueOf(itemNumber);
            // PASO 2: Crear la CustomView (será la ventana flotante).
            final StatefulButtonView statefulButton = new StatefulButtonView(
                this,
                buttonId,
                initialState
            );
            statefulButton.applyStyle(resolveButtonStyle(activeLayout, buttonId));

            // ************ NUEVA MODIFICACIÓN CLAVE (CARGA DE TEXTO) ************
            // Cargar y establecer el texto del botón desde SharedPreferences (el contenido del EditText)
            statefulButton.setButtonTextFromPrefs();
            // ************ FIN NUEVA MODIFICACIÓN CLAVE (CARGA DE TEXTO) ************

            // Esto asegura que el FrameLayout (padre) reciba los eventos táctiles
            // y no solo el Button (hijo).
            statefulButton.findViewById(R.id.stateful_button).setClickable(false);

            // PASO 3: Crear un WindowManager.LayoutParams para esta VISTA INDIVIDUAL.
            final WindowManager.LayoutParams individualParams = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                layout_parms,
                flagsForState(initialState, true),
                PixelFormat.TRANSLUCENT
            );

            individualParams.gravity = Gravity.TOP | Gravity.START;

            // ************ MODIFICACIÓN CLAVE (CARGA DE POSICIÓN) ************
            // Cargar posición guardada desde el repositorio o usar posición por defecto si no existe.
            ButtonConfig buttonConfig = activeLayout != null
                    ? activeLayout.findButtonById(buttonId)
                    : null;
            int defaultY = DEFAULT_INITIAL_Y_OFFSET + verticalOffset;
            int savedX = buttonConfig != null ? buttonConfig.getX() : DEFAULT_INITIAL_X;
            int savedY = buttonConfig != null ? buttonConfig.getY() : defaultY;

            individualParams.x = savedX;
            individualParams.y = savedY;
            // Solo incrementamos el offset para la próxima vista si estamos usando la posición Y por defecto
            if (savedY == defaultY) {
                 verticalOffset += OFFSET_INCREMENT;
            }
            // ************ FIN MODIFICACIÓN CLAVE (CARGA DE POSICIÓN) ************


            // PASO 4: Añadir el listener de arrastre a esta nueva vista y sus parámetros.
            // MODIFICACIÓN: Se añade el itemNumber para guardar la posición.
            setupDragListener(statefulButton, individualParams, itemNumber);

            // PASO 5: Añadir la vista al WindowManager. Esto crea la ventana flotante.
            windowManager.addView(statefulButton, individualParams);
            viewCreationCount++;

            // PASO 6: Rastrear la vista y sus parámetros para poder reutilizarla u ocultarla más tarde.
            floatingButtons.add(new FloatingButtonEntry(statefulButton, individualParams));
        }

        currentItems = new ArrayList<>(items);
        buttonsVisible = !floatingButtons.isEmpty();
    }
    
    /**
     * MODIFICADO: Se añade el parámetro itemNumber para guardar la posición al finalizar el arrastre.
     * ADICIÓN: Lógica para detectar deslizamiento (swipe) en modo WORKING.
     */
    private void setupDragListener(final View viewToDrag, final WindowManager.LayoutParams viewParams, final int itemNumber) {
        viewToDrag.setOnTouchListener(new View.OnTouchListener() {
            private int initialX;
            private int initialY;
            private float initialTouchX;
            private float initialTouchY;
            private long startTime;
            private boolean isMoving = false; // Bandera para rastrear si realmente hubo arrastre.
            private static final int MAX_CLICK_DURATION = 200;

            @Override
            public boolean onTouch(View v, MotionEvent event) {
                if (!buttonsVisible) {
                    return false;
                }
                final StatefulButtonView.State state = currentButtonState;
                
                // NOTA: Se elimina la restricción de arrastre para WORKING en ACTION_MOVE.
                // Ahora el arrastre/deslizamiento es posible en ambos estados, pero 
                // con diferentes consecuencias en ACTION_UP.
                
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        // Usamos los parámetros de la VISTA ESPECÍFICA
                        initialX = viewParams.x;
                        initialY = viewParams.y;
                        initialTouchX = event.getRawX();
                        initialTouchY = event.getRawY();
                        startTime = System.currentTimeMillis();
                        isMoving = false; // Reiniciar la bandera
                        EstadoPrueba.abajo(FloatingButtonService.this, itemNumber, state.name()); // señal de pruebas (SUG-37)
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        // Solo permitimos el *arrastre de la vista* si el estado es EDITING.
                        if (state == StatefulButtonView.State.EDITING) {
                            // Solo procesar el movimiento si el movimiento excede la tolerancia para evitar
                            // un arrastre accidental al intentar un click.
                            if (Math.abs(event.getRawX() - initialTouchX) > touchSlopPx || 
                                Math.abs(event.getRawY() - initialTouchY) > touchSlopPx) {
                                
                                isMoving = true; // El arrastre ha comenzado (para modo EDITING).
                                // Actualizamos los parámetros de la VISTA ESPECÍFICA
                                viewParams.x = initialX + (int) (event.getRawX() - initialTouchX);
                                viewParams.y = initialY + (int) (event.getRawY() - initialTouchY);
                                // Usamos updateViewLayout para actualizar SOLO esa vista.
                                windowManager.updateViewLayout(viewToDrag, viewParams); 
                            }
                            return true;
                        } else {
                            // En modo WORKING, solo necesitamos rastrear si hubo un movimiento significativo 
                            // que califique como deslizamieto (swipe).
                            if (Math.abs(event.getRawX() - initialTouchX) > touchSlopPx || 
                                Math.abs(event.getRawY() - initialTouchY) > touchSlopPx) {
                                isMoving = true; // El deslizamiento ha comenzado (para modo WORKING).
                                EstadoPrueba.mueve(calculateSwipeDirection(event.getRawX() - initialTouchX, event.getRawY() - initialTouchY).name()); // señal de pruebas (SUG-37)
                            }
                            // No se actualiza la posición de la vista en modo WORKING para impedir el arrastre.
                            return true; 
                        }
                    case MotionEvent.ACTION_UP:
                        long endTime = System.currentTimeMillis();
                        float deltaX = event.getRawX() - initialTouchX;
                        float deltaY = event.getRawY() - initialTouchY;

                        // Lógica de "click" vs "drag/swipe"

                        if (state == StatefulButtonView.State.WORKING) {
                            // --- Lógica para WORKING: Click vs Swipe ---
                            
                            // 1. Detección de Click (Toque simple)
                            if (endTime - startTime < MAX_CLICK_DURATION && 
                                Math.abs(deltaX) < touchSlopPx && 
                                Math.abs(deltaY) < touchSlopPx) {
                                
                                // Si es un click, llamamos a la acción de la CustomView.
                                EstadoPrueba.suelta("toque"); // señal de pruebas (SUG-37)
                                if (viewToDrag instanceof StatefulButtonView) {
                                    ((StatefulButtonView) viewToDrag).performClickAction();
                                }
                                return true; // Consumir el evento de clic.
                            } 
                            
                            // 2. Detección de Swipe (Deslizamiento)
                            if (isMoving && (Math.abs(deltaX) > swipeMinDistancePx || Math.abs(deltaY) > swipeMinDistancePx)) {
                                
                                // Asegurarse de que el botón no se movió del lugar accidentalmente
                                if (Math.abs(viewParams.x - initialX) < dragMaxDistancePx &&
                                    Math.abs(viewParams.y - initialY) < dragMaxDistancePx) {
                                    
                                    // Calcular la dirección
                                    StatefulButtonView.Direction direction = calculateSwipeDirection(deltaX, deltaY);
                                    EstadoPrueba.suelta(direction == StatefulButtonView.Direction.NONE ? "ninguno" : "deslizamiento:" + direction.name()); // señal de pruebas (SUG-37)
                                    
                                    if (viewToDrag instanceof StatefulButtonView) {
                                        ((StatefulButtonView) viewToDrag).performSwipeAction(direction);
                                    }
                                    return true; // Consumir el evento de deslizamiento.
                                }
                            }
                            
                            // Si llegó hasta aquí, fue un movimiento que no calificó ni como click ni como swipe.
                            EstadoPrueba.suelta("ninguno"); // señal de pruebas (SUG-37)
                            return true;

                        } else if (state == StatefulButtonView.State.EDITING) {
                            // --- Lógica para EDITING: Click vs Drag ---
                            
                             if (endTime - startTime < MAX_CLICK_DURATION && 
                                Math.abs(deltaX) < touchSlopPx && 
                                Math.abs(deltaY) < touchSlopPx) {
                                
                                // Si es un click, llamamos a la acción de la CustomView.
                                EstadoPrueba.suelta("toque"); // señal de pruebas (SUG-37)
                                if (viewToDrag instanceof StatefulButtonView) {
                                    ((StatefulButtonView) viewToDrag).performClickAction();
                                }
                                
                                return true; // Consumir el evento de clic.
                            } else if (isMoving) {
                                // ************ MODIFICACIÓN CLAVE (GUARDADO DE POSICIÓN) ************
                                // Si fue un arrastre en modo EDITING, guardar la posición final en el repositorio.
                                saveButtonPosition(itemNumber, viewParams.x, viewParams.y);
                                // ************ FIN MODIFICACIÓN CLAVE (GUARDADO DE POSICIÓN) ************
                                EstadoPrueba.suelta("arrastre"); // señal de pruebas (SUG-37)
                            } else {
                                EstadoPrueba.suelta("ninguno"); // señal de pruebas (SUG-37)
                            }
                            return true; // Consumir el evento (fue un arrastre o un click).
                        }
                        return false; 
                    case MotionEvent.ACTION_CANCEL:
                        // El sistema canceló el toque: solo se deja de estar presionada (señal de pruebas, SUG-37).
                        EstadoPrueba.cancela();
                        return false; // igual que antes: no se pide consumir el evento
                }
                return false;
            }
        });
    }

    private void saveButtonPosition(int itemNumber, int x, int y) {
        if (configRepository == null) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                config,
                KeyboardConfigRepository.resolveOrientation(this)
        );
        if (activeLayout == null) {
            return;
        }
        String buttonId = String.valueOf(itemNumber);
        ButtonConfig button = activeLayout.findButtonById(buttonId);
        if (button != null) {
            button.setX(x);
            button.setY(y);
        } else {
            activeLayout.addButton(new ButtonConfig(buttonId, x, y));
        }
        configRepository.save(config);
    }
    
    /**
     * CORREGIDO: Calcula la dirección del deslizamiento (swipe) a partir de los deltas X e Y.
     * Se ajusta la lógica para detectar movimientos diagonales que no son puramente
     * horizontales o verticales, asegurando que se cumpla el umbral de distancia.
     */
    private StatefulButtonView.Direction calculateSwipeDirection(float deltaX, float deltaY) {
        
        // La distancia mínima requerida para un swipe.
        final float swipeThreshold = swipeMinDistancePx;
        
        // Umbral para considerar un movimiento en una dirección principal (horizontal o vertical)
        boolean isHorizontal = Math.abs(deltaY) <= swipeThreshold && Math.abs(deltaX) >= swipeThreshold;
        boolean isVertical = Math.abs(deltaX) <= swipeThreshold && Math.abs(deltaY) >= swipeThreshold;
        
        
        // Umbral para considerar una componente "significativa" para un swipe diagonal
        // (Usar un valor un poco menor al umbral principal para ser permisivo)
        final float diagonalThreshold = swipeThreshold * 0.7f; 

        // 1. Clasificación como Cardinal (Horizontal o Vertical)
        if (isHorizontal) {
            if (Math.abs(deltaX) > swipeThreshold) {
                // Si el movimiento horizontal es dominante Y supera el umbral
                return deltaX > 0 ? StatefulButtonView.Direction.RIGHT : StatefulButtonView.Direction.LEFT;
            }
        } else if (isVertical) {
            if (Math.abs(deltaY) > swipeThreshold) {
                // Si el movimiento vertical es dominante Y supera el umbral
                return deltaY > 0 ? StatefulButtonView.Direction.DOWN : StatefulButtonView.Direction.UP;
            }
        }
        
        // 2. Clasificación como Diagonal (Si ambas componentes son significativas)
        // Se ejecuta si el movimiento no se clasificó como puramente Cardinal,
        // pero ambas componentes superan el umbral diagonal.
        if (Math.abs(deltaX) > diagonalThreshold && Math.abs(deltaY) > diagonalThreshold) {
            
            // Cuadrante UP/LEFT
            if (deltaY < 0 && deltaX < 0) return StatefulButtonView.Direction.UP_LEFT;
            
            // Cuadrante UP/RIGHT
            if (deltaY < 0 && deltaX > 0) return StatefulButtonView.Direction.UP_RIGHT;
            
            // Cuadrante DOWN/LEFT
            if (deltaY > 0 && deltaX < 0) return StatefulButtonView.Direction.DOWN_LEFT;
            
            // Cuadrante DOWN/RIGHT
            if (deltaY > 0 && deltaX > 0) return StatefulButtonView.Direction.DOWN_RIGHT;
        }

        // Si no cumple los umbrales para una dirección clara (Cardinal o Diagonal), devuelve NINGUNO.
        return StatefulButtonView.Direction.NONE; 
    }

    private class DataUpdateReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (MainActivity.ACTION_DATA_UPDATE.equals(intent.getAction())) {
                ArrayList<Integer> dataList = intent.getIntegerArrayListExtra(MainActivity.DATA_LIST_KEY);

                // MODIFICACIÓN: Leer el estado del Intent antes de actualizar.
                if (intent.hasExtra(MainActivity.INITIAL_STATE_KEY)) {
                    int stateIndex = intent.getIntExtra(MainActivity.INITIAL_STATE_KEY, MainActivity.STATE_WORKING_VALUE);
                    StatefulButtonView.State[] states = StatefulButtonView.State.values();
                    if (stateIndex >= 0 && stateIndex < states.length) {
                        FloatingButtonService.this.currentButtonState = states[stateIndex];
                    }
                }

                if (dataList != null) {
                    if (buttonsVisible) {
                        if (!dataList.equals(currentItems)) {
                            updateButtons(dataList);
                        }
                    } else {
                        // Si las teclas están ocultas y cambió la lista, descartar las viejas sin mostrar nada
                        // para reconstruirlas recién al abrir el teclado.
                        if (!dataList.equals(currentItems)) {
                            removeAllFloatingViews();
                        }
                    }
                }
            }
        }
    }

    // *** NUEVA CLASE: Receiver para la actualización del texto ***
    private class TextUpdateReceiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (MyAdapter.ACTION_TEXT_UPDATE.equals(intent.getAction())) {
                String updatedButtonValue = intent.getStringExtra(MyAdapter.UPDATED_BUTTON_VALUE_KEY);

                if (updatedButtonValue != null) {
                    // Buscar el StatefulButtonView correspondiente y actualizar su texto
                    for (FloatingButtonEntry entry : floatingButtons) {
                        StatefulButtonView statefulButton = entry.view;
                        if (updatedButtonValue.equals(statefulButton.getButtonValue())) {
                            // Se encontró el botón, ahora le pedimos que recargue su texto
                            statefulButton.setButtonTextFromPrefs();
                            break; // Ya lo encontramos, salimos del bucle
                        }
                    }
                }
            }
        }
    }
    // *************************************************************

    @Override
    public void onDestroy() {
        super.onDestroy();
        removeAllFloatingViews();
        buttonsVisible = false;

        if (dataUpdateReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(dataUpdateReceiver);
        }

        // *** NUEVA MODIFICACIÓN: Desregistrar el TextUpdateReceiver ***
        if (textUpdateReceiver != null) {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(textUpdateReceiver);
        }
        // ***************************************************************
        EstadoPrueba.limpiar(); // señal de pruebas (SUG-37): al ocultarse el teclado no queda nada anotado
    }

    // Señal de pruebas (SUG-37): lo que responde `adb shell dumpsys activity service .../.FloatingButtonService`.
    // Solo la puede pedir adb (dumpsys exige un permiso que las apps normales no tienen). Dice qué tecla se
    // presiona y en qué dirección, nunca el texto de una tecla. Con el interruptor apagado dice solo activo=no.
    @Override
    protected void dump(FileDescriptor fd, PrintWriter writer, String[] args) {
        super.dump(fd, writer, args);
        String lineaEstado = EstadoPrueba.linea(this);
        writer.println(lineaEstado);
        if (lineaEstado.startsWith("SugarType-verificacion: activo=si")) {
            writer.println("SugarType-vistas: creadas=" + viewCreationCount
                    + " visibles=" + (buttonsVisible ? "si" : "no"));
        }
    }
}
