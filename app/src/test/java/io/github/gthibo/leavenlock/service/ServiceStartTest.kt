package io.github.gthibo.leavenlock.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceStartTest {

    @Test
    fun beforeAndroid12NearbyDevicesIsGrantedAtInstall() {
        assertTrue(canWatch(sdkInt = 30, nearbyDevicesGranted = false))
    }

    @Test
    fun fromAndroid12WatchingNeedsNearbyDevices() {
        assertFalse(canWatch(sdkInt = 31, nearbyDevicesGranted = false))
        assertFalse(canWatch(sdkInt = 37, nearbyDevicesGranted = false))
        assertTrue(canWatch(sdkInt = 37, nearbyDevicesGranted = true))
    }

    @Test
    fun grantedStartsTheForegroundService() {
        assertEquals(ServiceStart.FOREGROUND, serviceStart(AutoLockService.ACTION_START_WATCH, 37, true))
        assertEquals(ServiceStart.FOREGROUND, serviceStart(null, 37, true))
        assertEquals(ServiceStart.FOREGROUND, serviceStart(AutoLockService.ACTION_STOP_WATCH, 37, true))
    }

    @Test
    fun withoutNearbyDevicesWatchingAndRunsAreSkipped() {
        // Starting a connectedDevice foreground service without it throws a SecurityException
        // inside the service, which crashes the app (Android 14+).
        assertEquals(ServiceStart.SKIP, serviceStart(AutoLockService.ACTION_START_WATCH, 37, false))
        assertEquals(ServiceStart.SKIP, serviceStart(null, 37, false))
    }

    @Test
    fun withoutNearbyDevicesStopIsAPlainStop() {
        // A stop must never become a foreground start: that would crash the same way.
        assertEquals(ServiceStart.STOP_ONLY, serviceStart(AutoLockService.ACTION_STOP_WATCH, 37, false))
    }
}
