package com.example.joggingapp

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionHelperTest {
    @Test
    fun notificationPermissionIsRequiredOnlyOnAndroid13AndAbove() {
        assertTrue(PermissionHelper.shouldRequestNotificationPermission(33, false))
        assertFalse(PermissionHelper.shouldRequestNotificationPermission(33, true))
        assertFalse(PermissionHelper.shouldRequestNotificationPermission(32, false))
    }
}
