package com.nuvio.app.features.player

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerSeekThumbnailsTest {
    @Test
    fun onlyReadsVideoFiles() {
        assertTrue(canReadSeekThumbnails("https://cdn.example.com/dl/movie.mkv?token=1", null))
        assertTrue(canReadSeekThumbnails("file:///data/user/0/app/movie.mp4", null))
        assertFalse(canReadSeekThumbnails("https://cdn.example.com/live/index.m3u8?x=1", null))
        assertFalse(canReadSeekThumbnails("https://cdn.example.com/play/12", "HLS"))
        assertFalse(canReadSeekThumbnails("http://127.0.0.1:8090/stream", null))
        assertFalse(canReadSeekThumbnails("torrent://abc?index=1", null))
    }
}
