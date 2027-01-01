package com.nuvio.app.features.downloads

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadSpaceTest {
    private val gb = 1024L * 1024L * 1024L

    @Test
    fun keepsAReserveFree() {
        assertTrue(downloadFits(4 * gb, 5 * gb))
        assertFalse(downloadFits(4 * gb, 4 * gb + 100))
    }

    @Test
    fun countsOtherDownloadsAndTheReplacedFile() {
        assertFalse(downloadFits(4 * gb, 6 * gb, pendingBytes = 2 * gb))
        assertTrue(downloadFits(4 * gb, 2 * gb, releasedBytes = 3 * gb))
    }

    @Test
    fun anUnknownSizeDoesNotBlock() {
        assertTrue(downloadFits(null, 0))
        assertTrue(downloadFits(4 * gb, null))
    }

    @Test
    fun knowsExpiredLinks() {
        assertTrue(isExpiredDownloadLink(403))
        assertFalse(isExpiredDownloadLink(500))
    }
}
