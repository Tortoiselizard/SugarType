package com.example.customkeyboardsystemlevel;

import java.util.ArrayList;
import java.util.List;

/**
 * Lógica pura (sin dependencias de Android) para convertir el recorrido de un trazo
 * en la secuencia ordenada de botones atravesados en la capa activa (SUG-89).
 */
public final class SwipePathResolver {

    /** Margen interior por defecto en dp para descartar roces accidentales en esquinas/bordes. */
    public static final float DEFAULT_EDGE_INSET_DP = 6f;

    /** El margen efectivo nunca supera el 25 % del ancho o alto del botón (protege botones pequeños). */
    public static final float MAX_INSET_RATIO = 0.25f;

    public static final class ButtonBounds {
        private final String buttonId;
        private final String layerId;
        private final float left;
        private final float top;
        private final float right;
        private final float bottom;

        public ButtonBounds(String buttonId, float left, float top, float right, float bottom) {
            this(buttonId, null, left, top, right, bottom);
        }

        public ButtonBounds(
                String buttonId,
                String layerId,
                float left,
                float top,
                float right,
                float bottom
        ) {
            this.buttonId = buttonId;
            this.layerId = layerId;
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
        }

        public String getButtonId() {
            return buttonId;
        }

        public String getLayerId() {
            return layerId;
        }

        public float getLeft() {
            return left;
        }

        public float getTop() {
            return top;
        }

        public float getRight() {
            return right;
        }

        public float getBottom() {
            return bottom;
        }

        public float getWidth() {
            return right - left;
        }

        public float getHeight() {
            return bottom - top;
        }

        public float getCenterX() {
            return (left + right) * 0.5f;
        }

        public float getCenterY() {
            return (top + bottom) * 0.5f;
        }

        public boolean isValid() {
            return buttonId != null
                    && !buttonId.trim().isEmpty()
                    && right > left
                    && bottom > top;
        }
    }

    public static final class TracePoint {
        private final float x;
        private final float y;

        public TracePoint(float x, float y) {
            this.x = x;
            this.y = y;
        }

        public float getX() {
            return x;
        }

        public float getY() {
            return y;
        }
    }

    private SwipePathResolver() {
    }

    public static float dpToPx(float dp, float density) {
        if (dp <= 0f || density <= 0f || Float.isNaN(dp) || Float.isNaN(density)) {
            return 0f;
        }
        return dp * density;
    }

    /**
     * Comprueba si el punto (x, y) cae dentro de la zona interior del botón, descontando
     * el margen anti-roce (acotado al 25 % de cada dimensión para no bloquear botones pequeños).
     */
    public static boolean containsWithInset(
            ButtonBounds bounds,
            float x,
            float y,
            float edgeInsetPx
    ) {
        if (bounds == null || !bounds.isValid() || Float.isNaN(x) || Float.isNaN(y)) {
            return false;
        }
        float safeInset = (!Float.isNaN(edgeInsetPx) && edgeInsetPx > 0f) ? edgeInsetPx : 0f;
        float insetX = Math.min(safeInset, bounds.getWidth() * MAX_INSET_RATIO);
        float insetY = Math.min(safeInset, bounds.getHeight() * MAX_INSET_RATIO);
        return x >= bounds.left + insetX
                && x <= bounds.right - insetX
                && y >= bounds.top + insetY
                && y <= bounds.bottom - insetY;
    }

    public static List<String> resolveWithDp(
            String originButtonId,
            List<ButtonBounds> buttons,
            String activeLayerId,
            List<TracePoint> points,
            float edgeInsetDp,
            float density
    ) {
        return resolve(
                originButtonId,
                buttons,
                activeLayerId,
                points,
                dpToPx(edgeInsetDp, density)
        );
    }

    /**
     * Resuelve la secuencia ordenada de IDs de botones atravesados por un trazo.
     * - Solo considera botones válidos de la capa activa (si activeLayerId != null).
     * - El botón origen cuenta siempre como el primero si pertenece a la capa activa.
     * - Colapsa repeticiones consecutivas (temblor dentro del mismo botón), pero conserva
     *   regresos (A -> B -> A).
     */
    public static List<String> resolve(
            String originButtonId,
            List<ButtonBounds> buttons,
            String activeLayerId,
            List<TracePoint> points,
            float edgeInsetPx
    ) {
        ArrayList<String> result = new ArrayList<>();
        if (buttons == null || buttons.isEmpty()) {
            return result;
        }

        ArrayList<ButtonBounds> eligible = new ArrayList<>(buttons.size());
        boolean originInEligible = false;
        for (ButtonBounds bounds : buttons) {
            if (bounds == null || !bounds.isValid()) {
                continue;
            }
            if (activeLayerId != null && !activeLayerId.equals(bounds.layerId)) {
                continue;
            }
            eligible.add(bounds);
            if (originButtonId != null && originButtonId.equals(bounds.buttonId)) {
                originInEligible = true;
            }
        }

        if (eligible.isEmpty()) {
            return result;
        }

        if (originInEligible) {
            result.add(originButtonId);
        }

        if (points == null || points.isEmpty()) {
            return result;
        }

        for (TracePoint point : points) {
            if (point == null || Float.isNaN(point.x) || Float.isNaN(point.y)) {
                continue;
            }
            String hitButtonId = findHitButtonId(eligible, point.x, point.y, edgeInsetPx);
            if (hitButtonId != null) {
                if (result.isEmpty() || !hitButtonId.equals(result.get(result.size() - 1))) {
                    result.add(hitButtonId);
                }
            }
        }
        return result;
    }

    private static String findHitButtonId(
            List<ButtonBounds> eligible,
            float x,
            float y,
            float edgeInsetPx
    ) {
        String bestId = null;
        float bestDistSq = Float.POSITIVE_INFINITY;
        for (ButtonBounds bounds : eligible) {
            if (!containsWithInset(bounds, x, y, edgeInsetPx)) {
                continue;
            }
            float dx = x - bounds.getCenterX();
            float dy = y - bounds.getCenterY();
            float distSq = dx * dx + dy * dy;
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                bestId = bounds.buttonId;
            }
        }
        return bestId;
    }
}
