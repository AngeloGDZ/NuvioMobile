package com.nuvio.app.features.livetv

/** Chilean channels and many cable ones, renewed every day. */
internal const val INCLUDED_GUIDE = "https://epgshare01.online/epgshare01/epg_ripper_CL1.xml.gz"

private val NATIONAL_GUIDE_IDS = mapOf(
    "tvn" to "Canal.TVN.(Chile).cl",
    "24horas" to "Canal.24.Horas.(Chile).cl",
    "mega" to "Canal.Mega.(Chile).cl",
    "chv" to "Canal.Chilevisión.(CHV).cl",
    "canal13" to "Canal.13.de.Chile.cl",
    "lared" to "Canal.La.Red.(Chile).cl",
)

/**
 * Chilean channels, from what each one broadcasts itself: its verified YouTube channel and the signal
 * of its own site. A YouTube channel is stored, never a video, because every broadcast has a new one.
 */
internal fun nationalChannels(group: String): List<LiveChannel> {
    fun channel(id: String, name: String, website: String, vararg sources: LiveSource) = LiveChannel(
        id = "cl:$id",
        name = name,
        group = group,
        sources = sources.toList(),
        website = website,
        guideIds = listOfNotNull(NATIONAL_GUIDE_IDS[id]),
    )
    fun youTube(handle: String) = LiveSource.YouTube("https://www.youtube.com/@$handle")
    fun signal(url: String) = LiveSource.Direct(url)
    return listOf(
        channel(
            "tvn", "TVN", "https://www.tvn.cl/en-vivo",
            signal("https://mdstrm.com/live-stream-playlist-v/555c9a91eb4886825b07ee7b.m3u8"),
            youTube("TVN_Chile"),
        ),
        channel(
            "24horas", "24 Horas", "https://www.24horas.cl/envivo/",
            youTube("24Horas_TVNChile"),
            signal("https://mdstrm.com/live-stream-playlist/689ba606ecfe7915e1f8f741.m3u8"),
        ),
        channel(
            "mega", "Mega", "https://www.mega.cl/",
            signal("https://unlimited1-cl-isp.dps.live/mega/mega.smil/playlist.m3u8"),
            signal("https://unlimited2-cl-isp.dps.live/mega/mega.smil/playlist.m3u8"),
        ),
        channel("meganoticias", "Meganoticias", "https://www.meganoticias.cl/", youTube("Meganoticiasoficial")),
        channel(
            "chv", "Chilevisión", "https://www.chilevision.cl/senal-online",
            signal("https://redirector.dps.live/hls/chv/playlist.m3u8"),
            youTube("Chilevision"),
        ),
        channel(
            "chvnoticias", "CHV Noticias", "https://www.chvnoticias.cl/senal-online/",
            youTube("CHVNoticiasTV"),
            signal("https://mdstrm.com/live-stream-playlist/6491ced935a5833c47dd7f41.m3u8"),
        ),
        channel("canal13", "Canal 13", "https://www.13.cl/en-vivo", youTube("El13Chile")),
        channel("t13", "T13", "https://www.t13.cl/en-vivo", youTube("T13_cl")),
        channel(
            "lared", "La Red", "https://www.lared.cl/senal-online",
            signal("https://alba-cl-lared-lared.stream.mediatiquestream.com/index.m3u8"),
        ),
    )
}
