package com.example.customkeyboardsystemlevel;

/**
 * Reglas puras (sin dependencias de Android) para decidir cuándo mostrar,
 * mantener, reabrir tras rotación u ocultar los botones flotantes del IME.
 */
public final class InputVisibilityPolicy {

    /** Equivale a android.text.InputType.TYPE_NULL sin acoplar tests JVM a Android. */
    public static final int INPUT_TYPE_NULL = 0;

    public enum StartInputAction {
        HIDE,
        KEEP,
        REOPEN
    }

    private InputVisibilityPolicy() {
    }

    public static boolean isStandardEditableInput(boolean hasEditorInfo, int inputType) {
        return hasEditorInfo && inputType != INPUT_TYPE_NULL;
    }

    public static boolean shouldShowOnRequest(
            boolean hasEditorInfo,
            int inputType,
            boolean hasInputConnection
    ) {
        return hasEditorInfo && hasInputConnection;
    }

    public static StartInputAction decideOnStartInput(
            boolean hasEditorInfo,
            int inputType,
            boolean hasInputConnection,
            String packageName,
            String lastVisiblePackageName,
            boolean floatingButtonsVisible,
            boolean restarting,
            boolean withinReopenWindow
    ) {
        if (!hasEditorInfo || !hasInputConnection) {
            return StartInputAction.HIDE;
        }
        if (inputType != INPUT_TYPE_NULL) {
            return withinReopenWindow ? StartInputAction.REOPEN : StartInputAction.KEEP;
        }
        boolean samePackage = isSameNonEmptyPackage(packageName, lastVisiblePackageName);
        if (!samePackage) {
            return StartInputAction.HIDE;
        }
        if (withinReopenWindow) {
            return StartInputAction.REOPEN;
        }
        if (floatingButtonsVisible || restarting) {
            return StartInputAction.KEEP;
        }
        return StartInputAction.HIDE;
    }

    public static boolean shouldReopenOnConfigChange(
            boolean wasOpenBeforeRotation,
            boolean floatingButtonsVisible,
            boolean hasEditorInfo,
            int inputType,
            boolean hasInputConnection,
            String packageName,
            String lastVisiblePackageName
    ) {
        if (!wasOpenBeforeRotation || floatingButtonsVisible) {
            return false;
        }
        if (!hasEditorInfo || !hasInputConnection) {
            return false;
        }
        if (inputType != INPUT_TYPE_NULL) {
            return true;
        }
        return isSameNonEmptyPackage(packageName, lastVisiblePackageName);
    }

    public static boolean shouldIgnoreHideDuringRotation(
            boolean withinRotationIgnoreWindow,
            boolean hasEditorInfo,
            int inputType,
            boolean hasInputConnection,
            String packageName,
            String lastVisiblePackageName
    ) {
        if (!withinRotationIgnoreWindow || !hasEditorInfo || !hasInputConnection) {
            return false;
        }
        if (inputType != INPUT_TYPE_NULL) {
            return true;
        }
        return isSameNonEmptyPackage(packageName, lastVisiblePackageName);
    }

    private static boolean isSameNonEmptyPackage(String packageName, String lastVisiblePackageName) {
        return packageName != null
                && !packageName.isEmpty()
                && packageName.equals(lastVisiblePackageName);
    }
}
