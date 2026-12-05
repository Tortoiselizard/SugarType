package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class EditModeLifecyclePolicyTest {

    @Test
    public void shouldStopEditingOnActivityStopWhenLeavingAppWithEditingActive() {
        assertTrue(EditModeLifecyclePolicy.shouldStopEditingOnActivityStop(false, true));
    }

    @Test
    public void shouldKeepEditingOnActivityStopDuringConfigurationChange() {
        assertFalse(EditModeLifecyclePolicy.shouldStopEditingOnActivityStop(true, true));
    }

    @Test
    public void shouldNotStopEditingOnActivityStopWhenEditingInactive() {
        assertFalse(EditModeLifecyclePolicy.shouldStopEditingOnActivityStop(false, false));
        assertFalse(EditModeLifecyclePolicy.shouldStopEditingOnActivityStop(true, false));
    }

    @Test
    public void shouldStopEditingOnTaskRemovedOnlyWhenServiceIsEditing() {
        assertTrue(EditModeLifecyclePolicy.shouldStopEditingOnTaskRemoved(true));
        assertFalse(EditModeLifecyclePolicy.shouldStopEditingOnTaskRemoved(false));
    }

    @Test
    public void shouldStopServiceForEditingExitProtectsWorkingMode() {
        assertTrue(EditModeLifecyclePolicy.shouldStopServiceForEditingExit(true));
        assertFalse(EditModeLifecyclePolicy.shouldStopServiceForEditingExit(false));
    }

    @Test
    public void shouldSyncEditButtonActiveMatchesServiceState() {
        assertTrue(EditModeLifecyclePolicy.shouldSyncEditButtonActive(true));
        assertFalse(EditModeLifecyclePolicy.shouldSyncEditButtonActive(false));
    }
}
