package com.example.customkeyboardsystemlevel;

import com.example.customkeyboardsystemlevel.config.ButtonStyle;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;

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

    @Test
    public void resolveInitialButtonStyle_prefersCustomThenGeneralThenDefault() {
        ButtonStyle general = new ButtonStyle(0x1976D2, 120, 0xFFFFFF, 200, 2);
        ButtonStyle custom = new ButtonStyle(0x009688, 180, 0xFFA000, 230, 3);

        ButtonStyle fromCustom = ButtonStyleEditorDialog.resolveInitialButtonStyle(general, custom);
        assertEquals(custom, fromCustom);
        assertNotSame(custom, fromCustom);

        ButtonStyle fromGeneral = ButtonStyleEditorDialog.resolveInitialButtonStyle(general, null);
        assertEquals(general, fromGeneral);
        assertNotSame(general, fromGeneral);

        ButtonStyle fromDefault = ButtonStyleEditorDialog.resolveInitialButtonStyle(null, null);
        assertEquals(ButtonStyle.defaultTranslucent(), fromDefault);
    }

    @Test
    public void resolvePreviewLabel_usesTrimmedTextOrFallsBackToNumber() {
        assertEquals("A", ButtonStyleEditorDialog.resolvePreviewLabel(" A ", 1));
        assertEquals("1", ButtonStyleEditorDialog.resolvePreviewLabel("", 1));
        assertEquals("2", ButtonStyleEditorDialog.resolvePreviewLabel("   ", 2));
        assertEquals("3", ButtonStyleEditorDialog.resolvePreviewLabel(null, 3));
    }
}
