package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class InputVisibilityPolicyTest {

    private static final int TYPE_CLASS_TEXT = 1;
    private static final String PKG_TERMUX = "com.termux";
    private static final String PKG_LAUNCHER = "com.miui.home";
    private static final String PKG_SUGARTYPE = "com.example.customkeyboardsystemlevel";

    @Test
    public void shouldShowOnRequestAllowsTermuxTypeNullWithActiveConnection() {
        assertTrue(InputVisibilityPolicy.shouldShowOnRequest(
                true,
                InputVisibilityPolicy.INPUT_TYPE_NULL,
                true
        ));
    }

    @Test
    public void shouldShowOnRequestAllowsStandardEditableFieldWithActiveConnection() {
        assertTrue(InputVisibilityPolicy.shouldShowOnRequest(
                true,
                TYPE_CLASS_TEXT,
                true
        ));
    }

    @Test
    public void shouldShowOnRequestRejectsMissingEditorInfoOrConnection() {
        assertFalse(InputVisibilityPolicy.shouldShowOnRequest(
                false,
                InputVisibilityPolicy.INPUT_TYPE_NULL,
                true
        ));
        assertFalse(InputVisibilityPolicy.shouldShowOnRequest(
                true,
                InputVisibilityPolicy.INPUT_TYPE_NULL,
                false
        ));
        assertFalse(InputVisibilityPolicy.shouldShowOnRequest(
                true,
                TYPE_CLASS_TEXT,
                false
        ));
    }

    @Test
    public void decideOnStartInputKeepsVisibleTermuxSessionOrRestart() {
        assertEquals(
                InputVisibilityPolicy.StartInputAction.KEEP,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        InputVisibilityPolicy.INPUT_TYPE_NULL,
                        true,
                        PKG_TERMUX,
                        PKG_TERMUX,
                        true,
                        false,
                        false
                )
        );
        assertEquals(
                InputVisibilityPolicy.StartInputAction.KEEP,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        InputVisibilityPolicy.INPUT_TYPE_NULL,
                        true,
                        PKG_TERMUX,
                        PKG_TERMUX,
                        false,
                        true,
                        false
                )
        );
    }

    @Test
    public void decideOnStartInputReopensTermuxDuringRotationWindow() {
        assertEquals(
                InputVisibilityPolicy.StartInputAction.REOPEN,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        InputVisibilityPolicy.INPUT_TYPE_NULL,
                        true,
                        PKG_TERMUX,
                        PKG_TERMUX,
                        false,
                        false,
                        true
                )
        );
    }

    @Test
    public void decideOnStartInputHidesWhenSwitchingToLauncherOrDifferentTypeNullApp() {
        assertEquals(
                InputVisibilityPolicy.StartInputAction.HIDE,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        InputVisibilityPolicy.INPUT_TYPE_NULL,
                        true,
                        PKG_LAUNCHER,
                        PKG_TERMUX,
                        true,
                        false,
                        false
                )
        );
        assertEquals(
                InputVisibilityPolicy.StartInputAction.HIDE,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        InputVisibilityPolicy.INPUT_TYPE_NULL,
                        true,
                        PKG_LAUNCHER,
                        PKG_TERMUX,
                        false,
                        false,
                        true
                )
        );
        assertEquals(
                InputVisibilityPolicy.StartInputAction.HIDE,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        InputVisibilityPolicy.INPUT_TYPE_NULL,
                        false,
                        PKG_TERMUX,
                        PKG_TERMUX,
                        true,
                        true,
                        true
                )
        );
        assertEquals(
                InputVisibilityPolicy.StartInputAction.HIDE,
                InputVisibilityPolicy.decideOnStartInput(
                        false,
                        InputVisibilityPolicy.INPUT_TYPE_NULL,
                        true,
                        null,
                        PKG_TERMUX,
                        true,
                        false,
                        true
                )
        );
    }

    @Test
    public void decideOnStartInputPreservesStandardEditableFieldBehavior() {
        assertEquals(
                InputVisibilityPolicy.StartInputAction.KEEP,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        TYPE_CLASS_TEXT,
                        true,
                        PKG_SUGARTYPE,
                        PKG_TERMUX,
                        false,
                        false,
                        false
                )
        );
        assertEquals(
                InputVisibilityPolicy.StartInputAction.REOPEN,
                InputVisibilityPolicy.decideOnStartInput(
                        true,
                        TYPE_CLASS_TEXT,
                        true,
                        PKG_SUGARTYPE,
                        PKG_SUGARTYPE,
                        false,
                        false,
                        true
                )
        );
    }

    @Test
    public void rotationHelpersSupportTermuxAndRejectOtherTypeNullApps() {
        assertTrue(InputVisibilityPolicy.shouldReopenOnConfigChange(
                true,
                false,
                true,
                InputVisibilityPolicy.INPUT_TYPE_NULL,
                true,
                PKG_TERMUX,
                PKG_TERMUX
        ));
        assertFalse(InputVisibilityPolicy.shouldReopenOnConfigChange(
                true,
                false,
                true,
                InputVisibilityPolicy.INPUT_TYPE_NULL,
                true,
                PKG_LAUNCHER,
                PKG_TERMUX
        ));
        assertTrue(InputVisibilityPolicy.shouldIgnoreHideDuringRotation(
                true,
                true,
                InputVisibilityPolicy.INPUT_TYPE_NULL,
                true,
                PKG_TERMUX,
                PKG_TERMUX
        ));
        assertFalse(InputVisibilityPolicy.shouldIgnoreHideDuringRotation(
                true,
                true,
                InputVisibilityPolicy.INPUT_TYPE_NULL,
                true,
                PKG_LAUNCHER,
                PKG_TERMUX
        ));
        assertTrue(InputVisibilityPolicy.shouldIgnoreHideDuringRotation(
                true,
                true,
                TYPE_CLASS_TEXT,
                true,
                PKG_SUGARTYPE,
                PKG_TERMUX
        ));
    }
}
