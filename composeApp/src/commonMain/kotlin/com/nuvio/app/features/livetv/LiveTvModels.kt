package com.nuvio.app.features.livetv

import kotlinx.serialization.Serializable

/** Content type of a live channel in the player. Nothing with it is saved as watched. */
const val LIVE_TV_CONTENT_TYPE = "livetv"

data class LiveChannel(
    val id: String,
    val name: String,
    val group: String,
    val logo: String? = null,
    /** Tried in order until one answers. */
    val sources: List<LiveSource>,
    /** The channel's own page, offered when no source answers. */
    val website: String? = null,
    /** Its identifiers in the programme guides; without them it is looked up by name. */
    val guideIds: List<String> = emptyList(),
)

sealed interface LiveSource {
    data class Direct(val url: String, val headers: Map<String, String> = emptyMap()) : LiveSource

    /** A YouTube channel or video. A channel plays whatever it is broadcasting at that moment. */
    data class YouTube(val url: String) : LiveSource

    /** The add-on is asked for the stream when the channel is opened, as its links may expire. */
    data class Addon(
        val manifestUrl: String,
        val addonId: String,
        val addonName: String,
        val type: String,
        val channelId: String,
    ) : LiveSource
}

data class LiveStream(val url: String, val headers: Map<String, String> = emptyMap())

@Serializable
data class LivePlaylist(val name: String, val url: String)

@Serializable
internal data class LiveTvSettings(
    val playlists: List<LivePlaylist> = emptyList(),
    val favorites: List<String> = emptyList(),
    /** Add-on catalogs the user turned off, by [LiveAddonCatalog.key]. */
    val hiddenCatalogs: List<String> = emptyList(),
    /** XMLTV guides the user added, read before the included one. */
    val guides: List<String> = emptyList(),
    /** Last channels opened on this device, the newest first. Not synced. */
    val recents: List<String> = emptyList(),
)

data class LiveAddonCatalog(
    val key: String,
    val manifestUrl: String,
    val addonId: String,
    val addonName: String,
    val type: String,
    val catalogId: String,
    val name: String,
    val supportsPaging: Boolean,
)
