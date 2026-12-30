package com.nuvio.app.features.streams

/** Audio language groups shown in the source list, in the order they are listed. */
enum class StreamLanguage(val key: String) {
    LATINO("latino"),
    CASTELLANO("castellano"),
    SPANISH("espanol"),
    ENGLISH("ingles"),
    SUBTITLED("subtitulado"),
    OTHER("otros"),
    UNKNOWN("sin_identificar"),
    ;

    companion object {
        fun fromKey(key: String?): StreamLanguage? = entries.firstOrNull { it.key == key }
    }
}

/** What the release text says about a stream. Bigger ranks are better. */
internal data class StreamTraits(
    val languages: Set<StreamLanguage>,
    val resolution: Int,
    val sourceRank: Int,
    val sizeBytes: Long,
    val isCached: Boolean,
) {
    val isCinemaRecording: Boolean get() = sourceRank == CAM_RANK
}

private const val START = "(?<![\\p{L}\\p{N}])"
private const val END = "(?![\\p{L}\\p{N}])"

private fun word(pattern: String) = Regex("$START(?:$pattern)$END", RegexOption.IGNORE_CASE)

private const val SUBTITLE_WORDS =
    "(?:multi[ ._-]?)?(?:v\\.?o\\.?s\\.?(?:e|es|t|tfr)?|subs?|subbed|subtitulad[oa]s?|subt[ií]tulos?|subtitles?)"
private const val SUBTITLE_LANGUAGES =
    "esp(?:a[ñn]ol)?|spa(?:nish)?|lat(?:ino)?|castellano|cast|eng(?:lish)?|ingl[eé]s"
private val subtitleMention = word(
    SUBTITLE_WORDS + "(?:[ ._:-]+(?:en[ ._-]+)?(?:$SUBTITLE_LANGUAGES))+",
)
private val bareSubtitleMention = word(SUBTITLE_WORDS)
private val leadingSubtitleMention = word(
    "(?:esp(?:a[ñn]ol)?|spa(?:nish)?|lat(?:ino)?|castellano|eng(?:lish)?|ingl[eé]s)[ ._-]*(?:subs?|subbed|subtitles?)",
)
private val spanishSubtitles = word(
    "v\\.?o\\.?s\\.?e|vose|subtitulad[oa]s?|subt[ií]tulos?|" +
        "subs?[ ._:-]+(?:en[ ._-]+)?(?:esp(?:a[ñn]ol)?|spa(?:nish)?|lat(?:ino)?|castellano|cast)|" +
        "(?:esp(?:a[ñn]ol)?|spa(?:nish)?|lat(?:ino)?|castellano)[ ._-]*subs?",
)
private val latino = word(
    "latino|latam|lat|es[-_](?:419|mx|la)|spa(?:nish)?[ ._-]*\\(?lat(?:in(?:o|[ ._-]?america[n]?)?)?\\)?|" +
        "espa[ñn]ol[ ._-]*\\(?lat(?:ino(?:am[eé]rica)?)?\\)?|audio[ ._-]*latino|dual[ ._-]*lat(?:ino)?|latin[ ._-]*(?:spanish|american?)",
)
private val castellano = word("castellano|castilian|\\[cast\\]|es[-_]es|european[ ._-]*spanish|spanish[ ._-]*\\(?spain\\)?|espa[ñn]ol[ ._-]*\\(?espa[ñn]a\\)?")
private val spanish = word("spanish|espa[ñn]ol|esp|spa")
private val english = word("english|ingl[eé]s|eng")
private val otherLanguage = word(
    "french|truefrench|vff|vostfr|fran[cç]ais|german|deutsch|italian|italiano|ita|portuguese|portugu[eê]s|dublado|pt[-_]br|" +
        "russian|rus|hindi|tamil|telugu|japanese|jpn|korean|kor|chinese|mandarin|polish|turkish|arabic|ukrainian|dutch|czech|hungarian",
)

private val latinAmericanFlags = listOf("🇲🇽", "🇦🇷", "🇨🇱", "🇨🇴", "🇵🇪")
private val englishFlags = listOf("🇬🇧", "🇺🇸")
private val otherFlags = listOf(
    "🇫🇷", "🇩🇪", "🇮🇹", "🇧🇷", "🇵🇹", "🇷🇺", "🇮🇳", "🇯🇵", "🇰🇷", "🇨🇳", "🇵🇱", "🇹🇷", "🇸🇦", "🇺🇦", "🇳🇱", "🇨🇿", "🇭🇺",
)
private const val SPAIN_FLAG = "🇪🇸"

private const val FILE_ICON = "📁"
private val subtitleTrackList = Regex("(?:📝|💬)[^\\n]*")

private val resolution4k = word("2160p?|4k|uhd")
private val resolution1440 = word("1440p?|2k|qhd")
private val resolution1080 = word("1080[pi]?|fhd|full[ ._-]?hd")
private val resolution720 = word("720p?|hd")
private val resolution576 = word("576[pi]?")
private val resolution480 = word("480[pi]?|sd")
private val resolution360 = word("360p?")

private val cam = word("cam|camrip|hd[ ._-]?cam|ts|hd[ ._-]?ts|telesync|telecine|tc|hdtc|scr|screener|dvdscr")
private val remux = word("(?:bd|br|uhd)?[ ._-]?remux")
private val bluray = word("blu[ ._-]?ray|bdrip|brrip|bd|bdmv")
private val webDl = word("web[ ._-]?dl")
private val webRip = word("web[ ._-]?rip|web")
private val hdtv = word("hdtv|hdrip|dvdrip|dvd|tvrip|pdtv")

private val sizePattern = Regex("(\\d+(?:[.,]\\d+)?)\\s*(TB|TiB|GB|GiB|MB|MiB)$END", RegexOption.IGNORE_CASE)

private const val CAM_RANK = 0
private const val UNKNOWN_SOURCE_RANK = 2

internal fun StreamItem.releaseText(): String = listOfNotNull(
    name,
    title.takeIf { it != name },
    description,
    behaviorHints.filename,
    clientResolve?.filename,
    clientResolve?.torrentName,
).joinToString("\n")

internal fun StreamItem.streamTraits(): StreamTraits {
    val parsed = clientResolve?.stream?.raw?.parsed
    val text = releaseText()
    return StreamTraits(
        languages = detectStreamLanguages(
            text = text,
            declared = parsed?.languages.orEmpty(),
            releaseNames = listOfNotNull(behaviorHints.filename, clientResolve?.filename, clientResolve?.torrentName),
        ),
        resolution = parsed?.resolution?.let(::detectResolution)?.takeIf { it > 0 } ?: detectResolution(text),
        sourceRank = detectSourceRank(listOfNotNull(parsed?.quality, text).joinToString("\n")),
        sizeBytes = behaviorHints.videoSize?.takeIf { it > 0 }
            ?: clientResolve?.stream?.raw?.size?.takeIf { it > 0 }
            ?: detectSize(text),
        isCached = clientResolve?.isCached == true ||
            debridCacheStatus?.state == StreamDebridCacheState.CACHED ||
            "⚡" in text,
    )
}

/**
 * Most addons only repeat what the release name says, so anything unclear stays
 * [StreamLanguage.UNKNOWN] instead of being guessed. A dual release belongs to every
 * language it names.
 *
 * [releaseNames] are the file and torrent names, when the addon sends them apart from [text].
 */
internal fun detectStreamLanguages(
    text: String,
    declared: List<String> = emptyList(),
    releaseNames: List<String> = emptyList(),
): Set<StreamLanguage> {
    // AIOStreams lists audio after one icon and subtitles after another, on the same line.
    val subtitleTracks = subtitleTrackList.findAll(text).joinToString("\n") { it.value }
    val audioText = (text.replace(subtitleTrackList, "\n") + "\n" + declared.joinToString("\n") { it.toLanguageName() })
        .withoutSubtitleMentions()
    val releaseText = (releaseNames + text.substringAfter(FILE_ICON, "")).joinToString("\n").withoutSubtitleMentions()

    val found = linkedSetOf<StreamLanguage>()
    found += spanishVariants(audioText, releaseText)
    if (english.containsMatchIn(audioText) || englishFlags.any { it in audioText }) found += StreamLanguage.ENGLISH
    val hasSpanishAudio = found.any { it != StreamLanguage.ENGLISH }
    if (!hasSpanishAudio && (spanishSubtitles.containsMatchIn(text) || subtitleTracks.namesSpanish())) {
        found += StreamLanguage.SUBTITLED
    }
    if (found.isEmpty() && (otherLanguage.containsMatchIn(audioText) || otherFlags.any { it in audioText })) {
        found += StreamLanguage.OTHER
    }
    return found.ifEmpty { setOf(StreamLanguage.UNKNOWN) }
}

private fun spanishVariants(audioText: String, releaseText: String): Set<StreamLanguage> {
    val isLatino = latino.containsMatchIn(audioText) || latinAmericanFlags.any { it in audioText }
    val isCastellano = castellano.containsMatchIn(audioText)
    val isSpanish = spanish.containsMatchIn(audioText.replace(latino, " ")) || SPAIN_FLAG in audioText
    // Some addons tag every Spanish release as both "Latino" and "Spanish". Then the release name
    // decides: one that says Spanish and never Latino is not a Latino release.
    val latinoIsOnlyATag = isLatino && isSpanish &&
        spanish.containsMatchIn(releaseText) && !latino.containsMatchIn(releaseText)
    return buildSet {
        if (isLatino && !latinoIsOnlyATag) add(StreamLanguage.LATINO)
        if (isCastellano) add(StreamLanguage.CASTELLANO)
        if (isEmpty() && isSpanish) add(StreamLanguage.SPANISH)
    }
}

// "SUBS LATINO" says nothing about the audio, so those mentions go before looking for it.
private fun String.withoutSubtitleMentions(): String =
    replace(subtitleMention, " ").replace(leadingSubtitleMention, " ").replace(bareSubtitleMention, " ")

private fun String.namesSpanish(): Boolean =
    latino.containsMatchIn(this) || castellano.containsMatchIn(this) || spanish.containsMatchIn(this) ||
        SPAIN_FLAG in this || latinAmericanFlags.any { it in this }

private fun String.toLanguageName(): String = when (trim().lowercase()) {
    "es", "spa" -> "spanish"
    "la", "lat", "es-419", "es-mx" -> "latino"
    "en", "eng" -> "english"
    "fr" -> "french"
    "de" -> "german"
    "it" -> "italian"
    "pt" -> "portuguese"
    "ru" -> "russian"
    "hi" -> "hindi"
    "ja" -> "japanese"
    "ko" -> "korean"
    "zh" -> "chinese"
    else -> this
}

internal fun detectResolution(text: String): Int = when {
    resolution4k.containsMatchIn(text) -> 2160
    resolution1440.containsMatchIn(text) -> 1440
    resolution1080.containsMatchIn(text) -> 1080
    resolution720.containsMatchIn(text) -> 720
    resolution576.containsMatchIn(text) -> 576
    resolution480.containsMatchIn(text) -> 480
    resolution360.containsMatchIn(text) -> 360
    else -> 0
}

internal fun detectSourceRank(text: String): Int = when {
    cam.containsMatchIn(text) -> CAM_RANK
    remux.containsMatchIn(text) -> 6
    bluray.containsMatchIn(text) -> 5
    webDl.containsMatchIn(text) -> 4
    webRip.containsMatchIn(text) -> 3
    hdtv.containsMatchIn(text) -> 1
    else -> UNKNOWN_SOURCE_RANK
}

private fun detectSize(text: String): Long {
    val match = sizePattern.find(text) ?: return 0L
    val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return 0L
    val unit = when (match.groupValues[2].first().uppercaseChar()) {
        'T' -> 1024.0 * 1024.0 * 1024.0 * 1024.0
        'G' -> 1024.0 * 1024.0 * 1024.0
        else -> 1024.0 * 1024.0
    }
    return (amount * unit).toLong()
}

/**
 * Best first. A cinema recording goes last whatever resolution it claims, and a stream that is
 * ready to play goes ahead of an equal one that is not.
 */
private val bestQualityFirst: Comparator<Pair<StreamItem, StreamTraits>> =
    compareBy<Pair<StreamItem, StreamTraits>> { (_, traits) -> traits.sourceRank == CAM_RANK }
        .thenByDescending { (_, traits) -> traits.resolution }
        .thenByDescending { (_, traits) -> traits.isCached }
        .thenByDescending { (_, traits) -> traits.sourceRank }
        .thenByDescending { (_, traits) -> traits.sizeBytes }

/**
 * The streams of every addon regrouped by audio language, best quality first within each. Recordings
 * made in a cinema only show while there is nothing else.
 */
internal fun List<AddonStreamGroup>.groupedByLanguage(): Map<StreamLanguage, List<StreamItem>> {
    val ranked = flatMap { it.streams }
        .map { it to it.streamTraits() }
        .sortedWith(bestQualityFirst)
        .let { all -> all.filterNot { (_, traits) -> traits.isCinemaRecording }.ifEmpty { all } }
    return StreamLanguage.entries
        .associateWith { language -> ranked.filter { (_, traits) -> language in traits.languages }.map { it.first } }
        .filterValues { it.isNotEmpty() }
}
