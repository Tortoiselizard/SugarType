package com.example.customkeyboardsystemlevel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Modelo puro de la estela visual del trazo (SUG-93).
 * Sin dependencias de Android para facilitar pruebas unitarias con JUnit.
 */
final class SwipeTrailModel {

    static final long DEFAULT_LIVE_LIFETIME_MS = 220L;
    static final long DEFAULT_FADE_DURATION_MS = 260L;
    static final int DEFAULT_MAX_POINTS = 64;
    static final float DEFAULT_MIN_POINT_DISTANCE_DP = 2.0f;

    static final float MIN_CORE_WIDTH_DP = 2.5f;
    static final float MAX_CORE_WIDTH_DP = 8.0f;
    static final float HALO_EXTRA_WIDTH_DP = 7.0f;

    static final float MIN_SEGMENT_ALPHA_FACTOR = 0.18f;
    static final float MAX_SEGMENT_ALPHA_FACTOR = 1.0f;
    static final float HALO_ALPHA_MULTIPLIER = 0.34f;
    static final float CORE_ALPHA_MULTIPLIER = 0.94f;
    static final float ALPHA_CUTOFF = 0.01f;

    static final class TrailPoint {
        final float x;
        final float y;
        final long timestampMs;

        TrailPoint(float x, float y, long timestampMs) {
            this.x = x;
            this.y = y;
            this.timestampMs = timestampMs;
        }
    }

    private final ArrayList<TrailPoint> points = new ArrayList<>();
    private final float minDistanceSq;
    private final int maxPoints;
    private final long liveLifetimeMs;
    private final long fadeDurationMs;

    private boolean active = false;
    private boolean fading = false;
    private long fadeStartMs = 0L;

    SwipeTrailModel(float density) {
        this(
                DEFAULT_MIN_POINT_DISTANCE_DP * Math.max(0.5f, density),
                DEFAULT_MAX_POINTS,
                DEFAULT_LIVE_LIFETIME_MS,
                DEFAULT_FADE_DURATION_MS
        );
    }

    SwipeTrailModel(
            float minPointDistancePx,
            int maxPoints,
            long liveLifetimeMs,
            long fadeDurationMs
    ) {
        float safeMinDist = Math.max(0f, minPointDistancePx);
        this.minDistanceSq = safeMinDist * safeMinDist;
        this.maxPoints = Math.max(2, maxPoints);
        this.liveLifetimeMs = Math.max(1L, liveLifetimeMs);
        this.fadeDurationMs = Math.max(1L, fadeDurationMs);
    }

    void start(float x, float y, long nowMs) {
        points.clear();
        active = true;
        fading = false;
        fadeStartMs = 0L;
        points.add(new TrailPoint(x, y, nowMs));
    }

    boolean addPoint(float x, float y, long nowMs) {
        if (!active) {
            return false;
        }
        pruneOldPoints(nowMs);
        if (!points.isEmpty()) {
            TrailPoint last = points.get(points.size() - 1);
            float dx = x - last.x;
            float dy = y - last.y;
            if ((dx * dx + dy * dy) < minDistanceSq) {
                return false;
            }
        }
        points.add(new TrailPoint(x, y, nowMs));
        while (points.size() > maxPoints) {
            points.remove(0);
        }
        return true;
    }

    boolean end(long nowMs) {
        if (!active) {
            return false;
        }
        active = false;
        pruneOldPoints(nowMs);
        if (points.size() < 2) {
            clear();
            return false;
        }
        fading = true;
        fadeStartMs = nowMs;
        return true;
    }

    boolean update(long nowMs) {
        if (active) {
            pruneOldPoints(nowMs);
            return true;
        }
        if (fading) {
            float alpha = computeGlobalAlpha(nowMs);
            if (alpha <= ALPHA_CUTOFF || points.size() < 2) {
                clear();
                return false;
            }
            return true;
        }
        return false;
    }

    void clear() {
        points.clear();
        active = false;
        fading = false;
        fadeStartMs = 0L;
    }

    float computeGlobalAlpha(long nowMs) {
        if (active) {
            return 1.0f;
        }
        if (!fading) {
            return 0.0f;
        }
        long elapsed = Math.max(0L, nowMs - fadeStartMs);
        float alpha = 1.0f - ((float) elapsed / (float) fadeDurationMs);
        if (alpha <= ALPHA_CUTOFF) {
            return 0.0f;
        }
        return Math.min(1.0f, alpha);
    }

    List<TrailPoint> getPoints() {
        return Collections.unmodifiableList(points);
    }

    int getPointCount() {
        return points.size();
    }

    boolean isActive() {
        return active;
    }

    boolean isFading() {
        return fading;
    }

    boolean isIdle() {
        return !active && !fading && points.isEmpty();
    }

    long getLiveLifetimeMs() {
        return liveLifetimeMs;
    }

    long getFadeDurationMs() {
        return fadeDurationMs;
    }

    private void pruneOldPoints(long nowMs) {
        if (points.isEmpty()) {
            return;
        }
        int removeCount = 0;
        int size = points.size();
        while (removeCount < size && (nowMs - points.get(removeCount).timestampMs) > liveLifetimeMs) {
            removeCount++;
        }
        if (removeCount > 0) {
            points.subList(0, removeCount).clear();
        }
    }

    static float computeSegmentProgress(int segmentIndex, int totalPoints) {
        if (totalPoints <= 1) {
            return 0.0f;
        }
        float raw = (float) segmentIndex / (float) (totalPoints - 1);
        return clamp01(raw);
    }

    static float computeCoreWidthPx(float progress, float density) {
        float safeDensity = Math.max(0.5f, density);
        float clamped = clamp01(progress);
        float widthDp = MIN_CORE_WIDTH_DP + (MAX_CORE_WIDTH_DP - MIN_CORE_WIDTH_DP) * clamped;
        return widthDp * safeDensity;
    }

    static float computeHaloWidthPx(float coreWidthPx, float density) {
        float safeDensity = Math.max(0.5f, density);
        return Math.max(0f, coreWidthPx) + HALO_EXTRA_WIDTH_DP * safeDensity;
    }

    static float computeSegmentAlpha(float progress, float globalAlpha) {
        float clampedProgress = clamp01(progress);
        float clampedGlobal = clamp01(globalAlpha);
        float base = MIN_SEGMENT_ALPHA_FACTOR
                + (MAX_SEGMENT_ALPHA_FACTOR - MIN_SEGMENT_ALPHA_FACTOR) * clampedProgress;
        return clamp01(base * clampedGlobal);
    }

    private static float clamp01(float value) {
        if (value < 0.0f) {
            return 0.0f;
        }
        if (value > 1.0f) {
            return 1.0f;
        }
        return value;
    }
}
