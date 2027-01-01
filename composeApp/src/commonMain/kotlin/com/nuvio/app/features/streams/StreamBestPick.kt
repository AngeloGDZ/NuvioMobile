package com.nuvio.app.features.streams

import com.nuvio.app.features.debrid.DebridSettingsRepository
import com.nuvio.app.features.debrid.DirectDebridPlaybackResolver
import com.nuvio.app.features.p2p.P2pSettingsRepository

/** What the screen and the video decoders of this device can show. */
internal data class DeviceVideoSupport(
    /** Tallest video worth choosing: a bigger one is only a heavier download. */
    val targetResolution: Int = 2160,
    /** Tallest video the hardware decodes in each format, 0 when it has no decoder for it. */
    val maxAvc: Int = 2160,
    val maxHevc: Int = 2160,
    val maxAv1: Int = 2160,
    val dolbyVision: Boolean = true,
)

internal expect fun deviceVideoSupport(): DeviceVideoSupport

private const val START = "(?<![\\p{L}\\p{N}])"
private const val END = "(?![\\p{L}\\p{N}])"

private fun word(pattern: String) = Regex("$START(?:$pattern)$END", RegexOption.IGNORE_CASE)

private val hevc = word("hevc|[hx][ ._]?265")
private val av1 = word("av1")
private val dolbyVision = word("dv|dovi|dolby[ ._-]?vision")
private val hdr = word("hdr|hdr10(?:\\+|plus)?|hlg")

/** Movies above this size rarely start fast enough on a phone. */
private const val HEAVY_BYTES = 20L * 1024L * 1024L * 1024L

/** Whether the hardware can play what the release text announces. Unknown formats count as playable. */
internal fun DeviceVideoSupport.canPlay(text: String, resolution: Int): Boolean {
    val limit = when {
        av1.containsMatchIn(text) -> maxAv1
        hevc.containsMatchIn(text) -> maxHevc
        else -> maxAvc
    }
    if (resolution > limit || limit == 0) return false
    // Dolby Vision without an HDR layer looks green and purple on a screen that cannot decode it.
    return dolbyVision || !com.nuvio.app.features.streams.dolbyVision.containsMatchIn(text) || hdr.containsMatchIn(text)
}

/** Order of the languages when none was chosen in the source list. */
private fun languageRank(languages: Set<StreamLanguage>, preferred: StreamLanguage?): Int =
    if (preferred != null && preferred in languages) -1 else languages.minOf { it.ordinal }

/**
 * Every stream, the one to play first at the front: in the [preferred] language, in a format this
 * device plays, without recordings made in a cinema, and with the best picture its screen shows.
 */
internal fun List<StreamItem>.bestForDevice(
    preferred: StreamLanguage?,
    support: DeviceVideoSupport,
): List<StreamItem> =
    map { it to it.streamTraits() }
        .sortedWith(
            compareBy<Pair<StreamItem, StreamTraits>> { (_, traits) -> traits.isCinemaRecording }
                .thenBy { (stream, traits) -> !support.canPlay(stream.releaseText(), traits.resolution) }
                .thenBy { (_, traits) -> languageRank(traits.languages, preferred) }
                .thenByDescending { (_, traits) ->
                    // 4K on a 1080p screen comes right after 1080p, and still ahead of 720p.
                    if (traits.resolution > support.targetResolution) support.targetResolution - 1 else traits.resolution
                }
                .thenByDescending { (_, traits) -> traits.isCached }
                .thenBy { (_, traits) -> traits.sizeBytes > HEAVY_BYTES && support.targetResolution < 2160 }
                .thenByDescending { (_, traits) -> traits.sourceRank }
                .thenByDescending { (_, traits) -> traits.sizeBytes },
        )
        .map { it.first }

/**
 * The best stream of [streams] that starts right away, or null when none does. Torrents only count
 * when the user turned them on.
 */
internal fun bestReadyStream(
    streams: List<StreamItem>,
    preferred: StreamLanguage?,
    support: DeviceVideoSupport = deviceVideoSupport(),
): StreamItem? {
    val debrid = DebridSettingsRepository.snapshot()
    P2pSettingsRepository.ensureLoaded()
    val torrents = P2pSettingsRepository.uiState.value.p2pEnabled
    fun best(candidates: List<StreamItem>): StreamItem? = StreamAutoPlaySelector.evaluateAutoPlayStream(
        streams = candidates.bestForDevice(preferred, support),
        mode = StreamAutoPlayMode.FIRST_STREAM,
        regexPattern = "",
        source = StreamAutoPlaySource.ALL_SOURCES,
        installedAddonNames = emptySet(),
        selectedAddons = emptySet(),
        selectedPlugins = emptySet(),
        debridEnabled = debrid.canResolvePlayableLinks,
        activeResolverProviderId = debrid.activeResolverProviderId,
    ).stream

    val (torrentStreams, links) = streams.filterNot { it.shouldOpenExternally }.partition { it.needsLocalDebridResolve }
    val (byDebrid, byP2p) = torrentStreams.partition(DirectDebridPlaybackResolver::shouldResolveToPlayableStream)
    // The debrid service has to download first what it does not keep, so that is the last resort.
    val (kept, missing) = byDebrid.partition { it.streamTraits().isCached }
    return best(links + kept + if (torrents) byP2p else emptyList()) ?: best(missing)
}

/** The language to look for in place of [this] when it does not play. */
internal fun StreamItem.languageToReplace(): StreamLanguage? {
    val languages = streamTraits().languages
    return StreamLanguageFilter.current()?.takeIf { it in languages } ?: languages.minByOrNull { it.ordinal }
}

/** A source of the same resolution helps only when it is clearly smaller. */
private const val LIGHTER_SIZE_PERCENT = 60

/** The sources that ask less of the connection than [current], without becoming a cinema recording. */
internal fun List<StreamItem>.lighterThan(current: StreamItem): List<StreamItem> {
    val now = current.streamTraits()
    return filter { stream ->
        val traits = stream.streamTraits()
        val sizesKnown = traits.sizeBytes > 0 && now.sizeBytes > 0
        when {
            traits.isCinemaRecording || traits.resolution == 0 -> false
            sizesKnown && traits.sizeBytes * 100 > now.sizeBytes * LIGHTER_SIZE_PERCENT -> false
            traits.resolution < now.resolution -> true
            traits.resolution == now.resolution -> sizesKnown
            else -> false
        }
    }
}

/**
 * The best source lighter than [current] that starts right away in the [preferred] language, or null
 * when there is none. What the debrid service still has to download does not count.
 */
internal fun lighterReadyStream(
    streams: List<StreamItem>,
    current: StreamItem,
    preferred: StreamLanguage?,
    support: DeviceVideoSupport = deviceVideoSupport(),
): StreamItem? = bestReadyStream(
    streams = streams.lighterThan(current).filter { stream ->
        val traits = stream.streamTraits()
        (preferred == null || preferred in traits.languages) &&
            !stream.needsUsenetPreparation && !stream.needsServerPreparation &&
            (stream.playableDirectUrl != null || traits.isCached)
    },
    preferred = preferred,
    support = support,
)
