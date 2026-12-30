package com.nuvio.app.features.livetv

data class LiveProgramme(val startMs: Long, val endMs: Long, val title: String, val description: String? = null)

/** What the channels broadcast, read from XMLTV guides. */
class LiveGuide internal constructor(
    private val programmes: Map<String, List<LiveProgramme>> = emptyMap(),
    private val idsByName: Map<String, String> = emptyMap(),
) {
    val isEmpty: Boolean get() = programmes.isEmpty()

    /** The programmes of [channel] in order, or none when no guide has it. */
    fun of(channel: LiveChannel): List<LiveProgramme> =
        channel.guideIds.firstNotNullOfOrNull { programmes[it] }
            ?: idsByName[channel.name.guideName()]?.let { programmes[it] }
            ?: emptyList()

    /** The guides that come first win, as each channel is taken whole from one of them. */
    internal operator fun plus(other: LiveGuide) =
        LiveGuide(other.programmes + programmes, other.idsByName + idsByName)
}

internal fun List<LiveProgramme>.onAir(nowMs: Long): LiveProgramme? = firstOrNull { nowMs >= it.startMs && nowMs < it.endMs }

internal fun List<LiveProgramme>.upcoming(nowMs: Long): List<LiveProgramme> = filter { it.startMs > nowMs }

private const val HOUR_MS = 3_600_000L
private const val PAST_MS = 6 * HOUR_MS
private const val AHEAD_MS = 36 * HOUR_MS

/**
 * Reads an XMLTV guide, keeping only what is near [nowMs]. A guide can be tens of megabytes long, so
 * it is walked once instead of being turned into a tree.
 */
internal fun parseXmltv(text: String, nowMs: Long): LiveGuide {
    val programmes = HashMap<String, MutableList<LiveProgramme>>()
    val names = HashMap<String, String>()
    forEachElement(text, "channel") { attributes, body ->
        val id = attribute(attributes, "id") ?: return@forEachElement
        forEachElement(body, "display-name") { _, name -> names.getOrPut(name.unescapeXml().guideName()) { id } }
        names.getOrPut(id.guideName()) { id }
    }
    forEachElement(text, "programme") { attributes, body ->
        val start = attribute(attributes, "start")?.let(::parseXmltvTime) ?: return@forEachElement
        val end = attribute(attributes, "stop")?.let(::parseXmltvTime) ?: return@forEachElement
        if (end <= start || end < nowMs - PAST_MS || start > nowMs + AHEAD_MS) return@forEachElement
        val channel = attribute(attributes, "channel") ?: return@forEachElement
        val title = firstElement(body, "title")?.takeIf { it.isNotEmpty() } ?: return@forEachElement
        programmes.getOrPut(channel) { mutableListOf() } +=
            LiveProgramme(start, end, title, firstElement(body, "desc")?.takeIf { it.isNotEmpty() })
    }
    return LiveGuide(
        programmes = programmes.mapValues { (_, list) -> list.sortedBy { it.startMs }.distinctBy { it.startMs } },
        // A channel without programmes would hide the same one of another guide.
        idsByName = names.filterValues { it in programmes },
    )
}

private inline fun forEachElement(text: String, name: String, action: (attributes: String, body: String) -> Unit) {
    val open = "<$name"
    val close = "</$name>"
    var at = 0
    while (true) {
        val start = text.indexOf(open, at)
        if (start < 0) return
        val afterName = start + open.length
        val tagEnd = text.indexOf('>', afterName)
        if (tagEnd < 0) return
        at = tagEnd + 1
        // "<channel-x" is another element.
        if (text[afterName] != '>' && text[afterName] != '/' && !text[afterName].isWhitespace()) continue
        if (text[tagEnd - 1] == '/') continue
        val end = text.indexOf(close, tagEnd)
        if (end < 0) return
        at = end + close.length
        action(text.substring(afterName, tagEnd), text.substring(tagEnd + 1, end))
    }
}

private fun firstElement(body: String, name: String): String? {
    var found: String? = null
    forEachElement(body, name) { _, value -> if (found == null) found = value.unescapeXml().trim() }
    return found
}

private fun attribute(attributes: String, name: String): String? {
    var at = attributes.indexOf("$name=")
    while (at > 0 && !attributes[at - 1].isWhitespace()) at = attributes.indexOf("$name=", at + 1)
    if (at < 0) return null
    val quote = attributes.getOrNull(at + name.length + 1)?.takeIf { it == '"' || it == '\'' } ?: return null
    val start = at + name.length + 2
    val end = attributes.indexOf(quote, start)
    return if (end < 0) null else attributes.substring(start, end).unescapeXml()
}

private val entity = Regex("&(#x[0-9a-fA-F]{1,6}|#[0-9]{1,7}|amp|lt|gt|quot|apos);")

internal fun String.unescapeXml(): String {
    val plain = if (startsWith("<![CDATA[")) removePrefix("<![CDATA[").removeSuffix("]]>") else this
    if ('&' !in plain) return plain
    return entity.replace(plain) { match ->
        when (val name = match.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos" -> "'"
            else -> {
                val code = if (name[1] == 'x') name.drop(2).toInt(16) else name.drop(1).toInt()
                when {
                    code in 1..0xFFFF -> code.toChar().toString()
                    code in 0x10000..0x10FFFF -> charArrayOf(
                        (0xD800 + ((code - 0x10000) shr 10)).toChar(),
                        (0xDC00 + ((code - 0x10000) and 0x3FF)).toChar(),
                    ).concatToString()
                    else -> ""
                }
            }
        }
    }
}

private val xmltvTime = Regex("(\\d{4})(\\d{2})(\\d{2})(\\d{2})(\\d{2})(\\d{2})?(?:\\s*([+-])(\\d{2}):?(\\d{2}))?")

/** Epoch milliseconds of a time such as `20261230210000 -0300`. Without an offset it is UTC. */
internal fun parseXmltvTime(value: String): Long? {
    val parts = xmltvTime.matchEntire(value.trim())?.groupValues ?: return null
    fun number(index: Int) = parts[index].toLongOrNull() ?: 0L
    val month = number(2)
    if (month !in 1..12 || number(3) !in 1..31) return null
    // Days since 1970, counting the years from March so that February comes last.
    val year = if (month <= 2) number(1) - 1 else number(1)
    val dayOfYear = (153 * (if (month > 2) month - 3 else month + 9) + 2) / 5 + number(3) - 1
    val days = year * 365 + year / 4 - year / 100 + year / 400 + dayOfYear - 719_468
    val minutes = (days * 24 + number(4)) * 60 + number(5)
    val offset = (number(8) * 60 + number(9)) * (if (parts[7] == "-") -1 else 1)
    return ((minutes - offset) * 60 + number(6)) * 1000
}

private val noise = Regex("\\b(?:canal|hd|fhd|uhd|sd|4k|chile|en vivo|cl)\\b")
private val notLetters = Regex("[^a-z0-9ñ]+")
private const val ACCENTED = "áéíóúüàèìòùâêîôûãõç"
private const val PLAIN = "aeiouuaeiouaeiouaoc"

/** The name guides and playlists share: "Canal.TVN.(Chile).cl", "TVN HD" and "TVN" are the same. */
internal fun String.guideName(): String {
    val simple = lowercase().map { char ->
        val at = ACCENTED.indexOf(char)
        if (at >= 0) PLAIN[at] else char
    }.joinToString("").replace(notLetters, " ").trim()
    return simple.replace(noise, " ").replace(Regex("\\s+"), " ").trim().ifEmpty { simple }
}

private val guideAttribute = Regex("(?:x-tvg-url|url-tvg)\\s*=\\s*\"([^\"]+)\"", RegexOption.IGNORE_CASE)

/** The guides a playlist declares in its first line. */
internal fun parseM3uGuides(text: String): List<String> {
    val header = text.lineSequence().firstOrNull { it.isNotBlank() }?.takeIf { "#EXTM3U" in it } ?: return emptyList()
    return guideAttribute.findAll(header)
        .flatMap { it.groupValues[1].split(',') }
        .map { it.trim() }
        .filter { it.startsWith("http") }
        .distinct()
        .toList()
}
