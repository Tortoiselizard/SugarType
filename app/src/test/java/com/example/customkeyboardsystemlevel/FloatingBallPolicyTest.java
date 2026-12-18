package com.example.customkeyboardsystemlevel;

import android.view.WindowManager;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FloatingBallPolicyTest {

    @Test
    public void resolvesNearestEdgeCorrectly() {
        assertEquals(FloatingBallPolicy.Edge.LEFT, FloatingBallPolicy.resolveNearestEdge(0, 1080));
        assertEquals(FloatingBallPolicy.Edge.LEFT, FloatingBallPolicy.resolveNearestEdge(539, 1080));
        assertEquals(FloatingBallPolicy.Edge.RIGHT, FloatingBallPolicy.resolveNearestEdge(540, 1080));
        assertEquals(FloatingBallPolicy.Edge.RIGHT, FloatingBallPolicy.resolveNearestEdge(1079, 1080));
        assertEquals(FloatingBallPolicy.DEFAULT_EDGE, FloatingBallPolicy.resolveNearestEdge(100, 0));
    }

    @Test
    public void clampsVerticalAndHorizontalPositionsWithinScreen() {
        assertEquals(0, FloatingBallPolicy.clampX(-50, 1080, 180));
        assertEquals(900, FloatingBallPolicy.clampX(1200, 1080, 180));
        assertEquals(300, FloatingBallPolicy.clampX(300, 1080, 180));

        assertEquals(120, FloatingBallPolicy.clampY(20, 2400, 180, 120, 60));
        assertEquals(2160, FloatingBallPolicy.clampY(2350, 2400, 180, 120, 60));
        assertEquals(1000, FloatingBallPolicy.clampY(1000, 2400, 180, 120, 60));
        assertEquals(120, FloatingBallPolicy.clampY(500, 200, 180, 120, 60));
    }

    @Test
    public void computesAnchoredXForCompressedAndActivatedStates() {
        assertEquals(0, FloatingBallPolicy.computeAnchoredX(
                FloatingBallPolicy.Edge.LEFT, FloatingBallPolicy.State.COMPRESSED, 1080, 54, 36));
        assertEquals(1026, FloatingBallPolicy.computeAnchoredX(
                FloatingBallPolicy.Edge.RIGHT, FloatingBallPolicy.State.COMPRESSED, 1080, 54, 36));

        assertEquals(36, FloatingBallPolicy.computeAnchoredX(
                FloatingBallPolicy.Edge.LEFT, FloatingBallPolicy.State.ACTIVATED, 1080, 180, 36));
        assertEquals(864, FloatingBallPolicy.computeAnchoredX(
                FloatingBallPolicy.Edge.RIGHT, FloatingBallPolicy.State.ACTIVATED, 1080, 180, 36));
    }

    @Test
    public void roundTripsYRatioAndHandlesInvalidValues() {
        int topY = FloatingBallPolicy.computeYFromRatio(0.56f, 2000, 180, 100, 50);
        assertEquals(1030, topY);
        float ratio = FloatingBallPolicy.computeYRatio(topY, 180, 2000);
        assertEquals(0.56f, ratio, 0.002f);

        assertEquals(FloatingBallPolicy.DEFAULT_Y_RATIO, FloatingBallPolicy.clampYRatio(Float.NaN), 0.0001f);
        assertEquals(FloatingBallPolicy.DEFAULT_Y_RATIO, FloatingBallPolicy.clampYRatio(Float.POSITIVE_INFINITY), 0.0001f);
        assertEquals(0f, FloatingBallPolicy.clampYRatio(-0.5f), 0.0001f);
        assertEquals(1f, FloatingBallPolicy.clampYRatio(1.5f), 0.0001f);
        assertEquals(FloatingBallPolicy.DEFAULT_Y_RATIO, FloatingBallPolicy.computeYRatio(100, 60, 0), 0.0001f);
    }

    @Test
    public void resolvesWindowFlagsWithOutsideTouchOnlyWhenActivated() {
        int compressedFlags = FloatingBallPolicy.resolveWindowFlags(FloatingBallPolicy.State.COMPRESSED);
        assertTrue((compressedFlags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0);
        assertTrue((compressedFlags & WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0);
        assertEquals(0, compressedFlags & WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);

        int activatedFlags = FloatingBallPolicy.resolveWindowFlags(FloatingBallPolicy.State.ACTIVATED);
        assertTrue((activatedFlags & WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) != 0);
        assertTrue((activatedFlags & WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL) != 0);
        assertTrue((activatedFlags & WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH) != 0);
    }

    @Test
    public void checksStateTransitionsAndAutoHideDelay() {
        assertEquals(4000L, FloatingBallPolicy.AUTO_HIDE_DELAY_MS);
        assertEquals(FloatingBallPolicy.State.ACTIVATED,
                FloatingBallPolicy.nextStateOnTap(FloatingBallPolicy.State.COMPRESSED));
        assertEquals(FloatingBallPolicy.State.COMPRESSED,
                FloatingBallPolicy.nextStateOnTap(FloatingBallPolicy.State.ACTIVATED));
        assertEquals(FloatingBallPolicy.State.ACTIVATED, FloatingBallPolicy.nextStateOnDragEnd());
        assertEquals(FloatingBallPolicy.State.COMPRESSED,
                FloatingBallPolicy.nextStateOnOutsideTouch(FloatingBallPolicy.State.ACTIVATED));
        assertEquals(FloatingBallPolicy.State.COMPRESSED,
                FloatingBallPolicy.nextStateOnInactivityTimeout(FloatingBallPolicy.State.ACTIVATED));

        assertTrue(FloatingBallPolicy.shouldScheduleAutoHide(FloatingBallPolicy.State.ACTIVATED));
        assertFalse(FloatingBallPolicy.shouldScheduleAutoHide(FloatingBallPolicy.State.COMPRESSED));
    }

    @Test
    public void detectsDragThresholdAndParsesEdgeNamesSafely() {
        assertFalse(FloatingBallPolicy.isDragExceeded(6f, 8f, 10f));
        assertTrue(FloatingBallPolicy.isDragExceeded(7f, 8f, 10f));

        assertEquals(FloatingBallPolicy.Edge.LEFT,
                FloatingBallPolicy.Edge.fromName("left", FloatingBallPolicy.Edge.RIGHT));
        assertEquals(FloatingBallPolicy.Edge.RIGHT,
                FloatingBallPolicy.Edge.fromName(" RIGHT ", FloatingBallPolicy.Edge.LEFT));
        assertEquals(FloatingBallPolicy.Edge.RIGHT,
                FloatingBallPolicy.Edge.fromName("CENTER", FloatingBallPolicy.Edge.RIGHT));
        assertEquals(FloatingBallPolicy.Edge.LEFT,
                FloatingBallPolicy.Edge.fromName(null, FloatingBallPolicy.Edge.LEFT));
    }
}
