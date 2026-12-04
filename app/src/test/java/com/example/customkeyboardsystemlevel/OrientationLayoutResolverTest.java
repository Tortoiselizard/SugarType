package com.example.customkeyboardsystemlevel;

import android.content.res.Configuration;

import com.example.customkeyboardsystemlevel.config.Orientation;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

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
}
