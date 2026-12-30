package com.nuvio.app.features.livetv

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

private val attributePattern = Regex("([A-Za-z0-9_-]+)=\"([^\"]*)\"")
private val qualitySuffix = Regex("\\s*\\((?:\\d{3,4}[pi]|4K)\\)", RegexOption.IGNORE_CASE)
private val json = Json { ignoreUnknownKeys = true }

/**
 * Reads an M3U playlist. Entries with the same name in the same group are one channel with several
 * sources, which is how playlists list backups.
 */
internal fun parseM3u(text: String, playlistName: String): List<LiveChannel> {
    val channels = LinkedHashMap<String, LiveChannel>()
    var info: String? = null
    var group: String? = null
    var headers = emptyMap<String, String>()
    text.lineSequence().map { it.trim().removePrefix("\uFEFF") }.forEach { line ->
        when {
            line.isEmpty() -> Unit
            line.startsWith("#EXTINF", ignoreCase = true) -> {
                info = line
                group = null
                headers = emptyMap()
            }
            line.startsWith("#EXTGRP:", ignoreCase = true) -> group = line.substringAfter(':').trim()
            line.startsWith("#EXTVLCOPT:", ignoreCase = true) -> {
                val option = line.substringAfter(':')
                headerName(option.substringBefore('=').trim())?.let { name ->
                    headers = headers + (name to option.substringAfter('=', "").trim())
                }
            }
            line.startsWith("#") -> Unit
            else -> {
                val entry = info
                info = null
                val url = line.substringBefore('|').trim()
                if (entry != null && url.startsWith("http", ignoreCase = true)) {
                    val attributes = attributePattern.findAll(entry)
                        .associate { it.groupValues[1].lowercase() to it.groupValues[2].trim() }
                    val name = entry.replace(attributePattern, "").substringAfter(',', "")
                        .replace(qualitySuffix, "").trim()
                        .ifBlank { attributes["tvg-name"].orEmpty() }
                    if (name.isNotBlank()) {
                        val channelGroup = attributes["group-title"]?.substringBefore(';')?.takeIf { it.isNotBlank() }
                            ?: group?.takeIf { it.isNotBlank() }
                            ?: playlistName
                        val source = if (isYouTubeUrl(url)) {
                            LiveSource.YouTube(url)
                        } else {
                            LiveSource.Direct(url, headers + inlineHeaders(line.substringAfter('|', "")))
                        }
                        val id = "m3u:$playlistName:$channelGroup:$name"
                        val known = channels[id]
                        channels[id] = known?.copy(sources = (known.sources + source).distinct())
                            ?: LiveChannel(
                                id = id,
                                name = name,
                                group = channelGroup,
                                logo = attributes["tvg-logo"]?.takeIf { it.startsWith("http") },
                                sources = listOf(source),
                                guideIds = listOfNotNull(attributes["tvg-id"]?.takeIf { it.isNotBlank() }),
                            )
                    }
                }
            }
        }
    }
    return channels.values.toList()
}

private fun headerName(option: String): String? = when (option.lowercase()) {
    "http-referrer", "http-referer", "referer" -> "Referer"
    "http-user-agent", "user-agent" -> "User-Agent"
    "http-origin", "origin" -> "Origin"
    else -> null
}

/** Headers after the address, as in `https://host/a.m3u8|User-Agent=x&Referer=y`. */
private fun inlineHeaders(text: String): Map<String, String> =
    text.split('&').mapNotNull { pair ->
        val value = pair.substringAfter('=', "").trim()
        headerName(pair.substringBefore('=').trim())?.takeIf { value.isNotEmpty() }?.let { it to value }
    }.toMap()

internal fun isYouTubeUrl(url: String): Boolean {
    val host = url.substringAfter("://").substringBefore('/').substringBefore('?').lowercase()
    return host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com")
}

/** The page that shows what a YouTube channel is broadcasting, or null when [url] is one video. */
internal fun youTubeLivePage(url: String): String? {
    val path = url.substringAfter("://").substringAfter('/', "").substringBefore('?').trim('/')
    val isChannel = path.startsWith("@") || path.startsWith("channel/") ||
        path.startsWith("c/") || path.startsWith("user/")
    return if (isChannel) "https://www.youtube.com/${path.removeSuffix("/live")}/live" else null
}

private val videoAddress = Regex("(?:[?&]v=|youtu\\.be/|/embed/|/live/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])")

internal fun youTubeVideoId(url: String): String? = videoAddress.find(url)?.groupValues?.get(1)

private val canonicalVideo = Regex("<link rel=\"canonical\" href=\"https://www\\.youtube\\.com/watch\\?v=([A-Za-z0-9_-]{11})\"")
private val liveNow = Regex("\"isLive(?:Now)?\"\\s*:\\s*true")

/** The video on air in a channel's live page. Announced broadcasts that have not begun don't count. */
internal fun parseLiveVideoId(page: String): String? =
    canonicalVideo.find(page)?.groupValues?.get(1)?.takeIf { liveNow.containsMatchIn(page) }

internal fun parseAddonChannels(payload: String, catalog: LiveAddonCatalog): List<LiveChannel> {
    val metas = json.parseToJsonElement(payload).jsonObject["metas"] as? JsonArray ?: return emptyList()
    return metas.mapNotNull { element ->
        val meta = element as? JsonObject ?: return@mapNotNull null
        fun text(name: String) = (meta[name] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        val channelId = text("id") ?: return@mapNotNull null
        LiveChannel(
            id = "addon:${catalog.addonId}:$channelId",
            name = text("name") ?: return@mapNotNull null,
            group = catalog.name.ifBlank { catalog.addonName },
            logo = text("logo") ?: text("poster"),
            sources = listOf(
                LiveSource.Addon(
                    manifestUrl = catalog.manifestUrl,
                    addonId = catalog.addonId,
                    addonName = catalog.addonName,
                    type = text("type") ?: catalog.type,
                    channelId = channelId,
                ),
            ),
        )
    }
}
