package com.nuvio.app.features.livetv

import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiveTvCheckTest {
    private val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1\nlow/a.m3u8?t=1\n#EXT-X-STREAM-INF:BANDWIDTH=2\n/high/b.m3u8\n"
    private val media = "#EXTM3U\n#EXTINF:5,\n1.ts\n#EXTINF:5,\n2.ts\n"

    private fun opens(vararg pages: Pair<String, String>): Boolean {
        val server = pages.toMap()
        var result: Result<Boolean>? = null
        val check: suspend () -> Boolean = {
            deliversVideo(LiveStream("https://e.com/tv/live.m3u8")) { url, _, _ ->
                server[url]?.let { LiveResponse(url, it.encodeToByteArray()) }
            }
        }
        check.startCoroutine(Continuation(EmptyCoroutineContext) { result = it })
        return result!!.getOrThrow()
    }

    @Test
    fun followsThePlaylistToTheVideo() {
        assertTrue(opens("https://e.com/tv/live.m3u8" to media, "https://e.com/tv/2.ts" to "G"))
        assertTrue(
            opens(
                "https://e.com/tv/live.m3u8" to master,
                "https://e.com/tv/low/a.m3u8?t=1" to media,
                "https://e.com/tv/low/2.ts" to "G",
            ),
        )
        assertTrue(
            opens("https://e.com/tv/live.m3u8" to master, "https://e.com/high/b.m3u8" to media, "https://e.com/high/2.ts" to "G"),
        )
    }

    @Test
    fun findsSignalsThatOnlyAnswerWithAPlaylist() {
        assertFalse(opens())
        assertFalse(opens("https://e.com/tv/live.m3u8" to media))
        assertFalse(opens("https://e.com/tv/live.m3u8" to media, "https://e.com/tv/2.ts" to ""))
        assertFalse(opens("https://e.com/tv/live.m3u8" to master))
        assertFalse(opens("https://e.com/tv/live.m3u8" to "#EXTM3U\n"))
        assertFalse(opens("https://e.com/tv/live.m3u8" to "<html>No disponible</html>"))
        assertFalse(opens("https://e.com/tv/live.m3u8" to ""))
    }

    @Test
    fun leavesOtherFormatsToThePlayer() {
        assertTrue(opens("https://e.com/tv/live.m3u8" to "<?xml version=\"1.0\"?><MPD></MPD>"))
        assertTrue(opens("https://e.com/tv/live.m3u8" to "G@video"))
    }

    @Test
    fun resolvesAddresses() {
        assertEquals("https://b.com/x.ts", resolveAddress("https://e.com/a/b.m3u8", "https://b.com/x.ts"))
        assertEquals("https://b.com/x.ts", resolveAddress("https://e.com/a/b.m3u8", "//b.com/x.ts"))
        assertEquals("https://e.com/a/x.ts?u=http://c", resolveAddress("https://e.com/a/b.m3u8?p=/q/", "x.ts?u=http://c"))
        assertEquals("https://e.com/x.ts", resolveAddress("https://e.com", "x.ts"))
    }

    @Test
    fun triesThePreferredSourceFirst() {
        val web = LiveSource.Direct("https://e.com/1.m3u8")
        val backup = LiveSource.Direct("https://e.com/2.m3u8")
        val youTube = LiveSource.YouTube("https://www.youtube.com/@canal")
        val channel = LiveChannel("id", "Canal", "Grupo", sources = listOf(web, backup, youTube))
        assertEquals(listOf(web, backup, youTube), channel.sourcesPreferring(null))
        assertEquals(listOf(youTube, web, backup), channel.sourcesPreferring(LiveSourceKind.YOUTUBE))
        assertEquals(listOf(web, backup, youTube), channel.sourcesPreferring(LiveSourceKind.WEB))
        assertEquals(listOf(LiveSourceKind.WEB, LiveSourceKind.YOUTUBE), channel.sourceKinds)
    }
}
