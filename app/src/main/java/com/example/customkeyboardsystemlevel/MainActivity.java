package com.example.customkeyboardsystemlevel;

import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.RequiresApi;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.localbroadcastmanager.content.LocalBroadcastManager;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.Menu;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import com.example.customkeyboardsystemlevel.config.ActionType;
import com.example.customkeyboardsystemlevel.config.ButtonConfig;
import com.example.customkeyboardsystemlevel.config.ButtonStyle;
import com.example.customkeyboardsystemlevel.config.ConfigImportExport;
import com.example.customkeyboardsystemlevel.config.GestureType;
import com.example.customkeyboardsystemlevel.config.KeyAction;
import com.example.customkeyboardsystemlevel.config.KeyboardConfig;
import com.example.customkeyboardsystemlevel.config.KeyboardConfigRepository;
import com.example.customkeyboardsystemlevel.config.KeyboardLayoutConfig;
import com.example.customkeyboardsystemlevel.config.LayerConfig;
import com.example.customkeyboardsystemlevel.config.LayerManager;
import com.example.customkeyboardsystemlevel.config.LayerType;
import com.example.customkeyboardsystemlevel.config.LayoutManager;
import com.example.customkeyboardsystemlevel.config.Orientation;
import com.example.customkeyboardsystemlevel.databinding.ActivityMainBinding;

import rikka.shizuku.Shizuku;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private static final int CODE_DRAW_OVER_OTHER_APP_PERMISSION = 2084;
    public static final String SHARED_PREFS_NAME = "CustomKeyboardPrefs";
    public static final String DATA_LIST_KEY = "dataList";
    // Constante para la acción del Broadcast
    public static final String ACTION_DATA_UPDATE = "com.example.customkeyboardsystemlevel.DATA_UPDATE";
    public static final String ACTION_STYLE_UPDATE = "com.example.customkeyboardsystemlevel.STYLE_UPDATE";
    public static final String ACTION_LAYOUT_UPDATE = "com.example.customkeyboardsystemlevel.LAYOUT_UPDATE";
    public static final String ACTION_CONFIG_IMPORTED = "com.example.customkeyboardsystemlevel.CONFIG_IMPORTED";
    public static final String EXTRA_ORIENTATION = "extraOrientation";
    public static final String EXTRA_LAYOUT_ID = "extraLayoutId";
    
    // NUEVAS CONSTANTES PARA PASAR EL ESTADO
    public static final String INITIAL_STATE_KEY = "initialState";
    public static final int STATE_WORKING_VALUE = 0; // Corresponde a StatefulButtonView.State.WORKING
    public static final int STATE_EDITING_VALUE = 1; // Corresponde a StatefulButtonView.State.EDITING
    
    // Bandera para rastrear el estado del FloatingButtonService iniciado desde MainActivity
    // NOTA: Esta bandera no rastrea el estado si el servicio fue iniciado por CustomKeyboardApp
    private boolean isFloatingButtonServiceActive = false; 

    // Variables para RecyclerView y data
    private static final int DEFAULT_INITIAL_X = 0;
    private static final int DEFAULT_INITIAL_Y_OFFSET = 100;
    private static final int OFFSET_INCREMENT = 150;

    private static final String STATE_SELECTED_ORIENTATION = "selected_orientation";
    private static final String STATE_SELECTED_LAYOUT_ID = "selected_layout_id";
    private static final String STATE_SELECTED_LAYER_ID = "selected_layer_id";
    private static final String STATE_EDITING_ACTIVE = "editing_active";
    private static final int MENU_LAYOUT_RENAME = 1;
    private static final int MENU_LAYOUT_DELETE = 2;
    private static final int MENU_LAYER_RENAME = 1;
    private static final int MENU_LAYER_DELETE = 2;
    private static final int MENU_BACKUP_EXPORT = 1;
    private static final int MENU_BACKUP_IMPORT = 2;
    private static final int REQUEST_CODE_SHIZUKU_PERMISSION = 3108;
    private static final String DEFAULT_BACKUP_FILENAME = "sugartype-config.json";
    private static final String MIME_TYPE_JSON = "application/json";
    private static final String MIME_TYPE_ANY = "*/*";
    private static final String MIME_TYPE_TEXT_PLAIN = "text/plain";
    private static final int IMPORT_READ_BUFFER_SIZE = 8192;

    private static final class ImportFileTooLargeException extends IOException {
    }

    private final ActivityResultLauncher<Intent> exportConfigLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    this::handleExportConfigResult
            );

    private final ActivityResultLauncher<Intent> importConfigLauncher =
            registerForActivityResult(
                    new ActivityResultContracts.StartActivityForResult(),
                    this::handleImportConfigResult
            );

    private KeyboardConfigRepository configRepository;
    private RecyclerView recyclerView;
    private MyAdapter adapter;
    private ArrayList<Integer> dataList;
    private Orientation selectedOrientation;
    private String selectedLayoutId;
    private String selectedLayerId;
    private Object shizukuPermissionListener;
    private Object shizukuBinderReceivedListener;
    private Object shizukuBinderDeadListener;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        configRepository = new KeyboardConfigRepository(this);
        selectedOrientation = KeyboardConfigRepository.resolveOrientation(this);
        if (savedInstanceState != null) {
            String savedOrientation = savedInstanceState.getString(STATE_SELECTED_ORIENTATION);
            if (savedOrientation != null) {
                selectedOrientation = Orientation.fromName(savedOrientation, selectedOrientation);
            }
            selectedLayoutId = savedInstanceState.getString(STATE_SELECTED_LAYOUT_ID);
            selectedLayerId = savedInstanceState.getString(STATE_SELECTED_LAYER_ID);
            isFloatingButtonServiceActive = savedInstanceState.getBoolean(STATE_EDITING_ACTIVE, false)
                    && FloatingButtonService.isEditingActive();
            if (isFloatingButtonServiceActive) {
                binding.buttonEditItem.setText(R.string.main_button_edit_on);
            }
        }

        dataList = new ArrayList<>();
        recyclerView = binding.recyclerViewList;
        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        adapter = new MyAdapter(dataList);
        adapter.setOnButtonStyleClickListener(this::openButtonStyleEditor);
        recyclerView.setAdapter(adapter);

        styleLayoutsCardContainer();
        styleLayersBarContainer();
        styleTrackpadPanelCard();

        binding.buttonOrientationPortrait.setOnClickListener(v -> selectOrientation(Orientation.PORTRAIT));
        binding.buttonOrientationLandscape.setOnClickListener(v -> selectOrientation(Orientation.LANDSCAPE));
        binding.buttonAddLayout.setOnClickListener(v -> openCreateLayoutDialog());
        binding.buttonLayoutMenu.setOnClickListener(this::showLayoutOptionsMenu);

        binding.buttonAddLayer.setOnClickListener(v -> openCreateLayerDialog());
        binding.buttonLayerMenu.setOnClickListener(this::showLayerOptionsMenu);
        binding.buttonOpenAccessibilitySettings.setOnClickListener(
                v -> AccessibilityPermissionHelper.openAccessibilitySettings(this)
        );
        binding.buttonAuthorizeShizuku.setOnClickListener(v -> requestShizukuPermission());
        registerShizukuUiListeners();

        binding.buttonAddItem.setOnClickListener(v -> addItem());
        binding.buttonRemoveItem.setOnClickListener(v -> removeItem());
        binding.buttonBackup.setOnClickListener(this::showBackupOptionsMenu);
        binding.buttonGeneralStyle.setOnClickListener(v -> openGeneralStyleEditor());
        
        // Listener para el botón "Edit"
        binding.buttonEditItem.setOnClickListener(v -> showEditPopup());

        refreshSelectedLayout();
        sendDataListBroadcast();
        checkOverlayPermission();
        FloatingBallService.syncWithConfig(this);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (selectedOrientation != null) {
            outState.putString(STATE_SELECTED_ORIENTATION, selectedOrientation.name());
        }
        if (selectedLayoutId != null) {
            outState.putString(STATE_SELECTED_LAYOUT_ID, selectedLayoutId);
        }
        if (selectedLayerId != null) {
            outState.putString(STATE_SELECTED_LAYER_ID, selectedLayerId);
        }
        outState.putBoolean(STATE_EDITING_ACTIVE, isFloatingButtonServiceActive);
    }

    private KeyboardLayoutConfig resolveSelectedLayout(KeyboardConfig config) {
        Orientation orientation = selectedOrientation != null
                ? selectedOrientation
                : KeyboardConfigRepository.resolveOrientation(this);
        return LayoutManager.resolveLayout(config, orientation, selectedLayoutId);
    }

    private void refreshSelectedLayout() {
        refreshSelectedLayout(true);
    }

    private void refreshSelectedLayout(boolean notifyFloatingLayout) {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        selectedOrientation = activeLayout.getOrientation();
        selectedLayoutId = activeLayout.getId();

        LayerConfig baseLayer = activeLayout.getBaseLayer();
        if (baseLayer != null && !baseLayer.isTrackpad()) {
            if (baseLayer.getButtons().isEmpty()) {
                baseLayer.addButton(new ButtonConfig("1", DEFAULT_INITIAL_X, DEFAULT_INITIAL_Y_OFFSET));
                configRepository.save(config);
            }
        } else if (activeLayout.getButtons().isEmpty()) {
            activeLayout.addButton(new ButtonConfig("1", DEFAULT_INITIAL_X, DEFAULT_INITIAL_Y_OFFSET));
            configRepository.save(config);
        }

        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        selectedLayerId = currentLayer != null ? currentLayer.getId() : activeLayout.getBaseLayerId();

        populateDataListForLayer(activeLayout, currentLayer);

        adapter.setSelectedLayout(selectedOrientation, selectedLayoutId, selectedLayerId);
        refreshLayoutsUi(config, activeLayout);
        refreshLayersUi(activeLayout, currentLayer);

        if (notifyFloatingLayout && isFloatingButtonServiceActive) {
            sendLayoutUpdateBroadcast();
        }
    }

    private List<ButtonConfig> resolveButtonsForLayer(KeyboardLayoutConfig activeLayout, LayerConfig layer) {
        if (activeLayout == null) {
            return Collections.emptyList();
        }
        if (layer != null && layer.isTrackpad()) {
            return layer.getTrackpadButtons();
        }
        if (layer != null) {
            return layer.getButtons();
        }
        return activeLayout.getButtons();
    }

    private void populateDataListForLayer(KeyboardLayoutConfig activeLayout, LayerConfig currentLayer) {
        dataList.clear();
        if (activeLayout == null) {
            return;
        }
        List<ButtonConfig> sourceButtons = resolveButtonsForLayer(activeLayout, currentLayer);
        for (ButtonConfig button : sourceButtons) {
            if (button == null || LayerConfig.TRACKPAD_SWITCH_BUTTON_ID.equals(button.getId())) {
                continue;
            }
            try {
                dataList.add(Integer.parseInt(button.getId().trim()));
            } catch (NumberFormatException e) {
                // Ignorar valores no numéricos
            }
        }
    }

    private ArrayList<Integer> buildNormalButtonIdsForIntent() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        ArrayList<Integer> ids = new ArrayList<>();
        if (activeLayout == null) {
            return ids;
        }
        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        List<ButtonConfig> sourceButtons = (currentLayer != null && !currentLayer.isTrackpad())
                ? currentLayer.getButtons()
                : activeLayout.getButtons();
        for (ButtonConfig button : sourceButtons) {
            if (button == null) {
                continue;
            }
            try {
                ids.add(Integer.parseInt(button.getId().trim()));
            } catch (NumberFormatException e) {
                // Ignorar valores no numéricos
            }
        }
        return ids;
    }

    private int nextAvailableButtonNumber() {
        int max = 0;
        for (Integer id : dataList) {
            if (id != null && id > max) {
                max = id;
            }
        }
        return max + 1;
    }

    private void addItem() {
        int newItem = nextAvailableButtonNumber();
        int position = dataList.size();
        dataList.add(newItem);
        adapter.notifyItemInserted(position);
        recyclerView.scrollToPosition(position);
        addButtonToRepository(newItem);
        updateCurrentLayoutMeta();
        sendDataListBroadcast();
    }

    private void removeItem() {
        if (!dataList.isEmpty()) {
            int position = dataList.size() - 1;
            int removedItem = dataList.remove(position);
            adapter.notifyItemRemoved(position);
            removeButtonFromRepository(removedItem);
            updateCurrentLayoutMeta();
            sendDataListBroadcast();
        } else {
            Toast.makeText(this, "La lista está vacía.", Toast.LENGTH_SHORT).show();
        }
    }
    
    /**
     * MODIFICADO: Método para alternar (toggle) el FloatingButtonService.
     * 1. Detiene el servicio si está activo.
     * 2. Inicia el servicio si está inactivo.
     */
    private void showEditPopup() {
        Intent serviceIntent = new Intent(this, FloatingButtonService.class);
        
        if (isFloatingButtonServiceActive) {
            // DETENER EL MODO EDICIÓN (Toggle OFF) sin afectar nunca el modo WORKING
            FloatingButtonService.stopEditingIfActive();
            syncEditButtonState(false);
            InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null && binding != null) {
                imm.hideSoftInputFromWindow(binding.getRoot().getWindowToken(), 0);
            }
            Toast.makeText(this, "Floating Button Service Stopped", Toast.LENGTH_SHORT).show();

        } else {
            // 1. Verificar el permiso de superposición (draw over other apps)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                // Si no tiene permiso, solicita el permiso y NO inicia el servicio
                checkOverlayPermission();
                return; 
            }
            
            // INICIAR EL SERVICIO (Toggle ON)
            
            // 2. Pasar la lista de datos actual del layout normal al servicio
            serviceIntent.putIntegerArrayListExtra(DATA_LIST_KEY, buildNormalButtonIdsForIntent());
            if (selectedOrientation != null) {
                serviceIntent.putExtra(EXTRA_ORIENTATION, selectedOrientation.name());
            }
            if (selectedLayoutId != null) {
                serviceIntent.putExtra(EXTRA_LAYOUT_ID, selectedLayoutId);
            }
            if (selectedLayerId != null) {
                serviceIntent.putExtra(FloatingButtonService.EXTRA_ACTIVE_LAYER_ID, selectedLayerId);
            }
            
            // MODIFICACIÓN: Establecer el estado inicial a EDITING
            serviceIntent.putExtra(INITIAL_STATE_KEY, STATE_EDITING_VALUE); // EDITING
            
            // 3. Iniciar el servicio
            startService(serviceIntent);
            syncEditButtonState(true);
            Toast.makeText(this, "Floating Button Service Started", Toast.LENGTH_SHORT).show();
        }
    }


    private void addButtonToRepository(int itemNumber) {
        String buttonId = String.valueOf(itemNumber);
        if (LayerConfig.TRACKPAD_SWITCH_BUTTON_ID.equals(buttonId)) {
            return;
        }
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        if (currentLayer != null && currentLayer.isTrackpad()) {
            List<ButtonConfig> updated = new ArrayList<>(currentLayer.getTrackpadButtons());
            int defaultY = DEFAULT_INITIAL_Y_OFFSET + (updated.size() * OFFSET_INCREMENT);
            updated.add(new ButtonConfig(buttonId, DEFAULT_INITIAL_X, defaultY));
            if (LayerManager.updateTrackpadButtons(activeLayout, currentLayer.getId(), updated)) {
                configRepository.save(config);
            }
            return;
        }
        if (currentLayer != null) {
            int defaultY = DEFAULT_INITIAL_Y_OFFSET + (currentLayer.getButtons().size() * OFFSET_INCREMENT);
            if (currentLayer.addButton(new ButtonConfig(buttonId, DEFAULT_INITIAL_X, defaultY))) {
                configRepository.save(config);
            }
            return;
        }
        int defaultY = DEFAULT_INITIAL_Y_OFFSET + (activeLayout.getButtons().size() * OFFSET_INCREMENT);
        if (activeLayout.addButton(new ButtonConfig(buttonId, DEFAULT_INITIAL_X, defaultY))) {
            configRepository.save(config);
        }
    }

    private void removeButtonFromRepository(int itemNumber) {
        String buttonId = String.valueOf(itemNumber);
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        if (currentLayer != null && currentLayer.isTrackpad()) {
            List<ButtonConfig> updated = new ArrayList<>();
            boolean removed = false;
            for (ButtonConfig existing : currentLayer.getTrackpadButtons()) {
                if (existing != null && buttonId.equals(existing.getId())) {
                    removed = true;
                } else if (existing != null) {
                    updated.add(existing);
                }
            }
            if (removed && LayerManager.updateTrackpadButtons(activeLayout, currentLayer.getId(), updated)) {
                for (GestureType gesture : GestureType.values()) {
                    currentLayer.setAction(buttonId, gesture, KeyAction.none());
                }
                configRepository.save(config);
            }
            return;
        }
        if (currentLayer != null) {
            if (currentLayer.removeButton(buttonId)) {
                for (GestureType gesture : GestureType.values()) {
                    currentLayer.setAction(buttonId, gesture, KeyAction.none());
                }
                configRepository.save(config);
            }
            return;
        }
        if (activeLayout.removeButton(buttonId)) {
            configRepository.save(config);
        }
    }

    private void sendDataListBroadcast() {
        Intent intent = new Intent(ACTION_DATA_UPDATE);
        intent.putIntegerArrayListExtra(DATA_LIST_KEY, buildNormalButtonIdsForIntent());
        if (selectedOrientation != null) {
            intent.putExtra(EXTRA_ORIENTATION, selectedOrientation.name());
        }
        if (selectedLayoutId != null) {
            intent.putExtra(EXTRA_LAYOUT_ID, selectedLayoutId);
        }
        if (selectedLayerId != null) {
            intent.putExtra(FloatingButtonService.EXTRA_ACTIVE_LAYER_ID, selectedLayerId);
        }
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private void sendLayoutUpdateBroadcast() {
        Intent intent = new Intent(ACTION_LAYOUT_UPDATE);
        intent.putIntegerArrayListExtra(DATA_LIST_KEY, buildNormalButtonIdsForIntent());
        if (selectedOrientation != null) {
            intent.putExtra(EXTRA_ORIENTATION, selectedOrientation.name());
        }
        if (selectedLayoutId != null) {
            intent.putExtra(EXTRA_LAYOUT_ID, selectedLayoutId);
        }
        if (selectedLayerId != null) {
            intent.putExtra(FloatingButtonService.EXTRA_ACTIVE_LAYER_ID, selectedLayerId);
        }
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private void sendConfigImportedBroadcast() {
        Intent intent = new Intent(ACTION_CONFIG_IMPORTED);
        intent.putIntegerArrayListExtra(DATA_LIST_KEY, buildNormalButtonIdsForIntent());
        if (selectedOrientation != null) {
            intent.putExtra(EXTRA_ORIENTATION, selectedOrientation.name());
        }
        if (selectedLayoutId != null) {
            intent.putExtra(EXTRA_LAYOUT_ID, selectedLayoutId);
        }
        if (selectedLayerId != null) {
            intent.putExtra(FloatingButtonService.EXTRA_ACTIVE_LAYER_ID, selectedLayerId);
        }
        LocalBroadcastManager.getInstance(this).sendBroadcast(intent);
    }

    private void openGeneralStyleEditor() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        ButtonStyle currentStyle = activeLayout != null
                ? activeLayout.getDefaultStyle()
                : ButtonStyle.defaultTranslucent();
        ButtonStyleEditorDialog.show(
                this,
                currentStyle,
                config.isFloatingButtonAnimationEnabled(),
                config.isUserWordLearningEnabled(),
                config.isFloatingBallEnabled(),
                config.getTrackpadEdgeStripDp(),
                this::saveGeneralStyle
        );
    }

    private void saveGeneralStyle(
            ButtonStyle newStyle,
            boolean animationEnabled,
            boolean userWordLearningEnabled,
            boolean floatingBallEnabled,
            int trackpadEdgeStripDp
    ) {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        activeLayout.setDefaultStyle(newStyle);
        config.setFloatingButtonAnimationEnabled(animationEnabled);
        config.setUserWordLearningEnabled(userWordLearningEnabled);
        config.setFloatingBallEnabled(floatingBallEnabled);
        config.setTrackpadEdgeStripDp(trackpadEdgeStripDp);
        configRepository.save(config);
        adapter.notifyDataSetChanged();
        LocalBroadcastManager.getInstance(this).sendBroadcast(new Intent(ACTION_STYLE_UPDATE));
        if (floatingBallEnabled && !FloatingBallService.canDrawOverlays(this)) {
            Toast.makeText(
                    this,
                    R.string.floating_ball_overlay_permission_needed,
                    Toast.LENGTH_LONG
            ).show();
            checkOverlayPermission();
        }
        FloatingBallService.syncWithConfig(this);
    }

    private ButtonConfig findButtonForActiveLayer(
            KeyboardLayoutConfig activeLayout,
            LayerConfig activeLayer,
            String buttonId
    ) {
        if (activeLayout == null || buttonId == null) {
            return null;
        }
        if (activeLayer != null && activeLayer.isTrackpad()) {
            return activeLayer.findTrackpadButton(buttonId);
        }
        if (activeLayer != null) {
            return activeLayer.findButtonById(buttonId);
        }
        return activeLayout.findButtonById(buttonId);
    }

    private boolean updateNormalLayerButtonStyleOverride(
            LayerConfig activeLayer,
            String buttonId,
            ButtonStyle newStyle
    ) {
        if (activeLayer == null || activeLayer.isTrackpad() || buttonId == null) {
            return false;
        }
        List<ButtonConfig> updated = new ArrayList<>();
        boolean found = false;
        for (ButtonConfig existing : activeLayer.getButtons()) {
            if (existing == null) {
                continue;
            }
            if (buttonId.equals(existing.getId())) {
                existing.setStyleOverride(newStyle);
                found = true;
            }
            updated.add(existing);
        }
        if (found) {
            activeLayer.setButtons(updated);
        }
        return found;
    }

    private boolean updateTrackpadButtonStyleOverride(
            KeyboardLayoutConfig activeLayout,
            LayerConfig activeLayer,
            String buttonId,
            ButtonStyle newStyle
    ) {
        if (activeLayout == null || activeLayer == null || !activeLayer.isTrackpad() || buttonId == null) {
            return false;
        }
        List<ButtonConfig> updated = new ArrayList<>();
        boolean found = false;
        for (ButtonConfig existing : activeLayer.getTrackpadButtons()) {
            if (existing == null) {
                continue;
            }
            if (buttonId.equals(existing.getId())) {
                existing.setStyleOverride(newStyle);
                found = true;
            }
            updated.add(existing);
        }
        return found && LayerManager.updateTrackpadButtons(activeLayout, activeLayer.getId(), updated);
    }

    private void openButtonStyleEditor(int itemNumber) {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        String buttonId = String.valueOf(itemNumber);
        LayerConfig activeLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        ButtonConfig button = findButtonForActiveLayer(activeLayout, activeLayer, buttonId);
        if (button == null) {
            return;
        }
        String previewText = "";
        if (activeLayer != null) {
            KeyAction clickAction = activeLayer.getAction(buttonId, GestureType.CLICK);
            if (clickAction.getType() == ActionType.TEXT) {
                previewText = clickAction.getValue();
            }
        }
        ButtonStyleEditorDialog.showForButton(
                this,
                itemNumber,
                previewText,
                activeLayout.getDefaultStyle(),
                button.getStyleOverride(),
                newStyle -> saveButtonStyleOverride(itemNumber, newStyle),
                () -> clearButtonStyleOverride(itemNumber)
        );
    }

    private void saveButtonStyleOverride(int itemNumber, ButtonStyle newStyle) {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        String buttonId = String.valueOf(itemNumber);
        LayerConfig activeLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        if (activeLayer != null && activeLayer.isTrackpad()) {
            if (!updateTrackpadButtonStyleOverride(activeLayout, activeLayer, buttonId, newStyle)) {
                return;
            }
        } else if (activeLayer != null) {
            if (!updateNormalLayerButtonStyleOverride(activeLayer, buttonId, newStyle)) {
                return;
            }
        } else {
            ButtonConfig button = activeLayout.findButtonById(buttonId);
            if (button == null) {
                return;
            }
            button.setStyleOverride(newStyle);
        }
        configRepository.save(config);
        notifyButtonItemChanged(itemNumber);
        LocalBroadcastManager.getInstance(this).sendBroadcast(new Intent(ACTION_STYLE_UPDATE));
    }

    private void clearButtonStyleOverride(int itemNumber) {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        String buttonId = String.valueOf(itemNumber);
        LayerConfig activeLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        if (activeLayer != null && activeLayer.isTrackpad()) {
            if (!updateTrackpadButtonStyleOverride(activeLayout, activeLayer, buttonId, null)) {
                return;
            }
        } else if (activeLayer != null) {
            if (!updateNormalLayerButtonStyleOverride(activeLayer, buttonId, null)) {
                return;
            }
        } else {
            ButtonConfig button = activeLayout.findButtonById(buttonId);
            if (button == null) {
                return;
            }
            button.setStyleOverride(null);
        }
        configRepository.save(config);
        notifyButtonItemChanged(itemNumber);
        LocalBroadcastManager.getInstance(this).sendBroadcast(new Intent(ACTION_STYLE_UPDATE));
    }

    private void notifyButtonItemChanged(int itemNumber) {
        int index = dataList.indexOf(itemNumber);
        if (index >= 0) {
            adapter.notifyItemChanged(index);
        } else {
            adapter.notifyDataSetChanged();
        }
    }

    private void styleLayoutsCardContainer() {
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setColor(ContextCompat.getColor(this, R.color.style_surface_bg));
        cardBg.setCornerRadius(dpToPx(12));
        cardBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.style_border_soft));
        binding.layoutsCard.setBackground(cardBg);

        GradientDrawable toggleBg = new GradientDrawable();
        toggleBg.setShape(GradientDrawable.RECTANGLE);
        toggleBg.setColor(ContextCompat.getColor(this, R.color.style_sheet_bg));
        toggleBg.setCornerRadius(dpToPx(10));
        toggleBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.style_border_soft));
        binding.orientationToggle.setBackground(toggleBg);

        GradientDrawable activeTagBg = new GradientDrawable();
        activeTagBg.setShape(GradientDrawable.RECTANGLE);
        activeTagBg.setColor(ContextCompat.getColor(this, R.color.layout_active_badge_bg));
        activeTagBg.setCornerRadius(dpToPx(999));
        binding.textViewLayoutActiveTag.setBackground(activeTagBg);
    }

    private void refreshLayoutsUi(KeyboardConfig config, KeyboardLayoutConfig activeLayout) {
        int portraitCount = config.getLayoutsForOrientation(Orientation.PORTRAIT).size();
        int landscapeCount = config.getLayoutsForOrientation(Orientation.LANDSCAPE).size();

        binding.buttonOrientationPortrait.setText(getString(
                R.string.layout_orientation_tab_label,
                getString(R.string.layout_orientation_portrait),
                portraitCount
        ));
        binding.buttonOrientationLandscape.setText(getString(
                R.string.layout_orientation_tab_label,
                getString(R.string.layout_orientation_landscape),
                landscapeCount
        ));

        boolean isPortrait = selectedOrientation != Orientation.LANDSCAPE;
        styleOrientationTab(binding.buttonOrientationPortrait, isPortrait);
        styleOrientationTab(binding.buttonOrientationLandscape, !isPortrait);

        List<KeyboardLayoutConfig> layouts = config.getLayoutsForOrientation(selectedOrientation);
        binding.layoutChipsContainer.removeAllViews();
        for (int i = 0; i < layouts.size(); i++) {
            KeyboardLayoutConfig layout = layouts.get(i);
            boolean isSelected = layout.getId().equals(selectedLayoutId);
            TextView chip = buildLayoutChip(layout, isSelected, i < layouts.size() - 1);
            binding.layoutChipsContainer.addView(chip);
        }

        updateLayoutMeta(activeLayout);
        binding.textViewLayoutActiveTag.setText(isPortrait
                ? R.string.layout_active_tag_portrait
                : R.string.layout_active_tag_landscape);
    }

    private void styleOrientationTab(TextView tabView, boolean isSelected) {
        if (isSelected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.RECTANGLE);
            bg.setColor(ContextCompat.getColor(this, R.color.style_primary));
            bg.setCornerRadius(dpToPx(7));
            tabView.setBackground(bg);
            tabView.setTextColor(ContextCompat.getColor(this, R.color.style_on_primary));
        } else {
            tabView.setBackgroundColor(Color.TRANSPARENT);
            tabView.setTextColor(ContextCompat.getColor(this, R.color.style_text_muted));
        }
    }

    private TextView buildLayoutChip(KeyboardLayoutConfig layout, boolean isSelected, boolean addEndMargin) {
        TextView chip = new TextView(this);
        chip.setText(layout.getName());
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setSingleLine(true);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setPadding(dpToPx(11), dpToPx(6), dpToPx(11), dpToPx(6));

        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setShape(GradientDrawable.RECTANGLE);
        chipBg.setCornerRadius(dpToPx(18));
        if (isSelected) {
            int onPrimary = ContextCompat.getColor(this, R.color.style_on_primary);
            chipBg.setColor(ContextCompat.getColor(this, R.color.style_primary));
            chip.setTextColor(onPrimary);
            GradientDrawable activeDot = new GradientDrawable();
            activeDot.setShape(GradientDrawable.OVAL);
            activeDot.setColor(onPrimary);
            int dotSize = dpToPx(6);
            activeDot.setBounds(0, 0, dotSize, dotSize);
            chip.setCompoundDrawables(activeDot, null, null, null);
            chip.setCompoundDrawablePadding(dpToPx(5));
        } else {
            chipBg.setColor(ContextCompat.getColor(this, R.color.style_sheet_bg));
            chipBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.style_border_soft));
            chip.setTextColor(ContextCompat.getColor(this, R.color.style_text_main));
        }
        chip.setBackground(chipBg);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        if (addEndMargin) {
            lp.setMarginEnd(dpToPx(6));
        }
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> selectLayout(layout.getId()));
        return chip;
    }

    private void updateCurrentLayoutMeta() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout != null) {
            updateLayoutMeta(activeLayout);
        }
    }

    private void updateLayoutMeta(KeyboardLayoutConfig layout) {
        if (layout == null) {
            return;
        }
        LayerConfig currentLayer = LayerManager.resolveLayer(layout, selectedLayerId);
        int buttonCount = resolveButtonsForLayer(layout, currentLayer).size();
        int layerCount = layout.getLayers().size();
        String buttonsLabel = buttonCount == 1
                ? getString(R.string.layout_button_count_single)
                : getString(R.string.layout_button_count_multiple, buttonCount);
        String layersLabel = layerCount == 1
                ? getString(R.string.layer_count_single)
                : getString(R.string.layer_count_multiple, layerCount);
        binding.textViewLayoutMeta.setText(getString(R.string.layout_meta_format, buttonsLabel, layersLabel));
    }

    private void selectOrientation(Orientation orientation) {
        if (orientation == null || orientation == selectedOrientation) {
            return;
        }
        selectedOrientation = orientation;
        selectedLayoutId = null;
        selectedLayerId = null;
        refreshSelectedLayout();
    }

    private void selectLayout(String layoutId) {
        if (layoutId == null || layoutId.equals(selectedLayoutId)) {
            return;
        }
        configRepository.setActiveLayout(selectedOrientation, layoutId);
        selectedLayoutId = layoutId;
        selectedLayerId = null;
        refreshSelectedLayout();
    }

    private void openCreateLayoutDialog() {
        Orientation targetOrientation = selectedOrientation != null
                ? selectedOrientation
                : Orientation.PORTRAIT;
        LayoutDialogHelper.showCreateDialog(this, targetOrientation, cleanName -> {
            KeyboardLayoutConfig created = configRepository.addLayout(targetOrientation, cleanName);
            if (created == null) {
                return;
            }
            selectedOrientation = targetOrientation;
            selectedLayoutId = created.getId();
            selectedLayerId = null;
            refreshSelectedLayout();
            binding.layoutsScrollView.post(() -> binding.layoutsScrollView.fullScroll(View.FOCUS_RIGHT));
            Toast.makeText(
                    this,
                    getString(R.string.layout_toast_created, created.getName()),
                    Toast.LENGTH_SHORT
            ).show();
        });
    }

    private void showLayoutOptionsMenu(View anchor) {
        PopupMenu popupMenu = new PopupMenu(this, anchor);
        Menu menu = popupMenu.getMenu();
        menu.add(Menu.NONE, MENU_LAYOUT_RENAME, 0, R.string.layout_menu_rename);
        menu.add(Menu.NONE, MENU_LAYOUT_DELETE, 1, R.string.layout_menu_delete);
        popupMenu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_LAYOUT_RENAME) {
                openRenameLayoutDialog();
                return true;
            }
            if (item.getItemId() == MENU_LAYOUT_DELETE) {
                tryDeleteSelectedLayout();
                return true;
            }
            return false;
        });
        popupMenu.show();
    }

    private void openRenameLayoutDialog() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        String targetLayoutId = activeLayout.getId();
        LayoutDialogHelper.showRenameDialog(this, activeLayout.getName(), cleanName -> {
            if (configRepository.renameLayout(targetLayoutId, cleanName)) {
                refreshSelectedLayout();
                Toast.makeText(
                        this,
                        getString(R.string.layout_toast_renamed, cleanName),
                        Toast.LENGTH_SHORT
                ).show();
            }
        });
    }

    private void tryDeleteSelectedLayout() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        Orientation targetOrientation = activeLayout.getOrientation();
        if (!LayoutManager.canDeleteLayout(config, targetOrientation)) {
            Toast.makeText(this, R.string.layout_toast_min_one, Toast.LENGTH_SHORT).show();
            return;
        }
        String layoutIdToDelete = activeLayout.getId();
        String layoutNameToDelete = activeLayout.getName();
        LayoutDialogHelper.showDeleteDialog(this, layoutNameToDelete, () -> {
            if (configRepository.deleteLayout(targetOrientation, layoutIdToDelete)) {
                selectedLayoutId = null;
                selectedLayerId = null;
                refreshSelectedLayout();
                Toast.makeText(
                        this,
                        getString(R.string.layout_toast_deleted, layoutNameToDelete),
                        Toast.LENGTH_SHORT
                ).show();
            } else {
                Toast.makeText(this, R.string.layout_toast_min_one, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void styleLayersBarContainer() {
        GradientDrawable barBg = new GradientDrawable();
        barBg.setShape(GradientDrawable.RECTANGLE);
        barBg.setColor(ContextCompat.getColor(this, R.color.style_surface_bg));
        barBg.setCornerRadius(dpToPx(12));
        barBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.style_border_soft));
        binding.layersBar.setBackground(barBg);
    }

    private void styleTrackpadPanelCard() {
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setShape(GradientDrawable.RECTANGLE);
        cardBg.setColor(ContextCompat.getColor(this, R.color.style_surface_bg));
        cardBg.setCornerRadius(dpToPx(14));
        cardBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.style_border_soft));
        binding.trackpadPanelCard.setBackground(cardBg);

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.RECTANGLE);
        badgeBg.setColor(ContextCompat.getColor(this, R.color.layer_trackpad_bg));
        badgeBg.setCornerRadius(dpToPx(999));
        badgeBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.layer_trackpad_border));
        binding.textViewTrackpadBadge.setBackground(badgeBg);
    }

    private void styleTrackpadStatusBox(LinearLayout box, TextView statusView, boolean active) {
        GradientDrawable boxBg = new GradientDrawable();
        boxBg.setShape(GradientDrawable.RECTANGLE);
        boxBg.setCornerRadius(dpToPx(12));
        if (active) {
            boxBg.setColor(ContextCompat.getColor(this, R.color.layout_active_badge_bg));
            boxBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.layout_active_badge_text));
            statusView.setTextColor(ContextCompat.getColor(this, R.color.layout_active_badge_text));
        } else {
            boxBg.setColor(ContextCompat.getColor(this, R.color.trackpad_warn_bg));
            boxBg.setStroke(dpToPx(1), ContextCompat.getColor(this, R.color.trackpad_warn_border));
            statusView.setTextColor(ContextCompat.getColor(this, R.color.trackpad_warn_text));
        }
        box.setBackground(boxBg);
    }

    private void refreshTrackpadAccessibilityUi() {
        if (binding == null) {
            return;
        }
        boolean enabled = AccessibilityPermissionHelper.isAccessibilityServiceEnabled(this);
        styleTrackpadStatusBox(binding.accessibilityStatusBox, binding.textViewAccessibilityStatus, enabled);
        if (enabled) {
            binding.textViewAccessibilityStatus.setText(R.string.trackpad_accessibility_status_on);
            binding.textViewAccessibilityDescription.setText(R.string.trackpad_accessibility_desc_on);
            binding.buttonOpenAccessibilitySettings.setVisibility(View.GONE);
        } else {
            binding.textViewAccessibilityStatus.setText(R.string.trackpad_accessibility_status_off);
            binding.textViewAccessibilityDescription.setText(R.string.trackpad_accessibility_desc_off);
            binding.buttonOpenAccessibilitySettings.setVisibility(View.VISIBLE);
        }
    }

    private void refreshTrackpadShizukuUi() {
        if (binding == null) {
            return;
        }
        ShizukuDragClient.Status status = ShizukuDragClient.queryStatus(this);
        boolean ready = status == ShizukuDragClient.Status.READY;
        styleTrackpadStatusBox(binding.shizukuStatusBox, binding.textViewShizukuStatus, ready);
        if (status == ShizukuDragClient.Status.READY) {
            binding.textViewShizukuStatus.setText(R.string.trackpad_shizuku_status_on);
            binding.textViewShizukuDescription.setText(R.string.trackpad_shizuku_desc_on);
            binding.buttonAuthorizeShizuku.setVisibility(View.GONE);
        } else if (status == ShizukuDragClient.Status.PERMISSION_REQUIRED) {
            binding.textViewShizukuStatus.setText(R.string.trackpad_shizuku_status_permission);
            binding.textViewShizukuDescription.setText(R.string.trackpad_shizuku_desc_permission);
            binding.buttonAuthorizeShizuku.setVisibility(View.VISIBLE);
        } else {
            binding.textViewShizukuStatus.setText(R.string.trackpad_shizuku_status_stopped);
            binding.textViewShizukuDescription.setText(R.string.trackpad_shizuku_desc_stopped);
            binding.buttonAuthorizeShizuku.setVisibility(View.GONE);
        }
    }

    private void requestShizukuPermission() {
        ShizukuDragClient.requestPermission(REQUEST_CODE_SHIZUKU_PERMISSION);
        refreshTrackpadShizukuUi();
    }

    private void registerShizukuUiListeners() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        ShizukuUiListenerHelper.register(this);
    }

    private void unregisterShizukuUiListeners() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        ShizukuUiListenerHelper.unregister(this);
    }

    @RequiresApi(Build.VERSION_CODES.M)
    private static final class ShizukuUiListenerHelper {
        private ShizukuUiListenerHelper() {
        }

        static void register(final MainActivity activity) {
            try {
                Shizuku.OnRequestPermissionResultListener permListener =
                        (requestCode, grantResult) -> activity.runOnUiThread(activity::refreshTrackpadShizukuUi);
                Shizuku.OnBinderReceivedListener receivedListener =
                        () -> activity.runOnUiThread(activity::refreshTrackpadShizukuUi);
                Shizuku.OnBinderDeadListener deadListener =
                        () -> activity.runOnUiThread(activity::refreshTrackpadShizukuUi);
                activity.shizukuPermissionListener = permListener;
                activity.shizukuBinderReceivedListener = receivedListener;
                activity.shizukuBinderDeadListener = deadListener;
                Shizuku.addRequestPermissionResultListener(permListener);
                Shizuku.addBinderReceivedListenerSticky(receivedListener);
                Shizuku.addBinderDeadListener(deadListener);
            } catch (Throwable ignored) {
                // Ignorar en dispositivos sin soporte Shizuku.
            }
        }

        static void unregister(MainActivity activity) {
            try {
                if (activity.shizukuPermissionListener instanceof Shizuku.OnRequestPermissionResultListener) {
                    Shizuku.removeRequestPermissionResultListener(
                            (Shizuku.OnRequestPermissionResultListener) activity.shizukuPermissionListener
                    );
                }
                if (activity.shizukuBinderReceivedListener instanceof Shizuku.OnBinderReceivedListener) {
                    Shizuku.removeBinderReceivedListener(
                            (Shizuku.OnBinderReceivedListener) activity.shizukuBinderReceivedListener
                    );
                }
                if (activity.shizukuBinderDeadListener instanceof Shizuku.OnBinderDeadListener) {
                    Shizuku.removeBinderDeadListener(
                            (Shizuku.OnBinderDeadListener) activity.shizukuBinderDeadListener
                    );
                }
            } catch (Throwable ignored) {
                // Ignorar al cerrar.
            } finally {
                activity.shizukuPermissionListener = null;
                activity.shizukuBinderReceivedListener = null;
                activity.shizukuBinderDeadListener = null;
            }
        }
    }

    private void updateLayerContentVisibility(LayerConfig currentLayer) {
        boolean isTrackpad = currentLayer != null && currentLayer.isTrackpad();
        binding.recyclerViewList.setVisibility(View.VISIBLE);
        if (isTrackpad) {
            binding.trackpadLayerContainer.setVisibility(View.VISIBLE);
            refreshTrackpadAccessibilityUi();
            refreshTrackpadShizukuUi();
        } else {
            binding.trackpadLayerContainer.setVisibility(View.GONE);
        }
    }

    private String getLayerTypeLabel(LayerType type) {
        return type == LayerType.TRACKPAD
                ? getString(R.string.layer_type_trackpad)
                : getString(R.string.layer_type_normal);
    }

    private void refreshLayersUi() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (activeLayout == null) {
            return;
        }
        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        selectedLayerId = currentLayer != null ? currentLayer.getId() : activeLayout.getBaseLayerId();

        populateDataListForLayer(activeLayout, currentLayer);
        if (!String.valueOf(selectedLayerId).equals(String.valueOf(adapter.getSelectedLayerId()))) {
            adapter.setSelectedLayerId(selectedLayerId);
        } else {
            adapter.notifyDataSetChanged();
        }
        updateLayoutMeta(activeLayout);
        refreshLayersUi(activeLayout, currentLayer);
    }

    private void refreshLayersUi(KeyboardLayoutConfig activeLayout, LayerConfig currentLayer) {
        if (activeLayout == null) {
            return;
        }
        List<LayerConfig> layers = activeLayout.getLayers();

        binding.layerChipsContainer.removeAllViews();
        for (int i = 0; i < layers.size(); i++) {
            LayerConfig layer = layers.get(i);
            boolean isSelected = layer.getId().equals(selectedLayerId);
            View chip = buildLayerChip(layer, isSelected, i < layers.size() - 1);
            binding.layerChipsContainer.addView(chip);
        }

        String layerName = currentLayer != null ? currentLayer.getName() : "";
        LayerType layerType = currentLayer != null ? currentLayer.getType() : LayerType.NORMAL;
        String prefix = getString(R.string.layer_editing_prefix);
        SpannableStringBuilder contextText = new SpannableStringBuilder(prefix);
        contextText.append(" ");
        int nameStart = contextText.length();
        contextText.append(layerName);
        contextText.setSpan(
                new StyleSpan(Typeface.BOLD),
                nameStart,
                contextText.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
        contextText.setSpan(
                new ForegroundColorSpan(ContextCompat.getColor(this, R.color.style_text_main)),
                nameStart,
                contextText.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        );
        contextText.append(" ");
        contextText.append(getString(R.string.layer_editing_type_suffix, getLayerTypeLabel(layerType)));
        binding.textViewEditingLayer.setText(contextText);

        int layerCount = layers.size();
        binding.textViewLayerCount.setText(layerCount == 1
                ? getString(R.string.layer_count_single)
                : getString(R.string.layer_count_multiple, layerCount));

        updateLayerContentVisibility(currentLayer);
    }

    private View buildLayerChip(LayerConfig layer, boolean isSelected, boolean addEndMargin) {
        boolean isTrackpad = layer.isTrackpad();

        LinearLayout chip = new LinearLayout(this);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setClickable(true);
        chip.setFocusable(true);
        chip.setPadding(dpToPx(11), dpToPx(6), dpToPx(11), dpToPx(6));

        GradientDrawable chipBg = new GradientDrawable();
        chipBg.setShape(GradientDrawable.RECTANGLE);
        chipBg.setCornerRadius(dpToPx(18));
        if (isSelected) {
            chipBg.setColor(ContextCompat.getColor(this, R.color.style_primary));
        } else {
            chipBg.setColor(ContextCompat.getColor(this, R.color.style_sheet_bg));
            int strokeColor = isTrackpad ? R.color.layer_trackpad_border : R.color.style_border_soft;
            chipBg.setStroke(dpToPx(1), ContextCompat.getColor(this, strokeColor));
        }
        chip.setBackground(chipBg);

        TextView nameView = new TextView(this);
        nameView.setText(layer.getName());
        nameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        nameView.setTypeface(Typeface.DEFAULT_BOLD);
        nameView.setSingleLine(true);
        nameView.setTextColor(ContextCompat.getColor(
                this,
                isSelected ? R.color.style_on_primary : R.color.style_text_main
        ));
        chip.addView(nameView);

        TextView typeBadge = new TextView(this);
        typeBadge.setText(getLayerTypeLabel(layer.getType()));
        typeBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        typeBadge.setTypeface(Typeface.DEFAULT_BOLD);
        typeBadge.setSingleLine(true);
        typeBadge.setPadding(dpToPx(6), dpToPx(1), dpToPx(6), dpToPx(1));

        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setShape(GradientDrawable.RECTANGLE);
        badgeBg.setCornerRadius(dpToPx(999));
        if (isSelected) {
            badgeBg.setColor(ContextCompat.getColor(this, R.color.layer_chip_tag_selected_bg));
            typeBadge.setTextColor(ContextCompat.getColor(this, R.color.style_on_primary));
        } else if (isTrackpad) {
            badgeBg.setColor(ContextCompat.getColor(this, R.color.layer_trackpad_bg));
            typeBadge.setTextColor(ContextCompat.getColor(this, R.color.layer_trackpad_text));
        } else {
            badgeBg.setColor(ContextCompat.getColor(this, R.color.layer_normal_badge_bg));
            typeBadge.setTextColor(ContextCompat.getColor(this, R.color.layer_normal_badge_text));
        }
        typeBadge.setBackground(badgeBg);

        LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        badgeLp.setMarginStart(dpToPx(5));
        typeBadge.setLayoutParams(badgeLp);
        chip.addView(typeBadge);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        if (addEndMargin) {
            lp.setMarginEnd(dpToPx(6));
        }
        chip.setLayoutParams(lp);
        chip.setOnClickListener(v -> selectLayer(layer.getId()));
        return chip;
    }

    private void selectLayer(String layerId) {
        if (layerId == null || layerId.equals(selectedLayerId)) {
            return;
        }
        selectedLayerId = layerId;
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        populateDataListForLayer(activeLayout, currentLayer);
        adapter.setSelectedLayerId(selectedLayerId);
        updateLayoutMeta(activeLayout);
        refreshLayersUi(activeLayout, currentLayer);
        if (isFloatingButtonServiceActive) {
            sendLayoutUpdateBroadcast();
        }
    }

    private void openCreateLayerDialog() {
        LayerDialogHelper.showCreateDialog(this, (cleanName, layerType) -> {
            LayerConfig created = configRepository.addLayer(
                    selectedOrientation,
                    selectedLayoutId,
                    cleanName,
                    layerType,
                    selectedLayerId
            );
            if (created == null) {
                return;
            }
            selectedLayerId = created.getId();
            KeyboardConfig config = configRepository.load();
            KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
            LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
            populateDataListForLayer(activeLayout, currentLayer);
            adapter.setSelectedLayerId(selectedLayerId);
            updateLayoutMeta(activeLayout);
            refreshLayersUi(activeLayout, currentLayer);
            if (isFloatingButtonServiceActive) {
                sendLayoutUpdateBroadcast();
            }
            binding.layersScrollView.post(() -> binding.layersScrollView.fullScroll(View.FOCUS_RIGHT));
            Toast.makeText(
                    this,
                    getString(
                            R.string.layer_toast_created_with_type,
                            created.getName(),
                            getLayerTypeLabel(created.getType())
                    ),
                    Toast.LENGTH_SHORT
            ).show();
        });
    }

    private void showLayerOptionsMenu(View anchor) {
        PopupMenu popupMenu = new PopupMenu(this, anchor);
        Menu menu = popupMenu.getMenu();
        menu.add(Menu.NONE, MENU_LAYER_RENAME, 0, R.string.layer_menu_rename);
        menu.add(Menu.NONE, MENU_LAYER_DELETE, 1, R.string.layer_menu_delete);
        popupMenu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_LAYER_RENAME) {
                openRenameLayerDialog();
                return true;
            }
            if (item.getItemId() == MENU_LAYER_DELETE) {
                tryDeleteSelectedLayer();
                return true;
            }
            return false;
        });
        popupMenu.show();
    }

    private void openRenameLayerDialog() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        if (currentLayer == null) {
            return;
        }
        String targetLayerId = currentLayer.getId();
        LayerDialogHelper.showRenameDialog(this, currentLayer.getName(), cleanName -> {
            if (configRepository.renameLayer(selectedOrientation, selectedLayoutId, targetLayerId, cleanName)) {
                refreshLayersUi();
                Toast.makeText(
                        this,
                        getString(R.string.layer_toast_renamed, cleanName),
                        Toast.LENGTH_SHORT
                ).show();
            }
        });
    }

    private void tryDeleteSelectedLayer() {
        KeyboardConfig config = configRepository.load();
        KeyboardLayoutConfig activeLayout = resolveSelectedLayout(config);
        if (!LayerManager.canDeleteLayer(activeLayout)) {
            Toast.makeText(this, R.string.layer_toast_min_one, Toast.LENGTH_SHORT).show();
            return;
        }
        LayerConfig currentLayer = LayerManager.resolveLayer(activeLayout, selectedLayerId);
        if (currentLayer == null) {
            return;
        }
        String layerIdToDelete = currentLayer.getId();
        String layerNameToDelete = currentLayer.getName();
        LayerDialogHelper.showDeleteDialog(this, layerNameToDelete, () -> {
            if (configRepository.deleteLayer(selectedOrientation, selectedLayoutId, layerIdToDelete)) {
                selectedLayerId = null;
                refreshLayersUi();
                if (isFloatingButtonServiceActive) {
                    sendLayoutUpdateBroadcast();
                }
                Toast.makeText(
                        this,
                        getString(R.string.layer_toast_deleted, layerNameToDelete),
                        Toast.LENGTH_SHORT
                ).show();
            } else {
                Toast.makeText(this, R.string.layer_toast_min_one, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showBackupOptionsMenu(View anchor) {
        PopupMenu popupMenu = new PopupMenu(this, anchor);
        Menu menu = popupMenu.getMenu();
        menu.add(Menu.NONE, MENU_BACKUP_EXPORT, 0, R.string.backup_menu_export);
        menu.add(Menu.NONE, MENU_BACKUP_IMPORT, 1, R.string.backup_menu_import);
        popupMenu.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == MENU_BACKUP_EXPORT) {
                launchExportConfigPicker();
                return true;
            }
            if (item.getItemId() == MENU_BACKUP_IMPORT) {
                launchImportConfigPicker();
                return true;
            }
            return false;
        });
        popupMenu.show();
    }

    private void launchExportConfigPicker() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(MIME_TYPE_JSON);
        intent.putExtra(Intent.EXTRA_TITLE, DEFAULT_BACKUP_FILENAME);
        try {
            exportConfigLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.backup_picker_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void launchImportConfigPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(MIME_TYPE_ANY);
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{MIME_TYPE_JSON, MIME_TYPE_TEXT_PLAIN});
        try {
            importConfigLauncher.launch(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.backup_picker_unavailable, Toast.LENGTH_LONG).show();
        }
    }

    private void handleExportConfigResult(ActivityResult result) {
        if (result == null || result.getResultCode() != RESULT_OK || result.getData() == null) {
            return;
        }
        Uri uri = result.getData().getData();
        if (uri == null) {
            return;
        }
        exportConfigToUri(uri);
    }

    private void handleImportConfigResult(ActivityResult result) {
        if (result == null || result.getResultCode() != RESULT_OK || result.getData() == null) {
            return;
        }
        Uri uri = result.getData().getData();
        if (uri == null) {
            return;
        }
        importConfigFromUri(uri);
    }

    private void exportConfigToUri(Uri uri) {
        try {
            String json = configRepository.exportConfigJson();
            byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
            try (OutputStream outputStream = openExportOutputStream(uri)) {
                if (outputStream == null) {
                    throw new IOException("Null OutputStream for export URI");
                }
                outputStream.write(bytes);
                outputStream.flush();
            }
            Toast.makeText(this, R.string.backup_export_success, Toast.LENGTH_SHORT).show();
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            Toast.makeText(this, R.string.backup_export_error, Toast.LENGTH_LONG).show();
        }
    }

    private void importConfigFromUri(Uri uri) {
        String rawJson;
        try {
            rawJson = readImportJsonWithLimit(uri);
        } catch (ImportFileTooLargeException e) {
            Toast.makeText(this, R.string.backup_import_error_too_large, Toast.LENGTH_LONG).show();
            return;
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            Toast.makeText(this, R.string.backup_import_error_read, Toast.LENGTH_LONG).show();
            return;
        }

        ConfigImportExport.ImportResult importResult = ConfigImportExport.parseAndValidate(rawJson);
        if (!importResult.isSuccess()) {
            int errorRes = importResult.getErrorCode() == ConfigImportExport.ErrorCode.FILE_TOO_LARGE
                    ? R.string.backup_import_error_too_large
                    : R.string.backup_import_error_invalid;
            Toast.makeText(this, errorRes, Toast.LENGTH_LONG).show();
            return;
        }

        KeyboardConfig validatedConfig = importResult.getConfig();
        if (validatedConfig == null || isFinishing() || isDestroyed()) {
            return;
        }

        int layoutCount = validatedConfig.getLayouts().size();
        int buttonCount = countTotalButtons(validatedConfig);
        BackupDialogHelper.showImportConfirmDialog(
                this,
                layoutCount,
                buttonCount,
                () -> applyImportedConfig(validatedConfig)
        );
    }

    private String readImportJsonWithLimit(Uri uri) throws IOException {
        final int maxAllowed = ConfigImportExport.MAX_IMPORT_BYTES;
        final int hardReadLimit = maxAllowed + 1;
        try (InputStream inputStream = getContentResolver().openInputStream(uri)) {
            if (inputStream == null) {
                throw new IOException("Null InputStream for import URI");
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[IMPORT_READ_BUFFER_SIZE];
            int totalRead = 0;
            while (totalRead < hardReadLimit) {
                int toRead = Math.min(buffer.length, hardReadLimit - totalRead);
                int read = inputStream.read(buffer, 0, toRead);
                if (read == -1) {
                    break;
                }
                totalRead += read;
                if (totalRead > maxAllowed) {
                    throw new ImportFileTooLargeException();
                }
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private int countTotalButtons(KeyboardConfig config) {
        int total = 0;
        for (KeyboardLayoutConfig layout : config.getLayouts()) {
            total += layout.getButtons().size();
        }
        return total;
    }

    private void applyImportedConfig(KeyboardConfig validatedConfig) {
        configRepository.save(validatedConfig);
        selectedLayoutId = null;
        selectedLayerId = null;
        refreshSelectedLayout(false);
        sendConfigImportedBroadcast();
        FloatingBallService.syncWithConfig(this);
        Toast.makeText(this, R.string.backup_import_success, Toast.LENGTH_SHORT).show();
    }

    private OutputStream openExportOutputStream(Uri uri) throws IOException {
        try {
            return getContentResolver().openOutputStream(uri, "wt");
        } catch (IllegalArgumentException | UnsupportedOperationException e) {
            return getContentResolver().openOutputStream(uri, "w");
        }
    }

    private int dpToPx(int dp) {
        float density = getResources().getDisplayMetrics().density;
        return Math.max(1, Math.round(dp * density));
    }

    private void checkOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivityForResult(intent, CODE_DRAW_OVER_OTHER_APP_PERMISSION);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == CODE_DRAW_OVER_OTHER_APP_PERMISSION) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (Settings.canDrawOverlays(this)) {
                    Toast.makeText(this, "Permiso concedido para superponer apps.", Toast.LENGTH_SHORT).show();
                    FloatingBallService.syncWithConfig(this);
                } else {
                    Toast.makeText(this, "Permiso denegado. El botón flotante no funcionará.", Toast.LENGTH_LONG).show();
                }
            }
        } else {
            super.onActivityResult(requestCode, resultCode, data);
        }
    }

    private void syncEditButtonState(boolean active) {
        isFloatingButtonServiceActive = active;
        if (binding != null) {
            binding.buttonEditItem.setText(
                    active ? R.string.main_button_edit_on : R.string.main_button_edit_off
            );
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncEditButtonState(
                EditModeLifecyclePolicy.shouldSyncEditButtonActive(
                        FloatingButtonService.isEditingActive()
                )
        );
        if (binding != null && binding.trackpadLayerContainer.getVisibility() == View.VISIBLE) {
            refreshTrackpadAccessibilityUi();
            refreshTrackpadShizukuUi();
        }
        FloatingBallService.syncWithConfig(this);
    }

    @Override
    protected void onStop() {
        super.onStop();
        boolean editingActive = isFloatingButtonServiceActive || FloatingButtonService.isEditingActive();
        if (EditModeLifecyclePolicy.shouldStopEditingOnActivityStop(
                isChangingConfigurations(),
                editingActive
        )) {
            FloatingButtonService.stopEditingIfActive();
            syncEditButtonState(false);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterShizukuUiListeners();
        this.binding = null;
    }
}
