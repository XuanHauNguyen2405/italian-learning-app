package com.example.italianlearningapp.ui.onboarding

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionOnboardingLogicTest {

    @Test
    fun `Android 13 plus shows all three permission cards in priority order`() {
        val state = buildOnboardingPermissionState(
            sdkInt = 33,
            hasNotificationPermission = false,
            hasExactAlarmPermission = false,
            isIgnoringBatteryOptimizations = false
        )

        assertEquals(
            listOf(
                OnboardingPermissionType.NOTIFICATIONS,
                OnboardingPermissionType.EXACT_ALARM,
                OnboardingPermissionType.BATTERY_OPTIMIZATION
            ),
            state.applicableItems
        )
        assertEquals(0, state.grantedCount)
        assertEquals(3, state.totalApplicableCount)
        assertEquals(OnboardingPermissionType.NOTIFICATIONS, state.nextUngrantedPermission)
        assertFalse(state.allApplicableGranted)
        assertTrue(state.hasAnyMissingPermission)
    }

    @Test
    fun `Android 12 hides notification card and starts with exact alarm`() {
        val state = buildOnboardingPermissionState(
            sdkInt = 31,
            hasNotificationPermission = false,
            hasExactAlarmPermission = false,
            isIgnoringBatteryOptimizations = false
        )

        assertEquals(
            listOf(
                OnboardingPermissionType.EXACT_ALARM,
                OnboardingPermissionType.BATTERY_OPTIMIZATION
            ),
            state.applicableItems
        )
        assertEquals(2, state.totalApplicableCount)
        assertEquals(OnboardingPermissionType.EXACT_ALARM, state.nextUngrantedPermission)
    }

    @Test
    fun `Android 11 and below only shows battery optimization card`() {
        val state = buildOnboardingPermissionState(
            sdkInt = 30,
            hasNotificationPermission = false,
            hasExactAlarmPermission = false,
            isIgnoringBatteryOptimizations = false
        )

        assertEquals(
            listOf(OnboardingPermissionType.BATTERY_OPTIMIZATION),
            state.applicableItems
        )
        assertEquals(1, state.totalApplicableCount)
        assertEquals(OnboardingPermissionType.BATTERY_OPTIMIZATION, state.nextUngrantedPermission)
    }

    @Test
    fun `nextUngrantedPermission advances in Notification then Exact Alarm then Battery order`() {
        val step1 = buildOnboardingPermissionState(
            sdkInt = 34,
            hasNotificationPermission = false,
            hasExactAlarmPermission = true,
            isIgnoringBatteryOptimizations = false
        )
        assertEquals(OnboardingPermissionType.NOTIFICATIONS, step1.nextUngrantedPermission)

        val step2 = buildOnboardingPermissionState(
            sdkInt = 34,
            hasNotificationPermission = true,
            hasExactAlarmPermission = false,
            isIgnoringBatteryOptimizations = false
        )
        assertEquals(OnboardingPermissionType.EXACT_ALARM, step2.nextUngrantedPermission)

        val step3 = buildOnboardingPermissionState(
            sdkInt = 34,
            hasNotificationPermission = true,
            hasExactAlarmPermission = true,
            isIgnoringBatteryOptimizations = false
        )
        assertEquals(OnboardingPermissionType.BATTERY_OPTIMIZATION, step3.nextUngrantedPermission)

        val done = buildOnboardingPermissionState(
            sdkInt = 34,
            hasNotificationPermission = true,
            hasExactAlarmPermission = true,
            isIgnoringBatteryOptimizations = true
        )
        assertNull(done.nextUngrantedPermission)
        assertTrue(done.allApplicableGranted)
        assertEquals(3, done.grantedCount)
    }

    @Test
    fun `shouldShowPermissionOnboarding only shows when incomplete and at least one permission missing`() {
        val missingOne = buildOnboardingPermissionState(
            sdkInt = 33,
            hasNotificationPermission = true,
            hasExactAlarmPermission = true,
            isIgnoringBatteryOptimizations = false
        )
        val allGranted = buildOnboardingPermissionState(
            sdkInt = 33,
            hasNotificationPermission = true,
            hasExactAlarmPermission = true,
            isIgnoringBatteryOptimizations = true
        )

        assertTrue(shouldShowPermissionOnboarding(hasCompletedOnboarding = false, permissionState = missingOne))
        assertFalse(shouldShowPermissionOnboarding(hasCompletedOnboarding = true, permissionState = missingOne))
        assertFalse(shouldShowPermissionOnboarding(hasCompletedOnboarding = false, permissionState = allGranted))
        assertFalse(shouldShowPermissionOnboarding(hasCompletedOnboarding = true, permissionState = allGranted))
    }
}
