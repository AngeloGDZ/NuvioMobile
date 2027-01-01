package com.nuvio.app.features.downloads

import com.nuvio.app.features.streams.DeviceVideoSupport
import com.nuvio.app.features.streams.StreamItem
import com.nuvio.app.features.streams.StreamLanguage
import com.nuvio.app.features.streams.bestForDevice
import com.nuvio.app.features.streams.lighterThan
import kotlin.test.Test
import kotlin.test.assertEquals

class BestDownloadTest {
    private val gb = 1024L * 1024L * 1024L

    private fun stream(name: String, text: String, url: String = "https://example.com/$name.mkv") =
        StreamItem(name = name, description = text, url = url, addonName = "A", addonId = "a")

    private fun pick(vararg streams: StreamItem, preferred: StreamLanguage? = null, free: Long = 1_000 * gb) =
        bestDownloadStream(
            streams = streams.toList(),
            preferred = preferred,
            fits = { it <= free },
            best = { it.bestForDevice(preferred, DeviceVideoSupport()).firstOrNull() },
        )?.name

    @Test
    fun prefersAComfortableSizeInTheSameLanguage() {
        assertEquals("web", pick(
            stream("remux", "Latino 1080p BluRay REMUX 30 GB"),
            stream("web", "Latino 1080p WEB-DL 4 GB"),
            stream("eng", "English 1080p WEB-DL 3 GB"),
        ))
        assertEquals("remux", pick(
            stream("remux", "Latino 1080p BluRay REMUX 30 GB"),
            stream("eng", "English 1080p WEB-DL 3 GB"),
        ))
    }

    @Test
    fun skipsWhatDoesNotFitOrCannotBeStored() {
        assertEquals("small", pick(
            stream("big", "Latino 1080p WEB-DL 8 GB"),
            stream("hls", "Latino 1080p WEB-DL 1 GB", url = "https://example.com/a.m3u8"),
            stream("small", "Latino 720p WEB-DL 2 GB"),
            free = 3 * gb,
        ))
    }

    @Test
    fun aLighterSourceIsClearlySmaller() {
        val now = stream("now", "Latino 1080p BluRay 20 GB")
        val lighter = listOf(
            now,
            stream("same", "Latino 1080p BluRay 15 GB"),
            stream("web", "Latino 1080p WEB-DL 4 GB"),
            stream("hd", "Latino 720p WEB-DL 2 GB"),
            stream("uhd", "Latino 2160p WEB-DL 5 GB"),
            stream("cam", "Latino 720p HDCAM 1 GB"),
        ).lighterThan(now).map { it.name }
        assertEquals(listOf("web", "hd"), lighter)
    }
}
