package com.example.customkeyboardsystemlevel.config;

import java.util.Objects;

public final class ButtonConfig {
    public static final int DEFAULT_SIZE_DP = 60;
    public static final int DEFAULT_WIDTH_DP = DEFAULT_SIZE_DP;
    public static final int DEFAULT_HEIGHT_DP = DEFAULT_SIZE_DP;
    public static final int MIN_SIZE_DP = 32;
    public static final int MAX_SIZE_DP = 140;
    public static final SuggestionAnchorEdge DEFAULT_SUGGESTION_ANCHOR_EDGE = SuggestionAnchorEdge.LEFT;

    private final String id;
    private int x;
    private int y;
    private int widthDp;
    private int heightDp;
    private ButtonStyle styleOverride;
    private SuggestionAnchorEdge suggestionAnchorEdge;

    public ButtonConfig(String id, int x, int y) {
        this(id, x, y, DEFAULT_WIDTH_DP, DEFAULT_HEIGHT_DP, null, DEFAULT_SUGGESTION_ANCHOR_EDGE);
    }

    public ButtonConfig(
            String id,
            int x,
            int y,
            int widthDp,
            int heightDp,
            ButtonStyle styleOverride
    ) {
        this(id, x, y, widthDp, heightDp, styleOverride, DEFAULT_SUGGESTION_ANCHOR_EDGE);
    }

    public ButtonConfig(
            String id,
            int x,
            int y,
            int widthDp,
            int heightDp,
            ButtonStyle styleOverride,
            SuggestionAnchorEdge suggestionAnchorEdge
    ) {
        if (id == null || id.trim().isEmpty()) {
            throw new IllegalArgumentException("ButtonConfig id must not be empty");
        }
        this.id = id.trim();
        this.x = x;
        this.y = y;
        this.widthDp = clampSizeDp(widthDp);
        this.heightDp = clampSizeDp(heightDp);
        this.styleOverride = styleOverride != null ? styleOverride.copy() : null;
        this.suggestionAnchorEdge = suggestionAnchorEdge != null
                ? suggestionAnchorEdge
                : DEFAULT_SUGGESTION_ANCHOR_EDGE;
    }

    public static int clampSizeDp(int dp) {
        return Math.max(MIN_SIZE_DP, Math.min(MAX_SIZE_DP, dp));
    }

    public String getId() {
        return id;
    }

    public int getX() {
        return x;
    }

    public void setX(int x) {
        this.x = x;
    }

    public int getY() {
        return y;
    }

    public void setY(int y) {
        this.y = y;
    }

    public int getWidthDp() {
        return widthDp;
    }

    public void setWidthDp(int widthDp) {
        this.widthDp = clampSizeDp(widthDp);
    }

    public int getHeightDp() {
        return heightDp;
    }

    public void setHeightDp(int heightDp) {
        this.heightDp = clampSizeDp(heightDp);
    }

    public int getSizeDp() {
        return widthDp;
    }

    public void setSizeDp(int sizeDp) {
        int clamped = clampSizeDp(sizeDp);
        this.widthDp = clamped;
        this.heightDp = clamped;
    }

    public ButtonStyle getStyleOverride() {
        return styleOverride;
    }

    public void setStyleOverride(ButtonStyle styleOverride) {
        this.styleOverride = styleOverride != null ? styleOverride.copy() : null;
    }

    public SuggestionAnchorEdge getSuggestionAnchorEdge() {
        return suggestionAnchorEdge;
    }

    public void setSuggestionAnchorEdge(SuggestionAnchorEdge suggestionAnchorEdge) {
        this.suggestionAnchorEdge = suggestionAnchorEdge != null
                ? suggestionAnchorEdge
                : DEFAULT_SUGGESTION_ANCHOR_EDGE;
    }

    public ButtonConfig copy() {
        return new ButtonConfig(id, x, y, widthDp, heightDp, styleOverride, suggestionAnchorEdge);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ButtonConfig)) {
            return false;
        }
        ButtonConfig that = (ButtonConfig) o;
        return x == that.x
                && y == that.y
                && widthDp == that.widthDp
                && heightDp == that.heightDp
                && Objects.equals(id, that.id)
                && Objects.equals(styleOverride, that.styleOverride)
                && suggestionAnchorEdge == that.suggestionAnchorEdge;
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, x, y, widthDp, heightDp, styleOverride, suggestionAnchorEdge);
    }
}
