package com.nuvio.app.core.sync

import com.nuvio.app.features.livetv.LiveTvRepository
import com.nuvio.app.features.streams.StreamLanguageFilter
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * What this version adds to the profile's synced settings: live TV sources, favorites and guides, and
 * the language of the sources. It travels as one text, which other versions of the app leave out, so a
 * blank one means that nobody has written it yet and never that it was emptied.
 */
@Serializable
private data class ButacaSettingsPayload(
    val liveTv: String = "",
    val streamLanguage: String = "",
)

private val json = Json { ignoreUnknownKeys = true }

internal fun exportButacaSettings(): String = json.encodeToString(
    ButacaSettingsPayload(
        liveTv = LiveTvRepository.exportForSync(),
        streamLanguage = StreamLanguageFilter.current()?.key.orEmpty(),
    ),
)

internal fun importButacaSettings(payload: String) {
    if (payload.isBlank()) return
    val remote = runCatching { json.decodeFromString<ButacaSettingsPayload>(payload) }.getOrNull() ?: return
    if (remote.liveTv.isNotBlank()) LiveTvRepository.importFromSync(remote.liveTv)
    StreamLanguageFilter.select(remote.streamLanguage.ifBlank { null })
}
