package com.nuvio.app.features.livetv

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.core.ui.nuvioSafeBottomPadding
import com.nuvio.app.features.addons.AddonRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.live_tv_add
import nuvio.composeapp.generated.resources.live_tv_addon_channels
import nuvio.composeapp.generated.resources.live_tv_all
import nuvio.composeapp.generated.resources.live_tv_channel_options
import nuvio.composeapp.generated.resources.live_tv_check
import nuvio.composeapp.generated.resources.live_tv_check_all_ok
import nuvio.composeapp.generated.resources.live_tv_check_cancel
import nuvio.composeapp.generated.resources.live_tv_check_hidden
import nuvio.composeapp.generated.resources.live_tv_check_info
import nuvio.composeapp.generated.resources.live_tv_check_no_answer
import nuvio.composeapp.generated.resources.live_tv_check_progress
import nuvio.composeapp.generated.resources.live_tv_check_start
import nuvio.composeapp.generated.resources.live_tv_close
import nuvio.composeapp.generated.resources.live_tv_empty
import nuvio.composeapp.generated.resources.live_tv_favorite
import nuvio.composeapp.generated.resources.live_tv_favorites
import nuvio.composeapp.generated.resources.live_tv_guide
import nuvio.composeapp.generated.resources.live_tv_guide_add
import nuvio.composeapp.generated.resources.live_tv_guide_included
import nuvio.composeapp.generated.resources.live_tv_guide_url
import nuvio.composeapp.generated.resources.live_tv_hidden
import nuvio.composeapp.generated.resources.live_tv_hide
import nuvio.composeapp.generated.resources.live_tv_national
import nuvio.composeapp.generated.resources.live_tv_no_addons
import nuvio.composeapp.generated.resources.live_tv_not_on_air
import nuvio.composeapp.generated.resources.live_tv_opening_website
import nuvio.composeapp.generated.resources.live_tv_playlist_name
import nuvio.composeapp.generated.resources.live_tv_playlist_url
import nuvio.composeapp.generated.resources.live_tv_playlists
import nuvio.composeapp.generated.resources.live_tv_recents
import nuvio.composeapp.generated.resources.live_tv_refresh
import nuvio.composeapp.generated.resources.live_tv_remove
import nuvio.composeapp.generated.resources.live_tv_search
import nuvio.composeapp.generated.resources.live_tv_settings
import nuvio.composeapp.generated.resources.live_tv_show
import nuvio.composeapp.generated.resources.live_tv_show_all
import nuvio.composeapp.generated.resources.live_tv_source_auto
import nuvio.composeapp.generated.resources.live_tv_source_failed
import nuvio.composeapp.generated.resources.live_tv_source_general
import nuvio.composeapp.generated.resources.live_tv_source_info
import nuvio.composeapp.generated.resources.live_tv_source_preferred
import nuvio.composeapp.generated.resources.live_tv_source_web
import nuvio.composeapp.generated.resources.live_tv_source_youtube
import nuvio.composeapp.generated.resources.live_tv_sources
import nuvio.composeapp.generated.resources.live_tv_title
import org.jetbrains.compose.resources.stringResource

private const val ALL_FILTER = "all"
private const val FAVORITES_FILTER = "favorites"
private const val RECENTS_FILTER = "recents"
private const val HIDDEN_FILTER = "hidden"
private const val GROUP_FILTER_PREFIX = "group:"

@Composable
fun LiveTvScreen(
    onPlay: (LiveChannel, LiveStream) -> Unit,
    modifier: Modifier = Modifier,
    profileId: Int? = null,
) {
    val nationalGroup = stringResource(Res.string.live_tv_national)
    val notOnAir = stringResource(Res.string.live_tv_not_on_air)
    val openingWebsite = stringResource(Res.string.live_tv_opening_website)
    val addonsState by remember {
        LiveTvRepository.ensureAddonsLoaded()
        AddonRepository.uiState
    }.collectAsStateWithLifecycle()
    val state by LiveTvRepository.uiState.collectAsStateWithLifecycle()
    val catalogs = remember(addonsState) { addonsState.addons.liveCatalogs() }
    LaunchedEffect(profileId, nationalGroup, catalogs) {
        LiveTvRepository.load(nationalGroup, addonsState.addons)
    }

    var filter by rememberSaveable { mutableStateOf(ALL_FILTER) }
    var query by rememberSaveable { mutableStateOf("") }
    var showSources by rememberSaveable { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var openingChannel by remember { mutableStateOf<String?>(null) }
    var openJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val (hidden, shown) = remember(state.channels, state.hiddenChannels) {
        state.channels.partition { it.id in state.hiddenChannels }
    }
    val groups = remember(shown) { shown.map { it.group }.distinct() }
    val selected = filter.takeIf {
        it == ALL_FILTER || (it == HIDDEN_FILTER && hidden.isNotEmpty()) || it == FAVORITES_FILTER || it == RECENTS_FILTER || it.removePrefix(GROUP_FILTER_PREFIX) in groups
    } ?: ALL_FILTER
    val visible = remember(shown, hidden, state.favorites, state.recents, selected, query) {
        val matching = (if (selected == HIDDEN_FILTER) hidden else shown).filter { channel ->
            val matchesFilter = when (selected) {
                ALL_FILTER, HIDDEN_FILTER -> true
                FAVORITES_FILTER -> channel.id in state.favorites
                RECENTS_FILTER -> channel.id in state.recents
                else -> channel.group == selected.removePrefix(GROUP_FILTER_PREFIX)
            }
            matchesFilter && channel.name.contains(query.trim(), ignoreCase = true)
        }
        if (selected == RECENTS_FILTER) matching.sortedBy { state.recents.indexOf(it.id) } else matching
    }
    val nowMs by rememberLiveClock()
    var guideChannel by remember { mutableStateOf<LiveChannel?>(null) }

    fun open(channel: LiveChannel) {
        openJob?.cancel()
        openingChannel = channel.id
        openJob = scope.launch {
            val stream = LiveTvRepository.resolve(channel)
            openingChannel = null
            when {
                stream != null -> {
                    LiveTvRepository.rememberOpened(channel)
                    onPlay(channel, stream)
                }
                channel.website != null -> {
                    NuvioToastController.show(openingWebsite)
                    runCatching { uriHandler.openUri(channel.website) }
                }
                else -> NuvioToastController.show(notOnAir)
            }
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // On wide screens the navigation bar floats over the top of the page.
        val topSpace = WindowInsets.statusBars.asPaddingValues().calculateTopPadding() +
            if (maxWidth >= 768.dp) 76.dp else 12.dp
        Column(Modifier.fillMaxSize().padding(top = topSpace)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(Res.string.live_tv_title),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                if (state.isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                IconButton(onClick = LiveTvRepository::refresh) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(Res.string.live_tv_refresh),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(onClick = { showSources = true }) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = stringResource(Res.string.live_tv_sources),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(
                        Icons.Rounded.Settings,
                        contentDescription = stringResource(Res.string.live_tv_settings),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(stringResource(Res.string.live_tv_search)) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = ALL_FILTER) {
                    LiveFilterChip(stringResource(Res.string.live_tv_all), selected == ALL_FILTER) { filter = ALL_FILTER }
                }
                if (hidden.isNotEmpty()) {
                    item(key = HIDDEN_FILTER) {
                        LiveFilterChip(stringResource(Res.string.live_tv_hidden, hidden.size), selected == HIDDEN_FILTER) {
                            filter = HIDDEN_FILTER
                        }
                    }
                }
                if (state.favorites.isNotEmpty()) {
                    item(key = FAVORITES_FILTER) {
                        LiveFilterChip(stringResource(Res.string.live_tv_favorites), selected == FAVORITES_FILTER) {
                            filter = FAVORITES_FILTER
                        }
                    }
                }
                if (state.recents.isNotEmpty()) {
                    item(key = RECENTS_FILTER) {
                        LiveFilterChip(stringResource(Res.string.live_tv_recents), selected == RECENTS_FILTER) {
                            filter = RECENTS_FILTER
                        }
                    }
                }
                items(groups, key = { GROUP_FILTER_PREFIX + it }) { group ->
                    LiveFilterChip(group, selected == GROUP_FILTER_PREFIX + group) { filter = GROUP_FILTER_PREFIX + group }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = nuvioSafeBottomPadding(24.dp),
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(state.failedSources, key = { "failed:$it" }) { name ->
                    Text(
                        text = stringResource(Res.string.live_tv_source_failed, name),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (visible.isEmpty() && !state.isLoading) {
                    item(key = "empty") {
                        Text(
                            text = stringResource(Res.string.live_tv_empty),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp),
                        )
                    }
                }
                items(visible, key = LiveChannel::id) { channel ->
                    LiveChannelRow(
                        channel = channel,
                        programmes = remember(state.guide, channel) { state.guide.of(channel) },
                        nowMs = nowMs,
                        onOpenGuide = { guideChannel = channel },
                        isFavorite = channel.id in state.favorites,
                        isHidden = channel.id in state.hiddenChannels,
                        isOpening = openingChannel == channel.id,
                        source = state.channelSources[channel.id],
                        onClick = { open(channel) },
                        onToggleFavorite = { LiveTvRepository.toggleFavorite(channel) },
                    )
                }
            }
        }
    }

    guideChannel?.let { channel ->
        LiveGuideDialog(channel, state.guide.of(channel), nowMs, onDismiss = { guideChannel = null })
    }
    if (showSettings) LiveSettingsDialog(state = state, hiddenCount = hidden.size, onDismiss = { showSettings = false })
    if (showSources) LiveSourcesDialog(state = state, onDismiss = { showSources = false })
}

@Composable
private fun LiveFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label, maxLines = 1) })
}

@Composable
private fun LiveChannelRow(
    channel: LiveChannel,
    programmes: List<LiveProgramme>,
    nowMs: Long,
    onOpenGuide: () -> Unit,
    isFavorite: Boolean,
    isHidden: Boolean,
    isOpening: Boolean,
    source: LiveSourceKind?,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val hasProgrammes = programmes.any { it.endMs > nowMs }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .clickable(onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isOpening -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                channel.logo != null -> AsyncImage(
                    model = channel.logo,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(4.dp),
                )
                else -> Text(
                    text = channel.name.take(2).uppercase(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = channel.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hasProgrammes) {
                LiveNowAndNext(programmes, nowMs)
            } else {
                Text(
                    text = channel.group,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (isHidden) {
            IconButton(onClick = { LiveTvRepository.setChannelHidden(channel, false) }) {
                Icon(
                    Icons.Rounded.Visibility,
                    contentDescription = stringResource(Res.string.live_tv_show),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        } else {
            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = stringResource(Res.string.live_tv_favorite),
                    tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        LiveChannelMenu(channel, isHidden, source, onOpenGuide.takeIf { hasProgrammes })
    }
}

@Composable
private fun LiveChannelMenu(
    channel: LiveChannel,
    isHidden: Boolean,
    source: LiveSourceKind?,
    onOpenGuide: (() -> Unit)?,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { isOpen = true }) {
            Icon(
                Icons.Rounded.MoreVert,
                contentDescription = stringResource(Res.string.live_tv_channel_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = isOpen, onDismissRequest = { isOpen = false }) {
            if (onOpenGuide != null) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.live_tv_guide)) },
                    onClick = {
                        isOpen = false
                        onOpenGuide()
                    },
                )
            }
            val kinds = channel.sourceKinds
            if (kinds.size > 1) {
                (listOf<LiveSourceKind?>(null) + kinds).forEach { kind ->
                    DropdownMenuItem(
                        text = { Text(if (kind == null) stringResource(Res.string.live_tv_source_general) else sourceLabel(kind)) },
                        trailingIcon = if (kind == source) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else {
                            null
                        },
                        onClick = {
                            isOpen = false
                            LiveTvRepository.setChannelSource(channel, kind)
                        },
                    )
                }
            }
            DropdownMenuItem(
                text = { Text(stringResource(if (isHidden) Res.string.live_tv_show else Res.string.live_tv_hide)) },
                onClick = {
                    isOpen = false
                    LiveTvRepository.setChannelHidden(channel, !isHidden)
                },
            )
        }
    }
}

@Composable
private fun sourceLabel(kind: LiveSourceKind?): String = stringResource(
    when (kind) {
        null -> Res.string.live_tv_source_auto
        LiveSourceKind.YOUTUBE -> Res.string.live_tv_source_youtube
        LiveSourceKind.WEB -> Res.string.live_tv_source_web
    },
)

@Composable
private fun LiveSettingsDialog(state: LiveTvUiState, hiddenCount: Int, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.live_tv_settings)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(Res.string.live_tv_source_preferred), style = MaterialTheme.typography.titleSmall)
                (listOf<LiveSourceKind?>(null) + LiveSourceKind.entries).forEach { kind ->
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { LiveTvRepository.setPreferredSource(kind) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RadioButton(selected = state.preferredSource == kind, onClick = null)
                        Text(sourceLabel(kind))
                    }
                }
                Text(stringResource(Res.string.live_tv_source_info), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(Res.string.live_tv_check), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(Res.string.live_tv_check_info), style = MaterialTheme.typography.bodySmall)
                LiveCheckStatus(state.check, canStart = !state.isLoading && state.channels.size > hiddenCount)
                if (hiddenCount > 0) {
                    TextButton(onClick = LiveTvRepository::showAllChannels) {
                        Text(stringResource(Res.string.live_tv_show_all, hiddenCount))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.live_tv_close)) } },
    )
}

@Composable
private fun LiveCheckStatus(check: LiveCheck?, canStart: Boolean) {
    if (check?.isRunning == true) {
        Text(stringResource(Res.string.live_tv_check_progress, check.done, check.total))
        LinearProgressIndicator(
            progress = { check.done.toFloat() / check.total },
            modifier = Modifier.fillMaxWidth(),
        )
        TextButton(onClick = LiveTvRepository::cancelCheck) { Text(stringResource(Res.string.live_tv_check_cancel)) }
        return
    }
    if (check != null) {
        Text(
            when {
                check.nothingAnswered -> stringResource(Res.string.live_tv_check_no_answer)
                check.failed == 0 -> stringResource(Res.string.live_tv_check_all_ok, check.total)
                else -> stringResource(Res.string.live_tv_check_hidden, check.total - check.failed, check.failed)
            },
        )
    }
    TextButton(enabled = canStart, onClick = LiveTvRepository::checkChannels) {
        Text(stringResource(Res.string.live_tv_check_start))
    }
}

@Composable
private fun LiveSourcesDialog(state: LiveTvUiState, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var guideUrl by rememberSaveable { mutableStateOf("") }
    val isValid = url.trim().let { it.startsWith("https://") || it.startsWith("http://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.live_tv_sources)) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(Res.string.live_tv_playlists), style = MaterialTheme.typography.titleSmall)
                state.playlists.forEach { playlist ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = playlist.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { LiveTvRepository.removePlaylist(playlist) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(Res.string.live_tv_remove),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(Res.string.live_tv_playlist_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text(stringResource(Res.string.live_tv_playlist_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    enabled = isValid,
                    onClick = {
                        LiveTvRepository.addPlaylist(name, url)
                        name = ""
                        url = ""
                    },
                ) { Text(stringResource(Res.string.live_tv_add)) }
                Text(stringResource(Res.string.live_tv_guide), style = MaterialTheme.typography.titleSmall)
                Text(stringResource(Res.string.live_tv_guide_included), style = MaterialTheme.typography.bodySmall)
                state.guides.forEach { guide ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = guide.guideLabel(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { LiveTvRepository.removeGuide(guide) }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = stringResource(Res.string.live_tv_remove),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = guideUrl,
                    onValueChange = { guideUrl = it },
                    label = { Text(stringResource(Res.string.live_tv_guide_url)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(
                    enabled = guideUrl.trim().let { it.startsWith("https://") || it.startsWith("http://") },
                    onClick = {
                        LiveTvRepository.addGuide(guideUrl)
                        guideUrl = ""
                    },
                ) { Text(stringResource(Res.string.live_tv_guide_add)) }
                Text(stringResource(Res.string.live_tv_addon_channels), style = MaterialTheme.typography.titleSmall)
                if (state.catalogs.isEmpty()) {
                    Text(stringResource(Res.string.live_tv_no_addons), style = MaterialTheme.typography.bodySmall)
                }
                state.catalogs.forEach { catalog ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(catalog.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(catalog.addonName, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Switch(
                            checked = catalog.key !in state.hiddenCatalogs,
                            onCheckedChange = { LiveTvRepository.setCatalogVisible(catalog, it) },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.live_tv_close)) } },
    )
}
