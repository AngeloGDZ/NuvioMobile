package com.nuvio.app.features.livetv

import com.nuvio.app.features.addons.httpRequestRaw
import com.nuvio.app.features.streams.epochMs
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps each guide for a few hours, as channels publish theirs a day or more ahead. */
internal object LiveTvGuideLoader {
    private const val CACHE_MS = 3 * 60 * 60_000L
    private const val MAX_DOWNLOAD_BYTES = 12 * 1024 * 1024
    private const val MAX_GUIDE_BYTES = 40 * 1024 * 1024

    private class Entry(val loadedAtMs: Long, val guide: LiveGuide)

    private val mutex = Mutex()
    private val entries = mutableMapOf<String, Entry>()

    /** One at a time: a guide can take a good part of the memory while it is read. */
    suspend fun load(url: String): LiveGuide = mutex.withLock {
        val now = epochMs()
        entries[url]?.takeIf { now - it.loadedAtMs in 0 until CACHE_MS }?.let { return@withLock it.guide }
        val response = httpRequestRaw(
            method = "GET",
            url = url,
            headers = mapOf("Accept" to "*/*"),
            body = "",
            maxResponseBodyBytes = MAX_DOWNLOAD_BYTES,
        )
        check(response.status in 200..299) { "HTTP ${response.status}" }
        val bytes = response.bodyBytes
        val isCompressed = bytes.size > 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()
        val text = if (isCompressed) checkNotNull(gunzip(bytes, MAX_GUIDE_BYTES)) { "Unreadable guide" } else bytes
        val guide = parseXmltv(text.decodeToString(), now)
        check(!guide.isEmpty) { "Empty guide" }
        entries[url] = Entry(now, guide)
        guide
    }
}
