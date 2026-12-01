package io.github.gthibo.leavenlock.ui.permissions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppPermissionTest {

    @Test
    fun androidThirteenAndUpAsksForAllFourInWelcomeOrder() {
        assertEquals(
            listOf(AppPermission.BLUETOOTH, AppPermission.NOTIFICATIONS, AppPermission.LOCATION, AppPermission.ACTIVITY),
            AppPermission.applicable(sdk = 37),
        )
    }

    @Test
    fun olderAndroidSkipsPermissionsGrantedAtInstall() {
        // Android 11: no Nearby devices (12+) or notification (13+) permission to ask for.
        assertEquals(listOf(AppPermission.LOCATION, AppPermission.ACTIVITY), AppPermission.applicable(sdk = 30))
        // Android 8 (minSdk): activity recognition is install-time too.
        assertEquals(listOf(AppPermission.LOCATION), AppPermission.applicable(sdk = 26))
    }

    @Test
    fun homeWarnsOnlyAboutBluetoothAndNotifications() {
        assertEquals(
            setOf(AppPermission.BLUETOOTH, AppPermission.NOTIFICATIONS),
            AppPermission.entries.filter { it.warnOnHome }.toSet(),
        )
        assertTrue(AppPermission.entries.none { it.permission.endsWith("BACKGROUND_LOCATION") })
    }
}
