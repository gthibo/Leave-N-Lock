package io.github.gthibo.leavenlock.ui.settings

import io.github.gthibo.leavenlock.data.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class SettingsPlacementTest {
    private val fields: Set<String> = AppSettings::class.java.declaredFields
        .filterNot { it.isSynthetic || Modifier.isStatic(it.modifiers) }
        .map { it.name }
        .toSet()

    @Test
    fun everyFieldIsPlacedOrExcluded() {
        assertEquals(fields, SETTINGS_PLACEMENT.keys + NOT_ON_SETTINGS)
    }

    @Test
    fun noFieldIsBothPlacedAndExcluded() {
        assertTrue((SETTINGS_PLACEMENT.keys intersect NOT_ON_SETTINGS).isEmpty())
    }

    @Test
    fun noFieldIsListedTwice() {
        assertEquals(SETTINGS_PLACEMENT_ENTRIES.size, SETTINGS_PLACEMENT.size)
    }

    @Test
    fun demoModeIsOnApp() {
        assertEquals(SettingsPage.APP, SETTINGS_PLACEMENT["demoMode"])
    }

    @Test
    fun everyPageHasSettings() {
        assertEquals(SettingsPage.entries.toSet(), SETTINGS_PLACEMENT.values.toSet())
    }
}
