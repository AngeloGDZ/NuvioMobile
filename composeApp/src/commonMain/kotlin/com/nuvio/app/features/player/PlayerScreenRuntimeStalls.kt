package com.nuvio.app.features.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import co.touchlab.kermit.Logger
import com.nuvio.app.core.ui.NuvioStatusModal
import com.nuvio.app.core.ui.NuvioToastController
import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.downloads.formatBytes
import com.nuvio.app.features.livetv.LIVE_TV_CONTENT_TYPE
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.asBestPick
import com.nuvio.app.features.streams.languageToReplace
import com.nuvio.app.features.streams.lighterReadyStream
import com.nuvio.app.features.streams.streamTraits
import kotlin.time.TimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nuvio.composeapp.generated.resources.Res
import nuvio.composeapp.generated.resources.player_error_source_startup_timeout
import nuvio.composeapp.generated.resources.player_lighter_source_confirm
import nuvio.composeapp.generated.resources.player_lighter_source_failed
import nuvio.composeapp.generated.resources.player_lighter_source_keep
import nuvio.composeapp.generated.resources.player_lighter_source_message
import nuvio.composeapp.generated.resources.player_lighter_source_title
import nuvio.composeapp.generated.resources.player_reconnecting
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

private const val STALL_CHECK_INTERVAL_MS = 1_000L
private const val MANUAL_STARTUP_TIMEOUT_SECONDS = 20
private const val LIGHTER_SEARCH_POLLS = 30
private const val LIGHTER_SEARCH_POLL_INTERVAL_MS = 500L

private val log = Logger.withTag("PlayerStalls")

/** A lighter source for a connection that does not keep up, waiting for the user's answer. */
internal data class LighterSourceOffer(
    val stream: StreamItem,
    val details: String,
    /** The source it would replace; the offer is void once another one plays. */
    val insteadOfUrl: String,
)

/** Links played over the network. P2P, local files and live channels have their own ways to recover. */
private val PlayerScreenRuntime.playsRemoteLink: Boolean
    get() = activeTorrentInfoHash == null &&
        contentType != LIVE_TV_CONTENT_TYPE &&
        activeSourceUrl.startsWith("http", ignoreCase = true) &&
        !activeSourceUrl.startsWith("http://127.0.0.1") &&
        !activeSourceUrl.startsWith("http://localhost")

/** Recovers a source that does not start, or that stops while it is being watched. */
@Composable
internal fun PlayerScreenRuntime.BindStallRecovery() {
    LaunchedEffect(activePlaybackKey, activeSourceUrl) {
        lighterSourceOffer = null
        lighterSourceJob?.cancel()
        if (!playsRemoteLink) return@LaunchedEffect
        launch { replaceSourceThatDoesNotStart() }

        val monitor = PlaybackStallMonitor()
        val start = TimeSource.Monotonic.markNow()
        while (true) {
            delay(STALL_CHECK_INTERVAL_MS)
            val snapshot = playbackSnapshot
            if (!initialLoadCompleted || !shouldPlay || errorMessage != null || snapshot.isEnded) {
                monitor.onIdle()
                continue
            }
            when (
                monitor.onTick(
                    nowMs = start.elapsedNow().inWholeMilliseconds,
                    isLoading = snapshot.isLoading,
                    positionMs = snapshot.positionMs,
                    bufferedPositionMs = snapshot.bufferedPositionMs,
                )
            ) {
                PlaybackStallAction.None -> Unit
                PlaybackStallAction.Reopen -> {
                    log.w { "Nothing arrives at ${snapshot.positionMs}ms, opening the link again" }
                    NuvioToastController.show(getString(Res.string.player_reconnecting))
                    playerController?.reopenAt(snapshot.positionMs)
                }
                PlaybackStallAction.OfferLighter -> findLighterSource()
            }
        }
    }
}

/**
 * A source picked by hand that is still loading after a while gives way to the next best one in the
 * same language. If it starts while the next one is being looked for, it stays.
 */
private suspend fun PlayerScreenRuntime.replaceSourceThatDoesNotStart() {
    delay(MANUAL_STARTUP_TIMEOUT_SECONDS * 1_000L)
    if (initialLoadCompleted || errorMessage != null || sourceFallbackJob?.isActive == true) return
    // The engine has the picture already and is only filling its buffer.
    if (playbackSnapshot.bufferedPositionMs > playbackSnapshot.positionMs) return
    val message = getString(Res.string.player_error_source_startup_timeout, MANUAL_STARTUP_TIMEOUT_SECONDS)
    if (!tryNextBestSourceAfterError(message)) return
    val fallback = sourceFallbackJob
    snapshotFlow { initialLoadCompleted }.first { it }
    fallback?.cancel()
}

private fun PlayerScreenRuntime.findLighterSource() {
    val current = activeStream ?: return
    val videoId = activeVideoId ?: return
    val url = activeSourceUrl
    lighterSourceJob?.cancel()
    lighterSourceJob = scope.launch {
        try {
            PlayerStreamsRepository.loadSources(
                type = contentType ?: parentMetaType,
                parentMetaId = parentMetaId,
                videoId = videoId,
                season = activeSeasonNumber,
                episode = activeEpisodeNumber,
            )
            val language = current.languageToReplace()
            var polls = 0
            while (true) {
                val state = PlayerStreamsRepository.sourceState.value
                val searchDone = state.emptyStateReason != null || (!state.isAnyLoading && state.groups.isNotEmpty())
                if (searchDone || polls >= LIGHTER_SEARCH_POLLS) {
                    val lighter = withContext(Dispatchers.Default) {
                        lighterReadyStream(state.groups.flatMap { it.streams }, current, language)
                    } ?: return@launch
                    if (activeSourceUrl != url) return@launch
                    val pick = lighter.asBestPick(language)
                    lighterSourceOffer = LighterSourceOffer(
                        stream = lighter,
                        details = listOfNotNull(
                            pick.resolution,
                            pick.languageLabel?.let { getString(it) },
                            lighter.streamTraits().sizeBytes.takeIf { it > 0L }?.let(::formatBytes),
                            lighter.addonName,
                        ).joinToString(" · "),
                        insteadOfUrl = url,
                    )
                    return@launch
                }
                delay(LIGHTER_SEARCH_POLL_INTERVAL_MS)
                polls++
            }
        } finally {
            if (!showSourcesPanel) PlayerStreamsRepository.stopSourcesLoading()
        }
    }
}

private fun PlayerScreenRuntime.playLighterSource(offer: LighterSourceOffer): Job = scope.launch {
    val videoId = activeVideoId ?: return@launch
    val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
        offer.stream,
        activeSeasonNumber,
        activeEpisodeNumber,
    )
    if (activeSourceUrl != offer.insteadOfUrl) return@launch
    val stream = (resolved as? DirectDebridPlayableResult.Success)?.stream
    val url = stream?.playableDirectUrl
    if (stream == null || url.isNullOrBlank()) {
        NuvioToastController.show(getString(Res.string.player_lighter_source_failed))
        return@launch
    }
    playReplacementSource(stream, url, videoId)
}

@Composable
internal fun PlayerScreenRuntime.LighterSourceDialog() {
    val offer = lighterSourceOffer?.takeIf { it.insteadOfUrl == activeSourceUrl } ?: return
    NuvioStatusModal(
        title = stringResource(Res.string.player_lighter_source_title),
        message = stringResource(Res.string.player_lighter_source_message, offer.details),
        isVisible = true,
        confirmText = stringResource(Res.string.player_lighter_source_confirm),
        dismissText = stringResource(Res.string.player_lighter_source_keep),
        onConfirm = {
            lighterSourceOffer = null
            playLighterSource(offer)
        },
        onDismiss = { lighterSourceOffer = null },
    )
}
