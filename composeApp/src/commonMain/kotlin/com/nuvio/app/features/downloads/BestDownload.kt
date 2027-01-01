package com.nuvio.app.features.downloads

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.debrid.toastMessage
import com.nuvio.app.features.details.components.DetailSecondaryAction
import com.nuvio.app.features.player.PlayerStreamsRepository
import com.nuvio.app.features.servers.ServerStreams
import com.nuvio.app.features.servers.serverDownloadMessage
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLanguage
import com.nuvio.app.features.streams.StreamLanguageFilter
import com.nuvio.app.features.streams.StreamsUiState
import com.nuvio.app.features.streams.asBestPick
import com.nuvio.app.features.streams.bestReadyStream
import com.nuvio.app.features.streams.streamTraits
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.download_best_action
import nuvio.composeapp.generated.resources.download_best_already
import nuvio.composeapp.generated.resources.download_best_interrupted
import nuvio.composeapp.generated.resources.download_best_none
import nuvio.composeapp.generated.resources.download_best_progress
import nuvio.composeapp.generated.resources.download_best_searching
import nuvio.composeapp.generated.resources.download_best_started
import nuvio.composeapp.generated.resources.download_best_started_wifi
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/** The movie or episode the download button of a title page is for. */
internal data class BestDownloadRequest(
    val contentType: String,
    val videoId: String,
    val parentMetaId: String,
    val title: String,
    val logo: String?,
    val poster: String?,
    val background: String?,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    val episodeTitle: String? = null,
    val episodeThumbnail: String? = null,
) {
    val key: String get() = "$parentMetaId|$seasonNumber|$episodeNumber"

    fun matches(item: DownloadItem): Boolean =
        item.parentMetaId == parentMetaId && item.seasonNumber == seasonNumber && item.episodeNumber == episodeNumber
}

/** A bigger file of the same picture rarely shows a difference on a phone, and fills it sooner. */
private const val COMFORTABLE_BYTES = 10L * 1024L * 1024L * 1024L
private const val SEARCH_POLLS = 50
private const val SEARCH_POLL_INTERVAL_MS = 500L
private const val MAX_ATTEMPTS = 3

/**
 * The source to keep on the device: the best one to play that can be stored and fits. Among those in
 * its language and at least as sharp, up to 1080p, one of a comfortable size goes first.
 */
internal fun bestDownloadStream(
    streams: List<StreamItem>,
    preferred: StreamLanguage?,
    fits: (Long) -> Boolean,
    best: (List<StreamItem>) -> StreamItem? = { bestReadyStream(it, preferred) },
): StreamItem? {
    val storable = streams.filter { stream ->
        val size = stream.streamTraits().sizeBytes
        stream.canBeStored() && (size <= 0L || fits(size))
    }
    val top = best(storable) ?: return null
    val traits = top.streamTraits()
    if (traits.sizeBytes <= COMFORTABLE_BYTES) return top
    val language = preferred?.takeIf { it in traits.languages } ?: traits.languages.minByOrNull { it.ordinal }
    return best(
        storable.filter { stream ->
            val other = stream.streamTraits()
            other.sizeBytes in 1..COMFORTABLE_BYTES && !other.isCinemaRecording &&
                other.resolution >= minOf(traits.resolution, 1080) &&
                (language == null || language in other.languages)
        },
    ) ?: top
}

private fun StreamItem.canBeStored(): Boolean =
    !shouldOpenExternally && !needsUsenetPreparation && behaviorHints.clearKeys == null &&
        (playableDirectUrl?.isSupportedDownloadUrl() ?: true)

/** Looks for the best source of a title and downloads it, all from one tap. */
internal object BestDownload {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val _searching = MutableStateFlow<Set<String>>(emptySet())
    val searching: StateFlow<Set<String>> = _searching.asStateFlow()

    fun onTap(request: BestDownloadRequest) {
        scope.launch {
            val existing = DownloadsRepository.uiState.value.items.firstOrNull(request::matches)
            when (existing?.status) {
                DownloadStatus.Completed -> {
                    NuvioToastController.show(getString(Res.string.download_best_already))
                    return@launch
                }
                DownloadStatus.Downloading -> {
                    val percent = (existing.progressFraction * 100f).toInt()
                    NuvioToastController.show(getString(Res.string.download_best_progress, percent))
                    return@launch
                }
                DownloadStatus.Paused -> {
                    DownloadsRepository.resumeDownload(existing.id)
                    return@launch
                }
                DownloadStatus.Failed, null -> Unit
            }
            // One at a time: the search is shared with the player's source list.
            if (_searching.value.isNotEmpty()) return@launch
            _searching.update { it + request.key }
            try {
                NuvioToastController.show(getString(Res.string.download_best_searching))
                NuvioToastController.show(searchAndEnqueue(request), durationMillis = 4_000L)
            } finally {
                _searching.update { it - request.key }
            }
        }
    }

    /** Returns what to tell the user. */
    private suspend fun searchAndEnqueue(request: BestDownloadRequest): String {
        val streams = search(request) ?: return getString(Res.string.download_best_interrupted)
        val preferred = StreamLanguageFilter.current()
        val free = DownloadsPlatformDownloader.freeSpaceBytes()
        val pending = DownloadsRepository.uiState.value.items.pendingDownloadBytes()
        val fits = { size: Long -> downloadFits(size, free, pending) }

        val rejected = mutableSetOf<StreamItem>()
        var message: String? = null
        repeat(MAX_ATTEMPTS) {
            val pick = withContext(Dispatchers.Default) {
                bestDownloadStream(streams.filterNot { it in rejected }, preferred, fits)
            } ?: return@repeat
            rejected += pick
            val stream = try {
                when {
                    pick.needsServerPreparation -> ServerStreams.prepareDownload(pick)
                    else -> when (
                        val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
                            pick,
                            request.seasonNumber,
                            request.episodeNumber,
                        )
                    ) {
                        is DirectDebridPlayableResult.Success -> resolved.stream
                        else -> {
                            message = resolved.toastMessage()
                            return@repeat
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                message = error.serverDownloadMessage()
                return@repeat
            }
            val result = enqueue(request, stream)
            if (result.accepted) {
                val best = pick.asBestPick(preferred)
                val details = listOfNotNull(
                    best.resolution,
                    best.languageLabel?.let { getString(it) },
                    pick.streamTraits().sizeBytes.takeIf { it > 0L }?.let(::formatBytes),
                    pick.addonName,
                ).joinToString(" · ")
                val started = if (result == DownloadEnqueueResult.WaitingForWifi) {
                    Res.string.download_best_started_wifi
                } else {
                    Res.string.download_best_started
                }
                return getString(started, details)
            }
            message = result.toastMessage()
        }
        message?.let { return it }
        // Something was found, and nothing of it fits: say so instead of "nothing found".
        val smallest = streams.filter { it.canBeStored() }.map { it.streamTraits().sizeBytes }.filter { it > 0L }.minOrNull()
        return if (smallest != null && free != null && !fits(smallest)) {
            DownloadEnqueueResult.NotEnoughSpace(smallest, free).toastMessage()
        } else {
            getString(Res.string.download_best_none)
        }
    }

    /** Every source found, or null when something else took over the search meanwhile. */
    private suspend fun search(request: BestDownloadRequest): List<StreamItem>? {
        fun isOurs() = PlayerStreamsRepository.isSourceSearchFor(
            request.contentType, request.videoId, request.seasonNumber, request.episodeNumber,
        )
        PlayerStreamsRepository.loadSources(
            type = request.contentType,
            videoId = request.videoId,
            season = request.seasonNumber,
            episode = request.episodeNumber,
            parentMetaId = request.parentMetaId,
        )
        var polls = 0
        while (true) {
            val state = PlayerStreamsRepository.sourceState.value
            // Checked after reading, so the results can only be the ones of this title.
            if (!isOurs()) return null
            if (state.isSearchDone() || polls >= SEARCH_POLLS) {
                PlayerStreamsRepository.stopSourcesLoading()
                return state.groups.flatMap { it.streams }
            }
            delay(SEARCH_POLL_INTERVAL_MS)
            polls++
        }
    }

    private fun StreamsUiState.isSearchDone(): Boolean =
        emptyStateReason != null || (!isAnyLoading && groups.isNotEmpty())

    private fun enqueue(request: BestDownloadRequest, stream: StreamItem): DownloadEnqueueResult =
        DownloadsRepository.enqueueFromStream(
            contentType = request.contentType,
            videoId = request.videoId,
            parentMetaId = request.parentMetaId,
            parentMetaType = request.contentType,
            title = request.title,
            logo = request.logo,
            poster = request.poster,
            background = request.background,
            seasonNumber = request.seasonNumber,
            episodeNumber = request.episodeNumber,
            episodeTitle = request.episodeTitle,
            episodeThumbnail = request.episodeThumbnail,
            stream = stream,
        )
}

/** The download button for [request], showing whether it is already on the device. */
@Composable
internal fun rememberBestDownloadAction(request: BestDownloadRequest?): DetailSecondaryAction? {
    val downloads = remember {
        DownloadsRepository.ensureLoaded()
        DownloadsRepository.uiState
    }.collectAsStateWithLifecycle()
    // Only the status, so the title page is not drawn again with every second of progress.
    val status by remember(request) {
        derivedStateOf { request?.let { downloads.value.items.firstOrNull(it::matches)?.status } }
    }
    val searching by BestDownload.searching.collectAsStateWithLifecycle()
    val label = stringResource(Res.string.download_best_action)
    if (request == null) return null
    return DetailSecondaryAction(
        label = label,
        icon = when {
            status == DownloadStatus.Completed -> Icons.Rounded.DownloadDone
            status == DownloadStatus.Downloading || request.key in searching -> Icons.Rounded.Downloading
            else -> Icons.Rounded.Download
        },
        isActive = status == DownloadStatus.Completed,
        onClick = { BestDownload.onTap(request) },
    )
}
