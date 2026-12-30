package com.nuvio.app.features.streams

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StreamBestPickTest {
    private val phone = DeviceVideoSupport(targetResolution = 1080, maxAvc = 2160, maxHevc = 2160, maxAv1 = 0, dolbyVision = false)

    private fun stream(name: String, text: String) =
        StreamItem(name = name, description = text, url = "https://example.com/$name", addonName = "A", addonId = "a")

    private fun order(preferred: StreamLanguage?, support: DeviceVideoSupport, vararg streams: StreamItem) =
        streams.toList().bestForDevice(preferred, support).map { it.name }

    @Test
    fun knowsWhatTheDevicePlays() {
        assertTrue(phone.canPlay("Movie 1080p x265 HEVC", 1080))
        assertFalse(phone.canPlay("Movie 1080p AV1", 1080))
        assertFalse(phone.canPlay("Movie 2160p DV WEB-DL", 2160))
        assertTrue(phone.canPlay("Movie 2160p DV HDR10 WEB-DL", 2160))
        assertFalse(phone.copy(maxHevc = 1080).canPlay("Movie 2160p H.265", 2160))
        assertTrue(phone.canPlay("sin datos", 0))
    }

    @Test
    fun putsTheScreenResolutionAheadOf4k() {
        val streams = arrayOf(
            stream("uhd", "Latino 2160p WEB-DL x265 18 GB"),
            stream("hd", "Latino 720p WEB-DL 1 GB"),
            stream("full", "Latino 1080p WEB-DL 4 GB"),
        )
        assertEquals(listOf("full", "uhd", "hd"), order(null, phone, *streams))
        assertEquals(listOf("uhd", "full", "hd"), order(null, DeviceVideoSupport(), *streams))
    }

    @Test
    fun languageGoesBeforeQuality() {
        val streams = arrayOf(
            stream("eng", "English 1080p BluRay 10 GB"),
            stream("lat", "Latino 720p WEB-DL 1 GB"),
            stream("cast", "Castellano 1080p WEB-DL 3 GB"),
        )
        assertEquals(listOf("lat", "cast", "eng"), order(null, phone, *streams))
        assertEquals("eng", order(StreamLanguage.ENGLISH, phone, *streams).first())
    }

    @Test
    fun leavesCinemaRecordingsAndUnplayableFormatsLast() {
        assertEquals(
            listOf("eng", "av1", "cam"),
            order(
                StreamLanguage.LATINO, phone,
                stream("cam", "Latino 1080p HDCAM 3 GB"),
                stream("av1", "Latino 1080p AV1 WEB-DL 2 GB"),
                stream("eng", "English 720p WEB-DL 1 GB"),
            ),
        )
    }

    @Test
    fun avoidsHugeFilesOnAPhone() {
        val streams = arrayOf(stream("remux", "Latino 1080p REMUX 34 GB"), stream("web", "Latino 1080p WEB-DL 6 GB"))
        assertEquals("web", order(null, phone, *streams).first())
        assertEquals("remux", order(null, DeviceVideoSupport(), *streams).first())
    }
}
