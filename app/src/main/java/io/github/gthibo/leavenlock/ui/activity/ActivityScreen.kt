package io.github.gthibo.leavenlock.ui.activity

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.gthibo.leavenlock.R
import io.github.gthibo.leavenlock.domain.ActivityItem
import io.github.gthibo.leavenlock.domain.activityItems
import io.github.gthibo.leavenlock.ui.components.ButtonVariant
import io.github.gthibo.leavenlock.ui.components.Eyebrow
import io.github.gthibo.leavenlock.ui.components.Hairline
import io.github.gthibo.leavenlock.ui.components.PgButton
import io.github.gthibo.leavenlock.ui.components.PgCard
import io.github.gthibo.leavenlock.ui.components.PgTopBar
import io.github.gthibo.leavenlock.ui.components.mutedText
import io.github.gthibo.leavenlock.ui.theme.porcelain.Porcelain
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainShape
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainSpace
import io.github.gthibo.leavenlock.ui.theme.porcelain.PorcelainText
import io.github.gthibo.leavenlock.ui.util.TimeFormat
import io.github.gthibo.leavenlock.ui.util.copyToClipboard
import io.github.gthibo.leavenlock.ui.util.toClipboardText
import kotlinx.coroutines.delay
import java.time.ZoneId

private const val NOW_TICK_MS = 60_000L

@Composable
fun ActivityScreen(
    onBack: () -> Unit,
    viewModel: ActivityViewModel = hiltViewModel(),
) {
    val log by viewModel.log.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val exportText = remember(log) { log.toClipboardText() }
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(NOW_TICK_MS)
            value = System.currentTimeMillis()
        }
    }
    val groups = remember(log, now) {
        dayGroups(activityItems(log), now, ZoneId.systemDefault())
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            shape = PorcelainShape.radiusSm,
            containerColor = Porcelain.colors.surfaceRaised,
            title = { Text(stringResource(R.string.activity_clear_title), style = PorcelainText.heading2) },
            text = { Text(stringResource(R.string.activity_clear_msg), style = PorcelainText.body) },
            confirmButton = {
                PgButton(stringResource(R.string.stats_clear), { viewModel.clear(); confirmClear = false }, variant = ButtonVariant.Danger)
            },
            dismissButton = {
                PgButton(stringResource(R.string.action_cancel), { confirmClear = false }, variant = ButtonVariant.Ghost)
            },
        )
    }

    val chooserTitle = stringResource(R.string.activity_share)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Porcelain.colors.surface,
        topBar = {
            PgTopBar(title = stringResource(R.string.activity_title), onBack = onBack) {
                if (log.isNotEmpty()) {
                    PgButton(
                        stringResource(R.string.action_copy),
                        { context.copyToClipboard("LEAVE/LOCK activity log", exportText) },
                        variant = ButtonVariant.Ghost,
                    )
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                            MoreDots()
                        }
                        DropdownMenu(
                            expanded = menuOpen,
                            onDismissRequest = { menuOpen = false },
                            containerColor = Porcelain.colors.surfaceRaised,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.activity_share), style = PorcelainText.body) },
                                onClick = {
                                    menuOpen = false
                                    val send = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, exportText)
                                    }
                                    context.startActivity(Intent.createChooser(send, chooserTitle))
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(stringResource(R.string.activity_clear), style = PorcelainText.body, color = Porcelain.colors.danger)
                                },
                                onClick = { menuOpen = false; confirmClear = true },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (groups.isEmpty()) {
            Text(
                stringResource(R.string.stats_no_activity),
                style = PorcelainText.body,
                color = mutedText,
                modifier = Modifier
                    .padding(padding)
                    .padding(horizontal = PorcelainSpace.screenMargin, vertical = PorcelainSpace.s4),
            )
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding).fillMaxSize(),
                contentPadding = PaddingValues(
                    start = PorcelainSpace.screenMargin, end = PorcelainSpace.screenMargin,
                    top = PorcelainSpace.s1, bottom = PorcelainSpace.s6,
                ),
                verticalArrangement = Arrangement.spacedBy(PorcelainSpace.s2),
            ) {
                groups.forEach { group ->
                    item(key = "h-${group.day}") {
                        val label = when (group.day) {
                            ActivityWhen.Today -> stringResource(R.string.activity_today)
                            ActivityWhen.Yesterday -> stringResource(R.string.activity_yesterday)
                            is ActivityWhen.Earlier -> TimeFormat.dayHeader(context, group.items.first().timestamp)
                        }
                        Row(
                            Modifier.fillMaxWidth().padding(top = PorcelainSpace.s3),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Eyebrow(label)
                            Text(
                                group.counts.joinToString(" · ") { (headline, n) -> "$n ${headline.lowercase()}" },
                                style = PorcelainText.bodySm,
                                color = mutedText,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1f).padding(start = PorcelainSpace.s3),
                            )
                        }
                    }
                    item(key = "c-${group.day}") {
                        PgCard(contentPadding = PaddingValues(horizontal = PorcelainSpace.s5, vertical = PorcelainSpace.s2), spacing = 0.dp) {
                            group.items.forEachIndexed { i, item ->
                                if (i > 0) Hairline()
                                key(if (item is ActivityItem.Run) item.id else item.timestamp) {
                                    ActivityItemRow(item, now)
                                }
                            }
                        }
                    }
                }
                item(key = "end") {
                    Text(
                        stringResource(R.string.activity_end),
                        style = PorcelainText.bodySm,
                        color = mutedText,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = PorcelainSpace.s4),
                    )
                }
            }
        }
    }
}

/** Three 3dp squares stacked 3dp apart (the more-options mark); no drawable exists for it. */
@Composable
private fun MoreDots() {
    val cd = stringResource(R.string.cd_more)
    Column(
        Modifier.semantics { contentDescription = cd },
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(3) { Box(Modifier.size(3.dp).background(Porcelain.colors.ink)) }
    }
}
