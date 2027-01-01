package com.nuvio.app.features.downloads

import com.nuvio.app.features.debrid.DirectDebridPlayableResult
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.streams.StreamBehaviorHints
import com.nuvio.app.features.streams.StreamItem
import kotlinx.coroutines.CancellationException

/** The answers a debrid server gives to a link that is no longer valid. */
internal fun isExpiredDownloadLink(httpStatus: Int): Boolean = httpStatus in setOf(401, 403, 404, 410)

/** The torrent behind a link the app itself got from TorBox or another debrid service. */
internal fun StreamItem.debridDownloadSource(): DownloadTorrentSource? {
    if (!debridResolved) return null
    return DownloadTorrentSource(
        infoHash = p2pInfoHash ?: return null,
        fileIdx = p2pFileIdx,
        filename = behaviorHints.filename,
        trackers = p2pTrackers,
    )
}

/**
 * A new link for a download whose own expired, which happens when it waited long for Wi-Fi or was
 * paused. Null when it has none, or while the app was not opened and its accounts are not loaded.
 */
internal suspend fun DownloadItem.renewedSourceUrl(): String? {
    val source = debridSource ?: return null
    if (!DownloadsRepository.isLoaded) return null
    val stream = StreamItem(
        infoHash = source.infoHash,
        fileIdx = source.fileIdx,
        sources = source.trackers.map { "tracker:$it" },
        addonName = providerName,
        addonId = providerAddonId ?: return null,
        behaviorHints = StreamBehaviorHints(filename = source.filename),
    )
    return try {
        val resolved = DirectDebridPlaybackResolver.resolveToPlayableStream(
            stream = stream,
            season = seasonNumber,
            episode = episodeNumber,
            forceRefresh = true,
        )
        (resolved as? DirectDebridPlayableResult.Success)?.stream?.playableDirectUrl?.takeIf { it != sourceUrl }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
}
