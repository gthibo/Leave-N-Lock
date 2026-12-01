package io.github.gthibo.leavenlock.ui.activity

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.gthibo.leavenlock.domain.ActivityLog
import io.github.gthibo.leavenlock.domain.LogEntry
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class ActivityViewModel @Inject constructor(private val activityLog: ActivityLog) : ViewModel() {
    val log: StateFlow<List<LogEntry>> = activityLog.entries
    fun clear() = activityLog.clear()
}
