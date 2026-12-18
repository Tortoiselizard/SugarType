package com.example.customkeyboardsystemlevel;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AccessibilityPermissionHelperTest {

    private static final String PKG = "com.example.customkeyboardsystemlevel";

    @Test
    public void returnsFalseWhenAccessibilityDisabledEvenIfPackageListed() {
        String services = PKG + "/" + PKG + ".TrackpadAccessibilityService";
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, false, services));
    }

    @Test
    public void returnsFalseWhenEnabledServicesNullOrBlank() {
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, true, null));
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, true, ""));
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, true, "   "));
    }

    @Test
    public void returnsFalseWhenPackageNameNullOrBlank() {
        String services = PKG + "/.TrackpadAccessibilityService";
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices(null, true, services));
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices("  ", true, services));
    }

    @Test
    public void returnsTrueWhenPackageMatchesFullServiceComponent() {
        String services = PKG + "/" + PKG + ".TrackpadAccessibilityService";
        assertTrue(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, true, services));
    }

    @Test
    public void returnsTrueWhenPackageMatchesShortServiceComponentInColonList() {
        String services = "com.other.app/.OtherService:" + PKG + "/.TrackpadAccessibilityService:com.third.app/com.third.app.Svc";
        assertTrue(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, true, services));
    }

    @Test
    public void returnsFalseForDifferentPackageWithSamePrefix() {
        String services = PKG + ".extra/.TrackpadAccessibilityService:com.other.app/.Svc";
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, true, services));
    }

    @Test
    public void ignoresMalformedEntriesWithoutSlash() {
        String services = PKG + "::invalid_entry";
        assertFalse(AccessibilityPermissionHelper.isPackageEnabledInServices(PKG, true, services));
    }
}
