package com.example.customkeyboardsystemlevel;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parser puro (sin dependencias de Android) de paquetes {@code struct input_event} del kernel
 * Linux ({@code /dev/input/eventX}) y de la salida de {@code getevent -lp} (SUG-124).
 *
 * Se usa exclusivamente durante el deslizamiento inferior en modo WORKING para conservar el
 * seguimiento del dedo físico aunque HyperOS pilfere la ventana overlay.
 */
public final class EvdevTouchParser {

    public static final int PACKET_SIZE_64 = 24;
    public static final int PACKET_SIZE_32 = 16;

    public static final int ROTATION_0 = 0;
    public static final int ROTATION_90 = 1;
    public static final int ROTATION_180 = 2;
    public static final int ROTATION_270 = 3;

    public static final int EV_SYN = 0x0000;
    public static final int SYN_REPORT = 0;
    public static final int SYN_DROPPED = 3;

    public static final int EV_KEY = 0x0001;
    public static final int BTN_TOUCH = 0x014a;

    public static final int EV_ABS = 0x0003;
    public static final int ABS_MT_SLOT = 0x002f;
    public static final int ABS_MT_POSITION_X = 0x0035;
    public static final int ABS_MT_POSITION_Y = 0x0036;
    public static final int ABS_MT_TRACKING_ID = 0x0039;

    private static final int MAX_SLOTS = 16;
    private static final Pattern DEVICE_PATH_PATTERN =
            Pattern.compile("^/dev/input/event\\d{1,3}\\z");
    private static final Pattern ADD_DEVICE_PATTERN =
            Pattern.compile("^add\\s+device\\s+\\d+:\\s*(\\S+)\\s*$");
    private static final Pattern NAME_PATTERN =
            Pattern.compile("^name:\\s*\"([^\"]*)\"\\s*$");
    private static final Pattern ABS_MT_POS_X_PATTERN =
            Pattern.compile("ABS_MT_POSITION_X\\s*:\\s*value\\s*-?\\d+,\\s*min\\s*(-?\\d+),\\s*max\\s*(-?\\d+)");
    private static final Pattern ABS_MT_POS_Y_PATTERN =
            Pattern.compile("ABS_MT_POSITION_Y\\s*:\\s*value\\s*-?\\d+,\\s*min\\s*(-?\\d+),\\s*max\\s*(-?\\d+)");
    private static final Pattern ABS_MT_SLOT_PATTERN =
            Pattern.compile("ABS_MT_SLOT\\s*:\\s*value\\s*-?\\d+,\\s*min\\s*-?\\d+,\\s*max\\s*(-?\\d+)");

    public interface Listener {
        void onLivePosition(float screenX, float screenY);

        void onFingerUp(float lastScreenX, float lastScreenY);
    }

    public static final class TouchDeviceInfo {
        public final String devicePath;
        public final String name;
        public final int minX;
        public final int maxX;
        public final int minY;
        public final int maxY;
        public final int maxSlot;
        public final boolean hasInputPropDirect;

        public TouchDeviceInfo(
                String devicePath,
                String name,
                int minX,
                int maxX,
                int minY,
                int maxY,
                int maxSlot,
                boolean hasInputPropDirect
        ) {
            this.devicePath = devicePath;
            this.name = name != null ? name : "";
            this.minX = minX;
            this.maxX = maxX;
            this.minY = minY;
            this.maxY = maxY;
            this.maxSlot = Math.max(0, maxSlot);
            this.hasInputPropDirect = hasInputPropDirect;
        }
    }

    private static final class SlotState {
        int rawX;
        int rawY;
        boolean hasX;
        boolean hasY;
        boolean updatedInBatch;
        boolean downInBatch;
        boolean upInBatch;
    }

    private final TouchDeviceInfo deviceInfo;
    private final float downScreenX;
    private final float downScreenY;
    private final int screenWidthPx;
    private final int screenHeightPx;
    private final int displayRotation;
    private final float initialNormX;
    private final float initialNormY;
    private final int packetSize;
    private final Listener listener;

    private final byte[] pendingBytes;
    private int pendingLength = 0;

    private final SlotState[] slots = new SlotState[MAX_SLOTS];
    private int currentSlot = 0;
    private int matchedSlot = -1;
    private boolean btnTouchUpInBatch = false;
    private boolean hasPositionInStream = false;
    private float lastEmittedX;
    private float lastEmittedY;
    private boolean finished = false;

    public EvdevTouchParser(
            TouchDeviceInfo deviceInfo,
            float downScreenX,
            float downScreenY,
            int screenWidthPx,
            int screenHeightPx,
            int displayRotation,
            boolean is64Bit,
            Listener listener
    ) {
        if (deviceInfo == null) {
            throw new IllegalArgumentException("deviceInfo must not be null");
        }
        if (listener == null) {
            throw new IllegalArgumentException("listener must not be null");
        }
        if (!isValidDevicePath(deviceInfo.devicePath)) {
            throw new IllegalArgumentException("Invalid evdev device path");
        }
        this.deviceInfo = deviceInfo;
        this.screenWidthPx = Math.max(1, screenWidthPx);
        this.screenHeightPx = Math.max(1, screenHeightPx);
        this.displayRotation = normalizeRotation(displayRotation);
        float maxW = Math.max(0f, this.screenWidthPx - 1f);
        float maxH = Math.max(0f, this.screenHeightPx - 1f);
        this.downScreenX = clamp(sanitizeFinite(downScreenX, 0f), 0f, maxW);
        this.downScreenY = clamp(sanitizeFinite(downScreenY, maxH), 0f, maxH);
        float[] initNorm = inverseRotateNormalized(
                maxW > 0f ? (this.downScreenX / maxW) : 0f,
                maxH > 0f ? (this.downScreenY / maxH) : 0f,
                this.displayRotation
        );
        this.initialNormX = initNorm[0];
        this.initialNormY = initNorm[1];
        this.lastEmittedX = this.downScreenX;
        this.lastEmittedY = this.downScreenY;
        this.packetSize = is64Bit ? PACKET_SIZE_64 : PACKET_SIZE_32;
        this.pendingBytes = new byte[this.packetSize];
        this.listener = listener;
        for (int i = 0; i < MAX_SLOTS; i++) {
            slots[i] = new SlotState();
        }
    }

    public static boolean isValidDevicePath(String path) {
        return path != null && DEVICE_PATH_PATTERN.matcher(path).matches();
    }

    /**
     * Parsea la salida de {@code getevent -lp} y devuelve el dispositivo de pantalla táctil
     * válido más adecuado, o {@code null} si no se encuentra ninguno.
     */
    public static TouchDeviceInfo parseGeteventLp(String output) {
        if (output == null || output.isEmpty()) {
            return null;
        }
        String currentPath = null;
        String currentName = "";
        int minX = 0;
        int maxX = 0;
        boolean hasAbsX = false;
        int minY = 0;
        int maxY = 0;
        boolean hasAbsY = false;
        int maxSlot = 9;
        boolean hasDirect = false;

        TouchDeviceInfo best = null;
        int bestScore = Integer.MIN_VALUE;

        String[] lines = output.split("\\r?\\n");
        for (String rawLine : lines) {
            String trimmed = rawLine.trim();
            Matcher addMatcher = ADD_DEVICE_PATTERN.matcher(trimmed);
            if (addMatcher.matches()) {
                if (currentPath != null && hasAbsX && hasAbsY && maxX > minX && maxY > minY) {
                    int score = scoreDevice(currentName, hasDirect);
                    if (score > bestScore) {
                        bestScore = score;
                        best = new TouchDeviceInfo(
                                currentPath, currentName, minX, maxX, minY, maxY, maxSlot, hasDirect
                        );
                    }
                }
                String candidatePath = addMatcher.group(1);
                currentPath = isValidDevicePath(candidatePath) ? candidatePath : null;
                currentName = "";
                minX = 0;
                maxX = 0;
                hasAbsX = false;
                minY = 0;
                maxY = 0;
                hasAbsY = false;
                maxSlot = 9;
                hasDirect = false;
                continue;
            }
            if (currentPath == null) {
                continue;
            }
            Matcher nameMatcher = NAME_PATTERN.matcher(trimmed);
            if (nameMatcher.matches()) {
                currentName = nameMatcher.group(1);
                continue;
            }
            if ("INPUT_PROP_DIRECT".equals(trimmed)) {
                hasDirect = true;
                continue;
            }
            Matcher xMatcher = ABS_MT_POS_X_PATTERN.matcher(trimmed);
            if (xMatcher.find()) {
                Integer parsedMin = parseIntSafe(xMatcher.group(1));
                Integer parsedMax = parseIntSafe(xMatcher.group(2));
                if (parsedMin != null && parsedMax != null) {
                    minX = parsedMin;
                    maxX = parsedMax;
                    hasAbsX = true;
                }
            }
            Matcher yMatcher = ABS_MT_POS_Y_PATTERN.matcher(trimmed);
            if (yMatcher.find()) {
                Integer parsedMin = parseIntSafe(yMatcher.group(1));
                Integer parsedMax = parseIntSafe(yMatcher.group(2));
                if (parsedMin != null && parsedMax != null) {
                    minY = parsedMin;
                    maxY = parsedMax;
                    hasAbsY = true;
                }
            }
            Matcher slotMatcher = ABS_MT_SLOT_PATTERN.matcher(trimmed);
            if (slotMatcher.find()) {
                Integer parsedMaxSlot = parseIntSafe(slotMatcher.group(1));
                if (parsedMaxSlot != null && parsedMaxSlot >= 0) {
                    maxSlot = Math.min(MAX_SLOTS - 1, parsedMaxSlot);
                }
            }
        }
        if (currentPath != null && hasAbsX && hasAbsY && maxX > minX && maxY > minY) {
            int score = scoreDevice(currentName, hasDirect);
            if (score > bestScore) {
                best = new TouchDeviceInfo(
                        currentPath, currentName, minX, maxX, minY, maxY, maxSlot, hasDirect
                );
            }
        }
        return best;
    }

    public static TouchDeviceInfo parseGeteventLpBytes(byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            return null;
        }
        return parseGeteventLp(new String(bytes, StandardCharsets.UTF_8));
    }

    private static int scoreDevice(String name, boolean hasDirect) {
        int score = hasDirect ? 1000 : 0;
        String lower = name != null ? name.toLowerCase(Locale.US) : "";
        if (lower.contains("goodix")
                || lower.contains("fts")
                || lower.contains("synaptics")
                || lower.contains("novatek")
                || lower.contains("focaltech")
                || lower.contains("ilitek")
                || lower.contains("himax")
                || lower.contains("atmel")
                || lower.contains("touch")) {
            score += 100;
        }
        if (lower.contains("virtual") || lower.contains("uinput") || lower.contains("mouse")) {
            score -= 200;
        }
        return score;
    }

    public boolean isFinished() {
        return finished;
    }

    public int getMatchedSlot() {
        return matchedSlot;
    }

    public float getLastEmittedX() {
        return lastEmittedX;
    }

    public float getLastEmittedY() {
        return lastEmittedY;
    }

    public void feedBytes(byte[] buffer, int length) {
        if (finished || buffer == null || length <= 0) {
            return;
        }
        int safeLen = Math.min(length, buffer.length);
        int offset = 0;

        if (pendingLength > 0) {
            int needed = packetSize - pendingLength;
            int toCopy = Math.min(needed, safeLen);
            System.arraycopy(buffer, 0, pendingBytes, pendingLength, toCopy);
            pendingLength += toCopy;
            offset += toCopy;
            if (pendingLength == packetSize) {
                pendingLength = 0;
                processPacket(pendingBytes, 0);
                if (finished) {
                    return;
                }
            }
        }

        while (!finished && offset + packetSize <= safeLen) {
            processPacket(buffer, offset);
            offset += packetSize;
        }

        if (!finished && offset < safeLen) {
            int remaining = safeLen - offset;
            System.arraycopy(buffer, offset, pendingBytes, 0, remaining);
            pendingLength = remaining;
        }
    }

    private void processPacket(byte[] data, int off) {
        int headerSize = packetSize == PACKET_SIZE_64 ? 16 : 8;
        int type = readUint16LE(data, off + headerSize);
        int code = readUint16LE(data, off + headerSize + 2);
        int value = readInt32LE(data, off + headerSize + 4);

        if (type == EV_ABS) {
            if (code == ABS_MT_SLOT) {
                if (value >= 0 && value < MAX_SLOTS) {
                    currentSlot = value;
                }
            } else if (code == ABS_MT_TRACKING_ID) {
                SlotState slot = slots[currentSlot];
                slot.updatedInBatch = true;
                if (value < 0) {
                    slot.upInBatch = true;
                } else {
                    slot.downInBatch = true;
                }
            } else if (code == ABS_MT_POSITION_X) {
                SlotState slot = slots[currentSlot];
                slot.rawX = value;
                slot.hasX = true;
                slot.updatedInBatch = true;
            } else if (code == ABS_MT_POSITION_Y) {
                SlotState slot = slots[currentSlot];
                slot.rawY = value;
                slot.hasY = true;
                slot.updatedInBatch = true;
            }
            return;
        }

        if (type == EV_KEY && code == BTN_TOUCH) {
            if (value == 0) {
                btnTouchUpInBatch = true;
            }
            return;
        }

        if (type == EV_SYN) {
            if (code == SYN_REPORT) {
                handleSynReport();
            } else if (code == SYN_DROPPED) {
                clearBatchFlags();
            }
        }
    }

    private void handleSynReport() {
        if (finished) {
            clearBatchFlags();
            return;
        }

        if (matchedSlot < 0) {
            matchedSlot = selectInitialSlot();
        }

        if (matchedSlot >= 0) {
            SlotState slot = slots[matchedSlot];
            boolean screenAxisUpdated = slot.updatedInBatch && (slot.hasX || slot.hasY);
            if (screenAxisUpdated) {
                float[] screenPt = mapSlotToScreen(slot);
                float nextX = screenPt[0];
                float nextY = screenPt[1];
                hasPositionInStream = true;
                if (Float.isFinite(nextX) && Float.isFinite(nextY)
                        && (nextX != lastEmittedX
                        || nextY != lastEmittedY
                        || (!slot.upInBatch && !btnTouchUpInBatch))) {
                    lastEmittedX = nextX;
                    lastEmittedY = nextY;
                    listener.onLivePosition(nextX, nextY);
                }
            }
            if (slot.upInBatch || btnTouchUpInBatch) {
                finished = true;
                clearBatchFlags();
                listener.onFingerUp(
                        hasPositionInStream ? lastEmittedX : Float.NaN,
                        hasPositionInStream ? lastEmittedY : Float.NaN
                );
                return;
            }
        } else if (btnTouchUpInBatch) {
            finished = true;
            clearBatchFlags();
            listener.onFingerUp(
                    hasPositionInStream ? lastEmittedX : Float.NaN,
                    hasPositionInStream ? lastEmittedY : Float.NaN
            );
            return;
        }

        clearBatchFlags();
    }

    private int selectInitialSlot() {
        int bestSlot = -1;
        float bestDist = Float.MAX_VALUE;
        for (int i = 0; i < MAX_SLOTS; i++) {
            SlotState slot = slots[i];
            if (!slot.updatedInBatch) {
                continue;
            }
            if (!slot.hasX && !slot.hasY) {
                if (slot.upInBatch && bestSlot < 0) {
                    bestSlot = i;
                }
                continue;
            }
            float[] pt = mapSlotToScreen(slot);
            float dist = (float) Math.hypot(pt[0] - downScreenX, pt[1] - downScreenY);
            // Penaliza un dedo nuevo si otro ya estaba apoyado.
            float adjustedDist = slot.downInBatch ? dist + 5000f : dist;
            if (adjustedDist < bestDist) {
                bestDist = adjustedDist;
                bestSlot = i;
            }
        }
        return bestSlot;
    }

    private float[] mapSlotToScreen(SlotState slot) {
        float nx = slot.hasX
                ? normalizeAxis(slot.rawX, deviceInfo.minX, deviceInfo.maxX)
                : initialNormX;
        float ny = slot.hasY
                ? normalizeAxis(slot.rawY, deviceInfo.minY, deviceInfo.maxY)
                : initialNormY;
        return mapNormalizedToScreen(nx, ny, screenWidthPx, screenHeightPx, displayRotation);
    }

    public static float[] mapNormalizedToScreen(
            float nx,
            float ny,
            int screenWidthPx,
            int screenHeightPx,
            int displayRotation
    ) {
        float safeNx = clamp(sanitizeFinite(nx, 0f), 0f, 1f);
        float safeNy = clamp(sanitizeFinite(ny, 0f), 0f, 1f);
        float maxX = Math.max(0f, screenWidthPx - 1f);
        float maxY = Math.max(0f, screenHeightPx - 1f);
        float rx;
        float ry;
        switch (normalizeRotation(displayRotation)) {
            case ROTATION_90:
                rx = safeNy;
                ry = 1f - safeNx;
                break;
            case ROTATION_180:
                rx = 1f - safeNx;
                ry = 1f - safeNy;
                break;
            case ROTATION_270:
                rx = 1f - safeNy;
                ry = safeNx;
                break;
            case ROTATION_0:
            default:
                rx = safeNx;
                ry = safeNy;
                break;
        }
        return new float[]{clamp(rx * maxX, 0f, maxX), clamp(ry * maxY, 0f, maxY)};
    }

    private static float[] inverseRotateNormalized(float sxNorm, float syNorm, int displayRotation) {
        float x = clamp(sanitizeFinite(sxNorm, 0f), 0f, 1f);
        float y = clamp(sanitizeFinite(syNorm, 0f), 0f, 1f);
        switch (normalizeRotation(displayRotation)) {
            case ROTATION_90:
                return new float[]{1f - y, x};
            case ROTATION_180:
                return new float[]{1f - x, 1f - y};
            case ROTATION_270:
                return new float[]{y, 1f - x};
            case ROTATION_0:
            default:
                return new float[]{x, y};
        }
    }

    private static float normalizeAxis(int raw, int min, int max) {
        int span = max - min;
        if (span <= 0) {
            return 0f;
        }
        return clamp((float) (raw - min) / (float) span, 0f, 1f);
    }

    private void clearBatchFlags() {
        btnTouchUpInBatch = false;
        for (int i = 0; i < MAX_SLOTS; i++) {
            slots[i].updatedInBatch = false;
            slots[i].downInBatch = false;
            slots[i].upInBatch = false;
        }
    }

    private static int readUint16LE(byte[] buf, int off) {
        return (buf[off] & 0xFF) | ((buf[off + 1] & 0xFF) << 8);
    }

    private static int readInt32LE(byte[] buf, int off) {
        return (buf[off] & 0xFF)
                | ((buf[off + 1] & 0xFF) << 8)
                | ((buf[off + 2] & 0xFF) << 16)
                | ((buf[off + 3] & 0xFF) << 24);
    }

    private static int normalizeRotation(int rotation) {
        if (rotation == ROTATION_90 || rotation == ROTATION_180 || rotation == ROTATION_270) {
            return rotation;
        }
        return ROTATION_0;
    }

    private static Integer parseIntSafe(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static float sanitizeFinite(float v, float fallback) {
        return Float.isFinite(v) ? v : fallback;
    }

    private static float clamp(float v, float min, float max) {
        if (!Float.isFinite(v)) {
            return min;
        }
        if (v < min) {
            return min;
        }
        if (v > max) {
            return max;
        }
        return v;
    }
}
