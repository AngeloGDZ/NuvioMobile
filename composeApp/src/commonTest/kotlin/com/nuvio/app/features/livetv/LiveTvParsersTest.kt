package com.nuvio.app.features.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveTvParsersTest {
    @Test
    fun readsPlaylist() {
        val channels = parseM3u(
            """
            #EXTM3U
            #EXTINF:-1 tvg-id="a.cl" tvg-logo="https://e.com/a.png" group-title="Noticias;General",Canal Uno, Chile (1080p)
            #EXTVLCOPT:http-referrer=https://e.com/
            https://e.com/a.m3u8
            #EXTINF:-1 group-title="Noticias",Canal Uno, Chile (720p)
            https://e.com/b.m3u8|User-Agent=Test&Referer=https://r.com/
            #EXTINF:-1,Canal Dos
            https://www.youtube.com/@canaldos
            #EXTINF:-1,Sin enlace
            """.trimIndent(),
            "Mi lista",
        )
        assertEquals(listOf("Canal Uno, Chile", "Canal Dos"), channels.map { it.name })
        assertEquals(listOf("Noticias", "Mi lista"), channels.map { it.group })
        assertEquals("https://e.com/a.png", channels[0].logo)
        assertEquals(
            listOf<LiveSource>(
                LiveSource.Direct("https://e.com/a.m3u8", mapOf("Referer" to "https://e.com/")),
                LiveSource.Direct("https://e.com/b.m3u8", mapOf("User-Agent" to "Test", "Referer" to "https://r.com/")),
            ),
            channels[0].sources,
        )
        assertEquals(listOf<LiveSource>(LiveSource.YouTube("https://www.youtube.com/@canaldos")), channels[1].sources)
    }

    @Test
    fun findsLivePageOfYouTubeChannels() {
        assertEquals("https://www.youtube.com/@canal/live", youTubeLivePage("https://www.youtube.com/@canal"))
        assertEquals("https://www.youtube.com/@canal/live", youTubeLivePage("https://youtube.com/@canal/live?x=1"))
        assertEquals("https://www.youtube.com/channel/UC1/live", youTubeLivePage("https://www.youtube.com/channel/UC1/"))
        assertNull(youTubeLivePage("https://www.youtube.com/watch?v=abcdefghijk"))
        assertNull(youTubeLivePage("https://youtu.be/abcdefghijk"))
        assertEquals("abcdefghijk", youTubeVideoId("https://www.youtube.com/watch?v=abcdefghijk&t=1"))
        assertEquals("abcdefghijk", youTubeVideoId("https://youtu.be/abcdefghijk"))
    }

    @Test
    fun onlyBroadcastsOnAirCount() {
        val video = """<link rel="canonical" href="https://www.youtube.com/watch?v=abcdefghijk">"""
        assertEquals("abcdefghijk", parseLiveVideoId("$video {\"isLive\":true}"))
        assertEquals("abcdefghijk", parseLiveVideoId("$video {\"isLiveNow\":true}"))
        assertNull(parseLiveVideoId("$video {\"isUpcoming\":true}"))
        assertNull(parseLiveVideoId("""<link rel="canonical" href="https://www.youtube.com/channel/UC1"> "isLive":true"""))
    }

    @Test
    fun readsAddonChannels() {
        val catalog = LiveAddonCatalog("k", "https://a.com/manifest.json", "tv.chile", "TV Chile", "tv", "todos", "Chile", false)
        val channels = parseAddonChannels(
            """{"metas":[{"id":"cl:1","type":"tv","name":"Uno","poster":"https://e.com/p.png"},{"id":"cl:2"}]}""",
            catalog,
        )
        assertEquals(listOf("Uno"), channels.map { it.name })
        assertEquals("Chile", channels.single().group)
        assertEquals("cl:1", (channels.single().sources.single() as LiveSource.Addon).channelId)
    }

    @Test
    fun nationalChannelsAreUnique() {
        val channels = nationalChannels("Nacionales")
        assertEquals(channels.size, channels.map { it.id }.toSet().size)
        assertEquals(emptyList(), channels.filter { it.sources.isEmpty() })
    }
}
