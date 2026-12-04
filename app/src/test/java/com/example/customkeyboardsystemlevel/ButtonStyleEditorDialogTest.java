package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ButtonStyleEditorDialogTest {

    @Test
    public void opacityToPercent_clampsAndRounds() {
        assertEquals(0, ButtonStyleEditorDialog.opacityToPercent(-10));
        assertEquals(0, ButtonStyleEditorDialog.opacityToPercent(0));
        assertEquals(55, ButtonStyleEditorDialog.opacityToPercent(140));
        assertEquals(71, ButtonStyleEditorDialog.opacityToPercent(180));
        assertEquals(100, ButtonStyleEditorDialog.opacityToPercent(255));
        assertEquals(100, ButtonStyleEditorDialog.opacityToPercent(300));
    }

    @Test
    public void percentToOpacity_clampsAndRounds() {
        assertEquals(0, ButtonStyleEditorDialog.percentToOpacity(-5));
        assertEquals(0, ButtonStyleEditorDialog.percentToOpacity(0));
        assertEquals(128, ButtonStyleEditorDialog.percentToOpacity(50));
        assertEquals(255, ButtonStyleEditorDialog.percentToOpacity(100));
        assertEquals(255, ButtonStyleEditorDialog.percentToOpacity(150));
    }

    @Test
    public void clampBorderWidthDp_boundsToZeroThroughMax() {
        assertEquals(0, ButtonStyleEditorDialog.clampBorderWidthDp(-3));
        assertEquals(0, ButtonStyleEditorDialog.clampBorderWidthDp(0));
        assertEquals(4, ButtonStyleEditorDialog.clampBorderWidthDp(4));
        assertEquals(ButtonStyleEditorDialog.MAX_BORDER_WIDTH_DP,
                ButtonStyleEditorDialog.clampBorderWidthDp(ButtonStyleEditorDialog.MAX_BORDER_WIDTH_DP));
        assertEquals(ButtonStyleEditorDialog.MAX_BORDER_WIDTH_DP,
                ButtonStyleEditorDialog.clampBorderWidthDp(20));
    }
}
