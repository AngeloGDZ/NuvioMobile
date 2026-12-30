package com.nuvio.app.features.livetv

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nuvio.app.core.format.formatLocalTime
import com.nuvio.app.features.streams.epochMs
import kotlinx.coroutines.delay
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.live_tv_close
import nuvio.composeapp.generated.resources.live_tv_next
import nuvio.composeapp.generated.resources.live_tv_now
import org.jetbrains.compose.resources.stringResource

/** The current time, often enough for what is on air to change while the list is open. */
@Composable
internal fun rememberLiveClock(): State<Long> = produceState(epochMs()) {
    while (true) {
        delay(30_000L)
        value = epochMs()
    }
}

/** What the channel shows now, how much of it has passed and what comes next. */
@Composable
internal fun LiveNowAndNext(programmes: List<LiveProgramme>, nowMs: Long) {
    val current = programmes.onAir(nowMs)
    val next = programmes.upcoming(nowMs).firstOrNull()
    if (current != null) {
        Text(
            text = current.title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
            progress = { ((nowMs - current.startMs).toFloat() / (current.endMs - current.startMs)).coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        )
    }
    if (next != null) {
        Text(
            text = stringResource(Res.string.live_tv_next, formatLocalTime(next.startMs), next.title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun LiveGuideDialog(channel: LiveChannel, programmes: List<LiveProgramme>, nowMs: Long, onDismiss: () -> Unit) {
    val listed = remember(programmes, nowMs) { programmes.filter { it.endMs > nowMs } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(channel.name) },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(listed, key = { it.startMs }) { programme ->
                    val isOnAir = programme.startMs <= nowMs
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = if (isOnAir) stringResource(Res.string.live_tv_now) else formatLocalTime(programme.startMs),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(68.dp),
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = programme.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isOnAir) FontWeight.Bold else FontWeight.Normal,
                            )
                            programme.description?.let {
                                Text(
                                    text = it,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.live_tv_close)) } },
    )
}
