package com.nuvio.app.features.streams

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.stream_play_best
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** What tells a source apart at a glance: its language, its resolution and where it comes from. */
internal data class StreamBestPick(
    val stream: StreamItem,
    val languageLabel: StringResource?,
    val resolution: String?,
)

internal fun StreamItem.asBestPick(preferred: StreamLanguage?): StreamBestPick {
    val traits = streamTraits()
    val language = preferred?.takeIf { it in traits.languages } ?: traits.languages.minByOrNull { it.ordinal }
    return StreamBestPick(
        stream = this,
        languageLabel = language?.takeIf { it != StreamLanguage.UNKNOWN }?.labelResource,
        resolution = when (traits.resolution) {
            0 -> null
            2160 -> "4K"
            else -> "${traits.resolution}p"
        },
    )
}

/** Plays the best source for this device in one tap. Nothing shows until there is one to play. */
@Composable
internal fun PlayBestStreamButton(
    uiState: StreamsUiState,
    onPlay: (StreamItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val preferred = StreamLanguage.fromKey(StreamLanguageFilter.selected)
    val groups = uiState.groups
    val pick by produceState<StreamBestPick?>(null, groups, preferred) {
        value = withContext(Dispatchers.Default) {
            bestReadyStream(groups.flatMap { it.streams }, preferred)?.asBestPick(preferred)
        }
    }
    val best = pick ?: return
    val details = listOfNotNull(best.languageLabel?.let { stringResource(it) }, best.resolution, best.stream.addonName)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(role = Role.Button) { onPlay(best.stream) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Rounded.PlayArrow,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(28.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.stream_play_best),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Text(
                text = details.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
