package com.nuvio.app.features.livetv

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LiveTvGuideTest {
    private fun channel(name: String, vararg guideIds: String) =
        LiveChannel(id = name, name = name, group = "", sources = emptyList(), guideIds = guideIds.toList())

    private val now = parseXmltvTime("20261230213000 -0300")!!
    private val guide = parseXmltv(
        """
        <?xml version="1.0"?><tv>
        <channel id="Canal.TVN.(Chile).cl"><display-name lang="es">TVN (Chile)</display-name></channel>
        <channel id="Canal.A&amp;E.cl"><display-name>A&amp;E</display-name><icon src="x" /></channel>
        <channel id="vacio"><display-name>Vacío</display-name></channel>
        <programme start="20261230220000 -0300" stop="20261230233000 -0300" channel="Canal.TVN.(Chile).cl"><title>Película &quot;X&quot;</title></programme>
        <programme channel="Canal.TVN.(Chile).cl" start="20261231000000 +0000" stop="20261231010000 +0000">
          <title lang="es"><![CDATA[24 Horas & más]]></title><desc>Noticias &#38; tiempo</desc></programme>
        <programme start="20240101000000 -0300" stop="20240101010000 -0300" channel="Canal.A&amp;E.cl"><title>Viejo</title></programme>
        <programme start="20261230210000 -0300" stop="20261230220000 -0300" channel="Canal.A&amp;E.cl"><title/></programme>
        </tv>
        """.trimIndent(),
        now,
    )

    @Test
    fun readsTimes() {
        assertEquals(0L, parseXmltvTime("19700101000000 +0000"))
        assertEquals(1_798_677_000_000L, now)
        assertEquals(now, parseXmltvTime("20261231003000"))
        assertEquals(951_782_400_000L, parseXmltvTime("20000229000000 +0000"))
        assertNull(parseXmltvTime("mañana"))
    }

    @Test
    fun tellsWhatIsOnAirAndNext() {
        val programmes = guide.of(channel("TVN"))
        assertEquals(LiveProgramme(now - 1_800_000, now + 1_800_000, "24 Horas & más", "Noticias & tiempo"), programmes.onAir(now))
        assertEquals(listOf("Película \"X\""), programmes.upcoming(now).map { it.title })
        assertEquals(programmes, guide.of(channel("Otro nombre", "no-existe", "Canal.TVN.(Chile).cl")))
    }

    @Test
    fun leavesOutOldAndUntitledProgrammes() {
        assertEquals(emptyList(), guide.of(channel("A&E")))
        assertEquals(emptyList(), guide.of(channel("Vacío")))
    }

    @Test
    fun theFirstGuideWins() {
        val other = parseXmltv(
            "<channel id=\"1\"><display-name>TVN</display-name></channel><channel id=\"2\"><display-name>Mega</display-name></channel>" +
                "<programme start=\"20261230210000 -0300\" stop=\"20261230220000 -0300\" channel=\"1\"><title>B</title></programme>" +
                "<programme start=\"20261230210000 -0300\" stop=\"20261230220000 -0300\" channel=\"2\"><title>C</title></programme>",
            now,
        )
        val both = guide + other
        assertEquals("24 Horas & más", both.of(channel("TVN HD")).onAir(now)?.title)
        assertEquals("C", both.of(channel("Mega")).onAir(now)?.title)
    }

    @Test
    fun comparesNames() {
        assertEquals("chilevision", "Chilevisión HD".guideName())
        assertEquals("13", "Canal 13".guideName())
        assertEquals("cnn", "CNN Chile".guideName())
        assertEquals("canal hd", "Canal HD".guideName())
    }

    @Test
    fun findsTheGuidesOfAPlaylist() {
        assertEquals(
            listOf("https://a.cl/g.xml.gz", "https://b.cl/g.xml"),
            parseM3uGuides("\n#EXTM3U x-tvg-url=\"https://a.cl/g.xml.gz, https://b.cl/g.xml\" refresh=\"1\"\n#EXTINF:-1,A\nhttps://e.com/a"),
        )
        assertEquals(emptyList(), parseM3uGuides("#EXTINF:-1 url-tvg=\"https://a.cl\",A"))
    }
}
