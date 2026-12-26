package com.example.customkeyboardsystemlevel.config;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ButtonStyleTest {

    @Test
    public void defaultTranslucentHasTranslucentBackgroundAndVisibleBorder() {
        ButtonStyle style = ButtonStyle.defaultTranslucent();

        assertEquals(ButtonStyle.DEFAULT_BACKGROUND_COLOR, style.getBackgroundColor());
        assertEquals(ButtonStyle.DEFAULT_BACKGROUND_OPACITY, style.getBackgroundOpacity());
        assertTrue(style.getBackgroundOpacity() > 0 && style.getBackgroundOpacity() < 255);
        assertEquals(
                (ButtonStyle.DEFAULT_BACKGROUND_OPACITY << 24) | ButtonStyle.DEFAULT_BACKGROUND_COLOR,
                style.getBackgroundArgb()
        );

        assertEquals(ButtonStyle.DEFAULT_BORDER_COLOR, style.getBorderColor());
        assertEquals(ButtonStyle.DEFAULT_BORDER_OPACITY, style.getBorderOpacity());
        assertEquals(
                (ButtonStyle.DEFAULT_BORDER_OPACITY << 24) | ButtonStyle.DEFAULT_BORDER_COLOR,
                style.getBorderArgb()
        );
        assertEquals(ButtonStyle.DEFAULT_BORDER_WIDTH_DP, style.getBorderWidthDp());
    }

    @Test
    public void combinesColorAndClampedOpacityIntoArgb() {
        ButtonStyle style = new ButtonStyle(0xFF009688, 128, 0xFF80CBC4, 300, -2);

        assertEquals(0x009688, style.getBackgroundColor());
        assertEquals(128, style.getBackgroundOpacity());
        assertEquals(0x80009688, style.getBackgroundArgb());

        assertEquals(0x80CBC4, style.getBorderColor());
        assertEquals(255, style.getBorderOpacity());
        assertEquals(0xFF80CBC4, style.getBorderArgb());
        assertEquals(0, style.getBorderWidthDp());
    }

    @Test
    public void resolveEffectiveUsesOverrideWhenPresentOtherwiseDefault() {
        ButtonStyle general = new ButtonStyle(0x21252D, 92, 0xFFFFFF, 184, 2);
        ButtonStyle custom = new ButtonStyle(0x009688, 107, 0x80CBC4, 230, 3);

        assertEquals(custom, ButtonStyle.resolveEffective(general, custom));
        assertEquals(general, ButtonStyle.resolveEffective(general, null));
        assertEquals(ButtonStyle.defaultTranslucent(), ButtonStyle.resolveEffective(null, null));
    }

    @Test
    public void layoutResolvesIndividualOverrideWithoutAffectingOtherButtons() {
        ButtonStyle general = new ButtonStyle(0x21252D, 92, 0xFFFFFF, 184, 2);
        ButtonStyle custom = new ButtonStyle(0x009688, 107, 0x80CBC4, 230, 3);

        ButtonConfig btn1 = new ButtonConfig("1", 10, 20);
        ButtonConfig btn2 = new ButtonConfig("2", 100, 20, 60, 60, custom);
        ButtonConfig btn3 = new ButtonConfig("3", 200, 20);

        KeyboardLayoutConfig layout = new KeyboardLayoutConfig(
                "portrait_default",
                "Principal",
                Orientation.PORTRAIT,
                general,
                Arrays.asList(btn1, btn2, btn3),
                Collections.singletonList(new LayerConfig("base", "Base", null)),
                "base"
        );

        assertEquals(general, layout.resolveStyle(layout.findButtonById("1")));
        assertEquals(custom, layout.resolveStyle(layout.findButtonById("2")));
        assertEquals(general, layout.resolveStyle(layout.findButtonById("3")));
        assertEquals(general, layout.resolveStyle(null));
    }

    @Test
    public void borderWidthToPxScalesWithDensityAndRespectsZero() {
        assertEquals(0, ButtonStyle.borderWidthToPx(0, 3.0f));
        assertEquals(0, ButtonStyle.borderWidthToPx(-1, 3.0f));
        assertEquals(3, ButtonStyle.borderWidthToPx(1, 3.0f));
        assertEquals(6, ButtonStyle.borderWidthToPx(2, 2.75f));
        assertEquals(1, ButtonStyle.borderWidthToPx(1, 0.25f));
    }
}
