package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ButtonConfigTest {

    @Test
    public void clampSizeDpEnforcesMinAndMaxBounds() {
        assertEquals(ButtonConfig.MIN_SIZE_DP, ButtonConfig.clampSizeDp(-20));
        assertEquals(ButtonConfig.MIN_SIZE_DP, ButtonConfig.clampSizeDp(0));
        assertEquals(ButtonConfig.MIN_SIZE_DP, ButtonConfig.clampSizeDp(31));
        assertEquals(32, ButtonConfig.clampSizeDp(32));

        assertEquals(60, ButtonConfig.clampSizeDp(60));
        assertEquals(84, ButtonConfig.clampSizeDp(84));

        assertEquals(140, ButtonConfig.clampSizeDp(140));
        assertEquals(ButtonConfig.MAX_SIZE_DP, ButtonConfig.clampSizeDp(141));
        assertEquals(ButtonConfig.MAX_SIZE_DP, ButtonConfig.clampSizeDp(500));
    }

    @Test
    public void constructorAndSettersClampSizeAndKeepCircularDiameter() {
        ButtonConfig tooSmall = new ButtonConfig("1", 10, 20, 12, 18, null);
        assertEquals(ButtonConfig.MIN_SIZE_DP, tooSmall.getWidthDp());
        assertEquals(ButtonConfig.MIN_SIZE_DP, tooSmall.getHeightDp());
        assertEquals(ButtonConfig.MIN_SIZE_DP, tooSmall.getSizeDp());

        ButtonConfig tooLarge = new ButtonConfig("2", 10, 20, 300, 250, null);
        assertEquals(ButtonConfig.MAX_SIZE_DP, tooLarge.getWidthDp());
        assertEquals(ButtonConfig.MAX_SIZE_DP, tooLarge.getHeightDp());
        assertEquals(ButtonConfig.MAX_SIZE_DP, tooLarge.getSizeDp());

        tooSmall.setSizeDp(88);
        assertEquals(88, tooSmall.getWidthDp());
        assertEquals(88, tooSmall.getHeightDp());
        assertEquals(88, tooSmall.getSizeDp());

        tooSmall.setSizeDp(10);
        assertEquals(ButtonConfig.MIN_SIZE_DP, tooSmall.getSizeDp());

        tooSmall.setSizeDp(999);
        assertEquals(ButtonConfig.MAX_SIZE_DP, tooSmall.getSizeDp());
    }

    @Test
    public void defaultConstructorUsesDefaultDiameter() {
        ButtonConfig config = new ButtonConfig("3", 40, 80);
        assertEquals(ButtonConfig.DEFAULT_SIZE_DP, config.getSizeDp());
        assertEquals(60, config.getWidthDp());
        assertEquals(60, config.getHeightDp());
    }
}
