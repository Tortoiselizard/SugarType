package com.example.customkeyboardsystemlevel.config;

import java.util.Objects;

public final class ButtonStyle {
    public static final int DEFAULT_BACKGROUND_COLOR = 0x1E1E1E;
    public static final int DEFAULT_BACKGROUND_OPACITY = 140; // ~55% traslúcido (0..255)
    public static final int DEFAULT_BORDER_COLOR = 0xFFFFFF;
    public static final int DEFAULT_BORDER_OPACITY = 180; // ~70% traslúcido (0..255)
    public static final int DEFAULT_BORDER_WIDTH_DP = 1;

    private final int backgroundColor;
    private final int backgroundOpacity;
    private final int borderColor;
    private final int borderOpacity;
    private final int borderWidthDp;

    public ButtonStyle(
            int backgroundColor,
            int backgroundOpacity,
            int borderColor,
            int borderOpacity,
            int borderWidthDp
    ) {
        this.backgroundColor = backgroundColor & 0x00FFFFFF;
        this.backgroundOpacity = clampOpacity(backgroundOpacity);
        this.borderColor = borderColor & 0x00FFFFFF;
        this.borderOpacity = clampOpacity(borderOpacity);
        this.borderWidthDp = Math.max(0, borderWidthDp);
    }

    public static ButtonStyle defaultTranslucent() {
        return new ButtonStyle(
                DEFAULT_BACKGROUND_COLOR,
                DEFAULT_BACKGROUND_OPACITY,
                DEFAULT_BORDER_COLOR,
                DEFAULT_BORDER_OPACITY,
                DEFAULT_BORDER_WIDTH_DP
        );
    }

    public static ButtonStyle resolveEffective(ButtonStyle defaultStyle, ButtonStyle overrideStyle) {
        if (overrideStyle != null) {
            return overrideStyle;
        }
        return defaultStyle != null ? defaultStyle : defaultTranslucent();
    }

    public static int borderWidthToPx(int borderWidthDp, float density) {
        if (borderWidthDp <= 0) {
            return 0;
        }
        float safeDensity = density > 0f ? density : 1f;
        return Math.max(1, Math.round(borderWidthDp * safeDensity));
    }

    private static int clampOpacity(int value) {
        if (value < 0) {
            return 0;
        }
        if (value > 255) {
            return 255;
        }
        return value;
    }

    public int getBackgroundColor() {
        return backgroundColor;
    }

    public int getBackgroundOpacity() {
        return backgroundOpacity;
    }

    public int getBackgroundArgb() {
        return (backgroundOpacity << 24) | backgroundColor;
    }

    public int getBorderColor() {
        return borderColor;
    }

    public int getBorderOpacity() {
        return borderOpacity;
    }

    public int getBorderArgb() {
        return (borderOpacity << 24) | borderColor;
    }

    public int getBorderWidthDp() {
        return borderWidthDp;
    }

    public ButtonStyle copy() {
        return new ButtonStyle(
                backgroundColor,
                backgroundOpacity,
                borderColor,
                borderOpacity,
                borderWidthDp
        );
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ButtonStyle)) {
            return false;
        }
        ButtonStyle that = (ButtonStyle) o;
        return backgroundColor == that.backgroundColor
                && backgroundOpacity == that.backgroundOpacity
                && borderColor == that.borderColor
                && borderOpacity == that.borderOpacity
                && borderWidthDp == that.borderWidthDp;
    }

    @Override
    public int hashCode() {
        return Objects.hash(
                backgroundColor,
                backgroundOpacity,
                borderColor,
                borderOpacity,
                borderWidthDp
        );
    }
}
