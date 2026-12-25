package com.example.customkeyboardsystemlevel;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;
import androidx.recyclerview.widget.RecyclerView;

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
import com.example.customkeyboardsystemlevel.config.LayoutManager;
import com.example.customkeyboardsystemlevel.config.Orientation;
import com.example.customkeyboardsystemlevel.config.SuggestionAnchorEdge;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;

// El Adapter se encarga de crear ViewHolders y vincular los datos a ellos.
public class MyAdapter extends RecyclerView.Adapter<MyAdapter.MyViewHolder> {
    private final ArrayList<Integer> mDataset;
    public static final String TEXT_KEY_PREFIX = "item_text_";

    // Constantes para el Broadcast cuando se actualiza una acción/texto
    public static final String ACTION_TEXT_UPDATE = "com.example.customkeyboardsystemlevel.TEXT_UPDATE";
    public static final String UPDATED_BUTTON_VALUE_KEY = "updatedButtonValue";

    // Mapa para rastrear el estado de colapso/expansión por botón
    private final HashMap<Integer, Boolean> expandedState = new HashMap<>();

    // Lista de nombres de sub-items (mantener presionado + 8 direcciones)
    private static final List<String> SUB_ITEM_NAMES = Arrays.asList(
            "HOLD", "RIGHT", "LEFT", "UP", "DOWN", "UP_LEFT", "UP_RIGHT", "DOWN_LEFT", "DOWN_RIGHT"
    );

    public interface OnButtonStyleClickListener {
        void onButtonStyleClick(int itemNumber);
    }

    private OnButtonStyleClickListener onButtonStyleClickListener;
    private Orientation selectedOrientation;
    private String selectedLayoutId;
    private String selectedLayerId;

    public MyAdapter(ArrayList<Integer> myDataset) {
        mDataset = myDataset;
    }

    public void setOnButtonStyleClickListener(OnButtonStyleClickListener listener) {
        this.onButtonStyleClickListener = listener;
    }

    public String getSelectedLayerId() {
        return selectedLayerId;
    }

    public void setSelectedLayerId(String layerId) {
        this.selectedLayerId = layerId;
        notifyDataSetChanged();
    }

    public void setSelectedLayout(Orientation orientation, String layoutId, String layerId) {
        boolean layoutChanged = !String.valueOf(this.selectedLayoutId).equals(String.valueOf(layoutId));
        this.selectedOrientation = orientation;
        this.selectedLayoutId = layoutId;
        this.selectedLayerId = layerId;
        if (layoutChanged) {
            expandedState.clear();
        }
        notifyDataSetChanged();
    }

    private KeyboardLayoutConfig resolveTargetLayout(Context context, KeyboardConfig config) {
        Orientation targetOrientation = selectedOrientation != null
                ? selectedOrientation
                : KeyboardConfigRepository.resolveOrientation(context);
        return LayoutManager.resolveLayout(config, targetOrientation, selectedLayoutId);
    }

    public static class MyViewHolder extends RecyclerView.ViewHolder {
        public LinearLayout itemParentLayout;
        public LinearLayout buttonItemExpand;
        public TextView textView;
        public TextView textViewChevron;
        public LinearLayout buttonActionChip;
        public TextView textViewActionSummary;
        public TextView textViewActionEditTag;
        public LinearLayout sublistContainer;

        // Vistas para el indicador de estilo individual
        public View buttonItemStyle;
        public View viewItemStyleRing;
        public View viewItemStyleDot;
        public View viewItemStyleCustomBadge;

        public MyViewHolder(View v) {
            super(v);
            itemParentLayout = v.findViewById(R.id.itemParentLayout);
            buttonItemExpand = v.findViewById(R.id.buttonItemExpand);
            textView = v.findViewById(R.id.textViewItemNumber);
            textViewChevron = v.findViewById(R.id.textViewItemChevron);
            buttonActionChip = v.findViewById(R.id.buttonActionChip);
            textViewActionSummary = v.findViewById(R.id.textViewActionSummary);
            textViewActionEditTag = v.findViewById(R.id.textViewActionEditTag);
            sublistContainer = v.findViewById(R.id.sublistContainer);

            buttonItemStyle = v.findViewById(R.id.buttonItemStyle);
            viewItemStyleRing = v.findViewById(R.id.viewItemStyleRing);
            viewItemStyleDot = v.findViewById(R.id.viewItemStyleDot);
            viewItemStyleCustomBadge = v.findViewById(R.id.viewItemStyleCustomBadge);
        }
    }

    @NonNull
    @Override
    public MyAdapter.MyViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.list_item, parent, false);
        return new MyViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull MyViewHolder holder, int position) {
        final Context context = holder.itemView.getContext();
        final int itemNumber = mDataset.get(position);
        final String itemNumberStr = String.valueOf(itemNumber);
        final KeyboardConfigRepository repository = new KeyboardConfigRepository(context);
        final KeyboardConfig config = repository.load();
        final KeyboardLayoutConfig activeLayout = resolveTargetLayout(context, config);
        final LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);

        // --- 1. Fila principal (número + chip de CLICK + estilo individual) ---
        boolean isExpanded = Boolean.TRUE.equals(expandedState.get(itemNumber));
        holder.textView.setText(itemNumberStr);
        holder.textViewChevron.setText(isExpanded
                ? R.string.action_chevron_expanded
                : R.string.action_chevron_collapsed);
        holder.buttonItemExpand.setBackground(makeRoundedDrawable(
                context,
                ContextCompat.getColor(context, R.color.style_surface_bg),
                ContextCompat.getColor(context, R.color.style_border_soft),
                1,
                8
        ));
        holder.buttonItemExpand.setContentDescription(
                context.getString(R.string.action_expand_desc, itemNumberStr)
        );

        KeyAction clickAction = currentLayer != null
                ? currentLayer.getAction(itemNumberStr, GestureType.CLICK)
                : KeyAction.none();
        bindActionChip(
                context,
                holder.buttonActionChip,
                holder.textViewActionSummary,
                holder.textViewActionEditTag,
                clickAction,
                itemNumberStr,
                GestureType.CLICK,
                activeLayout,
                currentLayer,
                repository,
                holder
        );

        ButtonConfig buttonConfig = findButtonForLayer(activeLayout, currentLayer, itemNumberStr);
        boolean hasCustomStyle = buttonConfig != null && buttonConfig.getStyleOverride() != null;
        ButtonStyle effectiveStyle = activeLayout != null
                ? activeLayout.resolveStyle(buttonConfig)
                : ButtonStyle.defaultTranslucent();
        bindStyleIndicator(context, holder, itemNumber, effectiveStyle, hasCustomStyle);

        // --- 2. Expansión / colapso ---
        holder.sublistContainer.setVisibility(isExpanded ? View.VISIBLE : View.GONE);
        View.OnClickListener toggleExpandListener = v -> {
            boolean newState = !Boolean.TRUE.equals(expandedState.get(itemNumber));
            expandedState.put(itemNumber, newState);
            int adapterPos = holder.getAdapterPosition();
            if (adapterPos != RecyclerView.NO_POSITION) {
                notifyItemChanged(adapterPos);
            } else {
                notifyDataSetChanged();
            }
        };
        holder.buttonItemExpand.setOnClickListener(toggleExpandListener);
        holder.itemParentLayout.setOnClickListener(toggleExpandListener);

        // --- 3. Sub-ítems de gestos (HOLD + 8 direcciones) ---
        holder.sublistContainer.removeAllViews();
        if (isExpanded) {
            LayoutInflater inflater = LayoutInflater.from(context);
            for (String subItemName : SUB_ITEM_NAMES) {
                final GestureType subGesture = GestureType.fromName(subItemName);
                if (subGesture == null) {
                    continue;
                }
                View subItemView = inflater.inflate(R.layout.list_gesture_item, holder.sublistContainer, false);
                TextView nameView = subItemView.findViewById(R.id.textViewGestureName);
                LinearLayout chipView = subItemView.findViewById(R.id.buttonGestureActionChip);
                TextView summaryView = subItemView.findViewById(R.id.textViewGestureSummary);
                TextView editTagView = subItemView.findViewById(R.id.textViewGestureEditTag);

                nameView.setText(subItemName);
                nameView.setTextColor(ContextCompat.getColor(
                        context,
                        subGesture == GestureType.HOLD ? R.color.style_primary : R.color.style_text_muted
                ));

                KeyAction subAction = currentLayer != null
                        ? currentLayer.getAction(itemNumberStr, subGesture)
                        : KeyAction.none();
                bindActionChip(
                        context,
                        chipView,
                        summaryView,
                        editTagView,
                        subAction,
                        itemNumberStr,
                        subGesture,
                        activeLayout,
                        currentLayer,
                        repository,
                        holder
                );

                holder.sublistContainer.addView(subItemView);
            }
        }
    }

    private void bindActionChip(
            Context context,
            LinearLayout chipView,
            TextView summaryView,
            TextView editTagView,
            KeyAction action,
            String buttonId,
            GestureType gesture,
            KeyboardLayoutConfig activeLayout,
            LayerConfig currentLayer,
            KeyboardConfigRepository repository,
            MyViewHolder holder
    ) {
        ActionType effectiveType = ActionLabelFormatter.effectiveType(action);
        String summary = ActionLabelFormatter.formatListSummary(action, activeLayout);
        summaryView.setText(summary);

        int bgColor;
        int textColor;
        int borderColor;
        int borderDp;

        switch (effectiveType) {
            case TEXT:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_text_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_text_text);
                borderColor = Color.TRANSPARENT;
                borderDp = 0;
                break;
            case KEY:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_key_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_key_text);
                borderColor = Color.TRANSPARENT;
                borderDp = 0;
                break;
            case MODIFIER:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_mod_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_mod_text);
                borderColor = Color.TRANSPARENT;
                borderDp = 0;
                break;
            case LAYER_SWITCH:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_layer_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_layer_text);
                borderColor = ContextCompat.getColor(context, R.color.action_chip_layer_border);
                borderDp = 1;
                break;
            case HIDE_KEYBOARD:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_hide_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_hide_text);
                borderColor = ContextCompat.getColor(context, R.color.action_chip_hide_border);
                borderDp = 1;
                break;
            case REPEAT_PRIMARY:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_repeat_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_repeat_text);
                borderColor = ContextCompat.getColor(context, R.color.action_chip_repeat_border);
                borderDp = 1;
                break;
            case SUGGESTION:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_suggestion_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_suggestion_text);
                borderColor = ContextCompat.getColor(context, R.color.action_chip_suggestion_border);
                borderDp = 1;
                break;
            case SWIPE_TYPING_MODE:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_swipe_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_swipe_text);
                borderColor = ContextCompat.getColor(context, R.color.action_chip_swipe_border);
                borderDp = 1;
                break;
            case VOICE_DICTATION:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_voice_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_voice_text);
                borderColor = ContextCompat.getColor(context, R.color.action_chip_voice_border);
                borderDp = 1;
                break;
            case CLIPBOARD:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_clipboard_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_clipboard_text);
                borderColor = ContextCompat.getColor(context, R.color.action_chip_clipboard_border);
                borderDp = 1;
                break;
            case NONE:
            default:
                bgColor = ContextCompat.getColor(context, R.color.action_chip_none_bg);
                textColor = ContextCompat.getColor(context, R.color.action_chip_none_text);
                borderColor = ContextCompat.getColor(context, R.color.style_border_soft);
                borderDp = 1;
                break;
        }

        chipView.setBackground(makeRoundedDrawable(context, bgColor, borderColor, borderDp, 10));
        summaryView.setTextColor(textColor);
        editTagView.setTextColor(textColor);
        chipView.setContentDescription(
                context.getString(R.string.action_edit_desc, gesture.name(), buttonId)
        );

        final List<LayerConfig> availableLayers = activeLayout != null
                ? activeLayout.getLayers()
                : Collections.emptyList();
        final String editingLayerId = currentLayer != null ? currentLayer.getId() : null;
        final ButtonConfig buttonConfig = findButtonForLayer(activeLayout, currentLayer, buttonId);
        final SuggestionAnchorEdge currentAnchorEdge = buttonConfig != null
                ? buttonConfig.getSuggestionAnchorEdge()
                : ButtonConfig.DEFAULT_SUGGESTION_ANCHOR_EDGE;

        chipView.setOnClickListener(v -> ActionPickerDialog.show(
                context,
                buttonId,
                gesture,
                action,
                availableLayers,
                editingLayerId,
                currentAnchorEdge,
                (newAction, newAnchorEdge) -> {
                    saveAction(context, repository, buttonId, gesture, newAction, newAnchorEdge);
                    sendActionUpdateBroadcast(context, buttonId, gesture);
                    int adapterPos = holder.getAdapterPosition();
                    if (adapterPos != RecyclerView.NO_POSITION) {
                        notifyItemChanged(adapterPos);
                    } else {
                        notifyDataSetChanged();
                    }
                }
        ));
    }

    private void saveAction(
            Context context,
            KeyboardConfigRepository repository,
            String buttonId,
            GestureType gesture,
            KeyAction action,
            SuggestionAnchorEdge suggestionAnchorEdge
    ) {
        if (gesture == null) {
            return;
        }
        KeyboardConfig config = repository.load();
        KeyboardLayoutConfig activeLayout = resolveTargetLayout(context, config);
        LayerConfig targetLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        if (targetLayer == null) {
            return;
        }
        KeyAction safeAction = action != null ? action : KeyAction.none();
        targetLayer.setAction(buttonId, gesture, safeAction);
        if (gesture == GestureType.CLICK
                && safeAction.getType() == ActionType.SUGGESTION
                && activeLayout != null) {
            if (targetLayer.isTrackpad()) {
                List<ButtonConfig> updated = new ArrayList<>();
                boolean found = false;
                for (ButtonConfig existing : targetLayer.getTrackpadButtons()) {
                    if (existing == null) {
                        continue;
                    }
                    if (buttonId.equals(existing.getId())) {
                        existing.setSuggestionAnchorEdge(suggestionAnchorEdge);
                        found = true;
                    }
                    updated.add(existing);
                }
                if (found) {
                    LayerManager.updateTrackpadButtons(activeLayout, targetLayer.getId(), updated);
                }
            } else {
                List<ButtonConfig> updated = new ArrayList<>();
                boolean found = false;
                for (ButtonConfig existing : targetLayer.getButtons()) {
                    if (existing == null) {
                        continue;
                    }
                    if (buttonId.equals(existing.getId())) {
                        existing.setSuggestionAnchorEdge(suggestionAnchorEdge);
                        found = true;
                    }
                    updated.add(existing);
                }
                if (found) {
                    targetLayer.setButtons(updated);
                }
            }
        }
        repository.save(config);
    }

    private ButtonConfig findButtonForLayer(
            KeyboardLayoutConfig activeLayout,
            LayerConfig currentLayer,
            String buttonId
    ) {
        if (activeLayout == null || buttonId == null) {
            return null;
        }
        if (currentLayer != null && currentLayer.isTrackpad()) {
            return currentLayer.findTrackpadButton(buttonId);
        }
        if (currentLayer != null) {
            return currentLayer.findButtonById(buttonId);
        }
        return activeLayout.findButtonById(buttonId);
    }

    private void sendActionUpdateBroadcast(Context context, String buttonId, GestureType gesture) {
        String key = (gesture == GestureType.CLICK)
                ? buttonId
                : (buttonId + "." + gesture.name());
        Intent intent = new Intent(ACTION_TEXT_UPDATE);
        intent.putExtra(UPDATED_BUTTON_VALUE_KEY, key);
        LocalBroadcastManager.getInstance(context).sendBroadcast(intent);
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

    private static GradientDrawable makeRoundedDrawable(
            Context context,
            int fillColor,
            int strokeColor,
            int strokeWidthDp,
            int radiusDp
    ) {
        float density = context.getResources().getDisplayMetrics().density;
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setColor(fillColor);
        drawable.setCornerRadius(Math.round(radiusDp * density));
        if (strokeWidthDp > 0 && strokeColor != Color.TRANSPARENT) {
            drawable.setStroke(dpToPx(density, strokeWidthDp), strokeColor);
        }
        return drawable;
    }

    private static int dpToPx(float density, int dp) {
        return Math.max(1, Math.round(dp * density));
    }

    @Override
    public int getItemCount() {
        return mDataset.size();
    }
}
