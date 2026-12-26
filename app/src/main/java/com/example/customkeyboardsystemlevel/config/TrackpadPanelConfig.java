package com.example.customkeyboardsystemlevel.config;

import java.util.Objects;

public final class TrackpadPanelConfig {
    public static final int DEFAULT_X = 40;
    public static final int DEFAULT_Y = 220;
    public static final int DEFAULT_WIDTH_DP = 240;
    public static final int DEFAULT_HEIGHT_DP = 160;
    public static final int MIN_WIDTH_DP = 120;
    public static final int MAX_WIDTH_DP = 600;
    public static final int MIN_HEIGHT_DP = 100;
    public static final int MAX_HEIGHT_DP = 500;

    private int x;
    private int y;
    private int widthDp;
    private int heightDp;

    public TrackpadPanelConfig() {
        this(DEFAULT_X, DEFAULT_Y, DEFAULT_WIDTH_DP, DEFAULT_HEIGHT_DP);
    }

    public TrackpadPanelConfig(int x, int y, int widthDp, int heightDp) {
        this.x = x;
        this.y = y;
        this.widthDp = clampWidthDp(widthDp);
        this.heightDp = clampHeightDp(heightDp);
    }

    public static TrackpadPanelConfig defaultConfig() {
        return new TrackpadPanelConfig();
    }

    public static int clampWidthDp(int dp) {
        return Math.max(MIN_WIDTH_DP, Math.min(MAX_WIDTH_DP, dp));
    }

    public static int clampHeightDp(int dp) {
        return Math.max(MIN_HEIGHT_DP, Math.min(MAX_HEIGHT_DP, dp));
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
        this.widthDp = clampWidthDp(widthDp);
    }

    public int getHeightDp() {
        return heightDp;
    }

    public void setHeightDp(int heightDp) {
        this.heightDp = clampHeightDp(heightDp);
    }

    public TrackpadPanelConfig copy() {
        return new TrackpadPanelConfig(x, y, widthDp, heightDp);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TrackpadPanelConfig)) {
            return false;
        }
        TrackpadPanelConfig that = (TrackpadPanelConfig) o;
        return x == that.x
                && y == that.y
                && widthDp == that.widthDp
                && heightDp == that.heightDp;
    }

    @Override
    public int hashCode() {
        return Objects.hash(x, y, widthDp, heightDp);
    }
}
