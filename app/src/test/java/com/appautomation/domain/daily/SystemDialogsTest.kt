package com.appautomation.domain.daily

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemDialogsTest {

    @Test fun `permission and installer dialogs of google, aosp and oem builds`() {
        assertTrue(SystemDialogs.isPermissionOrInstaller("com.google.android.permissioncontroller"))
        assertTrue(SystemDialogs.isPermissionOrInstaller("com.android.permissioncontroller"))
        assertTrue(SystemDialogs.isPermissionOrInstaller("com.android.packageinstaller"))
        assertTrue(SystemDialogs.isPermissionOrInstaller("com.google.android.packageinstaller"))
    }

    @Test fun `apps, play store and null are not dialogs`() {
        assertFalse(SystemDialogs.isPermissionOrInstaller("com.example.app"))
        assertFalse(SystemDialogs.isPermissionOrInstaller("com.android.vending"))
        assertFalse(SystemDialogs.isPermissionOrInstaller(null))
    }
}
