package io.github.gthibo.leavenlock.ui.stats

import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.data.settings.RunMode
import org.junit.Assert.assertEquals
import org.junit.Test

class DiagnosticsTextTest {

    @Test
    fun dryRun_readsDryRun() {
        assertEquals(R.string.set_dry_run, commandModeLabel(RunMode.DRY_RUN))
    }

    @Test
    fun armed_readsArmed() {
        assertEquals(R.string.set_armed, commandModeLabel(RunMode.ARMED))
    }
}
