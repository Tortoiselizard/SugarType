package com.example.customkeyboardsystemlevel;

import android.content.res.Configuration;

import com.example.customkeyboardsystemlevel.config.Orientation;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OrientationLayoutResolverTest {

    @Test
    public void resolveOrientationMapsLandscapeAndDefaultsOtherValuesToPortrait() {
        assertEquals(
                Orientation.LANDSCAPE,
                OrientationLayoutResolver.resolveOrientation(Configuration.ORIENTATION_LANDSCAPE)
        );
        assertEquals(
                Orientation.PORTRAIT,
                OrientationLayoutResolver.resolveOrientation(Configuration.ORIENTATION_PORTRAIT)
        );
        assertEquals(
                Orientation.PORTRAIT,
                OrientationLayoutResolver.resolveOrientation(Configuration.ORIENTATION_UNDEFINED)
        );
        assertEquals(
                Orientation.PORTRAIT,
                OrientationLayoutResolver.resolveOrientation((Configuration) null)
        );
    }

    @Test
    public void resolveChangeReturnsNoOpWhenOrientationDidNotChange() {
        assertEquals(
                OrientationLayoutResolver.Action.NO_OP,
                OrientationLayoutResolver.resolveChange(
                        Orientation.PORTRAIT,
                        Orientation.PORTRAIT,
                        true,
                        StatefulButtonView.State.WORKING
                )
        );
        assertEquals(
                OrientationLayoutResolver.Action.NO_OP,
                OrientationLayoutResolver.resolveChange(
                        Orientation.LANDSCAPE,
                        Orientation.LANDSCAPE,
                        true,
                        StatefulButtonView.State.EDITING
                )
        );
        assertEquals(
                OrientationLayoutResolver.Action.NO_OP,
                OrientationLayoutResolver.resolveChange(
                        Orientation.PORTRAIT,
                        Orientation.PORTRAIT,
                        false,
                        StatefulButtonView.State.WORKING
                )
        );
    }

    @Test
    public void resolveChangeDiscardsCacheWhenButtonsAreHidden() {
        assertEquals(
                OrientationLayoutResolver.Action.DISCARD_HIDDEN_CACHE,
                OrientationLayoutResolver.resolveChange(
                        Orientation.PORTRAIT,
                        Orientation.LANDSCAPE,
                        false,
                        StatefulButtonView.State.WORKING
                )
        );
        assertEquals(
                OrientationLayoutResolver.Action.DISCARD_HIDDEN_CACHE,
                OrientationLayoutResolver.resolveChange(
                        Orientation.LANDSCAPE,
                        Orientation.PORTRAIT,
                        false,
                        StatefulButtonView.State.EDITING
                )
        );
    }

    @Test
    public void resolveChangeReloadsWorkingLayoutWhenVisibleInWorkingMode() {
        assertEquals(
                OrientationLayoutResolver.Action.RELOAD_WORKING_LAYOUT,
                OrientationLayoutResolver.resolveChange(
                        Orientation.PORTRAIT,
                        Orientation.LANDSCAPE,
                        true,
                        StatefulButtonView.State.WORKING
                )
        );
        assertEquals(
                OrientationLayoutResolver.Action.RELOAD_WORKING_LAYOUT,
                OrientationLayoutResolver.resolveChange(
                        Orientation.LANDSCAPE,
                        Orientation.PORTRAIT,
                        true,
                        StatefulButtonView.State.WORKING
                )
        );
    }

    @Test
    public void resolveChangePreservesEditingLayoutWhenVisibleInEditingMode() {
        assertEquals(
                OrientationLayoutResolver.Action.PRESERVE_EDITING_LAYOUT,
                OrientationLayoutResolver.resolveChange(
                        Orientation.PORTRAIT,
                        Orientation.LANDSCAPE,
                        true,
                        StatefulButtonView.State.EDITING
                )
        );
        assertEquals(
                OrientationLayoutResolver.Action.PRESERVE_EDITING_LAYOUT,
                OrientationLayoutResolver.resolveChange(
                        Orientation.LANDSCAPE,
                        Orientation.PORTRAIT,
                        true,
                        StatefulButtonView.State.EDITING
                )
        );
    }

    @Test
    public void workingShowPrefersCurrentDeviceOrientationOverStaleRequest() {
        assertEquals(
                Orientation.LANDSCAPE,
                OrientationLayoutResolver.resolveWorkingShowOrientation(
                        Orientation.LANDSCAPE,
                        Orientation.PORTRAIT
                )
        );
        assertTrue(
                OrientationLayoutResolver.isStaleWorkingShowRequest(
                        Orientation.LANDSCAPE,
                        Orientation.PORTRAIT
                )
        );
        assertEquals(
                Orientation.PORTRAIT,
                OrientationLayoutResolver.resolveWorkingShowOrientation(
                        Orientation.PORTRAIT,
                        Orientation.LANDSCAPE
                )
        );
        assertTrue(
                OrientationLayoutResolver.isStaleWorkingShowRequest(
                        Orientation.PORTRAIT,
                        Orientation.LANDSCAPE
                )
        );
        assertFalse(
                OrientationLayoutResolver.isStaleWorkingShowRequest(
                        Orientation.LANDSCAPE,
                        Orientation.LANDSCAPE
                )
        );
        assertFalse(
                OrientationLayoutResolver.isStaleWorkingShowRequest(
                        Orientation.LANDSCAPE,
                        null
                )
        );
    }

    @Test
    public void resolveShowActionAvoidsDoubleRebuildWhenSameRotationMountIsPending() {
        assertEquals(
                OrientationLayoutResolver.ShowAction.KEEP_PENDING_MOUNT,
                OrientationLayoutResolver.resolveShowAction(
                        Orientation.LANDSCAPE,
                        "land-1",
                        true,
                        false,
                        null,
                        null,
                        false,
                        true,
                        Orientation.LANDSCAPE,
                        "land-1",
                        true
                )
        );
        assertEquals(
                OrientationLayoutResolver.ShowAction.REBUILD_VIEWS,
                OrientationLayoutResolver.resolveShowAction(
                        Orientation.PORTRAIT,
                        "port-1",
                        true,
                        false,
                        null,
                        null,
                        false,
                        true,
                        Orientation.LANDSCAPE,
                        "land-1",
                        true
                )
        );
    }

    @Test
    public void resolveShowActionReusesMountedViewsOnlyWhenOrientationAndLayoutMatch() {
        assertEquals(
                OrientationLayoutResolver.ShowAction.REUSE_MOUNTED_VIEWS,
                OrientationLayoutResolver.resolveShowAction(
                        Orientation.LANDSCAPE,
                        "land-1",
                        true,
                        true,
                        Orientation.LANDSCAPE,
                        "land-1",
                        true,
                        false,
                        null,
                        null,
                        false
                )
        );
        assertEquals(
                OrientationLayoutResolver.ShowAction.REBUILD_VIEWS,
                OrientationLayoutResolver.resolveShowAction(
                        Orientation.LANDSCAPE,
                        "land-1",
                        true,
                        true,
                        Orientation.PORTRAIT,
                        "port-1",
                        true,
                        false,
                        null,
                        null,
                        false
                )
        );
    }

    @Test
    public void shouldDeferMountOnlyWhenReplacingVisibleViews() {
        assertTrue(OrientationLayoutResolver.shouldDeferMountAfterRemoval(true));
        assertFalse(OrientationLayoutResolver.shouldDeferMountAfterRemoval(false));
    }
}
