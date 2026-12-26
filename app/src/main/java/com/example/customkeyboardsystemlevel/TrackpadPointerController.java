package com.example.customkeyboardsystemlevel;

/**
 * Controla en memoria la posición del puntero de mouse para la capa Trackpad (SUG-100).
 * Lógica pura sin dependencias de Android para facilitar pruebas unitarias y lectura
 * exacta de coordenadas desde SUG-101.
 */
public final class TrackpadPointerController {

    public static final float DEFAULT_SENSITIVITY = 1.6f;
    public static final float MIN_SENSITIVITY = 0.25f;
    public static final float MAX_SENSITIVITY = 5.0f;
    public static final float EDGE_BOTTOM_HOME_RATIO = 0.40f;
    public static final float EDGE_BOTTOM_RECENTS_RATIO = 0.58f;
    public static final float EDGE_BOTTOM_LIVE_RECENTS_PROGRESS = 0.70f;
    public static final float EDGE_BOTTOM_CANCEL_OVERSHOOT_PX = 6f;
    public static final int MIN_LIVE_BOTTOM_GESTURE_API_LEVEL = 23;

    private int screenWidthPx;
    private int screenHeightPx;
    private float pointerX;
    private float pointerY;
    private float sensitivity = DEFAULT_SENSITIVITY;
    private boolean initialized = false;

    public TrackpadPointerController() {
        this(1, 1);
        this.initialized = false;
    }

    public TrackpadPointerController(int screenWidthPx, int screenHeightPx) {
        this.screenWidthPx = Math.max(1, screenWidthPx);
        this.screenHeightPx = Math.max(1, screenHeightPx);
        centerPointer();
    }

    /**
     * Actualiza las dimensiones de pantalla. Si aún no estaba inicializado, centra el puntero.
     * Si ya había una posición válida y cambió el tamaño (p. ej. rotación), reescala
     * proporcionalmente y acota dentro de los nuevos bordes.
     */
    public void setScreenBounds(int widthPx, int heightPx) {
        int safeWidth = Math.max(1, widthPx);
        int safeHeight = Math.max(1, heightPx);
        if (!initialized) {
            this.screenWidthPx = safeWidth;
            this.screenHeightPx = safeHeight;
            centerPointer();
            return;
        }
        int previousWidth = this.screenWidthPx;
        int previousHeight = this.screenHeightPx;
        this.screenWidthPx = safeWidth;
        this.screenHeightPx = safeHeight;
        if (previousWidth > 1 && previousHeight > 1
                && (previousWidth != safeWidth || previousHeight != safeHeight)) {
            float ratioX = pointerX / (previousWidth - 1f);
            float ratioY = pointerY / (previousHeight - 1f);
            pointerX = ratioX * (safeWidth - 1f);
            pointerY = ratioY * (safeHeight - 1f);
        }
        clampPointer();
    }

    public void centerPointer() {
        this.pointerX = (screenWidthPx - 1) / 2f;
        this.pointerY = (screenHeightPx - 1) / 2f;
        this.initialized = true;
        clampPointer();
    }

    public void reset() {
        this.initialized = false;
        this.pointerX = (screenWidthPx - 1) / 2f;
        this.pointerY = (screenHeightPx - 1) / 2f;
    }

    public boolean moveBy(float deltaX, float deltaY) {
        if (!Float.isFinite(deltaX) || !Float.isFinite(deltaY)) {
            return false;
        }
        if (!initialized) {
            centerPointer();
        }
        float previousX = pointerX;
        float previousY = pointerY;
        pointerX += deltaX * sensitivity;
        pointerY += deltaY * sensitivity;
        clampPointer();
        return pointerX != previousX || pointerY != previousY;
    }

    public void setPosition(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y)) {
            return;
        }
        this.pointerX = x;
        this.pointerY = y;
        this.initialized = true;
        clampPointer();
    }

    public float getPointerX() {
        return pointerX;
    }

    public float getPointerY() {
        return pointerY;
    }

    public int getPointerXInt() {
        return Math.max(0, Math.min(screenWidthPx - 1, Math.round(pointerX)));
    }

    public int getPointerYInt() {
        return Math.max(0, Math.min(screenHeightPx - 1, Math.round(pointerY)));
    }

    public int getScreenWidthPx() {
        return screenWidthPx;
    }

    public int getScreenHeightPx() {
        return screenHeightPx;
    }

    public float getSensitivity() {
        return sensitivity;
    }

    public void setSensitivity(float sensitivity) {
        if (!Float.isFinite(sensitivity)) {
            return;
        }
        this.sensitivity = Math.max(MIN_SENSITIVITY, Math.min(MAX_SENSITIVITY, sensitivity));
    }

    public boolean isInitialized() {
        return initialized;
    }

    private void clampPointer() {
        float maxX = Math.max(0f, screenWidthPx - 1f);
        float maxY = Math.max(0f, screenHeightPx - 1f);
        if (pointerX < 0f) {
            pointerX = 0f;
        } else if (pointerX > maxX) {
            pointerX = maxX;
        }
        if (pointerY < 0f) {
            pointerY = 0f;
        } else if (pointerY > maxY) {
            pointerY = maxY;
        }
    }

    /**
     * Mapea una coordenada local del panel Trackpad a una coordenada absoluta en pantalla
     * (modo mini-pantalla, SUG-109). Siempre acotada a [0..screenW-1, 0..screenH-1].
     */
    public static float[] mapPanelToScreen(
            float localX,
            float localY,
            float panelWidthPx,
            float panelHeightPx,
            int screenWidthPx,
            int screenHeightPx
    ) {
        float maxX = Math.max(0f, screenWidthPx - 1f);
        float maxY = Math.max(0f, screenHeightPx - 1f);
        float ratioX = normalizePanelRatio(localX, panelWidthPx);
        float ratioY = normalizePanelRatio(localY, panelHeightPx);
        float screenX = clamp(ratioX * maxX, 0f, maxX);
        float screenY = clamp(ratioY * maxY, 0f, maxY);
        return new float[]{screenX, screenY};
    }

    private static float normalizePanelRatio(float localCoord, float panelSizePx) {
        if (!Float.isFinite(localCoord) || !Float.isFinite(panelSizePx) || panelSizePx <= 0f) {
            return 0f;
        }
        return clamp(localCoord / panelSizePx, 0f, 1f);
    }

    private static float clamp(float value, float min, float max) {
        if (!Float.isFinite(value)) {
            return min;
        }
        if (value < min) {
            return min;
        }
        if (value > max) {
            return max;
        }
        return value;
    }

    /**
     * Acota la coordenada X o Y de una vista flotante (panel trackpad o botón de capa)
     * dentro del área visible de la pantalla para que un valor guardado o importado
     * fuera de rango nunca deje la vista inaccesible (nota de seguridad SUG-97).
     */
    public static int clampViewPosition(int rawPos, int viewSizePx, int screenSizePx) {
        if (screenSizePx <= 0) {
            return Math.max(0, rawPos);
        }
        int safeViewSize = Math.max(0, viewSizePx);
        int maxPos = Math.max(0, screenSizePx - safeViewSize);
        if (rawPos < 0) {
            return 0;
        }
        return Math.min(maxPos, rawPos);
    }

    /**
     * Calcula el rectángulo {@code {x, y, width, height}} de la franja invisible exterior que
     * rodea al panel Trackpad con margen {@code stripWidthPx} a cada lado, recortado al
     * rectángulo de la pantalla {@code [0, screenWidthPx] x [0, screenHeightPx]} sin valores
     * negativos (SUG-114).
     */
    public static int[] computeEdgeStripBounds(
            int panelX,
            int panelY,
            int panelWidthPx,
            int panelHeightPx,
            int stripWidthPx,
            int screenWidthPx,
            int screenHeightPx
    ) {
        int safeScreenW = Math.max(0, screenWidthPx);
        int safeScreenH = Math.max(0, screenHeightPx);
        int safePanelW = Math.max(0, panelWidthPx);
        int safePanelH = Math.max(0, panelHeightPx);
        int safeStrip = Math.max(0, stripWidthPx);

        long rawLeft = (long) panelX - safeStrip;
        long rawTop = (long) panelY - safeStrip;
        long rawRight = (long) panelX + safePanelW + safeStrip;
        long rawBottom = (long) panelY + safePanelH + safeStrip;

        int left = (int) Math.max(0L, Math.min(safeScreenW, rawLeft));
        int top = (int) Math.max(0L, Math.min(safeScreenH, rawTop));
        int right = (int) Math.max(left, Math.min(safeScreenW, rawRight));
        int bottom = (int) Math.max(top, Math.min(safeScreenH, rawBottom));

        return new int[]{left, top, right - left, bottom - top};
    }

    /**
     * Clasifica en qué lado de la franja invisible exterior cayó un toque {@code (rawX, rawY)}
     * respecto al rectángulo en pantalla del panel Trackpad (SUG-116).
     * Devuelve {@link TrackpadGestureController.EdgeSide#NONE} si está dentro del panel o con
     * coordenadas no finitas/rectángulo inválido.
     */
    public static TrackpadGestureController.EdgeSide classifyEdgeStripSide(
            float rawX,
            float rawY,
            float panelLeft,
            float panelTop,
            float panelRight,
            float panelBottom
    ) {
        if (!Float.isFinite(rawX) || !Float.isFinite(rawY)
                || !Float.isFinite(panelLeft) || !Float.isFinite(panelTop)
                || !Float.isFinite(panelRight) || !Float.isFinite(panelBottom)
                || panelRight < panelLeft || panelBottom < panelTop) {
            return TrackpadGestureController.EdgeSide.NONE;
        }
        boolean isLeft = rawX < panelLeft;
        boolean isRight = rawX > panelRight;
        boolean isTop = rawY < panelTop;
        boolean isBottom = rawY > panelBottom;

        if (!isLeft && !isRight && !isTop && !isBottom) {
            return TrackpadGestureController.EdgeSide.NONE;
        }
        if (isLeft && !isTop && !isBottom) {
            return TrackpadGestureController.EdgeSide.LEFT;
        }
        if (isRight && !isTop && !isBottom) {
            return TrackpadGestureController.EdgeSide.RIGHT;
        }
        if (isTop && !isLeft && !isRight) {
            return TrackpadGestureController.EdgeSide.TOP;
        }
        if (isBottom && !isLeft && !isRight) {
            return TrackpadGestureController.EdgeSide.BOTTOM;
        }

        // Esquina: decide por el eje con mayor distancia fuera del panel.
        float horizontalDist = isLeft ? (panelLeft - rawX) : (rawX - panelRight);
        float verticalDist = isTop ? (panelTop - rawY) : (rawY - panelBottom);
        if (horizontalDist >= verticalDist) {
            return isLeft
                    ? TrackpadGestureController.EdgeSide.LEFT
                    : TrackpadGestureController.EdgeSide.RIGHT;
        }
        return isTop
                ? TrackpadGestureController.EdgeSide.TOP
                : TrackpadGestureController.EdgeSide.BOTTOM;
    }

    /**
     * Calcula {@code {startX, endX, y}} para inyectar el gesto real de pellizco lateral de Atrás
     * desde el borde físico de la pantalla (SUG-113, SUG-116).
     * {@code startX} nace en {@code 0} (izquierda) o {@code screenWidthPx - 1} (derecha),
     * entra ~80 dp (mínimo 120 px, acotado al 28% del ancho) y acota {@code y} a una banda
     * vertical segura {@code [22%, 82%]} de la pantalla.
     */
    public static float[] computeEdgeBackPeekCoordinates(
            boolean isLeftSide,
            float touchRawY,
            int screenWidthPx,
            int screenHeightPx,
            float density
    ) {
        float maxX = Math.max(0f, screenWidthPx - 1f);
        float maxY = Math.max(0f, screenHeightPx - 1f);
        float peekDistPx = computeEdgeBackPeekDistancePx(maxX, density);

        float startX = isLeftSide ? 0f : maxX;
        float endX = isLeftSide ? peekDistPx : Math.max(0f, maxX - peekDistPx);

        float minY = maxY * 0.22f;
        float safeMaxY = maxY * 0.82f;
        float defaultY = maxY * 0.65f;
        float targetY = Float.isFinite(touchRawY) ? clamp(touchRawY, minY, safeMaxY) : defaultY;

        return new float[]{startX, endX, targetY};
    }

    private static float computeEdgeBackPeekDistancePx(float maxX, float density) {
        float safeDensity = (Float.isFinite(density) && density > 0f)
                ? Math.max(0.5f, density)
                : 1f;
        float desiredPeekPx = Math.max(120f, 80f * safeDensity);
        float maxPeekPx = maxX * 0.28f;
        return Math.min(desiredPeekPx, maxPeekPx);
    }

    /**
     * Mapea el progreso horizontal {@code [0..1]} hacia adentro desde el borde físico lateral
     * ({@code 0.0}) hasta la distancia objetivo del pellizco de Atrás ({@code 1.0}) (SUG-127).
     */
    public static float computeEdgeBackLiveX(
            boolean isLeftSide,
            float inwardProgress,
            int screenWidthPx,
            float density
    ) {
        if (screenWidthPx <= 1) {
            return 0f;
        }
        float maxX = screenWidthPx - 1f;
        float peekDistPx = computeEdgeBackPeekDistancePx(maxX, density);
        float clamped = clamp(inwardProgress, 0f, 1f);
        return isLeftSide ? (peekDistPx * clamped) : Math.max(0f, maxX - peekDistPx * clamped);
    }

    /**
     * Devuelve la coordenada X de retorno al borde físico ({@code 0} o {@code W - 1}) para
     * cancelar el gesto lateral en vivo sin disparar Atrás (SUG-127).
     */
    public static float computeEdgeBackCancelX(boolean isLeftSide, int screenWidthPx) {
        if (screenWidthPx <= 1) {
            return 0f;
        }
        return isLeftSide ? 0f : (screenWidthPx - 1f);
    }

    /**
     * Calcula las coordenadas {@code {x, startY, endY}} para el gesto real desde el borde
     * inferior físico de la pantalla (SUG-113, SUG-115).
     * {@code startY} nace en {@code screenHeightPx - 1} y sube hasta ~40 % de la altura para
     * Inicio o ~58 % para Recientes, centrado horizontalmente.
     */
    public static float[] computeEdgeBottomGestureCoordinates(
            boolean forRecents,
            int screenWidthPx,
            int screenHeightPx
    ) {
        float maxX = Math.max(0f, screenWidthPx - 1f);
        float maxY = Math.max(0f, screenHeightPx - 1f);
        float centerX = maxX * 0.5f;
        float startY = maxY;
        float endRatio = forRecents ? EDGE_BOTTOM_RECENTS_RATIO : EDGE_BOTTOM_HOME_RATIO;
        float endY = maxY * endRatio;
        return new float[]{centerX, startY, endY};
    }

    /**
     * Mapea el progreso vertical {@code [0..1]} hacia arriba desde el borde físico inferior
     * {@code screenHeightPx - 1} ({@code 0.0}) hasta la altura objetivo de Inicio ({@code 1.0}, ~40 %),
     * pasando por la altura de Recientes ({@code 0.70}, ~58 %) (SUG-124).
     */
    public static float computeEdgeBottomLiveY(float upwardProgress, int screenHeightPx) {
        if (screenHeightPx <= 1) {
            return 0f;
        }
        float maxY = screenHeightPx - 1f;
        float clamped = clamp(upwardProgress, 0f, 1f);
        float minY = maxY * EDGE_BOTTOM_HOME_RATIO;
        return maxY - (maxY - minY) * clamped;
    }

    /**
     * Devuelve la coordenada Y de aterrizaje cerca del borde inferior ({@code H - 6}) verificada
     * en HyperOS para cancelar la animación en vivo sin salir de la app (SUG-124).
     */
    public static float computeEdgeBottomCancelOvershootY(int screenHeightPx) {
        if (screenHeightPx <= 1) {
            return 0f;
        }
        return Math.max(0f, screenHeightPx - EDGE_BOTTOM_CANCEL_OVERSHOOT_PX);
    }

    /**
     * Devuelve {@code true} cuando el teléfono usa navegación por gestos ({@code navigation_mode == 2})
     * y la API soporta {@code AccessibilityService.dispatchGesture} (API >= 24).
     */
    public static boolean shouldUseGestureNavigation(int navigationMode, int apiLevel) {
        return navigationMode == 2 && apiLevel >= 24;
    }

    /**
     * Devuelve {@code true} cuando el teléfono usa navegación por gestos ({@code navigation_mode == 2}),
     * la API soporta Shizuku (API >= 23), el canal en vivo por Shizuku está listo, el toque
     * proviene de un dispositivo táctil físico ({@code downDeviceId > 0}) y el lector temporal
     * {@code /dev/input/eventX} está activo (SUG-124). Si falla cualquiera, cae al respaldo SUG-115.
     */
    public static boolean shouldUseLiveBottomEdgeGesture(
            int navigationMode,
            int apiLevel,
            boolean shizukuLiveReady,
            int downDeviceId,
            boolean kernelReaderActive
    ) {
        return shouldUseLiveEdgeGesture(
                navigationMode,
                apiLevel,
                shizukuLiveReady,
                downDeviceId,
                kernelReaderActive
        );
    }

    /**
     * Devuelve {@code true} cuando el teléfono usa navegación por gestos ({@code navigation_mode == 2}),
     * la API soporta Shizuku (API >= 23), el canal en vivo por Shizuku está listo, el toque
     * proviene de un dispositivo táctil físico ({@code downDeviceId > 0}) y el lector temporal
     * {@code /dev/input/eventX} está activo para las franjas laterales (SUG-127).
     */
    public static boolean shouldUseLiveEdgeBackGesture(
            int navigationMode,
            int apiLevel,
            boolean shizukuLiveReady,
            int downDeviceId,
            boolean kernelReaderActive
    ) {
        return shouldUseLiveEdgeGesture(
                navigationMode,
                apiLevel,
                shizukuLiveReady,
                downDeviceId,
                kernelReaderActive
        );
    }

    private static boolean shouldUseLiveEdgeGesture(
            int navigationMode,
            int apiLevel,
            boolean shizukuLiveReady,
            int downDeviceId,
            boolean kernelReaderActive
    ) {
        return shizukuLiveReady
                && downDeviceId > 0
                && kernelReaderActive
                && navigationMode == 2
                && apiLevel >= MIN_LIVE_BOTTOM_GESTURE_API_LEVEL;
    }
}
