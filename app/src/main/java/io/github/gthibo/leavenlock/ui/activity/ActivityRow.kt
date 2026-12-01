package io.github.gthibo.leavenlock.ui.activity

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.domain.ActivityItem
import io.github.gthibo.leavenlock.domain.LogEntry
import io.github.gthibo.leavenlock.domain.LogLevel
import io.github.gthibo.leavenlock.ui.components.PgIcon
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.theme.porcelain.Porcelain
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText
import io.github.gthibo.leavenlock.ui.util.TimeFormat
import java.time.ZoneId

/**
 * One compact activity row: dot, headline with detail under it, an App tag for manual commands,
 * the time, and an arrow when the run has steps (tap to show them).
 */
@Composable
fun ActivityItemRow(item: ActivityItem, nowEpochMs: Long, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val text = remember(item) { rowText(item) }
    val steps = (item as? ActivityItem.Run)?.steps.orEmpty()
    var expanded by rememberSaveable((item as? ActivityItem.Run)?.id ?: item.timestamp) { mutableStateOf(false) }
    val timeLabel = when (activityWhen(item.timestamp, nowEpochMs, ZoneId.systemDefault())) {
        ActivityWhen.Today -> TimeFormat.clock(context, item.timestamp)
        ActivityWhen.Yesterday ->
            stringResource(R.string.activity_yesterday_at, TimeFormat.clock(context, item.timestamp))
        is ActivityWhen.Earlier -> TimeFormat.dateAndClock(context, item.timestamp)
    }
    val toggleLabel = stringResource(if (expanded) R.string.cd_hide_steps else R.string.cd_open_steps)
    val c = Porcelain.colors
    Column(modifier.animateContentSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .then(
                    if (text.hasSteps) Modifier.clickable(onClickLabel = toggleLabel) { expanded = !expanded }
                    else Modifier,
                )
                .padding(vertical = PorcelainSpace.s2),
            horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s3),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (text.pendingArrival) {
                Box(Modifier.size(6.dp).border(1.dp, c.lineStrong))
            } else {
                Box(Modifier.size(6.dp).background(levelColor(text.level)))
            }
            Column(Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(text.headline, style = PorcelainText.bodyStrong, modifier = Modifier.weight(1f, fill = false))
                    if (text.manual) {
                        Text(
                            stringResource(R.string.activity_app_tag).uppercase(),
                            style = PorcelainText.label,
                            color = mutedText,
                            modifier = Modifier
                                .border(1.dp, c.lineStrong, RoundedCornerShape(2.dp))
                                .padding(horizontal = 4.dp),
                        )
                    }
                }
                text.detail?.let { Text(it, style = PorcelainText.bodySm, color = mutedText) }
            }
            Text(timeLabel, style = PorcelainText.bodySm, color = mutedText)
            if (text.hasSteps) {
                PgIcon(
                    R.drawable.ic_pg_arrow_right,
                    contentDescription = null,
                    modifier = Modifier.rotate(if (expanded) 90f else 0f),
                    size = 16.dp,
                    tint = mutedText,
                )
            }
        }
        if (expanded && steps.isNotEmpty()) {
            Column(Modifier.padding(start = PorcelainSpace.s5, bottom = PorcelainSpace.s2)) {
                steps.forEach { LogRow(it, isOutcome = it.outcome) }
            }
        }
    }
}

@Composable
private fun levelColor(level: LogLevel): Color {
    val c = Porcelain.colors
    return when (level) {
        LogLevel.SUCCESS -> c.teal
        LogLevel.WARN -> c.signal
        LogLevel.ERROR -> c.danger
        LogLevel.INFO -> c.lineStrong
    }
}

/** One step inside an open run: mono time with seconds and the full message. */
@Composable
internal fun LogRow(entry: LogEntry, isOutcome: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val time = remember(entry.timestamp) { TimeFormat.clock(context, entry.timestamp, seconds = true) }
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = PorcelainSpace.s1),
        horizontalArrangement = Arrangement.spacedBy(PorcelainSpace.s3),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.padding(top = 7.dp).size(6.dp).background(levelColor(entry.level)))
        Text(time, style = PorcelainText.data, color = mutedText)
        Text(
            entry.message,
            style = PorcelainText.body,
            color = if (isOutcome) Porcelain.colors.ink else mutedText,
            modifier = Modifier.weight(1f),
        )
    }
}
