package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Arrays;
import java.util.List;

// El Adapter se encarga de crear ViewHolders y vincular los datos a ellos.
public class MyAdapter extends RecyclerView.Adapter<MyAdapter.MyViewHolder> {
    private ArrayList<Integer> mDataset;
    // NUEVA CONSTANTE para la clave de SharedPreferences del texto
    public static final String TEXT_KEY_PREFIX = "item_text_";
    
    // NUEVA CONSTANTE para la acción de Broadcast cuando se actualiza el texto
    public static final String ACTION_TEXT_UPDATE = "com.example.customkeyboardsystemlevel.TEXT_UPDATE";
    public static final String UPDATED_BUTTON_VALUE_KEY = "updatedButtonValue"; // Clave para el número de ítem

    // NUEVO: Mapa para rastrear el estado de colapso/expansión
    private HashMap<Integer, Boolean> expandedState = new HashMap<>();
    
    // Constante para el número de sub-items
    private static final int SUB_ITEM_COUNT = 8;
    
    // NUEVO: Lista de nombres de sub-items
    private static final List<String> SUB_ITEM_NAMES = Arrays.asList(
            "RIGHT", "LEFT", "UP", "DOWN", "UP_LEFT", "UP_RIGHT", "DOWN_LEFT", "DOWN_RIGHT"
    );

    public interface OnButtonStyleClickListener {
        void onButtonStyleClick(int itemNumber);
    }

    private OnButtonStyleClickListener onButtonStyleClickListener;

    // Constructor que acepta el conjunto de datos de números.
    public MyAdapter(ArrayList<Integer> myDataset) {
        mDataset = myDataset;
    }

    public void setOnButtonStyleClickListener(OnButtonStyleClickListener listener) {
        this.onButtonStyleClickListener = listener;
    }

    // 1. ViewHolder: Proporciona una referencia a las vistas para cada elemento de datos.
    public static class MyViewHolder extends RecyclerView.ViewHolder {
        public TextView textView;
        public EditText editText;
        // NUEVO: Listener para guardar el texto
        public TextWatcher textWatcher;
        
        // NUEVOS: Vistas para la funcionalidad de colapso
        public LinearLayout itemParentLayout;
        public LinearLayout sublistContainer;

        // Vistas para el indicador de estilo individual
        public View buttonItemStyle;
        public View viewItemStyleRing;
        public View viewItemStyleDot;
        public View viewItemStyleCustomBadge;

        public MyViewHolder(View v) {
            super(v);
            // Referencia al TextView del list_item.xml
            textView = v.findViewById(R.id.textViewItemNumber);
            // Referencia al EditText del list_item.xml
            editText = v.findViewById(R.id.editTextItemInput);
            
            // Referencias a los nuevos layouts
            itemParentLayout = v.findViewById(R.id.itemParentLayout);
            sublistContainer = v.findViewById(R.id.sublistContainer);

            buttonItemStyle = v.findViewById(R.id.buttonItemStyle);
            viewItemStyleRing = v.findViewById(R.id.viewItemStyleRing);
            viewItemStyleDot = v.findViewById(R.id.viewItemStyleDot);
            viewItemStyleCustomBadge = v.findViewById(R.id.viewItemStyleCustomBadge);
        }
    }

    // 2. onCreateViewHolder: Crea nuevas vistas (infla el layout del ítem).
    @NonNull
    @Override
    public MyAdapter.MyViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // Crea una nueva vista a partir de list_item.xml
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item, parent, false);
        return new MyViewHolder(v);
    }

    // 3. onBindViewHolder: Reemplaza el contenido de la vista con el dato en la posición dada.
    @Override
    public void onBindViewHolder(@NonNull MyViewHolder holder, int position) {
        final Context context = holder.itemView.getContext();
        final int itemNumber = mDataset.get(position);
        final String itemNumberStr = String.valueOf(itemNumber);
        final KeyboardConfigRepository repository = new KeyboardConfigRepository(context);
        final KeyboardConfig config = repository.load();
        final KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                config,
                KeyboardConfigRepository.resolveOrientation(context)
        );
        final LayerConfig baseLayer = activeLayout != null ? activeLayout.getBaseLayer() : null;

        // --- 1. Configuración del Item Padre ---

        // Establecer el número de ítem
        holder.textView.setText(itemNumberStr);

        // Cargar y gestionar el texto del padre
        loadAndSetText(context, repository, baseLayer, holder.editText, holder, itemNumberStr);

        // Configurar indicador de estilo individual
        ButtonConfig buttonConfig = activeLayout != null ? activeLayout.findButtonById(itemNumberStr) : null;
        boolean hasCustomStyle = buttonConfig != null && buttonConfig.getStyleOverride() != null;
        ButtonStyle effectiveStyle = activeLayout != null
                ? activeLayout.resolveStyle(buttonConfig)
                : ButtonStyle.defaultTranslucent();
        bindStyleIndicator(context, holder, itemNumber, effectiveStyle, hasCustomStyle);

        // --- 2. Configuración de la Sublista (Colapso/Expansión) ---
        
        // 2a. Aplicar estado de expansión/colapso
        boolean isExpanded = expandedState.get(itemNumber) != null && expandedState.get(itemNumber);
        holder.sublistContainer.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
        
        // 2b. Listener para colapsar/expandir al hacer clic en la vista padre
        holder.itemParentLayout.setOnClickListener(v -> {
            boolean currentState = expandedState.get(itemNumber) != null && expandedState.get(itemNumber);
            boolean newState = !currentState;
            expandedState.put(itemNumber, newState);
            holder.sublistContainer.setVisibility(newState ? View.VISIBLE : View.GONE);
            // Notificar el cambio para asegurar que el RecyclerView se redibuje correctamente
            notifyItemChanged(position); 
        });
        
        // --- 3. Generación y Configuración Dinámica de Sub-Items ---
        
        // 3a. Limpiar el contenedor antes de añadir nuevos sub-items
        holder.sublistContainer.removeAllViews();
        
        // 3b. Generar los 8 sub-items
        for (int i = 0; i < SUB_ITEM_COUNT; i++) { // Cambiado a empezar en 0
            // Usar el nombre de la lista para el sub-ítem
            final String subItemName = SUB_ITEM_NAMES.get(i);
            // La clave de almacenamiento usará el número del padre y el nombre del sub-ítem (e.g., "1.RIGHT")
            final String subItemKey = itemNumberStr + "." + subItemName; 
            
            // Inflar el layout de un sub-ítem (reutilizaremos la estructura base de list_item para simplificar)
            // NOTA: Para un diseño más limpio, se debería crear un layout separado para el sub-ítem.
            View subItemView = LayoutInflater.from(context).inflate(R.layout.list_item, holder.sublistContainer, false);
            
            // Encontrar las vistas dentro del sub-ítem inflado
            TextView subTextView = subItemView.findViewById(R.id.textViewItemNumber);
            EditText subEditText = subItemView.findViewById(R.id.editTextItemInput);
            LinearLayout subParentLayout = subItemView.findViewById(R.id.itemParentLayout);
            LinearLayout subContainer = subItemView.findViewById(R.id.sublistContainer);
            
            // Ocultar el separador si es el último sub-item.
            if (i == SUB_ITEM_COUNT - 1) { // i va de 0 a 7
                View separator = subItemView.findViewById(subItemView.getId() + 1); // Asumiendo que el separador es el siguiente View
                if (separator instanceof View && separator.getBackground() != null) {
                   // No se puede ocultar directamente, ya que el último <View> no tiene ID, lo dejamos visible.
                }
            }
            
            // El sub-ítem no debe ser clickeable para colapsar/expandir, y no tiene su propia sublista.
            subParentLayout.setOnClickListener(null);
            subContainer.setVisibility(View.GONE);
            View subStyleButton = subItemView.findViewById(R.id.buttonItemStyle);
            if (subStyleButton != null) {
                subStyleButton.setVisibility(View.GONE);
            }
            
            // Establecer el nombre del sub-ítem
            subTextView.setText(subItemName);
            
            // Cargar y gestionar el texto del sub-ítem desde el repositorio.
            final GestureType subGesture = GestureType.fromName(subItemName);
            String savedText = getActionText(baseLayer, itemNumberStr, subGesture);
            subEditText.setText(savedText);
            
            // Remover y crear un nuevo TextWatcher para el Sub-Item
            TextWatcher subTextWatcher = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    // Guardar el texto en el repositorio para el gesto del sub-ítem
                    saveActionText(context, repository, itemNumberStr, subGesture, s.toString());
                    
                    // Enviar Broadcast Local con la clave del sub-ítem actualizado
                    Intent intent = new Intent(ACTION_TEXT_UPDATE);
                    intent.putExtra(UPDATED_BUTTON_VALUE_KEY, subItemKey);
                    LocalBroadcastManager.getInstance(context).sendBroadcast(intent);
                }
            };
            
            // El subItemView contiene el layout del padre. 
            // Necesitamos acceder al EditText específico del sub-ítem.
            subEditText.addTextChangedListener(subTextWatcher);
            
            // Añadir el sub-ítem al contenedor
            holder.sublistContainer.addView(subItemView);
        }
    }
    
    /**
     * Método auxiliar para cargar el texto, aplicarlo y configurar el TextWatcher para el item padre.
     */
    private void loadAndSetText(
            Context context,
            KeyboardConfigRepository repository,
            LayerConfig baseLayer,
            EditText editText,
            MyViewHolder holder,
            String itemNumberStr
    ) {
        // 1. Cargar el texto guardado
        String savedText = getActionText(baseLayer, itemNumberStr, GestureType.CLICK);
        
        // 2. Remover el listener anterior
        if (holder.textWatcher != null) {
            editText.removeTextChangedListener(holder.textWatcher);
        }
        
        // 3. Establecer el texto cargado
        editText.setText(savedText);

        // 4. Crear y asignar un nuevo listener de texto para el item padre
        holder.textWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                // Guardar el texto en el repositorio
                saveActionText(context, repository, itemNumberStr, GestureType.CLICK, s.toString());
                
                // Enviar Broadcast Local con el número de ítem actualizado
                Intent intent = new Intent(ACTION_TEXT_UPDATE);
                intent.putExtra(UPDATED_BUTTON_VALUE_KEY, itemNumberStr);
                LocalBroadcastManager.getInstance(context).sendBroadcast(intent);
            }
        };
        editText.addTextChangedListener(holder.textWatcher);
    }

    private String getActionText(LayerConfig baseLayer, String buttonId, GestureType gesture) {
        if (baseLayer == null || gesture == null) {
            return "";
        }
        KeyAction action = baseLayer.getAction(buttonId, gesture);
        return action.getType() == ActionType.TEXT ? action.getValue() : "";
    }

    private void saveActionText(
            Context context,
            KeyboardConfigRepository repository,
            String buttonId,
            GestureType gesture,
            String text
    ) {
        if (gesture == null) {
            return;
        }
        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig activeLayout = KeyboardConfigRepository.resolveActiveLayout(
                config,
                KeyboardConfigRepository.resolveOrientation(context)
        );
        LayerConfig baseLayer = activeLayout != null ? activeLayout.getBaseLayer() : null;
        if (baseLayer == null) {
            return;
        }
        baseLayer.setAction(buttonId, gesture, KeyAction.text(text));
        repository.save(config);
    }

    private void bindStyleIndicator(
            Context context,
            MyViewHolder holder,
            int itemNumber,
            ButtonStyle effectiveStyle,
            boolean hasCustomStyle
    ) {
        if (holder.buttonItemStyle == null) {
            return;
        }
        float density = context.getResources().getDisplayMetrics().density;
        int surfaceColor = ContextCompat.getColor(context, R.color.style_surface_bg);
        int borderSoftColor = ContextCompat.getColor(context, R.color.style_border_soft);
        int primaryColor = ContextCompat.getColor(context, R.color.style_primary);
        int badgeRingColor = ContextCompat.getColor(context, R.color.style_badge_ring);

        GradientDrawable ringDrawable = new GradientDrawable();
        ringDrawable.setShape(GradientDrawable.OVAL);
        ringDrawable.setColor(surfaceColor);
        if (hasCustomStyle) {
            ringDrawable.setStroke(dpToPx(density, 2), primaryColor);
        } else {
            ringDrawable.setStroke(
                    dpToPx(density, 1),
                    borderSoftColor,
                    dpToPx(density, 3),
                    dpToPx(density, 2)
            );
        }
        holder.viewItemStyleRing.setBackground(ringDrawable);

        ButtonStyle safeStyle = effectiveStyle != null ? effectiveStyle : ButtonStyle.defaultTranslucent();
        GradientDrawable dotDrawable = new GradientDrawable();
        dotDrawable.setShape(GradientDrawable.OVAL);
        dotDrawable.setColor(safeStyle.getBackgroundArgb());
        if (safeStyle.getBorderWidthDp() > 0) {
            int previewBorderDp = Math.min(safeStyle.getBorderWidthDp(), 3);
            dotDrawable.setStroke(
                    ButtonStyle.borderWidthToPx(previewBorderDp, density),
                    safeStyle.getBorderArgb()
            );
        }
        holder.viewItemStyleDot.setBackground(dotDrawable);

        if (hasCustomStyle) {
            GradientDrawable badgeDrawable = new GradientDrawable();
            badgeDrawable.setShape(GradientDrawable.OVAL);
            badgeDrawable.setColor(primaryColor);
            badgeDrawable.setStroke(dpToPx(density, 2), badgeRingColor);
            holder.viewItemStyleCustomBadge.setBackground(badgeDrawable);
            holder.viewItemStyleCustomBadge.setVisibility(View.VISIBLE);
            holder.buttonItemStyle.setContentDescription(
                    context.getString(R.string.list_item_style_desc_custom, itemNumber)
            );
        } else {
            holder.viewItemStyleCustomBadge.setVisibility(View.GONE);
            holder.buttonItemStyle.setContentDescription(
                    context.getString(R.string.list_item_style_desc, itemNumber)
            );
        }

        holder.buttonItemStyle.setVisibility(View.VISIBLE);
        holder.buttonItemStyle.setOnClickListener(v -> {
            if (onButtonStyleClickListener != null) {
                onButtonStyleClickListener.onButtonStyleClick(itemNumber);
            }
        });
    }

    private static int dpToPx(float density, int dp) {
        return Math.max(1, Math.round(dp * density));
    }

    // 4. getItemCount: Devuelve el tamaño del dataset.
    @Override
    public int getItemCount() {
        return mDataset.size();
    }
}
