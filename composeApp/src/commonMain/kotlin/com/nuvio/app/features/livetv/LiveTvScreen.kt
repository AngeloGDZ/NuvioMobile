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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import nuvio.composeapp.generated.resources.live_tv_close
import nuvio.composeapp.generated.resources.live_tv_empty
import nuvio.composeapp.generated.resources.live_tv_favorite
import nuvio.composeapp.generated.resources.live_tv_favorites
import nuvio.composeapp.generated.resources.live_tv_guide
import nuvio.composeapp.generated.resources.live_tv_guide_add
import nuvio.composeapp.generated.resources.live_tv_guide_included
import nuvio.composeapp.generated.resources.live_tv_guide_url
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
import nuvio.composeapp.generated.resources.live_tv_source_failed
import nuvio.composeapp.generated.resources.live_tv_sources
import nuvio.composeapp.generated.resources.live_tv_title
import org.jetbrains.compose.resources.stringResource

private const val ALL_FILTER = "all"
private const val FAVORITES_FILTER = "favorites"
private const val RECENTS_FILTER = "recents"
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
    var openingChannel by remember { mutableStateOf<String?>(null) }
    var openJob by remember { mutableStateOf<Job?>(null) }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val groups = remember(state.channels) { state.channels.map { it.group }.distinct() }
    val selected = filter.takeIf {
        it == ALL_FILTER || it == FAVORITES_FILTER || it == RECENTS_FILTER || it.removePrefix(GROUP_FILTER_PREFIX) in groups
    } ?: ALL_FILTER
    val visible = remember(state.channels, state.favorites, state.recents, selected, query) {
        val matching = state.channels.filter { channel ->
            val matchesFilter = when (selected) {
                ALL_FILTER -> true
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
                        isOpening = openingChannel == channel.id,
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
    isOpening: Boolean,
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
        if (hasProgrammes) {
            IconButton(onClick = onOpenGuide) {
                Icon(
                    Icons.Rounded.CalendarMonth,
                    contentDescription = stringResource(Res.string.live_tv_guide),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = onToggleFavorite) {
            Icon(
                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                contentDescription = stringResource(Res.string.live_tv_favorite),
                tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
