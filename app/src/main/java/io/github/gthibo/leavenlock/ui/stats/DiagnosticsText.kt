package io.github.gthibo.leavenlock.ui.stats

import androidx.annotation.StringRes
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.data.settings.RunMode

/** Diagnostics' "Command mode" in words, not the enum name. No `else`: a new mode must pick a label. */
@StringRes
fun commandModeLabel(mode: RunMode): Int = when (mode) {
    RunMode.DRY_RUN -> R.string.set_dry_run
    RunMode.ARMED -> R.string.set_armed
}
