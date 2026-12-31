package com.nuvio.app.features.livetv

/** Progress of the check that opens every channel, and what it found once it ends. */
data class LiveCheck(
    val done: Int,
    val total: Int,
    val isRunning: Boolean = true,
    val failed: Int = 0,
) {
    /** Points to the connection rather than to the channels, so nothing is hidden. */
    val nothingAnswered: Boolean get() = !isRunning && total > 0 && failed == total
}

/** [url] is the final address, after redirects. */
internal class LiveResponse(val url: String, val bytes: ByteArray)

private const val PLAYLIST_BYTES = 2 * 1024 * 1024
private const val SEGMENT_BYTES = 2 * 1024
private const val MAX_VARIANTS = 2

/**
 * Whether [stream] delivers video: its playlist opens and so does a piece of it. A playlist alone
 * proves little, as many dead or region locked signals still answer with one. [fetch] reads up to the
 * given bytes, or returns null when the server refuses.
 */
internal suspend fun deliversVideo(
    stream: LiveStream,
    fetch: suspend (url: String, headers: Map<String, String>, maxBytes: Int) -> LiveResponse?,
): Boolean {
    suspend fun opens(url: String, isVariant: Boolean): Boolean {
        val response = fetch(url, stream.headers, PLAYLIST_BYTES) ?: return false
        val text = response.bytes.decodeToString().trimStart('\uFEFF', ' ', '\r', '\n')
        if (!text.startsWith("#EXTM3U")) {
            // DASH manifests and plain video are left to the player. Web pages and JSON are errors.
            return !isVariant && text.isNotEmpty() &&
                ("<MPD" in text.take(4096) || (text[0] != '<' && text[0] != '{'))
        }
        val lines = text.lines().map { it.trim() }
            // The last line of a cut playlist may be half an address.
            .let { if (response.bytes.size >= PLAYLIST_BYTES) it.dropLast(1) else it }
        val variants = lines.indices
            .filter { lines[it].startsWith("#EXT-X-STREAM-INF") }
            .mapNotNull { at -> lines.drop(at + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } }
        if (variants.isNotEmpty()) {
            if (isVariant) return false
            for (variant in variants.take(MAX_VARIANTS)) {
                if (opens(resolveAddress(response.url, variant), isVariant = true)) return true
            }
            return false
        }
        val segment = lines.lastOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: return false
        return fetch(resolveAddress(response.url, segment), stream.headers, SEGMENT_BYTES)?.bytes?.isNotEmpty() == true
    }
    return opens(stream.url, isVariant = false)
}

/** The address of [reference] as written in the playlist at [base]. */
internal fun resolveAddress(base: String, reference: String): String {
    if (Regex("^[A-Za-z][A-Za-z0-9+.-]*://").containsMatchIn(reference)) return reference
    val page = base.substringBefore('#').substringBefore('?')
    val scheme = page.substringBefore("://")
    val origin = scheme + "://" + page.substringAfter("://").substringBefore('/')
    return when {
        reference.startsWith("//") -> "$scheme:$reference"
        reference.startsWith("/") -> origin + reference
        reference.startsWith("?") -> page + reference
        else -> origin + page.removePrefix(origin).substringBeforeLast('/', "") + "/" + reference
    }
}
